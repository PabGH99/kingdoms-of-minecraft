package net.kingdomsmod.work;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import net.kingdomsmod.api.KingdomsEvents;
import net.kingdomsmod.build.Blueprint;
import net.kingdomsmod.build.Building;
import net.kingdomsmod.build.Council;
import net.kingdomsmod.build.Effects;
import net.kingdomsmod.build.Obstacle;
import net.kingdomsmod.build.Planner;
import net.kingdomsmod.build.Project;
import net.kingdomsmod.build.Proposal;
import net.kingdomsmod.build.Works;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.labour.Support;
import net.kingdomsmod.labour.Trade;
import net.kingdomsmod.labour.Worker;
import net.kingdomsmod.labour.Workforce;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.realm.Simulation;
import net.kingdomsmod.rule.Aim;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Economy;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.Specialization;
import net.kingdomsmod.rule.Trait;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/** Connects the books of {@link Works} to the buildings of the data packs, the treasury and the workforce. */
public final class Construction {
	/** Extra yield and appeal of the trades that go with a settlement's specialization. */
	private static final double FOCUS_OUTPUT = 0.15;
	private static final double FOCUS_PULL = 1.4;
	private static final double SHIFT_PULL = 2;
	/** Part of a day during which people work. */
	private static final double WORKING_DAY = 11800.0 / 24000;
	/** Days of wages a villager ruler likes to keep aside. */
	private static final double RESERVE_DAYS = 6;
	private static final double SHIFT_CHANCE = 0.05;

	/** What the data packs of the running world allow. They are only read when a world is opened. */
	private static Map<String, Blueprint> catalogue = Map.of();
	/** The same, as each culture builds them. */
	private static final Map<Culture, Map<String, Blueprint>> BY_CULTURE = new HashMap<>();

	private Construction() {
	}

	public static Registry<BuildingType> types(MinecraftServer server) {
		return server.registryAccess().lookupOrThrow(BuildingType.REGISTRY);
	}

	public static @Nullable BuildingType type(MinecraftServer server, String id) {
		Identifier key = Identifier.tryParse(id);
		return key == null ? null : types(server).getValue(key);
	}

	public static void load(MinecraftServer server) {
		Map<String, Blueprint> found = new LinkedHashMap<>();
		types(server).entrySet().stream()
				.sorted(Comparator.<Map.Entry<ResourceKey<BuildingType>, BuildingType>>comparingInt(entry -> entry.getValue().sort())
						.thenComparing(entry -> entry.getKey().identifier().toString()))
				.forEach(entry -> found.put(entry.getKey().identifier().toString(), entry.getValue().blueprint()));
		catalogue = Collections.unmodifiableMap(found);

		for (Culture culture : Culture.values()) {
			Map<String, Blueprint> own = new LinkedHashMap<>();
			found.forEach((id, blueprint) -> own.put(id, blueprint.with(Trait.of(culture))));
			BY_CULTURE.put(culture, Collections.unmodifiableMap(own));
		}
	}

	public static void clear() {
		catalogue = Map.of();
		BY_CULTURE.clear();
	}

	/** Every kind of building, in the order of the register. */
	public static Map<String, Blueprint> catalogue() {
		return catalogue;
	}

	/** Whether a building takes up a lot more room than a house. */
	public static boolean isGreat(String type) {
		Blueprint blueprint = catalogue.get(type);
		return blueprint != null && blueprint.wonder();
	}

	/** Every kind of building as the people of a settlement put it up. */
	public static Map<String, Blueprint> catalogue(Settlement settlement) {
		return BY_CULTURE.getOrDefault(settlement.culture, catalogue);
	}

	// --- what buildings are good for ------------------------------------------------------------

	public static Effects effects(Settlement settlement) {
		return settlement.works.effects(catalogue).plus(settlement.bonus).bounded();
	}

	static Support support(MinecraftServer server, Settlement settlement) {
		Works works = settlement.works;
		Effects effects = effects(settlement);
		Map<String, Double> output = new HashMap<>(effects.output());
		Map<String, Double> pull = new HashMap<>();
		Map<String, Integer> jobs = new HashMap<>();
		int hands = works.hands(effects);
		KingdomsState state = KingdomsState.get(server);
		Lands.boost(state, settlement, Labour.trades(server)).forEach((trade, boost) -> output.merge(trade, boost, Double::sum));

		for (Map.Entry<String, Trade> trade : Labour.trades(server).entrySet()) {
			String id = trade.getKey();

			if (works.focus() != Specialization.NONE && trade.getValue().suits().contains(works.focus())) {
				output.merge(id, FOCUS_OUTPUT, Double::sum);
				pull.put(id, FOCUS_PULL);
			} else if (works.shift() != null && trade.getValue().suits().contains(works.shift().to())) {
				pull.put(id, SHIFT_PULL);
			}

			if (trade.getValue().building() > 0 && hands > 0) {
				jobs.put(id, hands);
				hands = 0;
			}
		}

		return new Support(effects.places(), output, pull, jobs, works.missing(), effects.learning() + Trait.of(settlement.culture).learning(), Trait.of(settlement.culture).renewal());
	}

	// --- the ruler decides ----------------------------------------------------------------------

	public static Obstacle obstacle(KingdomsState state, Realm realm, Settlement settlement, String type, int building) {
		Blueprint blueprint = catalogue(settlement).get(type);

		if (blueprint != null && blueprint.coastal() && building == 0 && !Atlas.isCoastal(settlement)) {
			return Obstacle.COAST;
		}

		if (blueprint != null && building == 0 && !Scholars.knows(state, realm, blueprint.technology())) {
			return Obstacle.TECHNOLOGY;
		}

		Obstacle wonder = blueprint != null && building == 0 && blueprint.wonder() ? Wonders.obstacle(state, realm, type) : Obstacle.NONE;

		if (wonder != Obstacle.NONE) {
			return wonder;
		}

		return blueprint == null ? Obstacle.BUSY : settlement.works.obstacle(type, building, blueprint, settlement.level.index(), realm.treasury);
	}

	/** Gives the go-ahead: pays, sets the materials aside and calls the builders (GDD 9.1, step 5). */
	public static boolean authorise(MinecraftServer server, Realm realm, Settlement settlement, String type, int building) {
		Blueprint blueprint = catalogue(settlement).get(type);

		if (blueprint == null || obstacle(KingdomsState.get(server), realm, settlement, type, building) != Obstacle.NONE) {
			return false;
		}

		Project project = settlement.works.authorise(type, building, blueprint, settlement.level.index(), realm.treasury, settlement.stock).orElse(null);

		if (project == null) {
			return false;
		}

		realm.treasury -= project.coins;
		callBuilders(server, settlement);
		Wonders.begun(server, realm, settlement, type);
		return true;
	}

	private static void callBuilders(MinecraftServer server, Settlement settlement) {
		Map<String, Trade> trades = Labour.trades(server);
		trades.forEach((id, trade) -> {
			if (trade.building() > 0) {
				settlement.workforce.obey(id, trades, Labour.conditions(server, settlement));
			}
		});
	}

	public static void cancel(Realm realm, Settlement settlement, Project project) {
		realm.treasury += settlement.works.cancel(project, settlement.stock);
		Building old = settlement.works.building(project.building);

		if (old != null) {
			old.raised = false;
		}
	}

	public static Obstacle shiftObstacle(Realm realm, Settlement settlement, Specialization to) {
		return settlement.works.shiftObstacle(to, catalogue, settlement.level.index(), realm.treasury, settlement.stock);
	}

	public static boolean shift(Realm realm, Settlement settlement, Specialization to) {
		if (shiftObstacle(realm, settlement, to) != Obstacle.NONE) {
			return false;
		}

		settlement.works.beginShift(to, settlement.level.index(), settlement.stock);
		realm.treasury -= Works.shiftCoins(to, settlement.level.index());
		return true;
	}

	/** People working in trades that go with a specialization. */
	public static int devoted(MinecraftServer server, Settlement settlement, Specialization to) {
		Map<String, Trade> trades = Labour.trades(server);
		return (int) settlement.workforce.workers().stream().map(Worker::trade).filter(trade -> trades.containsKey(trade) && trades.get(trade).suits().contains(to)).count();
	}

	// --- time goes by ---------------------------------------------------------------------------

	/** Moves the sites on a little, so that whoever watches sees the walls grow instead of finding them finished. */
	public static void tick(MinecraftServer server) {
		KingdomsState state = KingdomsState.get(server);
		int day = KingdomsConfig.get().ticksPerDay;
		double moment = Math.min(1, server.overworld().getOverworldClockTime() % day / (day * WORKING_DAY));

		for (Settlement settlement : state.settlements()) {
			if (!settlement.works.projects().isEmpty()) {
				work(server, state.realmOf(settlement), settlement, moment);
				state.setDirty();
			} else {
				settlement.works.idle(moment);
			}
		}
	}

	private static void work(MinecraftServer server, Realm realm, Settlement settlement, double moment) {
		List<Double> builders = settlement.workforce.builders(Labour.trades(server), Economy.productivity(settlement.satisfaction));

		announce(server, realm, settlement, settlement.works.work(builders, moment, effects(settlement)));
	}

	/** A shortcut for operators: everything under construction is ready. */
	public static int finishAll(MinecraftServer server, Realm realm, Settlement settlement) {
		List<Project> finished = settlement.works.finishAll();
		announce(server, realm, settlement, finished);
		return finished.size();
	}

	private static void announce(MinecraftServer server, Realm realm, Settlement settlement, List<Project> finished) {
		for (Project project : finished) {
			Component name = BuildingType.name(project.type);
			Chronicle.tell(server, realm, project.building == 0 ? Component.translatable("message.kingdoms.build.finished", settlement.name, name)
					: Component.translatable("message.kingdoms.build.improved", settlement.name, name, project.level));
			Wonders.finished(server, KingdomsState.get(server), realm, settlement, project.type);
			KingdomsEvents.finished(server, realm, settlement, project.type, project.level);
		}
	}

	/** Finishes the day on the sites and lets the people think about the next one. Returns what was spent since yesterday. */
	public static double passDay(MinecraftServer server, Realm realm, Settlement settlement, boolean maintained) {
		Works works = settlement.works;
		works.gather(settlement.stock);
		work(server, realm, settlement, 1);
		boolean shifting = works.shift() != null;
		double spent = works.passDay(maintained, shifting ? devoted(server, settlement, works.shift().to()) : 0, settlement.level.index());

		if (shifting && works.shift() == null) {
			Chronicle.tell(server, realm, Component.translatable("message.kingdoms.build.specialized", settlement.name, Component.translatable(works.focus().translationKey())));
		}

		suggest(server, realm, settlement);

		if (realm.hasVillagerRuler() || realm.leavesToSteward(Realm.STEWARD_BUILDS)) {
			decide(server, realm, settlement);
		}

		return spent;
	}

	/** Whoever lives there brings up what is missing most, one thing a day. */
	private static void suggest(MinecraftServer server, Realm realm, Settlement settlement) {
		for (Planner.Idea idea : Planner.ideas(town(server, settlement), settlement.works, catalogue(settlement))) {
			if (idea.score() < Planner.WORTH) {
				return;
			}

			Blueprint blueprint = catalogue.get(idea.type());

			// Wonders are for kings to dream of. And nobody asks for what nobody has ever heard of.
			if (idea.building() == 0 && (blueprint.wonder() || blueprint.coastal() && !Atlas.isCoastal(settlement) || !Scholars.knows(KingdomsState.get(server), realm, blueprint.technology()))) {
				continue;
			}

			if (settlement.works.propose(idea.type(), idea.building(), idea.reason()).isPresent()) {
				Chronicle.tell(server, realm, Component.translatable(idea.building() == 0 ? "message.kingdoms.build.proposal" : "message.kingdoms.build.proposal.upgrade", settlement.name,
						BuildingType.name(idea.type()), Component.translatable("gui.kingdoms.build.reason." + idea.reason().id())));
				return;
			}
		}
	}

	private static Planner.Town town(MinecraftServer server, Settlement settlement) {
		Map<String, Trade> trades = Labour.trades(server);
		Workforce force = settlement.workforce;
		Workforce.Conditions today = Labour.conditions(server, settlement);
		double eaten = Math.max(1, today.eaters() * KingdomsConfig.get().economy.foodPerPerson);
		return new Planner.Town(settlement.level.index(), settlement.population, Simulation.capacity(settlement), settlement.soldiers(), settlement.satisfaction,
				settlement.stock.getOrDefault(Resource.FOOD, 0.0) / eaten, settlement.stock, today.capacity(), resource -> force.goal(resource, settlement.population), force::count,
				id -> trades.containsKey(id) ? force.places(id, trades.get(id), today) : 0, id -> trades.containsKey(id) ? trades.get(id).produces().keySet() : Set.of());
	}

	/** A villager on the throne goes through the same proposals as a player, one a day (GDD 9.1). */
	private static void decide(MinecraftServer server, Realm realm, Settlement settlement) {
		Works works = settlement.works;
		ThreadLocalRandom random = ThreadLocalRandom.current();
		double reserve = settlement.lastReport == null ? 20 : settlement.lastReport.wagesDue() * RESERVE_DAYS;
		Aim aim = KingdomsState.get(server).lands().affairs(realm.id).aim();

		for (Proposal proposal : List.copyOf(works.proposals())) {
			Blueprint blueprint = catalogue(settlement).get(proposal.type());
			Building old = works.building(proposal.building());

			// One thing at a time: he does not open a site while the last one waits for its turn.
			if (blueprint == null || works.projects().size() > effects(settlement).sites()) {
				continue;
			}

			double coins = blueprint.bill(old == null ? 1 : old.level + 1, works.focus()).coins();

			switch (Council.answer(realm.personality, aim, blueprint.purpose(), proposal.reason(), coins, realm.treasury, reserve, random)) {
				case YES -> {
					if (authorise(server, realm, settlement, proposal.type(), proposal.building())) {
						return;
					}
				}
				case NO -> {
					// A steward leaves what he would not build himself to his lord.
					if (realm.hasVillagerRuler()) {
						works.refuse(proposal);
					}
				}
				case LATER -> {
				}
			}
		}

		if (!realm.hasVillagerRuler()) {
			return;
		}

		Specialization dream = Specialization.preferredBy(realm.personality, settlement.culture);

		if (works.focus() == Specialization.NONE && random.nextDouble() < SHIFT_CHANCE && realm.treasury > reserve + Works.shiftCoins(dream, settlement.level.index())) {
			shift(realm, settlement, dream);
		}
	}
}
