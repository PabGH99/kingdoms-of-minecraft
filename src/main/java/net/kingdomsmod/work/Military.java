package net.kingdomsmod.work;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

import net.kingdomsmod.army.Army;
import net.kingdomsmod.army.Contract;
import net.kingdomsmod.army.Formation;
import net.kingdomsmod.army.Hurdle;
import net.kingdomsmod.army.Offer;
import net.kingdomsmod.army.Role;
import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.army.Temper;
import net.kingdomsmod.army.Unit;
import net.kingdomsmod.build.Effects;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.naming.NameGenerator;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.Field;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.realm.Simulation;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.Trait;
import net.kingdomsmod.war.Battle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Connects the books of {@link Army} to the units of the data packs, the treasury and the map (GDD ch. 11). */
public final class Military {
	/** Days of food a company takes along without any military stores. */
	private static final double RATIONS = 3;
	/** Days without food before a company turns back on its own. */
	private static final int HUNGER_LIMIT = 3;
	/** Part of the stores a betrayed band helps itself to, for each of them. */
	private static final double LOOT = 0.025;
	private static final int FIRST_SQUAD = 6;
	/** Soldiers a villager ruler keeps at home before he sends a company around. */
	private static final int HOME_GUARD = 3;
	private static final double RESERVE_DAYS = 6;
	private static final double HIRING_CHANCE = 0.2;
	private static final double RALLY_DISTANCE = 64;

	/** What the data packs of the running world allow, in the order of the register. */
	private static Map<String, Unit> units = Map.of();
	/** What has to be known to train some of them. */
	private static final Map<String, String> TECHNOLOGIES = new HashMap<>();
	/** The same, as each culture trains them. */
	private static final Map<Culture, Map<String, Unit>> BY_CULTURE = new HashMap<>();

	private Military() {
	}

	// --- data packs -----------------------------------------------------------------------------

	public static Registry<UnitType> types(MinecraftServer server) {
		return server.registryAccess().lookupOrThrow(UnitType.REGISTRY);
	}

	public static @Nullable UnitType type(MinecraftServer server, String id) {
		Identifier key = id.isEmpty() ? null : Identifier.tryParse(id);
		return key == null ? null : types(server).getValue(key);
	}

	public static void load(MinecraftServer server) {
		Map<String, Unit> found = new LinkedHashMap<>();
		TECHNOLOGIES.clear();
		types(server).entrySet().forEach(entry -> TECHNOLOGIES.put(entry.getKey().identifier().toString(), entry.getValue().technology()));
		types(server).entrySet().stream()
				.sorted(Comparator.<Map.Entry<ResourceKey<UnitType>, UnitType>>comparingInt(entry -> entry.getValue().sort())
						.thenComparing(entry -> entry.getKey().identifier().toString()))
				.forEach(entry -> found.put(entry.getKey().identifier().toString(), entry.getValue().stats()));
		units = Collections.unmodifiableMap(found);

		for (Culture culture : Culture.values()) {
			Map<String, Unit> own = new LinkedHashMap<>();
			found.forEach((id, unit) -> own.put(id, unit.with(Trait.of(culture))));
			BY_CULTURE.put(culture, Collections.unmodifiableMap(own));
		}
	}

	public static void clear() {
		units = Map.of();
		TECHNOLOGIES.clear();
		BY_CULTURE.clear();
	}

	/** What a realm has to know to train a kind of soldier, or nothing. */
	public static String technology(String unit) {
		return TECHNOLOGIES.getOrDefault(unit, "");
	}

	public static Map<String, Unit> units() {
		return units;
	}

	/** Kinds of soldiers as the people of a settlement make them. */
	public static Map<String, Unit> units(Settlement settlement) {
		return BY_CULTURE.getOrDefault(settlement.culture, units);
	}

	// --- people ---------------------------------------------------------------------------------

	/** Soldiers as they count in a battle nobody sees. */
	public static List<Battle.Fighter> fighters(Settlement settlement, Collection<Soldier> people) {
		Map<String, Unit> kinds = units(settlement);
		List<Battle.Fighter> fighters = new ArrayList<>();

		for (Soldier soldier : people) {
			Unit unit = kinds.get(soldier.unit());
			Squad squad = settlement.army.squad(soldier.squad());
			double might = soldier.experience().might();
			double health = unit == null ? 22 : unit.health();
			double damage = unit == null ? 4 : unit.damage();
			fighters.add(new Battle.Fighter(soldier.id, health * might * (1 + settlement.army.influence(soldier, Temper::health)),
					damage * might * (1 + settlement.army.influence(soldier, Temper::damage)) * (squad != null && squad.isHungry() ? 0.75 : 1), unit != null && unit.role() == Role.ARCHER));
		}

		return fighters;
	}

	public static Army.Conditions conditions(Realm realm, Settlement settlement) {
		Effects effects = Construction.effects(settlement);
		Trait trait = Trait.of(settlement.culture);
		return new Army.Conditions(settlement.level.index(), Simulation.garrison(settlement), effects.stables() + trait.horses(), effects.training(), RATIONS + effects.rations(), realm.capitalId == settlement.id,
				trait.thrift(), trait.learning());
	}

	private static Supplier<String> names(Settlement settlement) {
		return () -> NameGenerator.person(settlement.culture, ThreadLocalRandom.current());
	}

	/** Gives names to soldiers who were only a number: those of a new settlement, or of a world saved before version 0.4.0. */
	public static boolean ensure(Settlement settlement) {
		return settlement.army.settle(units, settlement.level.index(), settlement.level.throneGuards(), ThreadLocalRandom.current(), names(settlement));
	}

	public static void enlist(Settlement settlement) {
		ensure(settlement);
		settlement.army.enlist(units, names(settlement).get(), ThreadLocalRandom.current());
	}

	/** Calls everybody back, as when the sovereign who sent them is gone. */
	public static void recall(Settlement settlement) {
		settlement.army.squads().forEach(squad -> squad.obey(Squad.Order.GARRISON, 0, 0, 0, 0));
	}

	/** The settlement has a new lord. Bands had a deal with the old one. */
	public static void changeHands(Settlement settlement) {
		recall(settlement);
		List.copyOf(settlement.army.contracts()).forEach(settlement.army::dismiss);
	}

	// --- the ruler decides ----------------------------------------------------------------------

	public static Hurdle hurdle(KingdomsState state, Realm realm, Settlement settlement, String unit) {
		if (!Scholars.knows(state, realm, technology(unit))) {
			return Hurdle.TECHNOLOGY;
		}

		return settlement.army.hurdle(unit, units(settlement), conditions(realm, settlement), realm.treasury, settlement.stock);
	}

	public static Optional<Soldier> train(KingdomsState state, Realm realm, Settlement settlement, String unit) {
		if (!Scholars.knows(state, realm, technology(unit))) {
			return Optional.empty();
		}

		Optional<Soldier> chosen = settlement.army.train(unit, units(settlement), conditions(realm, settlement), realm.treasury, settlement.stock);
		chosen.ifPresent(soldier -> realm.treasury -= units(settlement).get(unit).coins());
		return chosen;
	}

	public static Optional<Offer> offer(MinecraftServer server, Settlement settlement) {
		int day = KingdomsState.get(server).lastDay();
		return Offer.on(server.overworld().getSeed(), settlement.id, day, settlement.level.index(), KingdomsConfig.get().economy.soldierWage, units).filter(settlement.army::isOpen);
	}

	public static Hurdle hiringHurdle(Realm realm, Settlement settlement, Offer offer) {
		return settlement.army.contracts().size() >= settlement.army.bandLimit(settlement.level.index()) ? Hurdle.LIMIT : realm.treasury < offer.advance() ? Hurdle.COINS : Hurdle.NONE;
	}

	public static boolean hire(MinecraftServer server, Realm realm, Settlement settlement) {
		Offer offer = offer(server, settlement).orElse(null);

		if (offer == null || hiringHurdle(realm, settlement, offer) != Hurdle.NONE) {
			return false;
		}

		realm.treasury -= offer.advance();
		settlement.army.hire(offer, ThreadLocalRandom.current(), () -> NameGenerator.mercenary(ThreadLocalRandom.current()));
		Chronicle.tell(server, realm, Component.translatable("message.kingdoms.band.hired", offer.name(), offer.people(), settlement.name, offer.days()));
		return true;
	}

	/** A renewal is paid for one day in advance, so that nobody renews what he cannot afford. */
	public static boolean renew(Realm realm, Settlement settlement, Contract contract) {
		double price = settlement.army.daily(contract);

		if (realm.treasury < price) {
			return false;
		}

		realm.treasury -= price;
		settlement.army.renew(contract);
		return true;
	}

	/**
	 * Gives a company its orders. One that leaves the town takes food for the road with it.
	 *
	 * @param place  where to stand, for {@link Squad.Order#HOLD}
	 * @param target where to go, for {@link Squad.Order#MARCH}
	 */
	public static boolean command(KingdomsState state, Realm realm, Settlement settlement, Squad squad, Squad.Order order, @Nullable BlockPos place, float yaw, @Nullable Settlement target) {
		if (settlement.army.members(squad).isEmpty() || order == Squad.Order.MARCH && (target == null || !Diplomacy.mayCross(state, realm, target))
				|| order == Squad.Order.HOLD && place == null || order == Squad.Order.FOLLOW && (realm.ruler == null || !realm.ruler.isPlayer())) {
			return false;
		}

		// Marching home is the same as going home.
		if (order == Squad.Order.MARCH && target.id == settlement.id) {
			order = Squad.Order.GARRISON;
		}

		BlockPos center = settlement.site.center();
		BlockPos goal = order == Squad.Order.HOLD ? place : order == Squad.Order.MARCH ? target.site.center() : center;
		squad.obey(order, order == Squad.Order.MARCH ? target.id : 0, goal.getX() + 0.5, goal.getZ() + 0.5, yaw);

		if (order == Squad.Order.GARRISON) {
			return true;
		}

		if (!squad.isAway()) {
			squad.depart(center.getX() + 0.5, center.getZ() + 0.5);
			settlement.army.members(squad).forEach(soldier -> soldier.post = null);
		}

		if (order != Squad.Order.PATROL && settlement.site.contains(BlockPos.containing(squad.x, center.getY(), squad.z)) && !state.isOccupied(settlement)) {
			load(realm, settlement, squad, settlement);
		}

		return true;
	}

	/** Fills the packs of a company from a warehouse, its own or that of another town of the realm. */
	private static void load(Realm realm, Settlement home, Squad squad, Settlement from) {
		double food = from.stock.getOrDefault(Resource.FOOD, 0.0);
		// The town must not starve for it.
		double spare = Math.max(0, food - from.population);
		from.stock.put(Resource.FOOD, food - squad.load(home.army.members(squad).size(), conditions(realm, home).provisions(), spare));
	}

	/** Whether an order can be given to all companies together: it takes somebody they all listen to. */
	public static boolean canCommandAll(Settlement settlement) {
		return settlement.army.general() != null || settlement.army.squads().size() == 1;
	}

	/** Companies near a ruler fall in behind him, or halt where they are if some already follow. This is the rally key. */
	public static int rally(ServerPlayer player, Realm realm) {
		KingdomsState state = KingdomsState.get(player.level().getServer());
		List<Settlement> towns = state.settlementsOf(realm);
		boolean halt = towns.stream().flatMap(town -> town.army.squads().stream()).anyMatch(squad -> squad.order() == Squad.Order.FOLLOW);
		int moved = 0;

		for (Settlement town : towns) {
			for (Squad squad : town.army.squads()) {
				boolean near = squad.isAway() ? squad.distanceTo(player.getX(), player.getZ()) < RALLY_DISTANCE : town.covers(player.blockPosition());

				if (halt ? squad.order() == Squad.Order.FOLLOW : near) {
					BlockPos here = halt && squad.isAway() ? BlockPos.containing(squad.x, player.getY(), squad.z) : player.blockPosition();

					if (command(state, realm, town, squad, halt ? Squad.Order.HOLD : Squad.Order.FOLLOW, here, player.getYRot(), null)) {
						moved++;
					}
				}
			}
		}

		player.sendOverlayMessage(moved == 0 ? Component.translatable("message.kingdoms.rally.nobody") : Component.translatable(halt ? "message.kingdoms.rally.halt" : "message.kingdoms.rally.follow", moved));
		state.setDirty();
		return moved;
	}

	/** The ruler, if a player who is somewhere armies can reach. */
	public static @Nullable ServerPlayer sovereign(MinecraftServer server, Realm realm) {
		ServerPlayer player = realm.ruler == null ? null : realm.ruler.player().map(server.getPlayerList()::getPlayer).orElse(null);
		return player == null || player.level().dimension() != Level.OVERWORLD ? null : player;
	}

	/** Whether somebody is one of the royal guards who go with the sovereign while he is in town. */
	public static boolean isEscort(Settlement settlement, Soldier soldier) {
		return settlement.army.soldiers().stream().filter(each -> each.squad() == 0 && units.containsKey(each.unit()) && units.get(each.unit()).role() == Role.GUARD).limit(3)
				.anyMatch(each -> each == soldier);
	}

	// --- time goes by ---------------------------------------------------------------------------

	/** @param paid whether everybody in the settlement got their wages today */
	public static void passDay(MinecraftServer server, Realm realm, Settlement settlement, boolean paid) {
		Army army = settlement.army;
		KingdomsState state = KingdomsState.get(server);
		Army.Conditions town = conditions(realm, settlement);

		if (army.regulars() > army.wanted(town)) {
			army.discharge();
		}

		Set<Squad> resting = new HashSet<>();

		for (Squad squad : army.squads()) {
			if (squad.isAway() && squad.order() != Squad.Order.PATROL) {
				Settlement host = Field.hostOf(state, realm, squad);

				if (host != null && board(state, realm, host, army.members(squad).size()) && feed(host, army.members(squad).size())) {
					resting.add(squad);
					load(realm, settlement, squad, host);
				}
			}
		}

		Army.Day day = army.passDay(units, town, paid, resting::contains);

		if (!day.trained().isEmpty()) {
			Map<String, Integer> classes = new LinkedHashMap<>();
			day.trained().forEach(soldier -> classes.merge(soldier.unit(), 1, Integer::sum));
			classes.forEach((unit, count) -> Chronicle.tell(server, realm, Component.translatable("message.kingdoms.army.trained", settlement.name, count, count == 1 ? UnitType.name(unit) : UnitType.plural(unit))));
			// Better people deserve better posts: everybody is given his place anew.
			army.soldiers().forEach(soldier -> soldier.post = null);
		}

		for (Contract contract : day.over()) {
			Chronicle.tell(server, realm, Component.translatable("message.kingdoms.band.over", contract.name, settlement.name));
			army.dismiss(contract);
		}

		for (Contract contract : day.broken()) {
			betray(server, realm, settlement, contract);
		}

		for (Squad squad : day.starving()) {
			if (squad.hungryDays() >= HUNGER_LIMIT && squad.order() != Squad.Order.GARRISON) {
				Soldier captain = army.soldier(squad.captain());
				Chronicle.tell(server, realm, Component.translatable("message.kingdoms.army.starving", captain == null ? settlement.name : captain.name));
				command(state, realm, settlement, squad, Squad.Order.GARRISON, null, 0, null);
			}
		}

		if (realm.hasVillagerRuler() && !state.isOccupied(settlement)) {
			decide(server, realm, settlement, town);
		}
	}

	/** Friends eat for free; those who only have leave to pass pay what it costs. */
	private static boolean board(KingdomsState state, Realm realm, Settlement host, int people) {
		if (Diplomacy.isGuestOfHonour(state, realm, host)) {
			return true;
		}

		double bill = people * (1 + RATIONS) * Commerce.price(Resource.FOOD);

		if (realm.treasury < bill) {
			return false;
		}

		realm.treasury -= bill;
		state.holder(host).treasury += bill;
		return true;
	}

	private static boolean feed(Settlement host, int people) {
		double food = host.stock.getOrDefault(Resource.FOOD, 0.0);

		if (food < people) {
			return false;
		}

		host.stock.put(Resource.FOOD, food - people);
		return true;
	}

	/** People who fight for money do not take it well when there is none (GDD ch. 11). */
	private static void betray(MinecraftServer server, Realm realm, Settlement settlement, Contract contract) {
		List<Soldier> people = settlement.army.soldiers().stream().filter(soldier -> settlement.army.squads().stream().anyMatch(squad -> squad.id == soldier.squad() && squad.contract() == contract.id)).toList();
		double share = Math.min(0.3, people.size() * LOOT);
		settlement.stock.replaceAll((resource, amount) -> amount * (1 - share));
		Field.turnHostile(server.overworld(), people, units);
		settlement.army.dismiss(contract);
		Chronicle.report(server, realm, "band_betrayal", contract.name, settlement.name);
	}

	// --- villager rulers ------------------------------------------------------------------------

	/** A villager on the throne runs his army by the same rules as a player, a step or two a day. */
	private static void decide(MinecraftServer server, Realm realm, Settlement settlement, Army.Conditions town) {
		Army army = settlement.army;
		ThreadLocalRandom random = ThreadLocalRandom.current();
		double reserve = settlement.lastReport == null ? 20 : settlement.lastReport.wagesDue() * RESERVE_DAYS;

		if (random.nextDouble() < zeal(realm.personality) * KingdomsState.get(server).lands().affairs(realm.id).aim().zeal()) {
			KingdomsState books = KingdomsState.get(server);
			Map<String, Unit> known = new LinkedHashMap<>(units);
			known.keySet().removeIf(unit -> !Scholars.knows(books, realm, technology(unit)));
			army.mostWanted(known, town).filter(unit -> affordable(settlement, units(settlement).get(unit)) && realm.treasury >= reserve + units(settlement).get(unit).coins())
					.ifPresent(unit -> train(books, realm, settlement, unit));
		}

		if (army.ownSquads() < Math.min(2, army.squadLimit(town.level())) && army.regulars() >= FIRST_SQUAD * (army.ownSquads() + 1)) {
			army.form(town.level(), units, Math.min(Army.SQUAD_SIZE, (army.regulars() - HOME_GUARD) / 2)).ifPresent(squad -> {
				squad.formation = switch (realm.personality) {
					case MILITARIST, EXPANSIONIST, AMBITIOUS -> Formation.WEDGE;
					case DEFENSIVE, ISOLATIONIST, PEACEFUL -> Formation.LINE;
					case MERCANTILE, OPPORTUNIST -> random.nextBoolean() ? Formation.COLUMN : Formation.LINE;
				};
			});
		}

		if (army.general() == null && army.ownSquads() > 1) {
			army.appointGeneral();
		}

		// One company walks the rounds, the others rest; now and then they swap. In war they have better things to do.
		List<Squad> companies = List.copyOf(army.squads());
		KingdomsState state = KingdomsState.get(server);

		if (!companies.isEmpty() && !state.wars().isAtWar(realm.id) && (random.nextInt(4) == 0 || companies.stream().noneMatch(squad -> squad.order() == Squad.Order.PATROL))) {
			Squad next = companies.get(random.nextInt(companies.size()));
			boolean spare = army.size() - army.members(next).size() >= HOME_GUARD;
			companies.forEach(squad -> command(state, realm, settlement, squad, squad == next && spare ? Squad.Order.PATROL : Squad.Order.GARRISON, null, 0, null));
		}

		Offer offer = wantsBands(realm.personality) && random.nextDouble() < HIRING_CHANCE ? offer(server, settlement).orElse(null) : null;

		if (offer != null && realm.treasury >= reserve + offer.advance() + offer.daily() * offer.days() * 0.7 && hire(server, realm, settlement)) {
			Chronicle.note(KingdomsState.get(server), "band_hired", realm.name, offer.name());
		}
	}

	private static double zeal(Personality personality) {
		return switch (personality) {
			case MILITARIST -> 0.9;
			case EXPANSIONIST, AMBITIOUS -> 0.6;
			case DEFENSIVE -> 0.5;
			case OPPORTUNIST, ISOLATIONIST -> 0.35;
			case MERCANTILE -> 0.25;
			case PEACEFUL -> 0.15;
		};
	}

	private static boolean wantsBands(Personality personality) {
		return personality == Personality.MILITARIST || personality == Personality.EXPANSIONIST || personality == Personality.OPPORTUNIST || personality == Personality.AMBITIOUS;
	}

	/** Leaves enough in the stores for everybody else. */
	private static boolean affordable(Settlement settlement, Unit unit) {
		return unit.kit().entrySet().stream().allMatch(entry -> settlement.stock.getOrDefault(entry.getKey(), 0.0) >= entry.getValue() * 2.5);
	}
}
