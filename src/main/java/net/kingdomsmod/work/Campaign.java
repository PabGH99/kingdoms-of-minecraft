package net.kingdomsmod.work;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import net.kingdomsmod.army.Army;
import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.army.Walls;
import net.kingdomsmod.land.Outpost;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.Field;
import net.kingdomsmod.realm.Garrison;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Posts;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.war.Battle;
import net.kingdomsmod.war.Siege;
import net.kingdomsmod.war.War;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * War in the field: sieges, towns that fall, and the fights nobody is there to see, which are settled on the
 * books. Where a player is close the soldiers fight for themselves, and only the outcome is read here.
 */
public final class Campaign {
	/** Distance at which two companies fight each other. */
	private static final double CLASH = 34;
	/** How close to the square attackers have to be to be masters of it. */
	private static final double SQUARE = 48;
	/** Steps between two rounds of a fight nobody sees, and between two thoughts of a king at war. */
	private static final int ROUND = 10;
	private static final int THOUGHT = 24;
	private static final double SECONDS = Field.PACE / 20.0;
	/** A ruler at the head of his people counts for as many of them, as far as this from the square. */
	private static final double SOVEREIGN = 6;
	private static final double PRESENCE = 28;
	private static final int HOME_GUARD = 2;
	/** Ticks a beaten company is on the run. */
	private static final int FLIGHT = 20 * 45;

	/** Towns with enemies at the door, and where those stand. Found out anew at every step. */
	private static final Map<Integer, Walls.Point> THREATS = new HashMap<>();
	/** Companies in a fight nobody sees, which do not walk on. */
	private static final Set<Squad> ENGAGED = new HashSet<>();
	/** People a company had when it first met the enemy. */
	private static final Map<Squad, Integer> MUSTER = new HashMap<>();
	private static final Map<Squad, Long> FLEEING = new HashMap<>();
	private static int beat;

	/** A company on the move. */
	private record Troop(Settlement home, Realm realm, Squad squad, List<Soldier> people) {
		static Troop of(Settlement home, Realm realm, Squad squad) {
			return new Troop(home, realm, squad, home.army.members(squad));
		}

		List<Battle.Fighter> fighters() {
			return Military.fighters(home, people);
		}

		double power() {
			return Battle.power(fighters());
		}

		Troop now() {
			return of(home, realm, squad);
		}
	}

	private Campaign() {
	}

	public static void reset() {
		THREATS.clear();
		ENGAGED.clear();
		MUSTER.clear();
		FLEEING.clear();
		beat = 0;
	}

	// --- looking things up ----------------------------------------------------------------------

	public static boolean isThreatened(int settlement) {
		return THREATS.containsKey(settlement);
	}

	/** Where the enemies at the door of a town stand. */
	public static Walls.@Nullable Point threat(Settlement settlement) {
		return THREATS.get(settlement.id);
	}

	public static boolean isEngaged(Squad squad) {
		return ENGAGED.contains(squad);
	}

	/** Whether a company has been beaten and wants nothing but to get away. */
	public static boolean isFleeing(Squad squad) {
		return FLEEING.containsKey(squad);
	}

	public static boolean isBreached(KingdomsState state, Settlement settlement) {
		Siege siege = state.wars().siege(settlement.id);
		return siege != null && siege.isBreached();
	}

	/** Whether enemies have to break a gate to get in. Without anybody to work the winch it stays open. */
	public static boolean isShut(KingdomsState state, Settlement settlement) {
		if (settlement.site.gates().isEmpty() || isBreached(state, settlement)) {
			return false;
		}

		Realm holder = state.holder(settlement);
		return !atHome(state, settlement).isEmpty() || troops(state).stream().anyMatch(troop -> Wars.isFriend(state, troop.realm, holder) && Field.isNear(settlement, troop.squad));
	}

	/** Those who defend a town because they live there. One that has been taken has none. */
	private static List<Soldier> atHome(KingdomsState state, Settlement town) {
		return state.wars().occupation(town.id) != null ? List.of() : town.army.soldiers().stream().filter(town.army::isHome).toList();
	}

	private static List<Troop> troops(KingdomsState state) {
		List<Troop> troops = new ArrayList<>();

		for (Settlement home : state.settlements()) {
			Realm realm = state.realmOf(home);

			if (realm != null && state.wars().isAtWar(realm.id)) {
				home.army.squads().stream().filter(Squad::isAway).map(squad -> Troop.of(home, realm, squad)).filter(troop -> !troop.people.isEmpty()).forEach(troops::add);
			}
		}

		return troops;
	}

	private static double toSquare(Settlement town, Squad squad) {
		return squad.distanceTo(town.site.center().getX(), town.site.center().getZ());
	}

	// --- a step ---------------------------------------------------------------------------------

	/** Twice a second, right after the companies have moved. */
	public static void tick(ServerLevel level) {
		KingdomsState state = KingdomsState.get(level.getServer());
		THREATS.clear();
		ENGAGED.clear();

		if (state.wars().wars().isEmpty()) {
			MUSTER.clear();
			FLEEING.clear();
			return;
		}

		beat++;
		boolean round = beat % ROUND == 0;
		FLEEING.values().removeIf(until -> until < level.getGameTime());
		List<Troop> troops = troops(state);

		for (Settlement town : List.copyOf(state.settlements())) {
			contest(level, state, town, troops, round);
		}

		clash(level, state, troops, round);

		if (beat % THOUGHT == 0) {
			List.copyOf(state.realms()).stream().filter(realm -> realm.hasVillagerRuler() && state.wars().isAtWar(realm.id)).forEach(realm -> lead(state, realm));
		}
	}

	/** The realm of a player who stands in an enemy town himself. */
	private static @Nullable Realm conqueror(ServerLevel level, KingdomsState state, Settlement town, Realm holder) {
		for (ServerPlayer player : level.players()) {
			Realm own = state.realmRuledBy(player.getUUID());

			if (own != null && Wars.areAtWar(state, own, holder) && player.isAlive() && !player.isCreative() && !player.isSpectator() && town.site.center().closerToCenterThan(player.position(), PRESENCE)) {
				return own;
			}
		}

		return null;
	}

	/** Enemies at, or inside, a town. */
	private static void contest(ServerLevel level, KingdomsState state, Settlement town, List<Troop> troops, boolean round) {
		Realm holder = state.holder(town);

		if (holder == null || !state.wars().isAtWar(holder.id)) {
			return;
		}

		List<Troop> near = troops.stream().filter(troop -> !isFleeing(troop.squad) && Field.isNear(town, troop.squad)).toList();
		List<Troop> attackers = near.stream().filter(troop -> Wars.areAtWar(state, troop.realm, holder)).toList();
		Realm conqueror = conqueror(level, state, town, holder);

		if (attackers.isEmpty() && conqueror == null) {
			return;
		}

		if (!attackers.isEmpty()) {
			THREATS.put(town.id, new Walls.Point(attackers.getFirst().squad.x, attackers.getFirst().squad.z));
		}

		List<Troop> relief = near.stream().filter(troop -> Wars.isFriend(state, troop.realm, holder)).toList();
		boolean shut = isShut(state, town);
		Walls walls = town.site.walls();
		List<Troop> inside = attackers.stream().filter(troop -> !shut || walls.contains(troop.squad.x, troop.squad.z)).toList();

		if (round && !attackers.isEmpty()) {
			storm(level, state, town, attackers, relief, inside.isEmpty(), Garrison.isActive(level, town));
		}

		// Only those who are left count, and friends who hang about outside the walls do not hold the square.
		double defence = Battle.power(Military.fighters(town, atHome(state, town))) + relief.stream().filter(troop -> toSquare(town, troop.squad) < SQUARE).mapToDouble(troop -> troop.now().power()).sum();
		double attack = (conqueror == null ? 0 : SOVEREIGN) + inside.stream().filter(troop -> toSquare(town, troop.squad) < SQUARE).mapToDouble(troop -> troop.now().power()).sum();

		if (state.wars().besiege(town.id).hold(attack, defence, SECONDS)) {
			take(level.getServer(), state, town, holder, inside.stream().max(Comparator.comparingDouble(Troop::power)).map(Troop::realm).orElse(conqueror));
		}
	}

	/** A round between those at the gate, or in the streets, and those who live there. Where it can be seen it has been fought already. */
	private static void storm(ServerLevel level, KingdomsState state, Settlement town, List<Troop> attackers, List<Troop> relief, boolean outside, boolean seen) {
		double strength = Construction.effects(town).defence();
		double cover = outside ? 0.8 + strength : strength * 0.5;
		List<Soldier> home = atHome(state, town);
		List<Battle.Fighter> foes = attackers.stream().flatMap(troop -> troop.fighters().stream()).toList();
		List<Battle.Fighter> guards = new ArrayList<>(Military.fighters(town, home));
		relief.forEach(troop -> guards.addAll(troop.fighters()));
		Realm holder = state.holder(town);
		Realm enemy = attackers.getFirst().realm;
		Map<Soldier, Settlement> dead = new LinkedHashMap<>();
		Map<Soldier, Realm> killers = new HashMap<>();

		if (!seen) {
			strike(town, home, share(foes, home.size(), guards.size()), cover, outside, enemy, dead, killers);
			relief.forEach(troop -> strike(troop.home, troop.people, share(foes, troop.people.size(), guards.size()), cover, outside, enemy, dead, killers));
			attackers.forEach(troop -> strike(troop.home, troop.people, share(guards, troop.people.size(), foes.size()), 0, outside, holder, dead, killers));
		}

		dead.forEach((soldier, from) -> kill(level, state, from, soldier, killers.get(soldier)));
		attackers.forEach(troop -> waver(level, state, troop, Battle.power(foes), Battle.power(guards)));
		relief.forEach(troop -> waver(level, state, troop, Battle.power(guards), Battle.power(foes)));
	}

	private static void strike(Settlement home, List<Soldier> people, List<Battle.Fighter> blows, double cover, boolean archers, Realm killer, Map<Soldier, Settlement> dead, Map<Soldier, Realm> killers) {
		for (Battle.Fighter fighter : Battle.fallen(Military.fighters(home, people), blows, ROUND * SECONDS, cover, archers, ThreadLocalRandom.current())) {
			Soldier soldier = home.army.soldier(fighter.id());
			dead.put(soldier, home);
			killers.put(soldier, killer);
		}
	}

	/** As much of the enemies' time as a group of people gets. */
	private static List<Battle.Fighter> share(List<Battle.Fighter> enemies, double people, double all) {
		return all <= 0 ? List.of() : enemies.stream().map(enemy -> new Battle.Fighter(enemy.id(), enemy.health(), enemy.damage() * people / all, enemy.range())).toList();
	}

	/** Companies that have met in the open. */
	private static void clash(ServerLevel level, KingdomsState state, List<Troop> troops, boolean round) {
		Map<Troop, List<Troop>> fights = new LinkedHashMap<>();
		// Inside or at the gates of a town everything is part of the siege.
		List<Troop> afield = troops.stream().filter(troop -> !isFleeing(troop.squad) && state.settlements().stream().noneMatch(town -> isThreatened(town.id) && Field.isNear(town, troop.squad))).toList();

		for (Troop troop : afield) {
			List<Troop> foes = afield.stream().filter(other -> Wars.areAtWar(state, troop.realm, other.realm) && other.squad.distanceTo(troop.squad.x, troop.squad.z) < CLASH).toList();

			if (!foes.isEmpty()) {
				fights.put(troop, foes);

				if (!Field.isSeen(level, troop.squad)) {
					ENGAGED.add(troop.squad);
				}
			}
		}

		if (!round || fights.isEmpty()) {
			return;
		}

		Map<Soldier, Settlement> dead = new LinkedHashMap<>();
		Map<Soldier, Realm> killers = new HashMap<>();
		Map<Squad, double[]> odds = new HashMap<>();

		fights.forEach((troop, foes) -> {
			if (ENGAGED.contains(troop.squad)) {
				// Whoever is up against two companies has half as much time for each.
				List<Battle.Fighter> blows = foes.stream().flatMap(foe -> share(foe.fighters(), 1, fights.get(foe).size()).stream()).toList();
				strike(troop.home, troop.people, blows, 0, false, foes.getFirst().realm, dead, killers);
			}

			odds.put(troop.squad, new double[] {troop.power(), foes.stream().mapToDouble(Troop::power).sum()});
		});
		dead.forEach((soldier, from) -> kill(level, state, from, soldier, killers.get(soldier)));
		fights.keySet().forEach(troop -> waver(level, state, troop, odds.get(troop.squad)[0], odds.get(troop.squad)[1]));
	}

	private static void kill(ServerLevel level, KingdomsState state, Settlement home, Soldier soldier, Realm killer) {
		Field.vanish(level, soldier);
		Garrison.soldierDied(level, home, soldier);
		bury(state, state.realmOf(home), killer);
	}

	/** Somebody has died for one realm at the hand of another. */
	public static void bury(KingdomsState state, @Nullable Realm victim, @Nullable Realm killer) {
		War war = victim == null || killer == null ? null : state.wars().between(victim.id, killer.id);

		if (war != null) {
			war.bury(war.side(victim.id), 1);
			state.setDirty();
		}
	}

	/** Checks whether a company has had enough after a round, and lets it run. */
	private static void waver(ServerLevel level, KingdomsState state, Troop troop, double own, double enemy) {
		int left = troop.home.army.members(troop.squad).size();
		int before = MUSTER.merge(troop.squad, troop.people.size(), Math::max);

		if (left == 0) {
			MUSTER.remove(troop.squad);
		} else if (Battle.isRouted(left, before, own, enemy)) {
			MUSTER.remove(troop.squad);
			Soldier captain = troop.home.army.soldier(troop.squad.captain());
			Chronicle.tell(level.getServer(), troop.realm, Component.translatable("message.kingdoms.war.routed", captain == null ? troop.home.name : captain.name, left));
			FLEEING.put(troop.squad, level.getGameTime() + FLIGHT);
			retreat(state, troop.now());
		}
	}

	/** Home, if it is still there, or to the nearest town that will have them. */
	private static void retreat(KingdomsState state, Troop troop) {
		Settlement shelter = state.holder(troop.home) == troop.realm ? troop.home
				: state.settlements().stream().filter(town -> Diplomacy.mayEnter(state, troop.realm, town)).min(Comparator.comparingDouble(town -> toSquare(town, troop.squad))).orElse(null);

		if (shelter == null) {
			// Nowhere to go: they throw away their arms and walk off.
			troop.people.forEach(soldier -> troop.home.army.remove(soldier.id));
		} else {
			Military.command(state, troop.realm, troop.home, troop.squad, shelter == troop.home ? Squad.Order.GARRISON : Squad.Order.MARCH, null, 0, shelter);
		}
	}

	/** People with axes at the gate of a town. */
	public static void batter(ServerLevel level, KingdomsState state, Settlement town, Realm by, int people) {
		if (state.wars().besiege(town.id).batter(people, SECONDS * Scholars.siegecraft(state, by), Construction.effects(town).defence())) {
			War war = state.wars().between(by.id, state.holder(town).id);

			if (war != null) {
				war.turn(war.side(by.id), 5);
			}

			Chronicle.proclaim(level.getServer(), List.of(by, state.realmOf(town), state.holder(town)), "gate_broken", town.name, by.name);
		}

		state.setDirty();
	}

	// --- towns change hands ---------------------------------------------------------------------

	/** A town has fallen, or has been set free. */
	private static void take(MinecraftServer server, KingdomsState state, Settlement town, Realm holder, Realm victor) {
		Realm owner = state.realmOf(town);
		War war = state.wars().between(holder.id, victor.id);

		if (war == null) {
			return;
		}

		int side = war.side(victor.id);
		war.turn(side, 12 + 4 * town.level.index() + (town.id == owner.capitalId ? 25 : 0) + Math.min(8, Construction.effects(town).garrison()));
		state.setDirty();

		if (owner != holder && !Wars.areAtWar(state, victor, owner)) {
			state.wars().release(town.id);
			state.repaint(town);
			Chronicle.proclaim(server, List.of(owner, victor, holder), "town_freed", town.name, victor.name, holder.name);
			return;
		}

		// Whoever helps a friend takes towns for him.
		Realm master = state.realm(war.leader(side));
		List<Soldier> prisoners = atHome(state, town);
		Prisons.sack(server, state, town, owner, master, prisoners);
		state.wars().occupy(town.id, master.id, war, state.lastDay());
		prisoners.forEach(soldier -> town.army.remove(soldier.id));
		town.satisfaction = Math.max(0, town.satisfaction - 8);
		state.repaint(town);
		Chronicle.proclaim(server, List.of(owner, victor, master), "town_taken", town.name, victor.name, owner.name);

		if (town.id == owner.capitalId) {
			double loot = Math.floor(owner.treasury * 0.15);
			owner.treasury -= loot;
			master.treasury += loot;
			Wars.negotiate(server, state, war);
		}
	}

	// --- villager kings in the field ------------------------------------------------------------

	/** How much stronger than the defenders he wants to be. */
	private static double caution(Personality personality) {
		return switch (personality) {
			case MILITARIST, EXPANSIONIST -> 1.0;
			case AMBITIOUS, OPPORTUNIST -> 1.15;
			case DEFENSIVE, ISOLATIONIST, MERCANTILE -> 1.35;
			case PEACEFUL -> 1.5;
		};
	}

	/** Puts as many people as possible into companies. */
	private static void mobilise(Settlement town) {
		Army army = town.army;

		while (army.ownSquads() < army.squadLimit(town.level.index())) {
			int free = (int) army.soldiers().stream().filter(soldier -> soldier.squad() == 0 && !soldier.isHired()).count() - HOME_GUARD;

			if (free < Army.SQUAD_LEAST || army.form(town.level.index(), Military.units(), Math.min(Army.SQUAD_SIZE, free)).isEmpty()) {
				return;
			}
		}
	}

	/** A villager king moves his companies: first to whoever is in danger, then to the enemy's weakest town. */
	private static void lead(KingdomsState state, Realm me) {
		List<Settlement> own = state.settlementsOf(me);
		own.stream().filter(town -> state.holder(town) == me).forEach(Campaign::mobilise);
		List<Troop> companies = own.stream().flatMap(home -> home.army.squads().stream().map(squad -> Troop.of(home, me, squad))).filter(troop -> !troop.people.isEmpty() && !isFleeing(troop.squad)).toList();

		if (companies.isEmpty()) {
			return;
		}

		Settlement refuge = state.settlements().stream().filter(town -> isThreatened(town.id) && Wars.isFriend(state, state.holder(town), me) && (town.realmId == me.id || Wars.near(own, town) < Wars.REACH))
				.min(Comparator.comparingDouble(town -> town.realmId == me.id ? 0 : Wars.near(own, town))).orElse(null);
		Settlement target = refuge == null ? target(state, me, own, companies.stream().mapToDouble(Troop::power).sum()) : refuge;

		// Nothing better to do: at least one company looks after the outposts.
		Outpost beset = target != null ? null : state.lands().outposts().stream().filter(post -> own.stream().anyMatch(town -> town.id == post.town) && Posts.isThreatened(state, post)).findFirst().orElse(null);
		Troop relief = beset == null ? null : companies.stream().filter(troop -> troop.squad.hungryDays() < 2).min(Comparator.comparingDouble(troop -> beset.distanceTo(troop.squad.x, troop.squad.z))).orElse(null);

		for (Troop troop : companies) {
			if (troop == relief) {
				if (troop.squad.order() != Squad.Order.HOLD || beset.distanceTo(troop.squad.goalX(), troop.squad.goalZ()) > 2) {
					Military.command(state, troop.realm, troop.home, troop.squad, Squad.Order.HOLD, new BlockPos(beset.x, 64, beset.z), troop.squad.yaw, null);
				}

				continue;
			}

			if (target != null && (target == refuge || troop.squad.hungryDays() < 2)) {
				send(state, troop, target);
			} else if (troop.squad.order() != Squad.Order.GARRISON && !isHolding(state, troop)) {
				// Not into the arms of those who have taken it meanwhile.
				Settlement shelter = state.holder(troop.home) == me ? troop.home
						: own.stream().filter(town -> state.holder(town) == me).min(Comparator.comparingDouble(town -> toSquare(town, troop.squad))).orElse(null);

				if (shelter != null) {
					send(state, troop, shelter);
				}
			}
		}
	}

	/** A company that sits in a town taken from the enemy stays there. */
	private static boolean isHolding(KingdomsState state, Troop troop) {
		Settlement place = troop.squad.order() == Squad.Order.MARCH ? state.settlement(troop.squad.target()) : null;
		return place != null && state.wars().occupation(place.id) != null && Wars.isFriend(state, state.holder(place), troop.realm) && troop.squad.hungryDays() < 2;
	}

	private static void send(KingdomsState state, Troop troop, Settlement goal) {
		Squad squad = troop.squad;
		Squad.Order order = goal == troop.home ? Squad.Order.GARRISON : Squad.Order.MARCH;

		if (squad.order() != order || order == Squad.Order.MARCH && squad.target() != goal.id) {
			Military.command(state, troop.realm, troop.home, squad, order, null, 0, goal);
		}
	}

	/** The town an attack has the best prospects at, or none if it would be madness. */
	private static @Nullable Settlement target(KingdomsState state, Realm me, List<Settlement> own, double strike) {
		Settlement best = null;
		double hope = 0;
		List<Troop> troops = troops(state);

		for (Settlement town : state.settlements()) {
			Realm holder = state.holder(town);

			if (!Wars.areAtWar(state, me, holder) || Wars.near(own, town) > Wars.REACH) {
				continue;
			}

			double help = troops.stream().filter(troop -> troop.realm != me && Wars.isFriend(state, troop.realm, me) && troop.squad.target() == town.id).mapToDouble(Troop::power).sum();
			double guards = Battle.power(Military.fighters(town, atHome(state, town)))
					+ troops.stream().filter(troop -> Wars.isFriend(state, troop.realm, holder) && Field.isNear(town, troop.squad)).mapToDouble(Troop::power).sum();
			double needed = (guards + 1) * (town.site.gates().isEmpty() ? 1 : 1.3) * (1 + Construction.effects(town).defence() * 0.5) * caution(me.personality);
			// Whoever is on his way already does not turn around for one man more or less.
			boolean going = own.stream().flatMap(home -> home.army.squads().stream()).anyMatch(squad -> squad.order() == Squad.Order.MARCH && squad.target() == town.id);

			if (strike + help < needed * (going ? 0.7 : 1)) {
				continue;
			}

			War war = state.wars().between(me.id, holder.id);
			double worth = 100 - Wars.near(own, town) / 60 - guards * 2 + (town.realmId == me.id ? 60 : 0) + (war != null && war.goal == town.id ? 25 : 0)
					+ (town.id == state.realmOf(town).capitalId ? 10 : 0) + (going ? 15 : 0);

			if (best == null || worth > hope) {
				best = town;
				hope = worth;
			}
		}

		return best;
	}
}
