package net.kingdomsmod.labour;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Economy;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.SettlementLevel;
import net.kingdomsmod.rule.TaxLevel;
import org.junit.jupiter.api.Test;

/** Runs whole settlements for months on the very data files the mod ships. */
class WorkforceTest {
	private static final Map<String, Trade> TRADES = load();
	private static final Economy.Tuning TUNING = new Economy.Tuning();

	private static Map<String, Trade> load() {
		Map<String, Trade> trades = new LinkedHashMap<>();

		try (Stream<Path> files = Files.list(Path.of("src/main/resources/data/kingdoms/kingdoms/profession"))) {
			Map<Integer, Map.Entry<String, Trade>> sorted = new java.util.TreeMap<>();

			for (Path file : files.toList()) {
				JsonElement json = JsonParser.parseString(Files.readString(file));
				Trade trade = Trade.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
				sorted.put(json.getAsJsonObject().get("sort").getAsInt(), Map.entry("kingdoms:" + file.getFileName().toString().replace(".json", ""), trade));
			}

			sorted.values().forEach(entry -> trades.put(entry.getKey(), entry.getValue()));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		return trades;
	}

	/** A world where a given share of the land around is rich, and a rich area lies every 300 blocks. */
	private record Land(double fraction) implements Workforce.Surveyor {
		@Override
		public Area home(String trade, Trade.Source source) {
			double full = source.richness() * (source.everywhere() + (1 - source.everywhere()) * fraction);
			return new Area(trade, 0, 0, 0, full, full);
		}

		@Override
		public Area far(String trade, Trade.Source source, List<Area> known) {
			int distance = 300 * known.size();
			return distance > 1500 ? null : new Area(trade, distance, 0, distance, source.richness(), source.richness());
		}
	}

	private static final class Town {
		final Workforce force = new Workforce();
		final Random random = new Random(5);
		final Land land;
		final Culture culture;
		final int level;
		final int people;
		final int soldiers;
		double satisfaction = 62;
		double treasury = 60;
		boolean hungry;
		Map<Resource, Double> stock = new EnumMap<>(Resource.class);
		int hungryDays;
		int unpaidDays;
		int parties;

		Town(Culture culture, SettlementLevel size, double land) {
			this.culture = culture;
			this.level = size.index();
			this.people = 12 + level * 9;
			this.soldiers = size.soldiers();
			this.land = new Land(land);
			stock.put(Resource.FOOD, people * 6.0);
			stock.put(Resource.WOOD, 40.0 + level * 40);
			stock.put(Resource.STONE, 30.0 + level * 50);
			stock.put(Resource.IRON, 8.0 + level * 20);
			stock.put(Resource.TOOLS, 5.0 + level * 5);
			force.found(hands(), TRADES, conditions(), land(), () -> "Aldo", random);
		}

		Land land() {
			return land;
		}

		int hands() {
			return (int) Math.round(people * TUNING.workforceShare);
		}

		Workforce.Conditions conditions() {
			return new Workforce.Conditions(level, people, people + soldiers, stock, resource -> Economy.capacity(people, TUNING),
					Economy.productivity(satisfaction) * (hungry ? TUNING.hungerOutput : 1), resource -> Economy.leaning(culture, resource), resource -> TUNING.prices[resource.ordinal()], Support.NONE);
		}

		void live(int days) {
			for (int i = 0; i < days; i++) {
				Workforce.Outcome outcome = force.passDay(hands(), TRADES, conditions(), land, () -> "Aldo", random);
				Economy.Result result = Economy.day(new Economy.Input(people, soldiers, satisfaction, TaxLevel.NORMAL, treasury, stock, outcome.work(), outcome.wages(), outcome.funding(),
						resource -> Economy.capacity(people, TUNING), 0, 0, 0), TUNING);
				stock = result.stock();
				satisfaction = result.satisfaction();
				treasury = result.treasury();
				hungry = result.hungry();
				hungryDays += hungry ? 1 : 0;
				unpaidDays += result.unpaid() ? 1 : 0;
				parties += outcome.departed().size();
				stock.forEach((resource, amount) -> assertTrue(amount >= -1e-9, resource + " fell below zero"));
			}
		}

		String describe() {
			StringBuilder text = new StringBuilder(culture + " " + level + ": mood " + Math.round(satisfaction) + ", coins " + Math.round(treasury) + ", hungry " + hungryDays + ", unpaid "
					+ unpaidDays + ", parties " + parties + ", " + stock);
			TRADES.keySet().forEach(trade -> text.append(' ').append(trade.substring(9)).append('=').append(force.count(trade)));
			return text.toString();
		}
	}

	@Test
	void everySettlementLivesOffItsOwnWork() {
		StringBuilder log = new StringBuilder();
		boolean good = true;

		for (Culture culture : Culture.values()) {
			for (SettlementLevel level : SettlementLevel.values()) {
				for (double land : new double[] {0, 0.5}) {
					Town town = new Town(culture, level, land);
					town.live(200);
					log.append(town.describe()).append('\n');
					good &= town.hungryDays < 10 && town.unpaidDays < 20 && town.satisfaction > 50;
				}
			}
		}

		System.out.println(log);
		assertTrue(good, log.toString());
	}

	@Test
	void peopleDoNotChangeTradeAllTheTime() {
		Town town = new Town(Culture.ROYAL, SettlementLevel.WALLED, 0.3);
		town.live(30);
		Map<Integer, String> before = new HashMap<>();
		int changes = 0;

		for (int day = 0; day < 60; day++) {
			town.force.workers().forEach(worker -> before.put(worker.id, worker.trade()));
			town.live(1);
			changes += (int) town.force.workers().stream().filter(worker -> !worker.trade().equals(before.get(worker.id))).count();
		}

		assertTrue(changes <= 30, changes + " changes in 60 days among " + town.force.workers().size() + " workers");
	}

	@Test
	void theRulerIsObeyedAtOnceWithinReason() {
		Town town = new Town(Culture.ROYAL, SettlementLevel.FORTIFIED, 0.3);
		town.force.order("kingdoms:miner", new Orders(Priority.URGENT, 8, 0));
		int before = town.force.count("kingdoms:miner");
		town.force.obey("kingdoms:miner", TRADES, town.conditions());
		assertTrue(town.force.count("kingdoms:miner") > before);
		town.live(12);
		assertEquals(8, town.force.count("kingdoms:miner"));
	}

	@Test
	void oneOrderDoesNotSwallowTheNext() {
		Town town = new Town(Culture.MARITIME, SettlementLevel.ENHANCED, 0.3);
		town.force.order("kingdoms:farmer", new Orders(Priority.HIGH, -1, 0));
		town.force.obey("kingdoms:farmer", TRADES, town.conditions());
		town.force.order("kingdoms:miner", new Orders(Priority.URGENT, 4, 1));
		town.force.obey("kingdoms:miner", TRADES, town.conditions());
		assertTrue(town.force.count("kingdoms:miner") >= 2, town.describe());
	}

	@Test
	void hungerComesBeforeOrders() {
		Town town = new Town(Culture.ROYAL, SettlementLevel.FORTIFIED, 0.3);
		town.force.order("kingdoms:mason", new Orders(Priority.URGENT, 99, 0));
		town.live(60);
		assertTrue(town.hungryDays < 12, town.describe());
		assertTrue(town.force.count("kingdoms:mason") > 4, town.describe());
	}

	@Test
	void expeditionsTakeTimeAndDrainTheLand() {
		Town town = new Town(Culture.ROYAL, SettlementLevel.FORTIFIED, 0.3);
		Trade miner = TRADES.get("kingdoms:miner");
		town.force.order("kingdoms:miner", new Orders(Priority.URGENT, 3, 0));
		town.live(8);
		List<Worker> members = town.force.candidates("kingdoms:miner");
		Party party = town.force.send("kingdoms:miner", miner, members, town.conditions(), town.land).orElseThrow();
		assertTrue(party.days >= 2);
		assertTrue(members.stream().allMatch(Worker::isAway));
		assertTrue(party.load.get(Resource.IRON) > 0);
		double carried = party.load.values().stream().mapToDouble(Double::doubleValue).sum();
		assertTrue(carried <= 40 * members.size() + 1e-6);
		double iron = town.stock.get(Resource.IRON);
		town.live(1);
		assertTrue(town.stock.get(Resource.IRON) <= iron + 1e-6, "nothing arrives before the party is back");
		town.live(party.days - 1);
		assertTrue(members.stream().noneMatch(Worker::isAway));
	}

	@Test
	void practiceMakesMasters() {
		Town town = new Town(Culture.NORDIC, SettlementLevel.ENHANCED, 0.5);
		town.live(120);
		Worker best = town.force.workers().stream().max(Comparator.comparingDouble(worker -> worker.skill(worker.trade()).practice())).orElseThrow();
		assertEquals(Grade.MASTER, best.grade());
		assertFalse(best.specialty().isEmpty() && !TRADES.get(best.trade()).specialties().isEmpty());
	}

	@Test
	void theWorkforceSurvivesSaving() {
		Town town = new Town(Culture.DESERT, SettlementLevel.SUPERPOWER, 0.1);
		town.force.setGoal(Resource.IRON, 123);
		town.live(9);
		JsonElement saved = Workforce.CODEC.encodeStart(JsonOps.INSTANCE, town.force).getOrThrow();
		Workforce loaded = Workforce.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
		assertEquals(saved, Workforce.CODEC.encodeStart(JsonOps.INSTANCE, loaded).getOrThrow());
		assertEquals(123, loaded.goal(Resource.IRON, 10));
		assertNotNull(loaded.worker(town.force.workers().getFirst().id));
	}
}
