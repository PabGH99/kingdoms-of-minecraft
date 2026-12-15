package net.kingdomsmod.work;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.diplomacy.Ledger;
import net.kingdomsmod.diplomacy.Pact;
import net.kingdomsmod.diplomacy.Treaty;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.Government;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Discontent;
import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.war.Battle;
import net.kingdomsmod.war.Cause;
import net.kingdomsmod.war.Occupation;
import net.kingdomsmod.war.Terms;
import net.kingdomsmod.war.War;
import net.kingdomsmod.war.WarBook;
import net.kingdomsmod.war.Warlord;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/**
 * Connects the {@link WarBook} to realms and their rulers (GDD ch. 13): declarations, calls to arms, civil
 * war and peace, and the villager kings who decide about all of it. What happens in the field is the
 * business of {@link Campaign}.
 */
public final class Wars {
	/** Squares of contested land worth a war. */
	private static final int BORDER = 3;
	/** How far a villager king looks for somebody to attack. */
	static final double REACH = 3500;
	/** Days a player has to answer a call to arms. */
	public static final int ANSWER = 2;
	private static final int OFFER_DAYS = 3;
	/** Days a capital can be held before its master dictates the peace. */
	private static final int DICTATE = 3;
	/** Coins a day each soldier away from home costs in war, besides his pay. */
	private static final double CAMPAIGN = 0.2;

	/** Strength of armies while kings make up their minds, or null at any other time. */
	private static @Nullable Map<Integer, Double> counted;

	private Wars() {
	}

	// --- looking things up ----------------------------------------------------------------------

	public static boolean areAtWar(KingdomsState state, @Nullable Realm a, @Nullable Realm b) {
		return a != null && b != null && state.wars().areAtWar(a.id, b.id);
	}

	/** Whether the people of a settlement have the soldiers of a realm against them. */
	public static boolean isHostile(KingdomsState state, Realm realm, Settlement settlement) {
		return areAtWar(state, realm, state.holder(settlement));
	}

	public static boolean isFriend(KingdomsState state, Realm a, Realm b) {
		return a == b || state.wars().areComrades(a.id, b.id);
	}

	static boolean isPlayer(Realm realm) {
		return realm.ruler != null && realm.ruler.isPlayer();
	}

	/** Worth of all soldiers of a realm, an ordinary swordsman being 1. */
	public static double strength(KingdomsState state, Realm realm) {
		Double known = counted == null ? null : counted.get(realm.id);

		if (known != null) {
			return known;
		}

		double strength = state.settlementsOf(realm).stream().mapToDouble(town -> Battle.power(Military.fighters(town, town.army.soldiers()))).sum();

		if (counted != null) {
			counted.put(realm.id, strength);
		}

		return strength;
	}

	/** The same with those who could be expected to come to its help. */
	private static double strengthWithFriends(KingdomsState state, Realm realm, int except) {
		return strength(state, realm) + friends(state, realm).stream().filter(id -> id != except).map(state::realm).filter(Objects::nonNull).mapToDouble(friend -> strength(state, friend) * 0.6).sum();
	}

	/** Realms that have promised to come to another's help. */
	public static Set<Integer> friends(KingdomsState state, Realm realm) {
		Ledger ledger = state.diplomacy();
		Set<Integer> friends = new HashSet<>(ledger.partners(realm.id, Treaty.ALLIANCE));
		ledger.pactsOf(realm.id).stream().filter(pact -> pact.treaty == Treaty.PROTECTION && pact.second == realm.id).forEach(pact -> friends.add(pact.first));
		return friends;
	}

	static double distance(Settlement a, Settlement b) {
		return Math.sqrt(a.site.center().distSqr(b.site.center()));
	}

	static double near(Collection<Settlement> own, Settlement town) {
		return own.stream().mapToDouble(each -> distance(each, town)).min().orElse(1e9);
	}

	/** Distance between the two closest towns of two realms. */
	private static double gap(KingdomsState state, Realm a, Realm b) {
		List<Settlement> own = state.settlementsOf(a);
		return state.settlementsOf(b).stream().mapToDouble(town -> near(own, town)).min().orElse(1e9);
	}

	/** Reasons a realm has to attack another, best first. The last one is always there. */
	public static List<Cause> causes(KingdomsState state, Realm me, Realm other) {
		Set<Cause> causes = new HashSet<>(state.wars().causes(me.id, other.id, state.lastDay()));

		if (state.settlementsOf(other).stream().anyMatch(town -> town.foundingRealmId == me.id)) {
			causes.add(Cause.RECONQUEST);
		}

		if (state.diplomacy().isOutcast(other.id)) {
			causes.add(Cause.OUTCAST);
		}

		if (Lands.contested(state, me, other) >= BORDER) {
			causes.add(Cause.BORDER);
		}

		causes.add(Cause.AMBITION);
		return causes.stream().sorted(Comparator.comparingDouble((Cause cause) -> -cause.right()).thenComparing(Enum::ordinal)).toList();
	}

	private static int goal(KingdomsState state, Realm me, Realm other, Cause cause) {
		List<Settlement> theirs = state.settlementsOf(other);

		if (cause == Cause.RECONQUEST) {
			return theirs.stream().filter(town -> town.foundingRealmId == me.id).findFirst().map(town -> town.id).orElse(0);
		}

		List<Settlement> own = state.settlementsOf(me);
		return cause != Cause.BORDER && cause != Cause.AMBITION ? 0 : theirs.stream().min(Comparator.comparingDouble(town -> near(own, town))).map(town -> town.id).orElse(0);
	}

	/** Coins it takes to call the army to arms. */
	public static int mobilisation(KingdomsState state, Realm realm) {
		return 10 + state.settlementsOf(realm).stream().mapToInt(Settlement::soldiers).sum();
	}

	// --- declaring ------------------------------------------------------------------------------

	public static boolean mayDeclare(KingdomsState state, Realm me, Realm other) {
		return me != other && state.wars().mayDeclare(me.id, other.id, state.lastDay()) && Diplomacy.distance(state, me, other) <= Diplomacy.HORIZON && me.treasury >= mobilisation(state, me);
	}

	/**
	 * Goes to war. Every treaty with the other one is broken by it, and the worse the reason the worse the
	 * name one gets.
	 */
	public static boolean declare(MinecraftServer server, KingdomsState state, Realm me, Realm other, Cause cause) {
		if (!mayDeclare(state, me, other) || !causes(state, me, other).contains(cause)) {
			return false;
		}

		me.treasury -= mobilisation(state, me);
		begin(server, state, me, other, cause);
		return true;
	}

	/** The war breaks out, whether or not anybody may have forbidden it. */
	public static void begin(MinecraftServer server, KingdomsState state, Realm me, Realm other, Cause cause) {
		Ledger ledger = state.diplomacy();

		for (Pact pact : ledger.pacts().stream().filter(pact -> pact.binds(me.id, other.id)).toList()) {
			if (pact.treaty == Treaty.TRADE || pact.treaty == Treaty.ACCESS || pact.treaty == Treaty.TRIBUTE) {
				ledger.drop(pact);
			} else if (ledger.pacts().contains(pact)) {
				Diplomacy.betray(server, state, pact, me);
			}
		}

		ledger.honour(me.id, -14 * (1 - cause.right()));
		ledger.sway(me.id, other.id, -35);

		for (Realm neighbour : Diplomacy.neighbours(state, me)) {
			if (neighbour != other) {
				ledger.sway(me.id, neighbour.id, -6 * (1 - cause.right()));
			}
		}

		War war = state.wars().declare(cause, me.id, other.id, goal(state, me, other, cause), state.lastDay(), strength(state, me), strength(state, other));
		sever(server, state, me, other);
		Chronicle.proclaim(server, List.of(me, other), "war_declared." + cause.id(), me.name, other.name);
		Weddings.scandal(server, state, me, other);
		call(server, state, war, -1);
		call(server, state, war, 1);
		state.setDirty();
	}

	/** No more business between enemies: whatever is on the road is lost, and offers are forgotten. */
	private static void sever(MinecraftServer server, KingdomsState state, Realm one, Realm other) {
		Commerce.seize(server, state, one, other);
		state.diplomacy().offers().removeIf(offer -> offer.from() == one.id && offer.to() == other.id || offer.from() == other.id && offer.to() == one.id);
	}

	/** Asks the friends of one side to come. */
	private static void call(MinecraftServer server, KingdomsState state, War war, int side) {
		Realm leader = state.realm(war.leader(side));
		Realm enemy = state.realm(war.leader(-side));

		if (leader == null || enemy == null) {
			return;
		}

		for (int id : friends(state, leader)) {
			Realm friend = state.realm(id);

			// Whoever is the friend of both keeps out of it.
			if (friend == null || friend.ruler == null || war.side(id) != 0 || friends(state, enemy).contains(id)) {
				continue;
			}

			if (isPlayer(friend)) {
				war.called().add(id);
				Chronicle.tell(server, friend, Component.translatable("message.kingdoms.war.call", leader.name, enemy.name, ANSWER));
			} else if (Warlord.loyalty(new Warlord.Call(friend.personality, state.diplomacy().has(friend.id, leader.id, Treaty.UNION), side > 0, war.cause, state.diplomacy().trust(friend.id, leader.id),
					strength(state, leader) + strength(state, friend), strength(state, enemy), Diplomacy.distance(state, friend, enemy), state.wars().weariness(friend.id),
					state.wars().isAtWar(friend.id))) >= 0) {
				join(server, state, war, friend, side);
			} else {
				abandon(server, state, friend, leader);
			}
		}
	}

	private static void join(MinecraftServer server, KingdomsState state, War war, Realm friend, int side) {
		Realm leader = state.realm(war.leader(side));
		Realm enemy = state.realm(war.leader(-side));

		if (leader == null || enemy == null || war.side(friend.id) != 0) {
			return;
		}

		for (int id : war.people(-side)) {
			Realm foe = state.realm(id);
			state.diplomacy().dissolve(friend.id, id);

			if (foe != null) {
				sever(server, state, friend, foe);
				state.diplomacy().sway(friend.id, id, -20);
			}
		}

		state.wars().join(war, friend.id, side);
		state.diplomacy().sway(friend.id, leader.id, 12);
		state.diplomacy().honour(friend.id, 3);
		Chronicle.proclaim(server, List.of(friend, leader, enemy), "ally_joins", friend.name, leader.name, enemy.name);
		state.setDirty();
	}

	/** Somebody has not come when he was needed. That is the end of the friendship. */
	private static void abandon(MinecraftServer server, KingdomsState state, Realm friend, Realm leader) {
		Ledger ledger = state.diplomacy();

		for (Pact pact : List.copyOf(ledger.pacts())) {
			if (pact.binds(friend.id, leader.id) && (pact.treaty.isAlliance() || pact.treaty == Treaty.PROTECTION)) {
				ledger.drop(pact);
				ledger.honour(friend.id, -pact.treaty.shame() / 2);
			}
		}

		ledger.sway(friend.id, leader.id, -20);
		Chronicle.proclaim(server, List.of(friend, leader), "ally_refuses", friend.name, leader.name);
		state.setDirty();
	}

	/** Which side has called a realm: 1 for the one who has declared the war. */
	public static int caller(KingdomsState state, War war, Realm friend) {
		return friends(state, friend).contains(war.first) ? 1 : -1;
	}

	/** A player answers a call to arms. */
	public static boolean answer(MinecraftServer server, KingdomsState state, War war, Realm friend, boolean yes) {
		if (!war.called().remove((Integer) friend.id)) {
			return false;
		}

		int side = caller(state, war, friend);
		Realm leader = state.realm(war.leader(side));

		if (leader != null && yes) {
			join(server, state, war, friend, side);
		} else if (leader != null) {
			abandon(server, state, friend, leader);
		}

		state.setDirty();
		return true;
	}

	// --- civil war ------------------------------------------------------------------------------

	/** Part of a realm has broken away. Whoever is unhappy enough goes with it, and the crown has to fight or let go (GDD 14.3). */
	public static void rebel(MinecraftServer server, KingdomsState state, Realm crown, Realm rebels) {
		for (Settlement town : state.settlementsOf(crown)) {
			if (town.id != crown.capitalId && state.wars().occupation(town.id) == null && Discontent.joinsRebels(town.satisfaction, town.oldLoyalty)) {
				Government.handOver(state, rebels, town);
				town.oldLoyalty = 0;
				Chronicle.proclaim(server, List.of(crown), "rebels_join", town.name, rebels.name);
			}
		}

		for (Settlement town : state.settlementsOf(rebels)) {
			// Farmers with pitchforks.
			for (int i = 0; i < Math.max(2, town.population / 7); i++) {
				Military.enlist(town);
			}

			town.satisfaction = Math.max(town.satisfaction, 65);
		}

		double own = strength(state, crown);
		double foe = strength(state, rebels);
		boolean gentle = crown.personality == Personality.PEACEFUL || crown.personality == Personality.MERCANTILE;

		if (crown.hasVillagerRuler() && own < foe * (gentle ? 1.5 : 0.7)) {
			Chronicle.proclaim(server, List.of(crown), "independence", rebels.name, crown.name);
			return;
		}

		state.wars().declare(Cause.REBELLION, crown.id, rebels.id, rebels.capitalId, state.lastDay(), own, foe);
		state.diplomacy().sway(crown.id, rebels.id, -50);
		Chronicle.proclaim(server, List.of(crown), "civil_war", crown.name, rebels.name);
		state.setDirty();
	}

	// --- peace ----------------------------------------------------------------------------------

	/** Coins a realm gets on an ordinary day. */
	public static double income(KingdomsState state, Realm realm) {
		return state.settlementsOf(realm).stream().filter(town -> !state.isOccupied(town))
				.mapToDouble(town -> town.lastReport == null ? town.population * 0.2 : town.lastReport.taxIncome() + town.lastReport.trade()).sum();
	}

	private static Warlord.Party party(KingdomsState state, War war, Realm realm) {
		int side = war.side(realm.id);
		double before = war.power(side);
		double now = war.people(side).stream().map(state::realm).filter(Objects::nonNull).mapToDouble(each -> strength(state, each)).sum();
		// Nobody knows what a player thinks: to others he is somebody who knows when he has lost.
		return new Warlord.Party(realm.hasVillagerRuler() ? realm.personality : Personality.DEFENSIVE, war.score(realm.id), state.wars().weariness(realm.id),
				Math.min(1, war.lost(side) / Math.max(3, before * 1.5)), state.lastDay() - war.started(), state.wars().occupation(realm.capitalId) != null, before >= 3 && now < before * 0.25,
				realm.ruler == null, realm.treasury, income(state, realm));
	}

	/** What a realm could lose in a war. */
	public static List<Warlord.Claim> claims(KingdomsState state, War war, Realm loser) {
		List<Settlement> towns = state.settlementsOf(loser);
		return towns.stream().map(town -> new Warlord.Claim(town.id, town.level.index(), state.wars().occupation(town.id) != null, towns.size() == 1, town.id == war.goal && war.second == loser.id)).toList();
	}

	/** What a peace costs the one who signs it as the loser. */
	private static double price(KingdomsState state, War war, Realm loser, Terms terms) {
		Warlord.Party party = party(state, war, loser);
		List<Warlord.Claim> claims = claims(state, war, loser);
		boolean everything = claims.size() > 1 && terms.ceded().size() >= claims.size();
		return Warlord.priceOfCoins(terms.coins(), party.treasury(), party.income()) + Warlord.priceOfTribute(terms.tribute(), party.income())
				+ claims.stream().filter(claim -> terms.ceded().contains(claim.settlement())).mapToDouble(Warlord::price).sum() + (everything ? 25 : 0);
	}

	/** How much more a realm would put up with to have this peace. Below 0 it goes on fighting. */
	public static double patience(KingdomsState state, War war, Realm realm, Terms terms) {
		Realm loser = terms.winner() == realm.id ? state.realm(war.opponent(realm.id)) : realm;
		double price = terms.isWhite() || loser == null ? 0 : price(state, war, loser, terms);
		return Warlord.pressure(party(state, war, realm)) + (loser == realm ? -price : price);
	}

	/** Whether the numbers in a peace make sense: nobody gives away what is not his. */
	private static boolean isSound(KingdomsState state, War war, Terms terms) {
		if (terms.isWhite()) {
			return true;
		}

		Realm loser = war.isPrincipal(terms.winner()) ? state.realm(war.opponent(terms.winner())) : null;
		return loser != null && terms.coins() >= 0 && terms.tribute() >= 0 && terms.coins() <= loser.treasury
				&& terms.ceded().stream().allMatch(id -> state.settlement(id) != null && state.settlement(id).realmId == loser.id);
	}

	/**
	 * A player offers peace.
	 *
	 * @return what has come of it, as the end of a translation key
	 */
	public static String offer(MinecraftServer server, KingdomsState state, War war, Realm by, Terms terms) {
		Realm other = war.isPrincipal(by.id) ? state.realm(war.opponent(by.id)) : null;

		if (other == null || !isSound(state, war, terms)) {
			return "impossible";
		}

		if (isPlayer(other)) {
			propose(server, state, war, by, other, terms);
			return "sent";
		}

		if (patience(state, war, other, terms) < 0) {
			return "refused";
		}

		settle(server, state, war, terms);
		return "signed";
	}

	/** A player accepts, or turns down, the peace on the table. */
	public static boolean reply(MinecraftServer server, KingdomsState state, War war, Realm realm, boolean yes) {
		War.Proposal proposal = war.proposal;

		if (proposal == null || !war.isPrincipal(realm.id) || proposal.by() == realm.id) {
			return false;
		}

		war.proposal = null;
		state.setDirty();

		if (yes && isSound(state, war, proposal.terms())) {
			settle(server, state, war, proposal.terms());
		}

		return true;
	}

	/** Somebody gives up and takes whatever the other asks for. */
	public static boolean surrender(MinecraftServer server, KingdomsState state, War war, Realm realm) {
		Realm winner = war.isPrincipal(realm.id) ? state.realm(war.opponent(realm.id)) : null;

		if (winner == null) {
			return false;
		}

		Warlord.Party loser = party(state, war, realm);
		Warlord.Party beaten = new Warlord.Party(loser.personality(), Math.min(loser.score(), -45), loser.weariness(), loser.lost(), loser.days(), loser.capital(), loser.broken(), loser.headless(),
				loser.treasury(), loser.income());
		settle(server, state, war, Warlord.demands(winner.id, party(state, war, winner), beaten, claims(state, war, realm)));
		return true;
	}

	/** Villager kings look at how things stand, and make, or ask for, peace. */
	static void negotiate(MinecraftServer server, KingdomsState state, War war) {
		Realm first = state.realm(war.first);
		Realm second = state.realm(war.second);

		if (first == null || second == null || !state.wars().wars().contains(war) || isPlayer(first) && isPlayer(second)) {
			return;
		}

		boolean lead = war.score(first.id) > 0 || war.score(first.id) == 0 && state.wars().occupation(second.capitalId) != null;
		Realm winner = lead ? first : second;
		Realm loser = lead ? second : first;
		Warlord.Party best = party(state, war, winner);
		Warlord.Party worst = party(state, war, loser);
		Terms terms = Warlord.demands(winner.id, best, worst, claims(state, war, loser));
		double luck = ThreadLocalRandom.current().nextDouble();

		if (isPlayer(winner)) {
			// He does not wait until he is asked.
			if (war.proposal == null && (worst.capital() || worst.broken() || Warlord.pressure(worst) > 14 && luck < 0.35)) {
				propose(server, state, war, loser, winner, terms);
			}
		} else if (isPlayer(loser)) {
			Occupation capital = state.wars().occupation(loser.capitalId);

			if (capital != null && state.lastDay() - capital.since() >= DICTATE) {
				settle(server, state, war, terms);
			} else if (war.proposal == null && luck < 0.6 && (Warlord.isReady(best, worst) || best.days() >= 4 && Warlord.pressure(best) >= 0)) {
				propose(server, state, war, winner, loser, terms);
			}
		} else if (Warlord.isReady(best, worst) && (!terms.isWhite() || Warlord.signs(best, 0))) {
			// The demands never go beyond what the loser can bear.
			if (Warlord.signs(worst, terms.isWhite() ? 0 : price(state, war, loser, terms))) {
				settle(server, state, war, terms);
			}
		} else if (best.days() >= 4 && Warlord.signs(best, 0) && Warlord.signs(worst, 0)) {
			settle(server, state, war, Terms.WHITE);
		}
	}

	private static void propose(MinecraftServer server, KingdomsState state, War war, Realm from, Realm to, Terms terms) {
		war.proposal = new War.Proposal(from.id, terms, state.lastDay() + OFFER_DAYS);
		Chronicle.tell(server, to, Component.translatable("message.kingdoms.peace.offer", from.name));
		state.setDirty();
	}

	/** Puts a peace in force: the map, the treasuries and what the two think of each other are never the same again. */
	public static void settle(MinecraftServer server, KingdomsState state, War war, Terms terms) {
		Realm first = state.realm(war.first);
		Realm second = state.realm(war.second);

		if (first == null || second == null) {
			return;
		}

		List<Realm> concerned = List.of(first, second);
		List<Integer> held = new ArrayList<>();
		state.wars().occupations().forEach(occupation -> {
			if (occupation.war() == war.id) {
				held.add(occupation.settlement());
			}
		});
		state.wars().end(war, state.lastDay());
		state.diplomacy().sway(first.id, second.id, 8);

		if (!terms.isWhite()) {
			impose(server, state, war, terms, terms.winner() == first.id ? first : second, terms.winner() == first.id ? second : first);
		} else if (war.cause == Cause.REBELLION) {
			Chronicle.proclaim(server, concerned, "independence", second.name, first.name);
		} else {
			Chronicle.proclaim(server, concerned, "peace.white", first.name, second.name);
		}

		Prisons.peace(server, state, first, second, terms);
		held.stream().map(state::settlement).filter(Objects::nonNull).forEach(state::repaint);
		state.lands().outposts().forEach(post -> post.settle(war.id, terms.isWhite() && war.cause != Cause.REBELLION));

		// Whoever is still on enemy land goes home.
		for (Settlement home : state.settlements()) {
			Realm realm = state.realmOf(home);

			for (Squad squad : home.army.squads()) {
				Settlement goal = squad.order() == Squad.Order.MARCH ? state.settlement(squad.target()) : null;

				if (goal != null && war.side(realm.id) != 0 && !Diplomacy.mayCross(state, realm, goal)) {
					squad.obey(Squad.Order.GARRISON, 0, 0, 0, 0);
				}
			}
		}

		state.setDirty();
	}

	private static void impose(MinecraftServer server, KingdomsState state, War war, Terms terms, Realm winner, Realm loser) {
		List<Realm> concerned = List.of(winner, loser);
		state.progress().win(winner.id);
		double coins = Math.floor(Math.min(terms.coins(), Math.max(0, loser.treasury)));
		loser.treasury -= coins;
		winner.treasury += coins;
		List<Settlement> ceded = terms.ceded().stream().map(state::settlement).filter(town -> town != null && town.realmId == loser.id).toList();
		boolean everything = !ceded.isEmpty() && ceded.size() == state.settlementsOf(loser).size();
		boolean restored = war.cause == Cause.REBELLION && winner.id == war.first;

		if (coins > 0) {
			Chronicle.proclaim(server, concerned, "peace.coins", winner.name, loser.name, Diplomacy.number(coins));
		}

		if (everything) {
			Chronicle.proclaim(server, concerned, restored ? "civil_war_won" : "realm_conquered", loser.name, winner.name);
		} else {
			if (!ceded.isEmpty()) {
				Chronicle.proclaim(server, concerned, "peace.cession", winner.name, loser.name, ceded.stream().map(town -> town.name).collect(Collectors.joining(", ")));
			}

			if (terms.tribute() > 0) {
				state.diplomacy().sign(Treaty.TRIBUTE, winner.id, loser.id, terms.tribute(), (int) strength(state, winner), state.lastDay());
				Chronicle.proclaim(server, concerned, "peace.tribute", winner.name, loser.name);
			}
		}

		for (Settlement town : ceded) {
			Government.cede(server, state, winner, town);

			if (restored) {
				// They have come home, like it or not.
				town.oldLoyalty = Math.min(town.oldLoyalty, 40);
			}
		}
	}

	// --- a day ----------------------------------------------------------------------------------

	public static void passDay(MinecraftServer server, KingdomsState state) {
		WarBook book = state.wars();
		book.passDay(state.lastDay(), Campaign::isThreatened);

		for (Occupation occupation : book.occupations()) {
			War war = book.war(occupation.war());

			if (war != null) {
				war.turn(war.side(occupation.holder()), 1.5);
			}
		}

		for (War war : List.copyOf(book.wars())) {
			if (state.lastDay() - war.started() >= ANSWER) {
				// No answer is an answer too.
				for (int id : List.copyOf(war.called())) {
					if (state.realm(id) != null) {
						answer(server, state, war, state.realm(id), false);
					}
				}
			}

			if (war.proposal != null && war.proposal.expires() < state.lastDay()) {
				war.proposal = null;
			}

			negotiate(server, state, war);
		}

		// Everybody looks at everybody else's army, and nobody loses a man while they do.
		counted = new HashMap<>();

		for (Realm realm : List.copyOf(state.realms())) {
			realm.treasury = Math.max(0, realm.treasury - campaign(state, realm));

			if (realm.hasVillagerRuler() && KingdomsConfig.get().aiWars) {
				consider(server, state, realm);
			}
		}

		counted = null;
	}

	/** What the army in the field costs a realm at war every day. */
	public static double campaign(KingdomsState state, Realm realm) {
		return !state.wars().isAtWar(realm.id) ? 0
				: CAMPAIGN * state.settlementsOf(realm).stream().mapToLong(town -> town.army.soldiers().stream().filter(soldier -> !town.army.isHome(soldier)).count()).sum();
	}

	/** A villager king wonders whether the time has come. */
	private static void consider(MinecraftServer server, KingdomsState state, Realm me) {
		// A world where everybody fights everybody is no fun for anybody.
		if (state.wars().wars().stream().filter(war -> war.cause != Cause.REBELLION).count() >= Math.max(1, state.realms().size() / 4) || me.treasury < mobilisation(state, me) * 1.5) {
			return;
		}

		Ledger ledger = state.diplomacy();
		double mood = state.settlementsOf(me).stream().mapToDouble(town -> town.satisfaction).average().orElse(50);
		double best = 0;
		Realm victim = null;
		Cause reason = Cause.AMBITION;

		for (Realm other : Diplomacy.neighbours(state, me)) {
			boolean green = isPlayer(other) && state.lastDay() - other.ruler.crownedOnDay() < KingdomsConfig.get().peacefulDays;

			if (green || Diplomacy.distance(state, me, other) > REACH || !mayDeclare(state, me, other) || ledger.has(me.id, other.id, Treaty.ALLIANCE)) {
				continue;
			}

			Cause cause = causes(state, me, other).getFirst();
			double appetite = Warlord.appetite(new Warlord.Prospect(me.personality, strength(state, me), strengthWithFriends(state, other, me.id), ledger.trust(me.id, other.id), gap(state, me, other), cause,
					state.wars().weariness(me.id), state.wars().of(me.id).size(), mood, state.wars().isAtWar(other.id))) + Statesman.aim(state, me).appetite();

			if (ledger.has(me.id, other.id, Treaty.NON_AGGRESSION) || ledger.has(me.id, other.id, Treaty.TRIBUTE)) {
				appetite -= 25;
			}

			if (appetite > best) {
				best = appetite;
				victim = other;
				reason = cause;
			}
		}

		if (victim != null && ThreadLocalRandom.current().nextDouble() < Warlord.chance(best) * KingdomsConfig.get().warFrequency) {
			declare(server, state, me, victim, reason);
		}
	}
}
