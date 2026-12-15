package net.kingdomsmod.work;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.build.Effects;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.diplomacy.Treaty;
import net.kingdomsmod.land.Deposit;
import net.kingdomsmod.progress.Event;
import net.kingdomsmod.progress.Happening;
import net.kingdomsmod.progress.ProgressBook;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.Field;
import net.kingdomsmod.realm.Garrison;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Raids;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.realm.Simulation;
import net.kingdomsmod.war.Battle;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/** Good and bad days (GDD ch. 17): what can happen is in the data packs, where and when is decided here. */
public final class Events {
	/** Daily chance that something happens in a realm, for each of its towns, and the most it can be. */
	private static final double CHANCE = 0.05;
	private static final double MOST = 0.14;
	/** Villager realms are many, and the chronicle has only so many pages. */
	private static final double ELSEWHERE = 0.5;
	/** Days a town is left alone after something has happened. */
	private static final int CALM = 6;
	private static final int FEWEST = 6;
	private static final double RELIEF = 4;
	private static final double SCHOLAR = 0.2;
	private static final double SWAY = 12;
	/** What robbers carry off, at worst. */
	private static final double LOOT = 0.25;
	private static final double ROBBER_HEALTH = 22;
	private static final double ROBBER_DAMAGE = 3;

	private static Map<String, Event> catalogue = Map.of();

	private Events() {
	}

	// --- data packs -----------------------------------------------------------------------------

	static void load(MinecraftServer server) {
		Registry<EventType> types = server.registryAccess().lookupOrThrow(EventType.REGISTRY);
		Map<String, Event> found = new LinkedHashMap<>();
		types.entrySet().stream()
				.sorted(Comparator.<Map.Entry<ResourceKey<EventType>, EventType>>comparingInt(entry -> entry.getValue().sort())
						.thenComparing(entry -> entry.getKey().identifier().toString()))
				.forEach(entry -> found.put(entry.getKey().identifier().toString(), entry.getValue().stats()));
		catalogue = Collections.unmodifiableMap(found);
	}

	static void clear() {
		catalogue = Map.of();
	}

	public static Map<String, Event> catalogue() {
		return catalogue;
	}

	public static @Nullable String named(String word) {
		return catalogue.containsKey(word) ? word : catalogue.keySet().stream().filter(id -> Identifier.parse(id).getPath().equals(word)).findFirst().orElse(null);
	}

	// --- looking things up ----------------------------------------------------------------------

	/** What is going on in a town does to it. */
	static Effects effects(KingdomsState state, Settlement town) {
		Effects sum = Effects.NONE;

		for (Happening happening : state.progress().in(town.id)) {
			if (catalogue.containsKey(happening.event())) {
				sum = sum.plus(catalogue.get(happening.event()).effects().scaled(happening.severity()));
			}
		}

		return sum;
	}

	private static boolean isPrepared(KingdomsState state, Settlement town, String against) {
		return Scholars.catalogue().containsKey(against) ? Scholars.of(state, state.realmOf(town)).knows(against) : town.works.buildings().stream().anyMatch(building -> building.type.equals(against));
	}

	// --- something happens ----------------------------------------------------------------------

	/**
	 * Lets something happen to a town.
	 *
	 * @return whether it could happen there
	 */
	public static boolean strike(MinecraftServer server, KingdomsState state, Settlement town, String id) {
		Event event = catalogue.get(id);
		Realm realm = state.realmOf(town);
		ThreadLocalRandom random = ThreadLocalRandom.current();
		ProgressBook book = state.progress();

		if (event == null || book.in(town.id).stream().anyMatch(happening -> happening.event().equals(id))) {
			return false;
		}

		double severity = event.good() ? 1 : event.severity(against -> isPrepared(state, town, against));
		int days = event.days() + random.nextInt(event.spread() + 1);

		switch (event.action()) {
			case DEPOSIT -> {
				Deposit deposit = Lands.discover(state, town);

				if (deposit == null) {
					return false;
				}

				tell(server, state, realm, town, id, event);
				Chronicle.tell(server, realm, Component.translatable("message.kingdoms.deposit", Component.translatable(deposit.riches().translationKey()), deposit.x(), deposit.z()));
			}
			case RAID -> {
				int size = Math.max(2, (int) Math.round((3 + town.level.index() * 2 + random.nextInt(3) + town.soldiers() * 0.3) * Math.sqrt(severity)));
				tell(server, state, realm, town, id, event);
				Chronicle.tell(server, realm, Component.translatable("message.kingdoms.raid", size, town.name).withStyle(ChatFormatting.RED));
				book.begin(id, town.id, Math.max(1, days), severity, size);
			}
			case INSIGHT -> {
				if (!Scholars.inspire(server, state, realm, SCHOLAR)) {
					return false;
				}

				tell(server, state, realm, town, id, event);
			}
			case INCIDENT, GOODWILL -> {
				List<Realm> neighbours = Diplomacy.neighbours(state, realm).stream().filter(other -> other.ruler != null && !Wars.areAtWar(state, realm, other)).limit(5).toList();

				if (neighbours.isEmpty()) {
					return false;
				}

				Realm other = neighbours.get(random.nextInt(neighbours.size()));
				boolean good = event.action() == Event.Action.GOODWILL;
				state.diplomacy().sway(realm.id, other.id, good ? SWAY : -SWAY);
				Chronicle.proclaim(server, List.of(realm, other), good ? "goodwill" : "incident", realm.name, other.name, town.name);
			}
			case NONE -> {
				tell(server, state, realm, town, id, event);

				if (days > 0) {
					book.begin(id, town.id, days, severity, 0);
				}
			}
		}

		suffer(realm, town, event, severity);
		book.calm(town.id, CALM + days);
		Scholars.refresh(state);
		state.setDirty();
		return true;
	}

	private static void tell(MinecraftServer server, KingdomsState state, Realm realm, Settlement town, String id, Event event) {
		String[] words = {town.name, EventType.word(id), EventType.word(id) + ".description"};

		if (event.good()) {
			Chronicle.note(state, "happening", words);
			Chronicle.tell(server, realm, state.chronicle().getLast().text().copy().withStyle(ChatFormatting.GREEN));
		} else {
			Chronicle.report(server, realm, "happening", words);
		}
	}

	/** Whatever it does at once. */
	private static void suffer(Realm realm, Settlement town, Event event, double severity) {
		town.satisfaction = Math.clamp(town.satisfaction + event.mood() * severity, 0, 100);
		int people = (int) Math.round(town.population * event.people() * severity);
		int room = Math.max(0, Simulation.capacity(town) - town.population);
		town.population = people > 0 ? town.population + Math.min(people, room) : Math.min(town.population, Math.max(FEWEST, town.population + people));
		event.stock().forEach((resource, part) -> {
			double stored = town.stock.getOrDefault(resource, 0.0);
			double capacity = Labour.capacity(town, resource);
			town.stock.put(resource, part > 0 ? Math.max(stored, Math.min(capacity, stored + capacity * part)) : Math.max(0, stored * (1 + part * severity)));
		});
		realm.treasury = Math.max(0, realm.treasury + event.coins() * severity * (town.level.index() + 1));
	}

	// --- what can be done about it --------------------------------------------------------------

	/** What it takes to be rid of something, or null if nothing helps. */
	public static Event.@Nullable Remedy remedy(Settlement town, Happening happening) {
		Event event = catalogue.get(happening.event());
		return event == null ? null : event.remedy().map(remedy -> remedy.at(town.level.index())).orElse(null);
	}

	public static boolean relieve(MinecraftServer server, KingdomsState state, Realm realm, Happening happening) {
		Settlement town = state.settlement(happening.town());
		Event.Remedy remedy = town == null || town.realmId != realm.id ? null : remedy(town, happening);

		if (remedy == null || !remedy.isAffordable(realm.treasury, town.stock)) {
			return false;
		}

		realm.treasury -= remedy.coins();
		remedy.materials().forEach((resource, amount) -> town.stock.merge(resource, -amount, Double::sum));
		town.satisfaction = Math.min(100, town.satisfaction + RELIEF);
		state.progress().end(happening);
		Chronicle.proclaim(server, List.of(realm), "relief", realm.name, town.name, EventType.word(happening.event()));
		Scholars.refresh(state);
		state.setDirty();
		return true;
	}

	// --- robbers --------------------------------------------------------------------------------

	/**
	 * A raid is over.
	 *
	 * @param left part of the robbers who got away with it, 0 if they have been beaten
	 */
	public static void endRaid(MinecraftServer server, KingdomsState state, Happening raid, double left) {
		Settlement town = state.settlement(raid.town());
		state.progress().end(raid);

		if (town == null) {
			return;
		}

		Realm realm = state.realmOf(town);

		if (left <= 0) {
			double coins = 2 * raid.size();
			realm.treasury += coins;
			town.satisfaction = Math.min(100, town.satisfaction + 4);
			Chronicle.proclaim(server, List.of(realm), "raid_beaten", town.name, Diplomacy.number(coins));
		} else {
			town.stock.replaceAll((resource, stored) -> stored * (1 - LOOT * left));
			double coins = Math.floor(Math.min(realm.treasury * 0.12, 15 * (town.level.index() + 1)) * left);
			realm.treasury = Math.max(0, realm.treasury - coins);
			town.satisfaction = Math.max(0, town.satisfaction - 6);
			Chronicle.report(server, realm, "raid_lost", town.name, Diplomacy.number(coins));
		}

		Scholars.refresh(state);
		state.setDirty();
	}

	/** The day is over. If nobody was there to see it, it is told in numbers. */
	private static void fight(MinecraftServer server, KingdomsState state, Happening raid) {
		Settlement town = state.settlement(raid.town());
		double left = Raids.dismiss(server.overworld(), raid);

		if (town != null && left < 0) {
			List<Soldier> home = town.army.soldiers().stream().filter(town.army::isHome).toList();
			List<Battle.Fighter> robbers = new ArrayList<>();

			for (int i = 0; i < raid.size(); i++) {
				robbers.add(new Battle.Fighter(i, ROBBER_HEALTH, ROBBER_DAMAGE, true));
			}

			double cover = Construction.effects(town).defence();
			// The people defend what is theirs with whatever is at hand.
			double own = Battle.power(Military.fighters(town, home)) * (1 + cover) + town.population * 0.05;
			double theirs = Battle.power(robbers);
			double odds = own * own / (own * own + theirs * theirs);

			for (Battle.Fighter fighter : Battle.fallen(Military.fighters(town, home), robbers, 10, cover + 1, false, ThreadLocalRandom.current())) {
				Soldier soldier = town.army.soldier(fighter.id());

				if (soldier != null) {
					Field.vanish(server.overworld(), soldier);
					Garrison.soldierDied(server.overworld(), town, soldier);
				}
			}

			left = ThreadLocalRandom.current().nextDouble() < odds ? 0 : 1 - odds * 0.5;
		}

		endRaid(server, state, raid, left);
	}

	// --- a day ----------------------------------------------------------------------------------

	public static void passDay(MinecraftServer server, KingdomsState state) {
		ProgressBook book = state.progress();
		ThreadLocalRandom random = ThreadLocalRandom.current();

		for (Happening over : book.passDay()) {
			Settlement town = state.settlement(over.town());
			Event event = catalogue.get(over.event());

			if (town == null || event == null) {
				continue;
			}

			if (event.action() == Event.Action.RAID) {
				fight(server, state, over);
			} else {
				Chronicle.tell(server, state.realmOf(town), Component.translatable("message.kingdoms.event.over", town.name, EventType.name(over.event())));
			}
		}

		for (Happening happening : List.copyOf(book.happenings())) {
			Event event = catalogue.get(happening.event());

			if (event != null && random.nextDouble() < event.contagion()) {
				spread(server, state, happening);
			}
		}

		double often = KingdomsConfig.get().events ? Math.max(0, KingdomsConfig.get().eventFrequency) : 0;

		for (Realm realm : List.copyOf(state.realms())) {
			List<Settlement> towns = state.settlementsOf(realm).stream().filter(town -> !state.isOccupied(town) && !Campaign.isThreatened(town.id)).toList();

			if (realm.hasVillagerRuler()) {
				towns.forEach(town -> help(server, state, realm, town));
			}

			List<Settlement> quiet = towns.stream().filter(town -> !book.isCalm(town.id)).toList();

			if (!quiet.isEmpty() && random.nextDouble() < Math.min(MOST, CHANCE * quiet.size()) * often * (realm.hasVillagerRuler() ? ELSEWHERE : 1)) {
				Settlement town = quiet.get(random.nextInt(quiet.size()));
				String id = pick(state, town);

				if (id != null) {
					strike(server, state, town, id);
				}
			}
		}
	}

	/** A villager king helps where he can, once he has heard of it. */
	private static void help(MinecraftServer server, KingdomsState state, Realm realm, Settlement town) {
		for (Happening happening : state.progress().in(town.id)) {
			Event.Remedy remedy = remedy(town, happening);

			if (remedy != null && remedy.coins() < realm.treasury * 0.4 && ThreadLocalRandom.current().nextDouble() < 0.3 && relieve(server, state, realm, happening)) {
				return;
			}
		}
	}

	private static @Nullable String pick(KingdomsState state, Settlement town) {
		Map<String, Double> chances = new LinkedHashMap<>();
		int room = Simulation.capacity(town) - town.population;
		catalogue.forEach((id, event) -> chances.put(id, event.chance(town.level.index(), town.population, town.satisfaction, room, against -> isPrepared(state, town, against))));
		double roll = ThreadLocalRandom.current().nextDouble() * chances.values().stream().mapToDouble(Double::doubleValue).sum();

		for (Map.Entry<String, Double> entry : chances.entrySet()) {
			roll -= entry.getValue();

			if (roll < 0) {
				return entry.getKey();
			}
		}

		return null;
	}

	/** Traders carry more than goods. */
	private static void spread(MinecraftServer server, KingdomsState state, Happening happening) {
		Settlement from = state.settlement(happening.town());

		if (from == null) {
			return;
		}

		Set<Integer> realms = new HashSet<>(state.diplomacy().partners(from.realmId, Treaty.TRADE));
		realms.add(from.realmId);
		List<Settlement> near = state.settlements().stream().filter(town -> town != from && realms.contains(town.realmId) && !state.progress().isCalm(town.id)).toList();

		if (!near.isEmpty()) {
			strike(server, state, near.get(ThreadLocalRandom.current().nextInt(near.size())), happening.event());
		}
	}
}
