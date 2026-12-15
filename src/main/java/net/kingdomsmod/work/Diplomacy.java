package net.kingdomsmod.work;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.diplomacy.Diplomat;
import net.kingdomsmod.diplomacy.Ledger;
import net.kingdomsmod.diplomacy.Offer;
import net.kingdomsmod.diplomacy.Pact;
import net.kingdomsmod.diplomacy.Treaty;
import net.kingdomsmod.land.Land;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Aim;
import net.kingdomsmod.war.Cause;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.jspecify.annotations.Nullable;

/** Connects the promises in the {@link Ledger} to realms, rulers and their treasuries (GDD ch. 12). */
public final class Diplomacy {
	/** Realms further away than this have never heard of each other. */
	public static final double HORIZON = 6000;
	/** How firmly land has to be held for anybody to mind foreign soldiers on it. */
	private static final double HEARTLAND = 0.3;
	/** Blocks a messenger covers in a second. */
	private static final double MESSENGER = 20;
	/** Days an offer stands. */
	private static final int PATIENCE = 3;
	/** Days a villager ruler waits before he goes back to the same realm. */
	private static final int PAUSE = 4;
	/** Neighbours a villager ruler keeps in mind at a time. */
	private static final int ATTENTION = 8;
	/** Distance at which the other king hears an offer from the player's own mouth. */
	private static final double EARSHOT = 24;
	/** Days a wrong stays a good reason to go to war, a small and a big one. */
	private static final int INSULT = 10;
	private static final int GRUDGE = 30;

	/** Offers whose messenger has already been announced to a player. */
	private static final Set<Integer> ANNOUNCED = new HashSet<>();
	/** Time that has passed while the sun stood still: messengers do not wait for it. */
	private static long lost;
	private static long clock = -1;

	private Diplomacy() {
	}

	public static void reset() {
		ANNOUNCED.clear();
		lost = 0;
		clock = -1;
	}

	// --- what treaties are good for -------------------------------------------------------------

	/** Whether soldiers and caravans of a realm may go through a settlement's land and rest there. */
	public static boolean mayEnter(KingdomsState state, Realm traveller, Settlement settlement) {
		Realm host = state.holder(settlement);
		return host == traveller || state.diplomacy().has(traveller.id, host.id, Treaty.ACCESS) || state.wars().areComrades(traveller.id, host.id);
	}

	/** The same for soldiers, who do not ask an enemy. */
	public static boolean mayCross(KingdomsState state, Realm army, Settlement settlement) {
		return mayEnter(state, army, settlement) || Wars.isHostile(state, army, settlement);
	}

	/** Whether nothing is asked in return for what soldiers eat there. */
	public static boolean isGuestOfHonour(KingdomsState state, Realm traveller, Settlement settlement) {
		Realm host = state.holder(settlement);
		return host == traveller || state.diplomacy().has(traveller.id, host.id, Treaty.ALLIANCE) || state.wars().areComrades(traveller.id, host.id);
	}

	/** What merchants of a realm earn compared to usual, thanks to its trade partners or for want of any. */
	public static double commerce(KingdomsState state, Realm realm) {
		Ledger ledger = state.diplomacy();
		return (1 + Math.min(0.4, ledger.partners(realm.id, Treaty.TRADE).size() * 0.1)) * (ledger.isOutcast(realm.id) ? 0.75 : 1);
	}

	/** Soldiers' worth of safety people feel because somebody stronger answers for them. */
	public static double shelter(KingdomsState state, Realm realm) {
		return state.diplomacy().pactsOf(realm.id).stream().anyMatch(pact -> pact.treaty == Treaty.PROTECTION && pact.second == realm.id) ? 4 : 0;
	}

	// --- what rulers see ------------------------------------------------------------------------

	public static double distance(KingdomsState state, Realm a, Realm b) {
		Settlement one = state.settlement(a.capitalId);
		Settlement other = state.settlement(b.capitalId);
		return one == null || other == null ? HORIZON : Math.sqrt(one.site.center().distSqr(other.site.center()));
	}

	public static List<Realm> neighbours(KingdomsState state, Realm realm) {
		return state.realms().stream().filter(other -> other != realm && distance(state, realm, other) <= HORIZON).sorted(Comparator.comparingDouble(other -> distance(state, realm, other))).toList();
	}

	private static int soldiers(KingdomsState state, Realm realm) {
		return state.settlementsOf(realm).stream().mapToInt(Settlement::soldiers).sum();
	}

	public static Diplomat.Side side(KingdomsState state, Realm realm) {
		Ledger ledger = state.diplomacy();
		double friends = 0;

		for (Pact pact : ledger.pactsOf(realm.id)) {
			Realm other = state.realm(pact.other(realm.id));

			// Whoever protects somebody counts in full for him.
			if (other != null && (pact.treaty.isAlliance() || pact.treaty == Treaty.PROTECTION && pact.second == realm.id)) {
				friends += soldiers(state, other) * (pact.treaty == Treaty.PROTECTION ? 2 : 1);
			}
		}

		double income = state.settlementsOf(realm).stream().mapToDouble(settlement -> settlement.lastReport == null ? settlement.population * 0.2 : settlement.lastReport.taxIncome() + settlement.lastReport.trade()).sum();
		return new Diplomat.Side(realm.personality, realm.culture, soldiers(state, realm), friends, realm.treasury, income, ledger.reputation(realm.id), ledger.isOutcast(realm.id));
	}

	public static Diplomat.Bond bond(KingdomsState state, Realm a, Realm b) {
		Ledger ledger = state.diplomacy();
		List<Integer> friends = ledger.partners(a.id, Treaty.ALLIANCE);
		int ties = (int) ledger.partners(b.id, Treaty.ALLIANCE).stream().filter(friends::contains).count();
		return new Diplomat.Bond(ledger.trust(a.id, b.id), distance(state, a, b), ties);
	}

	/** How a ruler would take an offer, from the other side's point of view; see {@link Diplomat#weigh}. */
	public static double opinion(KingdomsState state, Realm judge, Realm other, Treaty treaty, boolean judgeFirst, double fee, double gift) {
		return Diplomat.weigh(treaty, judgeFirst, fee, gift, side(state, judge), side(state, other), bond(state, judge, other));
	}

	// --- offers ---------------------------------------------------------------------------------

	private static double now(MinecraftServer server) {
		return (double) (server.overworld().getOverworldClockTime() + lost) / KingdomsConfig.get().ticksPerDay;
	}

	/** When news from one realm get to another, as a day with fractions. */
	static double arrival(MinecraftServer server, KingdomsState state, Realm from, Realm to) {
		if (areFaceToFace(server, state, from, to) || areFaceToFace(server, state, to, from)) {
			return 0;
		}

		return now(server) + Math.max(5, distance(state, from, to) / MESSENGER) * 20 / KingdomsConfig.get().ticksPerDay;
	}

	/** Whether the player who rules one realm stands before the king of the other. */
	private static boolean areFaceToFace(MinecraftServer server, KingdomsState state, Realm visitor, Realm host) {
		ServerPlayer player = visitor.ruler == null || !visitor.ruler.isPlayer() ? null : server.getPlayerList().getPlayer(visitor.ruler.player().orElseThrow());
		return player != null && host.ruler != null && host.ruler.entity().map(player.level()::getEntity).filter(king -> king.distanceTo(player) < EARSHOT).isPresent();
	}

	/**
	 * Sends somebody to another realm with an offer.
	 *
	 * @param gift coins for the signature, negative to ask for them
	 * @return whether he has left
	 */
	public static boolean propose(MinecraftServer server, KingdomsState state, Realm from, Realm to, Treaty treaty, boolean asFirst, double fee, double gift) {
		Ledger ledger = state.diplomacy();

		if (!ledger.canBind(asFirst ? from.id : to.id, asFirst ? to.id : from.id, treaty) || fee < 0 || gift > 0 && from.treasury < gift || distance(state, from, to) > HORIZON || Wars.areAtWar(state, from, to)) {
			return false;
		}

		boolean demand = treaty == Treaty.TRIBUTE && asFirst;
		ledger.propose(from.id, to.id, treaty, asFirst, treaty.isPaid() ? fee : 0, gift, demand, false, arrival(server, state, from, to), state.lastDay() + PATIENCE);
		ledger.talk(from.id, to.id, state.lastDay());

		if (demand) {
			ledger.sway(from.id, to.id, -8);
		}

		state.setDirty();
		receive(server, state);
		return true;
	}

	/** Once a second. */
	public static void tick(MinecraftServer server) {
		KingdomsState state = KingdomsState.get(server);
		long time = server.overworld().getOverworldClockTime();
		lost += time == clock ? 20 : 0;
		clock = time;

		if (!state.diplomacy().offers().isEmpty()) {
			receive(server, state);
		}
	}

	/** Hands over the offers whose messenger has arrived. Villager rulers answer on the spot, players when they like. */
	static void receive(MinecraftServer server, KingdomsState state) {
		for (Offer offer : List.copyOf(state.diplomacy().offers())) {
			Realm from = state.realm(offer.from());
			Realm to = state.realm(offer.to());

			if (!hasArrived(server, offer) || state.diplomacy().offer(offer.id()) == null) {
				continue;
			}

			if (from == null || to == null) {
				state.diplomacy().offers().remove(offer);
			} else if (to.hasVillagerRuler()) {
				answer(server, state, offer, from, to);
			} else if (ANNOUNCED.add(offer.id())) {
				Chronicle.tell(server, to, describe(state, offer, from));
			}
		}
	}

	public static Component describe(KingdomsState state, Offer offer, Realm from) {
		if (offer.deal().isPresent()) {
			return Component.translatable(offer.counter() ? "message.kingdoms.offer.deal.counter" : "message.kingdoms.offer.deal", from.name, Commerce.describe(state, offer.deal().get()));
		}

		Component treaty = Component.translatable(offer.treaty().orElseThrow().translationKey());
		String key = offer.demand() ? "message.kingdoms.offer.demand" : offer.counter() ? "message.kingdoms.offer.counter" : "message.kingdoms.offer";
		return Component.translatable(key, from.name, treaty, terms(offer, true));
	}

	public static boolean hasArrived(MinecraftServer server, Offer offer) {
		double wait = offer.due() - now(server);
		// Nobody takes a whole day: somebody has turned back the clock.
		return wait <= 0 || wait > 1;
	}

	/** "3 coins a day, 10 coins to sign", as seen by whoever has to answer or by the one who asks. */
	public static Component terms(Offer offer, boolean answering) {
		List<Component> parts = new ArrayList<>();

		if (offer.fee() > 0) {
			parts.add(Component.translatable(offer.asFirst() == answering ? "gui.kingdoms.diplomacy.terms.pay" : "gui.kingdoms.diplomacy.terms.get", number(offer.fee())));
		}

		if (offer.gift() != 0) {
			parts.add(Component.translatable(offer.gift() < 0 == answering ? "gui.kingdoms.diplomacy.terms.price" : "gui.kingdoms.diplomacy.terms.gift", number(Math.abs(offer.gift()))));
		}

		return parts.isEmpty() ? Component.translatable("gui.kingdoms.diplomacy.terms.none") : parts.size() == 1 ? parts.getFirst() : Component.empty().append(parts.get(0)).append(", ").append(parts.get(1));
	}

	public static String number(double amount) {
		return amount == Math.rint(amount) ? String.valueOf((long) amount) : String.valueOf(Math.round(amount * 10) / 10.0);
	}

	private static void answer(MinecraftServer server, KingdomsState state, Offer offer, Realm from, Realm me) {
		Ledger ledger = state.diplomacy();
		ledger.offers().remove(offer);
		state.setDirty();

		if (offer.deal().isPresent()) {
			Commerce.answer(server, state, offer, from, me);
			return;
		}

		Treaty treaty = offer.treaty().orElseThrow();

		if (!ledger.canBind(offer.asFirst() ? from.id : me.id, offer.asFirst() ? me.id : from.id, treaty)) {
			refuse(server, state, offer, from, me);
			return;
		}

		Diplomat.Side mine = side(state, me);
		Diplomat.Side other = side(state, from);
		Diplomat.Bond bond = bond(state, me, from);
		boolean first = !offer.asFirst();
		double score = Diplomat.weigh(treaty, first, offer.fee(), offer.gift(), mine, other, bond);

		switch (Diplomat.answer(score)) {
			case YES -> {
				if (!sign(server, state, offer, from, me)) {
					refuse(server, state, offer, from, me);
				}
			}
			case HAGGLE -> {
				double fee = treaty.isPaid() ? Diplomat.bargain(treaty, first, offer.fee(), mine, other, bond) : 0;
				double price = treaty.isPaid() ? 0 : Diplomat.price(treaty, mine, other, bond);

				if (offer.counter() || fee == 0 && price == 0) {
					refuse(server, state, offer, from, me);
				} else {
					ledger.propose(me.id, from.id, treaty, first, fee, -price, false, true, arrival(server, state, me, from), state.lastDay() + PATIENCE);

					if (from.hasVillagerRuler()) {
						receive(server, state);
					}
				}
			}
			case NO -> refuse(server, state, offer, from, me);
		}
	}

	/** A player makes up his mind about an offer. */
	public static boolean accept(MinecraftServer server, KingdomsState state, Offer offer) {
		Realm from = state.realm(offer.from());
		Realm to = state.realm(offer.to());

		if (from == null || to == null || !hasArrived(server, offer)) {
			return false;
		}

		boolean done = offer.deal().isPresent() ? Commerce.sign(server, state, offer.deal().get()) : sign(server, state, offer, from, to);

		if (done) {
			state.diplomacy().offers().remove(offer);
			state.setDirty();
		}

		return done;
	}

	public static void decline(MinecraftServer server, KingdomsState state, Offer offer) {
		Realm from = state.realm(offer.from());
		Realm to = state.realm(offer.to());
		state.diplomacy().offers().remove(offer);
		state.setDirty();

		if (from != null && to != null && hasArrived(server, offer)) {
			refuse(server, state, offer, from, to);
		}
	}

	private static void refuse(MinecraftServer server, KingdomsState state, Offer offer, Realm from, Realm to) {
		Ledger ledger = state.diplomacy();

		if (offer.demand()) {
			// Whoever threatens has to do something about a no: from now on he has a reason to come and fetch it.
			ledger.sway(from.id, to.id, -12);
			state.wars().resent(from.id, to.id, Cause.REFUSED_TRIBUTE, state.lastDay() + INSULT);
			ledger.pacts().stream().filter(pact -> pact.binds(from.id, to.id)).toList().forEach(ledger::renounce);
			Chronicle.proclaim(server, List.of(from, to), "tribute_refused", to.name, from.name);
		} else {
			ledger.sway(from.id, to.id, -1);
			Chronicle.tell(server, from, offer.deal().isPresent() ? Component.translatable("message.kingdoms.deal.refused", to.name)
					: Component.translatable("message.kingdoms.offer.refused", to.name, Component.translatable(offer.treaty().orElseThrow().translationKey())));
		}
	}

	private static boolean sign(MinecraftServer server, KingdomsState state, Offer offer, Realm from, Realm to) {
		Ledger ledger = state.diplomacy();
		Treaty treaty = offer.treaty().orElseThrow();
		Realm payer = offer.gift() > 0 ? from : to;
		double gift = Math.abs(offer.gift());

		if (payer.treasury < gift || !ledger.canBind(offer.asFirst() ? from.id : to.id, offer.asFirst() ? to.id : from.id, treaty)) {
			return false;
		}

		payer.treasury -= gift;
		(payer == from ? to : from).treasury += gift;
		Realm first = offer.asFirst() ? from : to;
		Realm second = first == from ? to : from;
		Set<Integer> before = ledger.bloc(first.id);
		Set<Integer> others = ledger.bloc(second.id);
		ledger.sign(treaty, first.id, second.id, offer.fee(), soldiers(state, first), state.lastDay());
		ledger.honour(first.id, 1);
		ledger.honour(second.id, 1);
		Chronicle.proclaim(server, List.of(from, to), "treaty." + treaty.id(), first.name, second.name);
		Set<Integer> bloc = ledger.bloc(first.id);

		// Two allies are friends, three are a power.
		if (treaty.isAlliance() && bloc.size() > 2 && bloc.size() > Math.max(before.size(), others.size())) {
			Chronicle.proclaim(server, "bloc", String.join(", ", bloc.stream().map(state::realm).filter(java.util.Objects::nonNull).map(realm -> realm.name).toList()));
		}

		return true;
	}

	// --- the end of a treaty --------------------------------------------------------------------

	public static void renounce(MinecraftServer server, KingdomsState state, Pact pact, Realm by) {
		Realm other = state.realm(pact.other(by.id));

		if (pact.notice() > 0 || other == null) {
			return;
		}

		state.diplomacy().renounce(pact);
		state.setDirty();
		Chronicle.tell(server, other, Component.translatable("message.kingdoms.treaty.notice", by.name, Component.translatable(pact.treaty.translationKey()), Ledger.NOTICE));
		Chronicle.tell(server, by, Component.translatable("message.kingdoms.treaty.notice.own", other.name, Component.translatable(pact.treaty.translationKey()), Ledger.NOTICE));
	}

	/** Breaks a treaty without a word, and helps himself to whatever of the other's is at hand. */
	public static void betray(MinecraftServer server, KingdomsState state, Pact pact, Realm by) {
		Realm victim = state.realm(pact.other(by.id));
		state.diplomacy().betray(pact, by.id);
		state.setDirty();

		if (victim != null) {
			state.wars().resent(victim.id, by.id, Cause.BROKEN_WORD, state.lastDay() + GRUDGE);
			double loot = Commerce.seize(server, state, by, victim);
			Chronicle.proclaim(server, "betrayal", by.name, victim.name);

			if (loot > 0) {
				Chronicle.tell(server, by, Component.translatable("message.kingdoms.betrayal.loot", number(loot)));
			}
		}
	}

	/** A present for another ruler. Returns the trust it has won. */
	public static double give(MinecraftServer server, KingdomsState state, Realm from, Realm to, double coins) {
		if (coins <= 0 || from.treasury < coins || from == to) {
			return 0;
		}

		from.treasury -= coins;
		to.treasury += coins;
		double won = state.diplomacy().gift(from.id, to.id, coins, to.treasury, state.lastDay());
		Chronicle.tell(server, to, Component.translatable("message.kingdoms.gift", from.name, number(coins)));
		state.setDirty();
		return won;
	}

	/** A king has died at the hand of the ruler of another realm. Nobody likes to hear that. */
	public static void regicide(MinecraftServer server, KingdomsState state, Realm killer, Realm victim) {
		if (Wars.areAtWar(state, killer, victim)) {
			// In war that is what kings risk.
			state.diplomacy().sway(killer.id, victim.id, -20);
			return;
		}

		state.wars().resent(victim.id, killer.id, Cause.REGICIDE, state.lastDay() + GRUDGE);
		Ledger ledger = state.diplomacy();

		for (Pact pact : ledger.pacts().stream().filter(pact -> pact.binds(killer.id, victim.id)).toList()) {
			if (ledger.pacts().contains(pact)) {
				betray(server, state, pact, killer);
			}
		}

		for (int friend : ledger.bloc(victim.id)) {
			ledger.sway(killer.id, friend, friend == victim.id ? -40 : -25);
		}

		ledger.honour(killer.id, -10);
		state.setDirty();
	}

	/** A subject has been killed. If it was another ruler in person, his realm answers for it. */
	public static void murder(MinecraftServer server, Settlement home, DamageSource source) {
		if (source.getEntity() instanceof ServerPlayer culprit) {
			KingdomsState state = KingdomsState.get(server);
			offend(state, state.realmRuledBy(culprit.getUUID()), state.realmOf(home), 3, 0.5);
		}
	}

	/** Somebody's ruler has hurt another realm in person. */
	public static void offend(KingdomsState state, @Nullable Realm culprit, @Nullable Realm victim, double trust, double reputation) {
		if (culprit != null && victim != null && culprit != victim && !Wars.areAtWar(state, culprit, victim)) {
			state.diplomacy().sway(culprit.id, victim.id, -trust);
			state.diplomacy().honour(culprit.id, -reputation);
			state.setDirty();
		}
	}

	// --- a day ----------------------------------------------------------------------------------

	public static void passDay(MinecraftServer server, KingdomsState state) {
		Ledger ledger = state.diplomacy();
		ledger.offers().removeIf(offer -> offer.expires() < state.lastDay());
		receive(server, state);

		for (Pact pact : ledger.expire()) {
			Realm first = state.realm(pact.first);
			Realm second = state.realm(pact.second);

			if (first != null && second != null) {
				Chronicle.proclaim(server, List.of(first, second), "treaty_over", first.name, second.name);
			}
		}

		for (Pact pact : List.copyOf(ledger.pacts())) {
			keep(server, state, pact);
		}

		List<Realm> realms = List.copyOf(state.realms());
		List<Diplomat.Side> sides = realms.stream().map(realm -> side(state, realm)).toList();
		Map<Long, Integer> contests = Lands.contests(state);

		for (int i = 0; i < realms.size(); i++) {
			for (int j = i + 1; j < realms.size(); j++) {
				double distance = distance(state, realms.get(i), realms.get(j));

				if (distance <= HORIZON) {
					ledger.settle(realms.get(i).id, realms.get(j).id, Diplomat.affinity(sides.get(i), sides.get(j), distance)
							+ Statesman.friction(state, realms.get(i), realms.get(j), contests.getOrDefault(Lands.pair(realms.get(i), realms.get(j)), 0))
							+ Courts.friction(state, realms.get(i), realms.get(j)));
				}
			}
		}

		for (Realm realm : realms) {
			ledger.remember(realm.id);

			if (ledger.reviewOutcast(realm.id, neighbours(state, realm).stream().map(other -> other.id).toList())) {
				Chronicle.proclaim(server, List.of(realm), ledger.isOutcast(realm.id) ? "outcast" : "welcome_back", realm.name);
			}

			trespass(server, state, realm);

			if (realm.hasVillagerRuler() && state.realm(realm.id) != null) {
				think(server, state, realm);
			}
		}

		Commerce.passDay(server, state);
		state.setDirty();
	}

	/** Moves the payments of a treaty, and checks that the protector is still one. */
	private static void keep(MinecraftServer server, KingdomsState state, Pact pact) {
		Ledger ledger = state.diplomacy();
		Realm first = state.realm(pact.first);
		Realm second = state.realm(pact.second);

		if (first == null || second == null) {
			ledger.drop(pact);
			return;
		}

		if (pact.fee > 0) {
			boolean able = second.treasury >= pact.fee;

			if (able) {
				second.treasury -= pact.fee;
				first.treasury += pact.fee;
			} else {
				Chronicle.tell(server, second, Component.translatable("message.kingdoms.treaty.unpaid.own", Component.translatable(pact.treaty.translationKey()), first.name));
				Chronicle.tell(server, first, Component.translatable("message.kingdoms.treaty.unpaid", Component.translatable(pact.treaty.translationKey()), second.name));
			}

			if (ledger.pay(pact, able)) {
				ledger.drop(pact);
				ledger.honour(pact.second, -pact.treaty.shame() / 2);
				ledger.sway(pact.first, pact.second, -15);
				Chronicle.proclaim(server, List.of(first, second), "treaty_unpaid", first.name, second.name);
				return;
			}
		}

		if (pact.treaty == Treaty.PROTECTION && soldiers(state, first) * 2 < pact.strength) {
			ledger.drop(pact);
			ledger.honour(pact.first, -5);
			Chronicle.proclaim(server, List.of(first, second), "protection_failed", first.name, second.name);
		}
	}

	/** Companies on somebody else's land without leave. */
	private static void trespass(MinecraftServer server, KingdomsState state, Realm realm) {
		Set<Integer> angry = new HashSet<>();

		for (Settlement home : state.settlementsOf(realm)) {
			home.army.squads().stream().filter(squad -> squad.isAway()).forEach(squad -> {
				Land.Claim claim = Lands.at(state, squad.x, squad.z);
				Settlement place = claim == null || claim.contested() || claim.hold() < HEARTLAND ? null : state.settlement(claim.town());

				if (place != null && !mayCross(state, realm, place) && angry.add(place.realmId)) {
					Realm host = state.realmOf(place);
					state.diplomacy().sway(realm.id, host.id, state.diplomacy().has(realm.id, host.id, Treaty.NON_AGGRESSION) ? -6 : -3);
					Chronicle.tell(server, realm, Component.translatable("message.kingdoms.trespass.own", place.name, host.name));
					Chronicle.tell(server, host, Component.translatable("message.kingdoms.trespass", realm.name, place.name));
				}
			});
		}
	}

	// --- villager rulers ------------------------------------------------------------------------

	private record Plan(Realm to, Treaty treaty, boolean asFirst, double fee, double worth) {
	}

	/** A villager ruler looks over his treaties and, now and then, his neighbours (GDD 12.3). */
	private static void think(MinecraftServer server, KingdomsState state, Realm me) {
		Ledger ledger = state.diplomacy();
		ThreadLocalRandom random = ThreadLocalRandom.current();

		for (Pact pact : List.copyOf(ledger.pacts())) {
			Realm other = pact.binds(me.id) && ledger.pacts().contains(pact) ? state.realm(pact.other(me.id)) : null;

			if (other == null || pact.notice() > 0 || state.lastDay() - pact.signed < PAUSE) {
				continue;
			}

			double score = opinion(state, me, other, pact.treaty, pact.first == me.id, pact.fee, 0);
			double gain = Commerce.atHand(state, me, other) * 2 + (pact.second == me.id ? pact.fee * 4 : 0);

			if (random.nextDouble() < Diplomat.temptation(me.personality, pact.treaty, ledger.trust(me.id, other.id), gain, ledger.reputation(me.id))) {
				betray(server, state, pact, me);
				return;
			}

			if (score < (pact.second == me.id && pact.treaty == Treaty.TRIBUTE ? -45 : -40) && random.nextDouble() < 0.3) {
				renounce(server, state, pact, me);
				return;
			}
		}

		Aim aim = Statesman.aim(state, me);

		if (random.nextDouble() < (aim == Aim.COMMERCE || aim == Aim.DEFEND ? 1.5 : 1) * Diplomat.initiative(me.personality, (int) ledger.pacts().stream().filter(pact -> pact.binds(me.id)).count())) {
			plan(state, me).ifPresent(plan -> propose(server, state, me, plan.to, plan.treaty, plan.asFirst, plan.fee, 0));
		}
	}

	/** What a treaty does for what he is working on. */
	private static double use(Treaty treaty, Aim aim) {
		return switch (aim) {
			case COMMERCE -> treaty == Treaty.TRADE ? 12 : treaty == Treaty.ACCESS ? 5 : 0;
			case DEFEND -> treaty == Treaty.ALLIANCE || treaty == Treaty.PROTECTION ? 12 : treaty == Treaty.NON_AGGRESSION ? 9 : 0;
			case RECOVER -> treaty == Treaty.NON_AGGRESSION ? 8 : treaty == Treaty.TRADE ? 6 : 0;
			case ARM, CONQUER -> treaty == Treaty.ALLIANCE ? 6 : 0;
			case PROSPER, EXPAND -> treaty == Treaty.NON_AGGRESSION || treaty == Treaty.TRADE ? 3 : 0;
		};
	}

	private static Optional<Plan> plan(KingdomsState state, Realm me) {
		Ledger ledger = state.diplomacy();
		Plan best = null;
		Diplomat.Side mine = side(state, me);

		for (Realm other : neighbours(state, me).stream().limit(ATTENTION).toList()) {
			if (other.ruler == null || Wars.areAtWar(state, me, other) || !ledger.mayTalk(me.id, other.id, state.lastDay(), PAUSE) || ledger.offers().stream().anyMatch(offer -> offer.from() == other.id && offer.to() == me.id)) {
				continue;
			}

			Diplomat.Side theirs = side(state, other);
			Diplomat.Bond bond = bond(state, me, other);

			for (Treaty treaty : Treaty.values()) {
				// He asks for tributes, and for protection; he does not go around offering them.
				boolean asFirst = treaty != Treaty.PROTECTION;

				if (!ledger.canBind(asFirst ? me.id : other.id, asFirst ? other.id : me.id, treaty)) {
					continue;
				}

				double fee = Diplomat.fee(treaty, asFirst ? theirs : mine);

				if (treaty == Treaty.TRIBUTE && (!Diplomat.isBully(me.personality) || bond.trust() > 20 || mine.strength() < theirs.strength() * 1.6)) {
					continue;
				}

				double wish = Diplomat.weigh(treaty, asFirst, fee, 0, mine, theirs, bond);
				double hope = Diplomat.weigh(treaty, !asFirst, fee, 0, theirs, mine, bond);

				// No use asking for the impossible.
				if (wish < 4 || hope < -24) {
					continue;
				}

				double worth = wish + Math.min(10, hope) + treaty.standing() + use(treaty, Statesman.aim(state, me));

				if (best == null || worth > best.worth) {
					best = new Plan(other, treaty, asFirst, fee, worth);
				}
			}
		}

		return Optional.ofNullable(best);
	}
}
