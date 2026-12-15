package net.kingdomsmod.diplomacy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.kingdomsmod.travel.Route;
import org.jspecify.annotations.Nullable;

/**
 * Everything realms have promised each other and what they think of one another (GDD ch. 12). It knows
 * realms and settlements only by number.
 */
public final class Ledger {
	/** Reputation of somebody nobody knows anything about. */
	public static final double START = 50;
	/** Days of warning before a treaty somebody has given up ends. */
	public static final int NOTICE = 3;
	/** Payments a pact can miss before it counts as broken. */
	public static final int ARREARS = 3;
	private static final double OUTCAST_REPUTATION = 25;
	private static final double OUTCAST_TRUST = -30;

	public static final Codec<Ledger> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("next_id", 1).forGetter(ledger -> ledger.nextId),
			Relation.CODEC.listOf().optionalFieldOf("relations", List.of()).forGetter(ledger -> List.copyOf(ledger.relations.values())),
			Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Codec.DOUBLE).optionalFieldOf("reputation", Map.of()).forGetter(ledger -> Map.copyOf(ledger.reputation)),
			Codec.INT.listOf().optionalFieldOf("outcasts", List.of()).forGetter(ledger -> List.copyOf(ledger.outcasts)),
			Pact.CODEC.listOf().optionalFieldOf("pacts", List.of()).forGetter(ledger -> List.copyOf(ledger.pacts)),
			Offer.CODEC.listOf().optionalFieldOf("offers", List.of()).forGetter(ledger -> List.copyOf(ledger.offers)),
			TradeContract.CODEC.listOf().optionalFieldOf("contracts", List.of()).forGetter(ledger -> List.copyOf(ledger.contracts)),
			Shipment.CODEC.listOf().optionalFieldOf("shipments", List.of()).forGetter(ledger -> List.copyOf(ledger.shipments)),
			Road.CODEC.listOf().optionalFieldOf("roads", List.of()).forGetter(ledger -> List.copyOf(ledger.roads))
	).apply(i, Ledger::new));

	private int nextId;
	private final Map<Long, Relation> relations = new TreeMap<>();
	private final Map<Integer, Double> reputation;
	/** Realms nobody wants to deal with. Kept to notice when it changes. */
	private final Set<Integer> outcasts;
	private final List<Pact> pacts;
	/** The same by who is bound. Worked out again after any change, as it is asked for thousands of times a day. */
	private @Nullable Map<Integer, List<Pact>> bonds;
	private final List<Offer> offers;
	private final List<TradeContract> contracts;
	private final List<Shipment> shipments;
	private final List<Road> roads;

	public Ledger() {
		this(1, List.of(), Map.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
	}

	private Ledger(int nextId, List<Relation> relations, Map<Integer, Double> reputation, List<Integer> outcasts, List<Pact> pacts, List<Offer> offers, List<TradeContract> contracts,
			List<Shipment> shipments, List<Road> roads) {
		this.nextId = nextId;
		relations.forEach(relation -> this.relations.put(key(relation.one, relation.other), relation));
		this.reputation = new TreeMap<>(reputation);
		this.outcasts = new TreeSet<>(outcasts);
		this.pacts = new ArrayList<>(pacts);
		this.offers = new ArrayList<>(offers);
		this.contracts = new ArrayList<>(contracts);
		this.shipments = new ArrayList<>(shipments);
		this.roads = new ArrayList<>(roads);
	}

	private static long key(int a, int b) {
		return (long) Math.min(a, b) << 32 | Math.max(a, b);
	}

	public int takeId() {
		return nextId++;
	}

	// --- feelings -------------------------------------------------------------------------------

	public Relation relation(int a, int b) {
		return relations.computeIfAbsent(key(a, b), key -> new Relation(Math.min(a, b), Math.max(a, b)));
	}

	public double trust(int a, int b) {
		Relation relation = relations.get(key(a, b));
		return a == b ? 100 : relation == null ? 0 : relation.trust;
	}

	public void sway(int a, int b, double amount) {
		if (a != b) {
			relation(a, b).change(amount);
		}
	}

	/** What the world thinks of a realm's word, 0 to 100. */
	public double reputation(int realm) {
		return reputation.getOrDefault(realm, START);
	}

	public void honour(int realm, double amount) {
		reputation.put(realm, Math.clamp(reputation(realm) + amount, 0, 100));
	}

	/**
	 * Lets a day go by between two realms: trust slowly settles where circumstances put it.
	 *
	 * @param affinity how well they would get along without any treaty, from character, culture and distance
	 */
	public void settle(int a, int b, double affinity) {
		Relation relation = relation(a, b);
		double rest = affinity + (Math.min(reputation(a), reputation(b)) - START) * 0.5 - relation.wrongs * 12;

		for (Pact pact : pactsOf(a)) {
			if (pact.binds(a, b)) {
				rest += pact.treaty.standing();
			}
		}

		if (areInOneBloc(a, b)) {
			rest += 8;
		}

		double gap = Math.clamp(rest, -100, 100) - relation.trust;
		relation.change(Math.signum(gap) * Math.min(Math.abs(gap), 0.6 + Math.abs(gap) * 0.02));
	}

	/** A good name fades without deeds, a bad one is forgotten slowly. Kept treaties speak for themselves. */
	public void remember(int realm) {
		long kept = pactsOf(realm).stream().filter(pact -> pact.missed == 0 && pact.notice == 0).count();
		double gap = Math.min(80, START + kept * 4) - reputation(realm);
		honour(realm, Math.signum(gap) * Math.min(Math.abs(gap), gap > 0 ? 0.35 : 0.2));
	}

	public boolean mayTalk(int a, int b, int day, int pause) {
		return day - relation(a, b).talked >= pause;
	}

	public void talk(int a, int b, int day) {
		relation(a, b).talked = day;
	}

	/** Presents please less when they come every day. Returns the trust won. */
	public double gift(int from, int to, double coins, double wealth, int day) {
		Relation relation = relation(from, to);
		double rare = Math.clamp((day - relation.gift) / 5.0, 0.15, 1);
		double won = Math.min(20, 30 * Math.sqrt(coins / (wealth + 60))) * rare;
		relation.gift = day;
		relation.change(won);
		return won;
	}

	// --- blocs and outcasts ---------------------------------------------------------------------

	/** Everybody tied to a realm by a chain of alliances, itself included. */
	public Set<Integer> bloc(int realm) {
		Set<Integer> members = new TreeSet<>(Set.of(realm));
		List<Integer> open = new ArrayList<>(members);

		while (!open.isEmpty()) {
			int next = open.removeLast();

			for (Pact pact : pactsOf(next)) {
				if (pact.treaty.isAlliance() && members.add(pact.other(next))) {
					open.add(pact.other(next));
				}
			}
		}

		return members;
	}

	public boolean areInOneBloc(int a, int b) {
		return a != b && !pactsOf(a).isEmpty() && !pactsOf(b).isEmpty() && bloc(a).contains(b);
	}

	public boolean isOutcast(int realm) {
		return outcasts.contains(realm);
	}

	/**
	 * Finds out whether a realm has been left alone, or has found its way back.
	 *
	 * @return whether that has changed
	 */
	public boolean reviewOutcast(int realm, Collection<Integer> known) {
		double trust = known.stream().filter(other -> other != realm).mapToDouble(other -> trust(realm, other)).average().orElse(0);
		// It takes more to come back than it took to fall.
		double grace = isOutcast(realm) ? 8 : 0;
		boolean now = reputation(realm) < OUTCAST_REPUTATION + grace || trust < OUTCAST_TRUST + grace;
		return now ? outcasts.add(realm) : outcasts.remove(realm);
	}

	// --- treaties -------------------------------------------------------------------------------

	public List<Pact> pacts() {
		return Collections.unmodifiableList(pacts);
	}

	public List<Pact> pactsOf(int realm) {
		if (bonds == null) {
			bonds = new HashMap<>();

			for (Pact pact : pacts) {
				bonds.computeIfAbsent(pact.first, id -> new ArrayList<>()).add(pact);
				bonds.computeIfAbsent(pact.second, id -> new ArrayList<>()).add(pact);
			}
		}

		return bonds.getOrDefault(realm, List.of());
	}

	/** Whatever two realms had agreed on is void. */
	public void dissolve(int a, int b) {
		pacts.removeIf(pact -> pact.binds(a, b));
		bonds = null;
	}

	public @Nullable Pact pact(int id) {
		return pacts.stream().filter(pact -> pact.id == id).findFirst().orElse(null);
	}

	/** Whether a treaty is in force between two realms, by itself or as part of a wider one. */
	public boolean has(int a, int b, Treaty treaty) {
		for (Pact pact : pactsOf(a)) {
			if (pact.binds(a, b) && pact.treaty.covers(treaty)) {
				return true;
			}
		}

		return false;
	}

	public boolean canSign(int a, int b, Treaty treaty) {
		return a != b && !has(a, b, treaty) && pactsOf(a).stream().noneMatch(pact -> pact.binds(a, b) && pact.treaty.excludes(treaty)) && (treaty != Treaty.PROTECTION || mayProtect(a, b) || mayProtect(b, a));
	}

	/** @param first the one who is paid, in treaties with unequal duties */
	public boolean canBind(int first, int second, Treaty treaty) {
		return canSign(first, second, treaty) && (treaty != Treaty.PROTECTION || mayProtect(first, second));
	}

	/** Who needs a shield himself is nobody's shield, and one shield is enough. */
	private boolean mayProtect(int shield, int ward) {
		return pacts.stream().noneMatch(pact -> pact.treaty == Treaty.PROTECTION && (pact.second == shield || pact.second == ward || pact.first == ward));
	}

	/** Puts a treaty in force. The lesser ones it covers are no longer needed. */
	public Pact sign(Treaty treaty, int first, int second, double fee, int strength, int day) {
		pacts.removeIf(pact -> pact.binds(first, second) && treaty.covers(pact.treaty));
		Pact pact = new Pact(nextId++, treaty, first, second, treaty.isPaid() ? fee : 0, day, 0, 0, strength);
		pacts.add(pact);
		bonds = null;
		sway(first, second, Math.max(0, treaty.standing() / 3));
		return pact;
	}

	/** Gives notice: not nice, but fair. */
	public void renounce(Pact pact) {
		if (pact.notice == 0) {
			pact.notice = NOTICE;
			sway(pact.first, pact.second, pact.treaty == Treaty.TRIBUTE ? -10 : -Math.max(4, pact.treaty.standing() / 3));
		}
	}

	/**
	 * Breaks a treaty from one moment to the next. The victim does not forget, his friends take his side, and
	 * everybody else takes note.
	 */
	public void betray(Pact pact, int culprit) {
		int victim = pact.other(culprit);
		drop(pact);

		for (int friend : bloc(victim)) {
			if (friend != culprit) {
				sway(culprit, friend, friend == victim ? -25 - pact.treaty.shame() : -pact.treaty.shame());
			}
		}

		relation(culprit, victim).wrongs++;
		honour(culprit, -pact.treaty.shame());
	}

	/** Takes note of whether the daily payment of a pact has been made. Returns whether patience has run out. */
	public boolean pay(Pact pact, boolean paid) {
		if (paid) {
			pact.missed = 0;
			return false;
		}

		pact.missed++;
		sway(pact.first, pact.second, -4);
		honour(pact.second, -1);
		return pact.missed >= ARREARS;
	}

	/** Treaties whose notice has run out today; they are gone. */
	public List<Pact> expire() {
		List<Pact> over = new ArrayList<>();

		for (Pact pact : pacts) {
			if (pact.notice > 0 && --pact.notice == 0) {
				over.add(pact);
			}
		}

		pacts.removeAll(over);
		bonds = null;
		return over;
	}

	public void drop(Pact pact) {
		pacts.remove(pact);
		bonds = null;
	}

	/** What a realm gets, or pays, every day because of its treaties. */
	public double balance(int realm) {
		return pactsOf(realm).stream().mapToDouble(pact -> pact.first == realm ? pact.fee : pact.second == realm ? -pact.fee : 0).sum();
	}

	/** Realms a realm has a kind of treaty with. */
	public List<Integer> partners(int realm, Treaty treaty) {
		return pactsOf(realm).stream().filter(pact -> pact.treaty.covers(treaty)).map(pact -> pact.other(realm)).distinct().sorted().toList();
	}

	// --- offers ---------------------------------------------------------------------------------

	public List<Offer> offers() {
		return offers;
	}

	public @Nullable Offer offer(int id) {
		return offers.stream().filter(offer -> offer.id() == id).findFirst().orElse(null);
	}

	public Offer propose(int from, int to, Treaty treaty, boolean asFirst, double fee, double gift, boolean demand, boolean counter, double due, int expires) {
		return add(new Offer(nextId++, from, to, Optional.of(treaty), asFirst, fee, gift, demand, Optional.empty(), counter, due, expires));
	}

	public Offer propose(int from, int to, Deal deal, boolean counter, double due, int expires) {
		return add(new Offer(nextId++, from, to, Optional.empty(), true, 0, 0, false, Optional.of(deal), counter, due, expires));
	}

	/** An offer replaces whatever the same realm had asked the other before about the same kind of thing. */
	private Offer add(Offer offer) {
		offers.removeIf(old -> old.from() == offer.from() && old.to() == offer.to() && old.deal().isPresent() == offer.deal().isPresent());
		offers.add(offer);
		return offer;
	}

	// --- trade ----------------------------------------------------------------------------------

	public List<TradeContract> contracts() {
		return contracts;
	}

	public @Nullable TradeContract contract(int id) {
		return contracts.stream().filter(contract -> contract.id == id).findFirst().orElse(null);
	}

	public TradeContract sign(Deal deal, int firstDay) {
		TradeContract contract = new TradeContract(nextId++, deal, firstDay);
		contracts.add(contract);
		return contract;
	}

	public List<Shipment> shipments() {
		return shipments;
	}

	public @Nullable Shipment shipment(int id) {
		return shipments.stream().filter(shipment -> shipment.id == id).findFirst().orElse(null);
	}

	public List<Road> roads() {
		return roads;
	}

	public @Nullable Road road(int one, int other) {
		return roads.stream().filter(road -> road.joins(one, other)).findFirst().orElse(null);
	}

	public Road build(int from, int to, Route route) {
		Road road = new Road(nextId++, from, to, route);
		roads.add(road);
		return road;
	}

	/** A day of work on every road. Returns those finished today. */
	public List<Road> buildRoads() {
		List<Road> finished = new ArrayList<>();

		for (Road road : roads) {
			if (!road.isDone()) {
				road.built += Road.PACE;

				if (road.isDone()) {
					finished.add(road);
				}
			}
		}

		return finished;
	}

	/** Makes everything that waits for a day a day closer, for when time is skipped without touching the calendar. */
	public void hurry() {
		offers.replaceAll(offer -> new Offer(offer.id(), offer.from(), offer.to(), offer.treaty(), offer.asFirst(), offer.fee(), offer.gift(), offer.demand(), offer.deal(), offer.counter(),
				offer.due() - 1, offer.expires() - 1));
		contracts.forEach(contract -> contract.next--);
		relations.values().forEach(relation -> {
			relation.talked--;
			relation.gift--;
		});
	}

	// --- power changes hands --------------------------------------------------------------------

	/** Treaties bind realms, but friendship is between people: part of it has to be earned again. */
	public void newRuler(int realm) {
		for (Relation relation : relations.values()) {
			if (relation.one == realm || relation.other == realm) {
				relation.trust *= 0.6;
				relation.wrongs = Math.max(0, relation.wrongs - 1);
			}
		}

		reputation.computeIfPresent(realm, (id, value) -> START + (value - START) * 0.6);
		offers.removeIf(offer -> offer.from() == realm || offer.to() == realm);
	}

	/** The realm is no more. Contracts bind settlements, so they are left to whoever knows who owns those. */
	public void forget(int realm) {
		relations.values().removeIf(relation -> relation.one == realm || relation.other == realm);
		reputation.remove(realm);
		outcasts.remove(realm);
		pacts.removeIf(pact -> pact.binds(realm));
		bonds = null;
		offers.removeIf(offer -> offer.from() == realm || offer.to() == realm);
	}
}
