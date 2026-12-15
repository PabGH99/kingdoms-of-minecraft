package net.kingdomsmod.work;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.ToDoubleFunction;

import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.diplomacy.Broker;
import net.kingdomsmod.diplomacy.Deal;
import net.kingdomsmod.diplomacy.Ledger;
import net.kingdomsmod.diplomacy.Offer;
import net.kingdomsmod.diplomacy.Road;
import net.kingdomsmod.diplomacy.Shipment;
import net.kingdomsmod.diplomacy.TradeContract;
import net.kingdomsmod.diplomacy.Treaty;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.travel.Route;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;

/** Trade between settlements: contracts, the caravans that keep them and the roads they travel on (GDD 12.2 and 16). */
public final class Commerce {
	private static final int OFFER_DAYS = 3;
	/** Contracts a villager ruler signs for each of his towns. */
	private static final int CONTRACTS_PER_TOWN = 2;
	/** How far a villager ruler looks for customers. */
	private static final double MARKET = 3500;
	private static final int OFFER_PAUSE = 5;

	private Commerce() {
	}

	// --- deals ----------------------------------------------------------------------------------

	public static double price(Resource resource) {
		double[] prices = KingdomsConfig.get().economy.prices;
		return resource.ordinal() < prices.length ? prices[resource.ordinal()] : 0;
	}

	private static Broker.Town town(KingdomsState state, Settlement settlement) {
		Realm realm = state.realmOf(settlement);
		Map<Resource, Double> needs = settlement.works.missing();
		ToDoubleFunction<Resource> goal = resource -> settlement.workforce.goal(resource, settlement.population) + needs.getOrDefault(resource, 0.0);
		List<Double> change = settlement.lastReport == null ? List.of() : settlement.lastReport.change();
		return new Broker.Town(settlement.stock, goal, resource -> Labour.capacity(settlement, resource), resource -> resource.ordinal() < change.size() ? change.get(resource.ordinal()) : 0,
				realm.treasury, realm.personality);
	}

	static double distance(Settlement a, Settlement b) {
		return Math.sqrt(a.site.center().distSqr(b.site.center()));
	}

	/** Whether customs have to be paid between two realms. */
	public static boolean isTaxed(KingdomsState state, int a, int b) {
		return a != b && !state.diplomacy().has(a, b, Treaty.TRADE);
	}

	private static Broker.Verdict judge(KingdomsState state, Deal deal, Realm judge, Realm other) {
		Settlement seller = state.settlement(deal.seller());
		Settlement buyer = state.settlement(deal.buyer());
		boolean asSeller = seller.realmId == judge.id;
		return Broker.judge(deal, asSeller, town(state, asSeller ? seller : buyer), state.diplomacy().trust(judge.id, other.id), distance(seller, buyer), isTaxed(state, judge.id, other.id), Commerce::price);
	}

	/** "20 Food every 2 days, 6 times, from A to B, for 3 coins each". */
	public static Component describe(KingdomsState state, Deal deal) {
		Settlement seller = state.settlement(deal.seller());
		Settlement buyer = state.settlement(deal.buyer());
		return Component.translatable("gui.kingdoms.trade.summary", deal.amount(), Goods.name(deal.good()), deal.every(), deal.times(), seller == null ? "?" : seller.name, buyer == null ? "?" : buyer.name,
				payment(deal));
	}

	public static Component payment(Deal deal) {
		MutableComponent coins = deal.coins() > 0 ? Component.translatable("gui.kingdoms.trade.coins", Diplomacy.number(deal.coins())) : null;
		Component goods = deal.barter().<Component>map(resource -> Component.literal(deal.returned() + " ").append(Goods.name(resource))).orElse(null);
		return coins == null ? goods == null ? Component.translatable("gui.kingdoms.trade.free") : goods : goods == null ? coins : coins.append(" + ").append(goods);
	}

	/** Puts a deal to whoever rules the other settlement. Between two settlements of one realm nobody has to be asked. */
	public static boolean propose(MinecraftServer server, KingdomsState state, Realm from, Deal deal) {
		Settlement seller = state.settlement(deal.seller());
		Settlement buyer = state.settlement(deal.buyer());

		if (!deal.isSound() || seller == null || buyer == null || seller.realmId != from.id && buyer.realmId != from.id) {
			return false;
		}

		if (seller.realmId == buyer.realmId) {
			return sign(server, state, new Deal(deal.seller(), deal.buyer(), deal.good(), deal.amount(), deal.every(), deal.times(), 0, Optional.empty(), 0, 0));
		}

		Realm to = state.realmOf(seller.realmId == from.id ? buyer : seller);

		if (to.ruler == null || Wars.areAtWar(state, from, to) || Atlas.trade(state, from, seller, buyer).isEmpty()) {
			return false;
		}

		state.diplomacy().propose(from.id, to.id, deal, false, Diplomacy.arrival(server, state, from, to), state.lastDay() + OFFER_DAYS);
		state.diplomacy().talk(from.id, to.id, state.lastDay());
		state.setDirty();
		Diplomacy.receive(server, state);
		return true;
	}

	/** A villager ruler has heard somebody's deal. */
	static void answer(MinecraftServer server, KingdomsState state, Offer offer, Realm from, Realm me) {
		Deal deal = offer.deal().orElseThrow();
		Settlement seller = state.settlement(deal.seller());
		Settlement buyer = state.settlement(deal.buyer());

		// One of the towns may have changed hands while the messenger was on his way.
		if (seller == null || buyer == null || !(seller.realmId == me.id && buyer.realmId == from.id || seller.realmId == from.id && buyer.realmId == me.id)) {
			return;
		}

		Ledger ledger = state.diplomacy();
		double trust = ledger.trust(me.id, from.id);

		if (trust < -35 || ledger.isOutcast(from.id) && trust < 10) {
			Chronicle.tell(server, from, Component.translatable("message.kingdoms.deal.distrust", me.name));
			return;
		}

		Broker.Verdict verdict = judge(state, deal, me, from);

		if (verdict == Broker.Verdict.YES) {
			if (!sign(server, state, deal)) {
				Chronicle.tell(server, from, Component.translatable("message.kingdoms.deal.no_way", seller.name, buyer.name));
			}

			return;
		}

		boolean asSeller = seller.realmId == me.id;
		Optional<Deal> wish = offer.counter() ? Optional.empty()
				: Broker.haggle(deal, asSeller, town(state, asSeller ? seller : buyer), trust, distance(seller, buyer), isTaxed(state, me.id, from.id), Commerce::price);

		if (wish.isPresent()) {
			ledger.propose(me.id, from.id, wish.get(), true, Diplomacy.arrival(server, state, me, from), state.lastDay() + OFFER_DAYS);

			if (from.hasVillagerRuler()) {
				Diplomacy.receive(server, state);
			}
		} else {
			Chronicle.tell(server, from, Component.translatable("message.kingdoms.deal.refused." + verdict.name().toLowerCase(java.util.Locale.ROOT), me.name));
		}
	}

	static boolean sign(MinecraftServer server, KingdomsState state, Deal deal) {
		Settlement seller = state.settlement(deal.seller());
		Settlement buyer = state.settlement(deal.buyer());

		if (seller == null || buyer == null || !deal.isSound() || Atlas.trade(state, state.realmOf(seller), seller, buyer).isEmpty()) {
			return false;
		}

		state.diplomacy().sign(deal, state.lastDay() + 1);
		state.setDirty();
		Realm from = state.realmOf(seller);
		Realm to = state.realmOf(buyer);
		Component news = Component.translatable("message.kingdoms.deal.signed", describe(state, deal));
		Chronicle.tell(server, from, news);

		if (to != from) {
			Chronicle.tell(server, to, news);

			if (from.ruler != null && from.ruler.isPlayer() || to.ruler != null && to.ruler.isPlayer()) {
				Chronicle.note(state, "contract", seller.name, buyer.name);
			}
		}

		return true;
	}

	/** Either side can walk away; whoever does pays the fine once. */
	public static void cancel(MinecraftServer server, KingdomsState state, TradeContract contract, Realm by) {
		Settlement seller = state.settlement(contract.deal.seller());
		Settlement buyer = state.settlement(contract.deal.buyer());
		state.diplomacy().contracts().remove(contract);
		state.setDirty();

		if (seller != null && buyer != null && seller.realmId != buyer.realmId) {
			Realm other = state.realmOf(seller.realmId == by.id ? buyer : seller);
			fine(by, other, contract.deal.penalty());
			state.diplomacy().sway(by.id, other.id, -5);
			state.diplomacy().honour(by.id, -2);
			Chronicle.tell(server, other, Component.translatable("message.kingdoms.deal.cancelled", by.name, describe(state, contract.deal)));
		}
	}

	private static double fine(Realm culprit, Realm victim, double coins) {
		double paid = Math.min(Math.max(0, culprit.treasury), coins);
		culprit.treasury -= paid;
		victim.treasury += paid;
		return paid;
	}

	// --- deliveries -----------------------------------------------------------------------------

	/** Loads a caravan or a ship. Returns whether there is a way to get there. */
	private static boolean send(KingdomsState state, Settlement from, Settlement to, int contract, Map<Resource, Double> cargo) {
		Optional<Route> route = Atlas.trade(state, state.realmOf(from), from, to);

		if (route.isEmpty()) {
			return false;
		}

		cargo.forEach((resource, amount) -> from.stock.merge(resource, -amount, Double::sum));
		state.diplomacy().shipments().add(new Shipment(state.diplomacy().takeId(), contract, from.id, to.id, cargo, 0, route.get()));
		return true;
	}

	/** A caravan is where it was going. */
	public static void arrive(MinecraftServer server, KingdomsState state, Shipment shipment) {
		Ledger ledger = state.diplomacy();
		Settlement here = state.settlement(shipment.back ? shipment.home : shipment.target);
		Settlement home = state.settlement(shipment.home);
		state.setDirty();

		if (here == null || home == null) {
			ledger.shipments().remove(shipment);
			return;
		}

		shipment.cargo.forEach((resource, amount) -> {
			// What does not fit is given away: the town has been fed, if not its warehouse.
			double room = Math.max(0, Labour.capacity(here, resource) - here.stock.getOrDefault(resource, 0.0));
			here.stock.merge(resource, Math.min(room, amount), Double::sum);
		});

		if (shipment.back) {
			state.realmOf(here).treasury += shipment.coins;
			ledger.shipments().remove(shipment);

			if (!shipment.cargo.isEmpty() || shipment.coins > 0) {
				Chronicle.tell(server, state.realmOf(here), Component.translatable("message.kingdoms.caravan.home", here.name, load(shipment)));
			}

			finish(server, state, shipment.contract);
			return;
		}

		TradeContract contract = ledger.contract(shipment.contract);
		Realm seller = state.realmOf(home);
		Realm buyer = state.realmOf(here);
		Chronicle.tell(server, buyer, Component.translatable("message.kingdoms.caravan.arrived", here.name, home.name, Goods.list(shipment.cargo)));
		Map<Resource, Double> payment = new EnumMap<>(Resource.class);
		double coins = 0;

		if (contract != null) {
			contract.delivered++;
			Deal deal = contract.deal;

			if (seller != buyer) {
				boolean paid = buyer.treasury >= deal.coins() && deal.barter().map(resource -> here.stock.getOrDefault(resource, 0.0) >= deal.returned()).orElse(true);

				if (paid) {
					buyer.treasury -= deal.coins();
					coins = deal.coins();
					deal.barter().ifPresent(resource -> {
						here.stock.merge(resource, (double) -deal.returned(), Double::sum);
						payment.put(resource, (double) deal.returned());
					});
					ledger.sway(seller.id, buyer.id, 0.8);

					if (isTaxed(state, seller.id, buyer.id)) {
						double duty = price(deal.good()) * deal.amount() * Broker.DUTY;
						double kept = Math.min(coins, duty);
						coins -= kept;
						buyer.treasury += kept;
						fine(seller, buyer, duty - kept);
					}
				} else {
					breach(server, state, contract, buyer, seller, false);
				}
			}
		}

		shipment.turnBack(payment, coins);
	}

	public static Component load(Shipment shipment) {
		MutableComponent goods = Component.empty().append(Goods.list(shipment.cargo));
		return shipment.coins <= 0 ? goods : shipment.cargo.isEmpty() ? Component.translatable("gui.kingdoms.trade.coins", Diplomacy.number(shipment.coins))
				: goods.append(" + ").append(Component.translatable("gui.kingdoms.trade.coins", Diplomacy.number(shipment.coins)));
	}

	/** A contract ends well when the last caravan is back. */
	private static void finish(MinecraftServer server, KingdomsState state, int id) {
		Ledger ledger = state.diplomacy();
		TradeContract contract = ledger.contract(id);

		if (contract == null || contract.left() > 0 || ledger.shipments().stream().anyMatch(shipment -> shipment.contract == id)) {
			return;
		}

		ledger.contracts().remove(contract);
		Settlement seller = state.settlement(contract.deal.seller());
		Settlement buyer = state.settlement(contract.deal.buyer());

		if (seller == null || buyer == null) {
			return;
		}

		Realm from = state.realmOf(seller);
		Realm to = state.realmOf(buyer);
		Component news = Component.translatable("message.kingdoms.deal.completed", describe(state, contract.deal));
		Chronicle.tell(server, from, news);

		if (from != to) {
			Chronicle.tell(server, to, news);
			ledger.sway(from.id, to.id, contract.missedByBuyer + contract.missedBySeller == 0 ? 5 : 1);
			ledger.honour(from.id, contract.missedBySeller == 0 ? 2 : 0);
			ledger.honour(to.id, contract.missedByBuyer == 0 ? 2 : 0);
		}
	}

	private static void breach(MinecraftServer server, KingdomsState state, TradeContract contract, Realm culprit, Realm victim, boolean bySeller) {
		Ledger ledger = state.diplomacy();
		int missed = bySeller ? ++contract.missedBySeller : ++contract.missedByBuyer;
		double fine = fine(culprit, victim, contract.deal.penalty());
		ledger.sway(culprit.id, victim.id, -4);
		ledger.honour(culprit.id, -1.5);
		Component what = describe(state, contract.deal);
		Chronicle.tell(server, culprit, Component.translatable(bySeller ? "message.kingdoms.deal.breach.goods.own" : "message.kingdoms.deal.breach.pay.own", what, Diplomacy.number(fine)));
		Chronicle.tell(server, victim, Component.translatable(bySeller ? "message.kingdoms.deal.breach.goods" : "message.kingdoms.deal.breach.pay", culprit.name, what, Diplomacy.number(fine)));

		if (missed >= TradeContract.PATIENCE) {
			ledger.contracts().remove(contract);
			ledger.sway(culprit.id, victim.id, -10);
			ledger.honour(culprit.id, -4);
			Chronicle.proclaim(server, List.of(culprit, victim), "contract_broken", culprit.name, victim.name);
		}
	}

	/** A caravan has been robbed on the road, by somebody or something. */
	public static void lose(MinecraftServer server, KingdomsState state, Shipment shipment) {
		state.diplomacy().shipments().remove(shipment);
		state.setDirty();
		Settlement home = state.settlement(shipment.home);
		Settlement target = state.settlement(shipment.target);

		if (home != null && target != null) {
			Component news = Component.translatable("message.kingdoms.caravan.lost", home.name, target.name, load(shipment));
			Chronicle.tell(server, state.realmOf(home), news);

			if (target.realmId != home.realmId) {
				Chronicle.tell(server, state.realmOf(target), news);
			}
		}

		finish(server, state, shipment.contract);
	}

	/** What a realm could lay hands on if it turned against another: the goods on the road between them, in coins. */
	static double atHand(KingdomsState state, Realm thief, Realm victim) {
		return between(state, thief, victim).stream().mapToDouble(shipment -> shipment.coins + shipment.cargo.entrySet().stream().mapToDouble(good -> price(good.getKey()) * good.getValue()).sum()).sum();
	}

	private static List<Shipment> between(KingdomsState state, Realm one, Realm other) {
		return state.diplomacy().shipments().stream().filter(shipment -> {
			Settlement home = state.settlement(shipment.home);
			Settlement target = state.settlement(shipment.target);
			return home != null && target != null && (home.realmId == one.id && target.realmId == other.id || home.realmId == other.id && target.realmId == one.id);
		}).toList();
	}

	/** Takes everything on the road between two realms, and ends their contracts. Returns what it was worth. */
	static double seize(MinecraftServer server, KingdomsState state, Realm thief, Realm victim) {
		Settlement capital = state.settlement(thief.capitalId);
		double loot = atHand(state, thief, victim);

		for (Shipment shipment : between(state, thief, victim)) {
			state.diplomacy().shipments().remove(shipment);
			thief.treasury += shipment.coins;

			if (capital != null) {
				shipment.cargo.forEach((resource, amount) -> capital.stock.merge(resource, amount, (had, more) -> Math.min(Math.max(had, Labour.capacity(capital, resource)), had + more)));
			}
		}

		state.diplomacy().contracts().removeIf(contract -> {
			Settlement seller = state.settlement(contract.deal.seller());
			Settlement buyer = state.settlement(contract.deal.buyer());
			return seller != null && buyer != null && seller.realmId != buyer.realmId && List.of(thief.id, victim.id).containsAll(List.of(seller.realmId, buyer.realmId));
		});
		return loot;
	}

	// --- roads ----------------------------------------------------------------------------------

	/** Why a road cannot be built. */
	public enum Obstruction {
		NONE,
		/** There is one already. */
		DONE,
		/** The other realm has not given leave: it takes a trade or access treaty. */
		LEAVE,
		/** No way on foot. */
		SEA,
		COINS,
		STONE
	}

	public static Obstruction obstruction(KingdomsState state, Realm realm, Settlement from, Settlement to) {
		if (state.diplomacy().road(from.id, to.id) != null) {
			return Obstruction.DONE;
		}

		if (to.realmId != realm.id && isTaxed(state, realm.id, to.realmId) && !Diplomacy.mayEnter(state, realm, to)) {
			return Obstruction.LEAVE;
		}

		Optional<Route> route = Atlas.road(state, realm, from, to);
		return route.isEmpty() ? Obstruction.SEA : realm.treasury < Road.coins(route.get()) ? Obstruction.COINS
				: from.stock.getOrDefault(Resource.STONE, 0.0) < Road.stone(route.get()) ? Obstruction.STONE : Obstruction.NONE;
	}

	/** What came of the wish for a road, for whoever asked. */
	public static Component report(KingdomsState state, Realm realm, Settlement from, Settlement to, Obstruction obstruction) {
		Optional<Route> route = obstruction == Obstruction.COINS || obstruction == Obstruction.STONE ? Atlas.road(state, realm, from, to) : Optional.empty();
		return Component.translatable("message.kingdoms.road.obstruction." + obstruction.name().toLowerCase(java.util.Locale.ROOT), from.name, to.name, route.map(way -> (int) Road.coins(way)).orElse(0),
				route.map(way -> (int) Road.stone(way)).orElse(0));
	}

	/** Pays for a road and sends people out to build it. */
	public static boolean buildRoad(MinecraftServer server, KingdomsState state, Realm realm, Settlement from, Settlement to) {
		if (from.realmId != realm.id || from == to || obstruction(state, realm, from, to) != Obstruction.NONE) {
			return false;
		}

		Route route = Atlas.road(state, realm, from, to).orElseThrow();
		realm.treasury -= Road.coins(route);
		from.stock.merge(Resource.STONE, -Road.stone(route), Double::sum);
		state.diplomacy().build(from.id, to.id, route);
		state.setDirty();
		Chronicle.tell(server, realm, Component.translatable("message.kingdoms.road.begun", from.name, to.name, (int) Math.ceil(route.length() / Road.PACE)));

		if (to.realmId != realm.id) {
			state.diplomacy().sway(realm.id, to.realmId, 5);
			Chronicle.tell(server, state.realmOf(to), Component.translatable("message.kingdoms.road.begun", from.name, to.name, (int) Math.ceil(route.length() / Road.PACE)));
		}

		return true;
	}

	// --- a day ----------------------------------------------------------------------------------

	static void passDay(MinecraftServer server, KingdomsState state) {
		Ledger ledger = state.diplomacy();

		for (Road road : ledger.buildRoads()) {
			Settlement from = state.settlement(road.from);
			Settlement to = state.settlement(road.to);

			if (from != null && to != null) {
				Chronicle.proclaim(server, List.of(state.realmOf(from), state.realmOf(to)), "road", from.name, to.name);
			}
		}

		for (TradeContract contract : List.copyOf(ledger.contracts())) {
			if (contract.left() > 0 && state.lastDay() >= contract.next) {
				deliver(server, state, contract);
			} else {
				finish(server, state, contract.id);
			}
		}

		for (Realm realm : List.copyOf(state.realms())) {
			if (realm.hasVillagerRuler()) {
				for (Settlement settlement : state.settlementsOf(realm)) {
					trade(server, state, realm, settlement);
				}
			}
		}

		help(server, state);
	}

	private static void deliver(MinecraftServer server, KingdomsState state, TradeContract contract) {
		Deal deal = contract.deal;
		Settlement seller = state.settlement(deal.seller());
		Settlement buyer = state.settlement(deal.buyer());

		if (seller == null || buyer == null) {
			state.diplomacy().contracts().remove(contract);
			return;
		}

		Realm from = state.realmOf(seller);
		Realm to = state.realmOf(buyer);
		contract.schedule();

		if (seller.stock.getOrDefault(deal.good(), 0.0) < deal.amount()) {
			if (from == to) {
				Chronicle.tell(server, from, Component.translatable("message.kingdoms.deal.short", seller.name, deal.amount(), Goods.name(deal.good()), buyer.name));
			} else {
				breach(server, state, contract, from, to, true);
			}

			finish(server, state, contract.id);
			return;
		}

		if (send(state, seller, buyer, contract.id, Map.of(deal.good(), (double) deal.amount()))) {
			Chronicle.tell(server, from, Component.translatable("message.kingdoms.caravan.left", seller.name, buyer.name, deal.amount(), Goods.name(deal.good())));
		} else {
			state.diplomacy().contracts().remove(contract);
			Chronicle.tell(server, from, Component.translatable("message.kingdoms.deal.no_way", seller.name, buyer.name));
		}
	}

	/** A villager ruler looks for customers and suppliers for one of his towns. */
	private static void trade(MinecraftServer server, KingdomsState state, Realm me, Settlement town) {
		Ledger ledger = state.diplomacy();
		double zeal = me.personality == Personality.MERCANTILE ? 0.7 : me.personality == Personality.ISOLATIONIST ? 0.1 : 0.35;

		if (ThreadLocalRandom.current().nextDouble() > zeal || ledger.isOutcast(me.id)
				|| ledger.contracts().stream().filter(contract -> contract.deal.seller() == town.id || contract.deal.buyer() == town.id).count() >= CONTRACTS_PER_TOWN) {
			return;
		}

		List<Settlement> markets = new ArrayList<>(state.settlements().stream().filter(other -> other != town && distance(other, town) < MARKET).toList());
		markets.sort(Comparator.comparingDouble(other -> distance(other, town)));

		for (Settlement other : markets.stream().limit(5).toList()) {
			Realm partner = state.realmOf(other);
			boolean same = partner == me;

			if (partner.ruler == null || Wars.areAtWar(state, me, partner) || !same && (ledger.trust(me.id, partner.id) < -12 || ledger.isOutcast(partner.id)) || !same && partner.ruler.isPlayer() && !ledger.mayTalk(me.id, partner.id, state.lastDay(), OFFER_PAUSE)
					|| ledger.contracts().stream().anyMatch(contract -> contract.deal.seller() == town.id && contract.deal.buyer() == other.id || contract.deal.seller() == other.id && contract.deal.buyer() == town.id)) {
				continue;
			}

			int every = 1 + (int) Math.min(4, distance(other, town) / 1200);
			Optional<Deal> deal = Broker.match(town.id, town(state, town), other.id, town(state, other), every, Commerce::price)
					.or(() -> Broker.match(other.id, town(state, other), town.id, town(state, town), every, Commerce::price));

			if (deal.isPresent() && (same || judge(state, deal.get(), me, partner) == Broker.Verdict.YES) && propose(server, state, me, deal.get())) {
				build(server, state, me, town, other);
				return;
			}
		}
	}

	/** Good business is worth a road, for a ruler with money to spare. */
	private static void build(MinecraftServer server, KingdomsState state, Realm me, Settlement town, Settlement other) {
		double reserve = 25 + (town.lastReport == null ? 0 : town.lastReport.wagesDue() * 8);

		if (distance(town, other) < 1800 && (me.personality == Personality.MERCANTILE || me.personality == Personality.PEACEFUL || me.personality == Personality.AMBITIOUS)
				&& me.treasury > reserve + distance(town, other) * 0.05 && ThreadLocalRandom.current().nextDouble() < 0.5) {
			buildRoad(server, state, me, town, other);
		}
	}

	/** Those who have sworn everything to each other do not let a friend starve. */
	private static void help(MinecraftServer server, KingdomsState state) {
		Ledger ledger = state.diplomacy();

		for (Realm giver : state.realms()) {
			for (int id : giver.hasVillagerRuler() ? ledger.partners(giver.id, Treaty.UNION) : List.<Integer>of()) {
				Realm friend = state.realm(id);

				for (Settlement hungry : friend == null ? List.<Settlement>of() : state.settlementsOf(friend)) {
					if (days(hungry) > 2 || ledger.shipments().stream().anyMatch(shipment -> shipment.contract == 0 && shipment.target == hungry.id && !shipment.back)) {
						continue;
					}

					state.settlementsOf(giver).stream().filter(town -> days(town) > 10).max(Comparator.comparingDouble(Commerce::days)).ifPresent(town -> {
						double amount = Math.floor(Math.min(town.stock.get(Resource.FOOD) * 0.35, hungry.population * 4.0));

						if (send(state, town, hungry, 0, Map.of(Resource.FOOD, amount))) {
							Chronicle.proclaim(server, List.of(giver, friend), "aid", giver.name, hungry.name);
						}
					});
				}
			}
		}
	}

	private static double days(Settlement settlement) {
		return settlement.stock.getOrDefault(Resource.FOOD, 0.0) / Math.max(1, (settlement.population + settlement.army.mouths()) * KingdomsConfig.get().economy.foodPerPerson);
	}
}
