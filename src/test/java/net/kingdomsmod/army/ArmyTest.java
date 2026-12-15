package net.kingdomsmod.army;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.kingdomsmod.rule.Resource;
import org.junit.jupiter.api.Test;

/** Army rules, on the very data files the mod ships. */
class ArmyTest {
	private static final Map<String, Unit> UNITS = units();
	private static final String RECRUIT = "kingdoms:recruit";
	private static final String SWORDSMAN = "kingdoms:swordsman";
	private static final String ARCHER = "kingdoms:archer";
	private static final String CAVALRY = "kingdoms:cavalry";
	private static final String GUARD = "kingdoms:royal_guard";
	private static final Army.Conditions VILLAGE = new Army.Conditions(0, 6, 0, 0, 3, true);
	private static final Army.Conditions CAPITAL = new Army.Conditions(4, 40, 4, 2, 6, true);

	private static Map<String, Unit> units() {
		Map<Integer, Map.Entry<String, Unit>> sorted = new TreeMap<>();

		try (Stream<Path> files = Files.list(Path.of("src/main/resources/data/kingdoms/kingdoms/unit"))) {
			for (Path file : files.toList()) {
				JsonElement json = JsonParser.parseString(Files.readString(file));
				sorted.put(json.getAsJsonObject().get("sort").getAsInt(),
						Map.entry("kingdoms:" + file.getFileName().toString().replace(".json", ""), Unit.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow()));
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		Map<String, Unit> result = new LinkedHashMap<>();
		sorted.values().forEach(entry -> result.put(entry.getKey(), entry.getValue()));
		return result;
	}

	private static Map<Resource, Double> stock(double each) {
		Map<Resource, Double> stock = new EnumMap<>(Resource.class);

		for (Resource resource : Resource.values()) {
			stock.put(resource, each);
		}

		return stock;
	}

	private static Army settled(int people, int level, int guards) {
		Army army = new Army(people);
		assertTrue(army.settle(UNITS, level, guards, new Random(5), () -> "Aldo"));
		return army;
	}

	private static Army recruits(int people) {
		Army army = new Army(0);

		for (int i = 0; i < people; i++) {
			army.enlist(UNITS, "Aldo", new Random(i));
		}

		return army;
	}

	private static void days(Army army, Army.Conditions town, int days) {
		for (int i = 0; i < days; i++) {
			army.passDay(UNITS, town, true, squad -> false);
		}
	}

	private static Army reloaded(Army army) {
		return Army.CODEC.parse(JsonOps.INSTANCE, Army.CODEC.encodeStart(JsonOps.INSTANCE, army).getOrThrow()).getOrThrow();
	}

	@Test
	void everyUnitCanBeReached() {
		UNITS.forEach((id, unit) -> unit.from().forEach(from -> assertTrue(UNITS.containsKey(from), id + " comes from " + from)));
		assertEquals(RECRUIT, Army.entry(UNITS).orElseThrow());
		assertTrue(UNITS.values().stream().anyMatch(Unit::hired));
	}

	@Test
	void nobodyStandsOnSomebodyElse() {
		Role[] roles = Role.values();

		for (Formation formation : Formation.values()) {
			for (int size = 1; size <= 14; size++) {
				for (int mix = 0; mix < 6; mix++) {
					List<Role> people = new ArrayList<>();

					for (int i = 0; i < size; i++) {
						people.add(roles[mix < 4 ? mix : (i * (mix - 2) + mix) % roles.length]);
					}

					List<Formation.Slot> places = formation.places(people);
					assertEquals(size, places.size());

					for (int a = 0; a < size; a++) {
						for (int b = a + 1; b < size; b++) {
							double distance = Math.hypot(places.get(a).right() - places.get(b).right(), places.get(a).forward() - places.get(b).forward());
							assertTrue(distance > 1.3, formation + " with " + people + ": " + distance);
						}
					}
				}
			}
		}
	}

	@Test
	void archersStandBehindTheLine() {
		List<Role> people = List.of(Role.ARCHER, Role.INFANTRY, Role.ARCHER, Role.INFANTRY, Role.INFANTRY);
		List<Formation.Slot> places = Formation.LINE.places(people);
		assertTrue(places.get(0).forward() < places.get(1).forward());
		assertTrue(places.get(2).forward() < places.get(4).forward());
	}

	@Test
	void foundersGetNamesAndTrades() {
		Army army = settled(20, 4, 6);
		assertEquals(20, army.size());
		assertEquals(6, army.count(GUARD));
		assertTrue(army.count(ARCHER) > 2);
		assertTrue(army.count(SWORDSMAN) > 2);
		assertFalse(army.settle(UNITS, 4, 6, new Random(), () -> "Aldo"), "only once");
		assertEquals(0, settled(6, 0, 0).count(GUARD));
	}

	@Test
	void trainingTakesGoodsAndTime() {
		Army army = recruits(3);
		Map<Resource, Double> stock = stock(10);
		assertEquals(Hurdle.COINS, army.hurdle(SWORDSMAN, UNITS, VILLAGE, 0, stock));
		assertEquals(Hurdle.MATERIALS, army.hurdle(SWORDSMAN, UNITS, VILLAGE, 100, stock(0)));
		assertTrue(army.train(SWORDSMAN, UNITS, VILLAGE, 100, stock).isPresent());
		assertEquals(10 - UNITS.get(SWORDSMAN).kit().get(Resource.IRON), stock.get(Resource.IRON), 1e-9);
		assertEquals(1, army.learning(SWORDSMAN));
		assertEquals(0, army.count(SWORDSMAN));
		days(army, VILLAGE, UNITS.get(SWORDSMAN).days());
		assertEquals(1, army.count(SWORDSMAN));
		assertEquals(0, army.learning(SWORDSMAN));
	}

	@Test
	void betterTroopsNeedMore() {
		Army army = settled(12, 2, 0);
		Map<Resource, Double> plenty = stock(1000);
		assertEquals(Hurdle.LEVEL, army.hurdle(CAVALRY, UNITS, VILLAGE, 1000, plenty));
		assertEquals(Hurdle.DRILL, army.hurdle(CAVALRY, UNITS, new Army.Conditions(2, 20, 4, 0, 3, true), 1000, plenty));
		assertEquals(Hurdle.STABLES, army.hurdle(CAVALRY, UNITS, new Army.Conditions(2, 20, 0, 1, 3, true), 1000, plenty));
		assertEquals(Hurdle.CAPITAL, army.hurdle(GUARD, UNITS, new Army.Conditions(3, 20, 4, 2, 3, false), 1000, plenty));
		assertEquals(Hurdle.NONE, army.hurdle(GUARD, UNITS, CAPITAL, 1000, plenty));
		assertEquals(Hurdle.PEOPLE, recruits(3).hurdle(GUARD, UNITS, CAPITAL, 1000, plenty));
	}

	@Test
	void stablesAndLimitsHold() {
		Army army = settled(40, 4, 0);
		Map<Resource, Double> plenty = stock(10000);

		for (int i = 0; i < 20; i++) {
			army.train(CAVALRY, UNITS, CAPITAL, 1000, plenty);
			army.train(GUARD, UNITS, CAPITAL, 1000, plenty);
		}

		assertEquals(CAPITAL.stables(), army.learning(CAVALRY));
		assertEquals(UNITS.get(GUARD).limit(), army.learning(GUARD));
		assertEquals(Hurdle.STABLES, army.hurdle(CAVALRY, UNITS, CAPITAL, 1000, plenty));
		assertEquals(Hurdle.LIMIT, army.hurdle(GUARD, UNITS, CAPITAL, 1000, plenty));
	}

	@Test
	void aGoodBarracksTeachesFaster() {
		Army plain = recruits(1);
		Army drilled = recruits(1);
		days(plain, VILLAGE, 20);
		days(drilled, CAPITAL, 20);
		assertTrue(drilled.soldiers().iterator().next().points() > 2 * plain.soldiers().iterator().next().points());
		assertTrue(drilled.soldiers().iterator().next().experience().might() > 1);
	}

	@Test
	void companiesHaveACaptainWhoIsReplaced() {
		Army army = settled(20, 3, 2);
		Squad squad = army.form(3, UNITS, Army.SQUAD_SIZE).orElseThrow();
		assertEquals(Army.SQUAD_SIZE, army.members(squad).size());
		assertTrue(army.members(squad).stream().noneMatch(soldier -> soldier.unit().equals(GUARD)), "the throne keeps its guards");
		Soldier captain = army.soldier(squad.captain());
		assertNotNull(captain);
		assertTrue(army.members(squad).stream().allMatch(soldier -> soldier.points() <= captain.points()));
		army.remove(captain.id);
		assertNotNull(army.soldier(squad.captain()));
		assertNotEquals(captain.id, squad.captain());

		while (!army.members(squad).isEmpty()) {
			army.remove(squad.captain());
		}

		assertTrue(army.squads().isEmpty(), "a company without people is gone");
	}

	@Test
	void peopleJoinAndLeaveOnlyAtHome() {
		Army army = recruits(8);
		Squad squad = army.form(0, UNITS, 4).orElseThrow();
		assertTrue(army.join(squad, RECRUIT));
		assertEquals(5, army.members(squad).size());
		int captain = squad.captain();
		assertTrue(army.leave(squad, RECRUIT));
		assertEquals(captain, squad.captain(), "the captain leaves last");
		squad.obey(Squad.Order.PATROL, 0, 0, 0, 0);
		squad.depart(0, 0);
		assertFalse(army.join(squad, RECRUIT));
		assertFalse(army.leave(squad, RECRUIT));
		assertFalse(army.disband(squad));
		squad.arriveHome();
		assertTrue(army.disband(squad));
		assertTrue(army.soldiers().stream().allMatch(soldier -> soldier.squad() == 0));
	}

	@Test
	void aGeneralMakesRoomForMore() {
		Army army = settled(40, 4, 0);
		int limit = army.squadLimit(4);

		for (int i = 0; i < limit; i++) {
			assertTrue(army.form(4, UNITS, 4).isPresent());
		}

		assertTrue(army.form(4, UNITS, 4).isEmpty());
		days(army, CAPITAL, 40);
		assertTrue(army.canAppoint());
		Soldier general = army.appointGeneral().orElseThrow();
		assertEquals(general, army.general());
		assertTrue(army.isCaptain(general));
		assertTrue(army.form(4, UNITS, 4).isPresent());
		army.remove(general.id);
		assertNull(army.general());
	}

	@Test
	void farFromHomeFoodRunsOut() {
		Army army = recruits(6);
		Squad squad = army.form(0, UNITS, 4).orElseThrow();
		assertEquals(6, army.mouths());
		squad.obey(Squad.Order.HOLD, 0, 500, 0, 0);
		squad.depart(0, 0);
		assertEquals(12, squad.load(4, 3, 100), 1e-9);
		assertEquals(2, army.mouths());
		int days = 0;

		while (army.passDay(UNITS, VILLAGE, true, each -> false).starving().isEmpty()) {
			assertTrue(++days < 10);
		}

		assertTrue(days >= 3, "three days of food last at least three days, not " + days);
		assertTrue(squad.isHungry());
		assertTrue(army.passDay(UNITS, VILLAGE, true, each -> true).starving().isEmpty(), "who sleeps in a town eats");
	}

	@Test
	void marchingTakesTime() {
		Army army = recruits(4);
		Squad squad = army.form(0, UNITS, 4).orElseThrow();
		squad.depart(0, 0);
		double pace = army.pace(squad, UNITS);
		int seconds = 1;

		while (!squad.advance(300, 400, pace)) {
			seconds++;
		}

		assertEquals(500 / pace, seconds, 1.5);
		assertEquals(300, squad.x, 1e-9);
		assertEquals(400, squad.z, 1e-9);
	}

	private static Offer offer(int level) {
		for (int day = 0; day < 200; day++) {
			Offer offer = Offer.on(42, 7, day, level, 1, UNITS).orElse(null);

			if (offer != null) {
				return offer;
			}
		}

		throw new AssertionError("no band in 200 days");
	}

	@Test
	void offersAreStableAndChange() {
		assertEquals(Offer.on(42, 7, 13, 3, 1, UNITS), Offer.on(42, 7, 13, 3, 1, UNITS));
		assertTrue(java.util.stream.IntStream.range(0, 60).mapToObj(day -> Offer.on(42, 7, day, 3, 1, UNITS)).distinct().count() > 5);
	}

	@Test
	void bandsServeUntilTheirContractIsOver() {
		Army army = recruits(3);
		Offer offer = offer(2);
		Squad band = army.hire(offer, new Random(1), () -> "Karg");
		assertFalse(army.isOpen(offer), "they cannot be hired twice");
		assertEquals(3 + offer.people(), army.size());
		assertEquals(3, army.regulars());
		assertEquals(offer.daily(), army.bandPay(), 1e-9);
		assertFalse(army.join(band, RECRUIT));

		for (int day = 1; day < offer.days(); day++) {
			assertEquals(offer.daily(), army.payBands(1000), 1e-9);
			Army.Day news = army.passDay(UNITS, VILLAGE, true, squad -> false);
			assertTrue(news.over().isEmpty() && news.broken().isEmpty());
		}

		army.payBands(1000);
		Army.Day news = army.passDay(UNITS, VILLAGE, true, squad -> false);
		assertEquals(1, news.over().size());
		assertEquals(offer.people(), army.dismiss(news.over().getFirst()).size());
		assertEquals(3, army.size());
		assertTrue(army.squads().isEmpty() && army.contracts().isEmpty());
	}

	@Test
	void bandsWithoutPayTurnOnTheirEmployer() {
		Army army = recruits(3);
		army.hire(offer(2), new Random(1), () -> "Karg");
		int days = 0;

		while (army.contracts().getFirst().loyalty() > 0) {
			assertEquals(0, army.payBands(0), 1e-9);
			days++;
		}

		assertTrue(days >= 2 && days <= 4, "patience of " + days + " days");
		assertEquals(1, army.passDay(UNITS, VILLAGE, true, squad -> false).broken().size());
	}

	@Test
	void quotaAndWages() {
		Army army = recruits(6);
		assertEquals(6, army.wanted(VILLAGE));
		army.setQuota(4);
		assertEquals(4, army.wanted(VILLAGE));
		army.discharge();
		assertEquals(5, army.regulars());
		assertEquals(5 * UNITS.get(RECRUIT).wage() * Experience.GREEN.pay(), army.wages(UNITS), 1e-9);
		army.setQuota(-7);
		assertEquals(Army.AS_MANY, army.quota());
	}

	@Test
	void everythingIsSaved() {
		Army army = settled(16, 3, 2);
		Squad squad = army.form(3, UNITS, 6).orElseThrow();
		squad.formation = Formation.WEDGE;
		squad.obey(Squad.Order.HOLD, 0, 120, -40, 90);
		squad.depart(10, 20);
		squad.load(6, 4, 100);
		army.hire(offer(3), new Random(1), () -> "Karg");
		army.train(SWORDSMAN, UNITS, CAPITAL, 100, stock(100));
		army.setQuota(12);
		army.soldiers().iterator().next().body = java.util.UUID.randomUUID();
		Army copy = reloaded(army);
		assertEquals(Army.CODEC.encodeStart(JsonOps.INSTANCE, army).getOrThrow(), Army.CODEC.encodeStart(JsonOps.INSTANCE, copy).getOrThrow());
		assertEquals(army.size(), copy.size());
		Squad other = copy.squad(squad.id);
		assertNotNull(other);
		assertEquals(Formation.WEDGE, other.formation);
		assertEquals(Squad.Order.HOLD, other.order());
		assertEquals(90, other.goalYaw());
		assertTrue(other.isAway());
		assertEquals(4, other.provisions(), 1e-9);
		assertEquals(squad.captain(), other.captain());
		assertEquals(1, copy.contracts().size());
		assertEquals(14, reloaded(new Army(14)).size(), "people without a name are not forgotten");
	}
}
