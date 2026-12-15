package net.kingdomsmod.work;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.build.Blueprint;
import net.kingdomsmod.build.Building;
import net.kingdomsmod.build.Effects;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.diplomacy.Treaty;
import net.kingdomsmod.progress.Research;
import net.kingdomsmod.progress.Technology;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Economy;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/** Connects what realms know to the data packs, the treasury and their towns (GDD ch. 19). */
public final class Scholars {
	/** Coins a villager king would rather keep than spend on books. */
	private static final double RESERVE = 25;
	private static final double CURIOSITY = 0.4;
	/** Days between two reminders that the scholars have nothing to do. */
	private static final int REMINDER = 4;

	/** What the data packs of the running world allow, in the order of the register. */
	private static Map<String, Technology> catalogue = Map.of();

	private Scholars() {
	}

	// --- data packs -----------------------------------------------------------------------------

	private static Registry<TechnologyType> types(MinecraftServer server) {
		return server.registryAccess().lookupOrThrow(TechnologyType.REGISTRY);
	}

	public static void load(MinecraftServer server) {
		Map<String, Technology> found = new LinkedHashMap<>();
		types(server).entrySet().stream()
				.sorted(Comparator.<Map.Entry<ResourceKey<TechnologyType>, TechnologyType>>comparingInt(entry -> entry.getValue().sort())
						.thenComparing(entry -> entry.getKey().identifier().toString()))
				.forEach(entry -> found.put(entry.getKey().identifier().toString(), entry.getValue().stats()));
		catalogue = Collections.unmodifiableMap(found);
		Events.load(server);
		KingdomsState state = KingdomsState.get(server);
		state.progress().tidy(catalogue, Events.catalogue().keySet());
		refresh(state);
	}

	public static void clear() {
		catalogue = Map.of();
		Events.clear();
	}

	public static Map<String, Technology> catalogue() {
		return catalogue;
	}

	/** The technology a word typed by somebody stands for, with or without its namespace. */
	public static @Nullable String named(String word) {
		return catalogue.containsKey(word) ? word : catalogue.keySet().stream().filter(id -> Identifier.parse(id).getPath().equals(word)).findFirst().orElse(null);
	}

	// --- what a realm knows ---------------------------------------------------------------------

	/** What a realm knows. Its people did not fall from the sky: whatever they already build and train they must have learnt at some time. */
	public static Research of(KingdomsState state, Realm realm) {
		Research known = state.progress().research(realm.id);

		if (known != null) {
			return known;
		}

		Research research = state.progress().open(realm.id);

		for (Settlement town : state.settlementsOf(realm)) {
			research.inherit(catalogue, town.level.index());

			for (Building building : town.works.buildings()) {
				Blueprint blueprint = Construction.catalogue().get(building.type);

				if (blueprint != null) {
					research.learn(catalogue, blueprint.technology());
				}
			}

			for (Soldier soldier : town.army.soldiers()) {
				research.learn(catalogue, Military.technology(soldier.unit()));
			}
		}

		state.setDirty();
		return research;
	}

	/** Whether a realm knows something. What no data pack explains is no secret. */
	public static boolean knows(KingdomsState state, Realm realm, String technology) {
		return technology.isEmpty() || !catalogue.containsKey(technology) || of(state, realm).knows(technology);
	}

	/** Friends who know something already: allies and trading partners. */
	public static int teachers(KingdomsState state, Realm realm, String technology) {
		Set<Integer> friends = new HashSet<>(state.diplomacy().partners(realm.id, Treaty.ALLIANCE));
		friends.addAll(state.diplomacy().partners(realm.id, Treaty.TRADE));
		return (int) friends.stream().map(state::realm).filter(other -> other != null && of(state, other).knows(technology)).count();
	}

	public static double cost(KingdomsState state, Realm realm, String technology) {
		return Research.cost(catalogue.get(technology), teachers(state, realm, technology));
	}

	/** Knowledge the whole realm comes by in a day. */
	public static double insight(KingdomsState state, Realm realm) {
		return state.settlementsOf(realm).stream().filter(town -> !state.isOccupied(town))
				.mapToDouble(town -> Research.insight(town.population, Construction.effects(town).learning(), Economy.productivity(town.satisfaction))).sum() * Math.max(0, KingdomsConfig.get().researchSpeed);
	}

	/** How much faster the soldiers of a realm break a gate down, 1 for as usual. */
	static double siegecraft(KingdomsState state, Realm realm) {
		return 1 + of(state, realm).known().stream().map(catalogue::get).filter(Objects::nonNull).mapToDouble(Technology::siege).sum();
	}

	// --- what it is good for --------------------------------------------------------------------

	/** Works out anew what knowledge, wonders and events do for every town. */
	public static void refresh(KingdomsState state) {
		Map<Integer, Effects> realms = new HashMap<>();

		for (Realm realm : List.copyOf(state.realms())) {
			Effects sum = Effects.NONE;

			for (String id : of(state, realm).known()) {
				if (catalogue.containsKey(id)) {
					sum = sum.plus(catalogue.get(id).effects());
				}
			}

			realms.put(realm.id, sum);
		}

		for (Settlement town : state.settlements()) {
			for (Building building : town.works.buildings()) {
				Blueprint blueprint = Construction.catalogue().get(building.type);

				if (blueprint != null && blueprint.wonder()) {
					realms.merge(town.realmId, blueprint.stage(building.level).effects(), Effects::plus);
				}
			}
		}

		for (Settlement town : state.settlements()) {
			town.bonus = realms.getOrDefault(town.realmId, Effects.NONE).plus(Events.effects(state, town));
		}
	}

	// --- study ----------------------------------------------------------------------------------

	public static Research.Hurdle hurdle(KingdomsState state, Realm realm, String technology) {
		return of(state, realm).hurdle(technology, catalogue.get(technology), realm.treasury);
	}

	/** The sovereign has chosen what the scholars look into. */
	public static Research.Hurdle begin(KingdomsState state, Realm realm, String technology) {
		Research.Hurdle hurdle = hurdle(state, realm, technology);

		if (hurdle == Research.Hurdle.NONE) {
			realm.treasury -= of(state, realm).begin(technology, catalogue.get(technology), realm.treasury);
			state.setDirty();
		}

		return hurdle;
	}

	/** Gives a realm a technology out of the blue. */
	public static void teach(MinecraftServer server, KingdomsState state, Realm realm, String technology) {
		of(state, realm).learn(catalogue, technology);
		announce(server, state, realm, technology);
	}

	/** News from abroad: part of what the scholars are working on. */
	static boolean inspire(MinecraftServer server, KingdomsState state, Realm realm, double part) {
		Research research = of(state, realm);

		if (research.current().isEmpty()) {
			return false;
		}

		double cost = cost(state, realm, research.current());
		research.study(cost * part, cost).ifPresent(done -> announce(server, state, realm, done));
		return true;
	}

	private static void announce(MinecraftServer server, KingdomsState state, Realm realm, String technology) {
		Chronicle.proclaim(server, List.of(realm), "discovery", realm.name, TechnologyType.word(technology));
		unlocked(technology).ifPresent(news -> Chronicle.tell(server, realm, Component.translatable("message.kingdoms.progress.unlocked", news)));
		refresh(state);
		state.setDirty();
	}

	/** What can be built and trained from now on, in words. */
	private static Optional<Component> unlocked(String technology) {
		MutableComponent names = Component.empty();
		Construction.catalogue().forEach((id, blueprint) -> {
			if (blueprint.technology().equals(technology)) {
				names.append(names.getSiblings().isEmpty() ? "" : ", ").append(BuildingType.name(id));
			}
		});
		Military.units().keySet().forEach(id -> {
			if (Military.technology(id).equals(technology)) {
				names.append(names.getSiblings().isEmpty() ? "" : ", ").append(UnitType.plural(id));
			}
		});
		return names.getSiblings().isEmpty() ? Optional.empty() : Optional.of(names);
	}

	public static void passDay(MinecraftServer server, KingdomsState state) {
		for (Realm realm : List.copyOf(state.realms())) {
			Research research = of(state, realm);

			if (!research.current().isEmpty()) {
				research.study(insight(state, realm), cost(state, realm, research.current())).ifPresent(done -> announce(server, state, realm, done));
			}

			if (!research.current().isEmpty() || realm.ruler == null) {
				continue;
			}

			if (realm.hasVillagerRuler() || realm.leavesToSteward(Realm.STEWARD_STUDIES)) {
				if (ThreadLocalRandom.current().nextDouble() < CURIOSITY) {
					String wish = research.choose(catalogue, realm.personality, state.lands().affairs(realm.id).aim(), realm.treasury - RESERVE, ThreadLocalRandom.current());

					if (wish != null) {
						begin(state, realm, wish);
					}
				}
			} else if (ThreadLocalRandom.current().nextInt(REMINDER) == 0 && research.known().size() < catalogue.size()) {
				Chronicle.tell(server, realm, Component.translatable("message.kingdoms.progress.idle"));
			}
		}
	}
}
