package net.kingdomsmod.net;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.DoubleStream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.diplomacy.Diplomat;
import net.kingdomsmod.diplomacy.Ledger;
import net.kingdomsmod.diplomacy.Offer;
import net.kingdomsmod.diplomacy.Pact;
import net.kingdomsmod.diplomacy.Road;
import net.kingdomsmod.diplomacy.Shipment;
import net.kingdomsmod.diplomacy.TradeContract;
import net.kingdomsmod.diplomacy.Treaty;
import net.kingdomsmod.realm.Caravans;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.travel.Route;
import net.kingdomsmod.work.Commerce;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.Diplomacy;
import net.kingdomsmod.work.Goods;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.MinecraftServer;

/**
 * What a ruler knows about his dealings with other realms.
 *
 * @param balance coins a day from treaties, negative if he pays
 * @param pacts   those of the ruler and of everybody he knows
 * @param prices  usual price of one of each {@link Resource}
 * @param focus   realm the player asked about in person, 0 if none
 * @param word    what came of the last order, if there is something to say
 */
public record DiplomacyView(int reputation, boolean outcast, double balance, List<Neighbour> neighbours, List<PactView> pacts, List<OfferView> offers, List<ContractView> contracts, List<CaravanView> caravans,
		List<RoadView> roads, List<Town> towns, List<Double> prices, int focus, Optional<Component> word) {
	static final Codec<DiplomacyView> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("reputation").forGetter(DiplomacyView::reputation),
			Codec.BOOL.fieldOf("outcast").forGetter(DiplomacyView::outcast),
			Codec.DOUBLE.fieldOf("balance").forGetter(DiplomacyView::balance),
			Neighbour.CODEC.listOf().fieldOf("neighbours").forGetter(DiplomacyView::neighbours),
			PactView.CODEC.listOf().fieldOf("pacts").forGetter(DiplomacyView::pacts),
			OfferView.CODEC.listOf().fieldOf("offers").forGetter(DiplomacyView::offers),
			ContractView.CODEC.listOf().fieldOf("contracts").forGetter(DiplomacyView::contracts),
			CaravanView.CODEC.listOf().fieldOf("caravans").forGetter(DiplomacyView::caravans),
			RoadView.CODEC.listOf().fieldOf("roads").forGetter(DiplomacyView::roads),
			Town.CODEC.listOf().fieldOf("towns").forGetter(DiplomacyView::towns),
			Codec.DOUBLE.listOf().fieldOf("prices").forGetter(DiplomacyView::prices),
			Codec.INT.fieldOf("focus").forGetter(DiplomacyView::focus),
			ComponentSerialization.CODEC.optionalFieldOf("word").forGetter(DiplomacyView::word)
	).apply(i, DiplomacyView::new));

	/**
	 * How a neighbour would take a treaty at the usual terms, as scores: an offer above 0 is accepted.
	 *
	 * @param first  whether the player can be the first side, the one who gets paid
	 * @param second whether he can be the other
	 * @param asked score if the player is the first side, the one who gets paid
	 * @param given score if he is the second, only different for unequal treaties
	 * @param fee   usual payment if the neighbour pays
	 * @param due   usual payment if the player does
	 */
	public record Stance(boolean first, boolean second, int asked, int given, double fee, double due) {
		static final Codec<Stance> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.BOOL.fieldOf("first").forGetter(Stance::first),
				Codec.BOOL.fieldOf("second").forGetter(Stance::second),
				Codec.INT.fieldOf("asked").forGetter(Stance::asked),
				Codec.INT.fieldOf("given").forGetter(Stance::given),
				Codec.DOUBLE.fieldOf("fee").forGetter(Stance::fee),
				Codec.DOUBLE.fieldOf("due").forGetter(Stance::due)
		).apply(i, Stance::new));

		public boolean possible(boolean asFirst) {
			return asFirst ? first : second;
		}
	}

	/** @param stances one for each {@link Treaty} */
	public record Neighbour(int id, int trust, int reputation, boolean outcast, int distance, List<Stance> stances) {
		static final Codec<Neighbour> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(Neighbour::id),
				Codec.INT.fieldOf("trust").forGetter(Neighbour::trust),
				Codec.INT.fieldOf("reputation").forGetter(Neighbour::reputation),
				Codec.BOOL.fieldOf("outcast").forGetter(Neighbour::outcast),
				Codec.INT.fieldOf("distance").forGetter(Neighbour::distance),
				Stance.CODEC.listOf().fieldOf("stances").forGetter(Neighbour::stances)
		).apply(i, Neighbour::new));
	}

	public record PactView(int first, int second, Treaty treaty, double fee, int notice) {
		static final Codec<PactView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("first").forGetter(PactView::first),
				Codec.INT.fieldOf("second").forGetter(PactView::second),
				Treaty.CODEC.fieldOf("treaty").forGetter(PactView::treaty),
				Codec.DOUBLE.fieldOf("fee").forGetter(PactView::fee),
				Codec.INT.fieldOf("notice").forGetter(PactView::notice)
		).apply(i, PactView::new));
	}

	/** @param incoming whether it is for the player to answer */
	public record OfferView(int id, int realm, boolean incoming, boolean trade, Component title, Component terms, int days) {
		static final Codec<OfferView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(OfferView::id),
				Codec.INT.fieldOf("realm").forGetter(OfferView::realm),
				Codec.BOOL.fieldOf("incoming").forGetter(OfferView::incoming),
				Codec.BOOL.fieldOf("trade").forGetter(OfferView::trade),
				ComponentSerialization.CODEC.fieldOf("title").forGetter(OfferView::title),
				ComponentSerialization.CODEC.fieldOf("terms").forGetter(OfferView::terms),
				Codec.INT.fieldOf("days").forGetter(OfferView::days)
		).apply(i, OfferView::new));
	}

	/** @param next days to the next delivery */
	public record ContractView(int id, Resource good, Component summary, boolean selling, boolean internal, int left, int next, int missed, double penalty) {
		static final Codec<ContractView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(ContractView::id),
				Resource.CODEC.fieldOf("good").forGetter(ContractView::good),
				ComponentSerialization.CODEC.fieldOf("summary").forGetter(ContractView::summary),
				Codec.BOOL.fieldOf("selling").forGetter(ContractView::selling),
				Codec.BOOL.fieldOf("internal").forGetter(ContractView::internal),
				Codec.INT.fieldOf("left").forGetter(ContractView::left),
				Codec.INT.fieldOf("next").forGetter(ContractView::next),
				Codec.INT.fieldOf("missed").forGetter(ContractView::missed),
				Codec.DOUBLE.fieldOf("penalty").forGetter(ContractView::penalty)
		).apply(i, ContractView::new));
	}

	/** @param days until it is where it is going */
	public record CaravanView(String from, String to, Component load, boolean sea, double part, double days, int x, int z) {
		static final Codec<CaravanView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("from").forGetter(CaravanView::from),
				Codec.STRING.fieldOf("to").forGetter(CaravanView::to),
				ComponentSerialization.CODEC.fieldOf("load").forGetter(CaravanView::load),
				Codec.BOOL.fieldOf("sea").forGetter(CaravanView::sea),
				Codec.DOUBLE.fieldOf("part").forGetter(CaravanView::part),
				Codec.DOUBLE.fieldOf("days").forGetter(CaravanView::days),
				Codec.INT.fieldOf("x").forGetter(CaravanView::x),
				Codec.INT.fieldOf("z").forGetter(CaravanView::z)
		).apply(i, CaravanView::new));
	}

	public record RoadView(String from, String to, int length, double part) {
		static final Codec<RoadView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("from").forGetter(RoadView::from),
				Codec.STRING.fieldOf("to").forGetter(RoadView::to),
				Codec.INT.fieldOf("length").forGetter(RoadView::length),
				Codec.DOUBLE.fieldOf("part").forGetter(RoadView::part)
		).apply(i, RoadView::new));
	}

	/**
	 * A place to trade with, the player's own included. Merchants know what there is to buy and to sell, not how much.
	 *
	 * @param offers what there is more than enough of
	 * @param wants  what is missing
	 */
	public record Town(int id, String name, int realm, int x, int z, boolean harbour, List<Resource> offers, List<Resource> wants) {
		static final Codec<Town> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(Town::id),
				Codec.STRING.fieldOf("name").forGetter(Town::name),
				Codec.INT.fieldOf("realm").forGetter(Town::realm),
				Codec.INT.fieldOf("x").forGetter(Town::x),
				Codec.INT.fieldOf("z").forGetter(Town::z),
				Codec.BOOL.fieldOf("harbour").forGetter(Town::harbour),
				Resource.CODEC.listOf().fieldOf("offers").forGetter(Town::offers),
				Resource.CODEC.listOf().fieldOf("wants").forGetter(Town::wants)
		).apply(i, Town::new));
	}

	static DiplomacyView of(MinecraftServer server, KingdomsState state, Realm realm, int focus, Optional<Component> word) {
		Ledger ledger = state.diplomacy();
		List<Realm> known = Diplomacy.neighbours(state, realm);
		Set<Integer> ids = new HashSet<>(known.stream().map(other -> other.id).toList());
		ids.add(realm.id);
		List<OfferView> offers = new ArrayList<>();

		for (Offer offer : ledger.offers()) {
			boolean incoming = offer.to() == realm.id;

			if (incoming && Diplomacy.hasArrived(server, offer) || offer.from() == realm.id) {
				offers.add(new OfferView(offer.id(), incoming ? offer.from() : offer.to(), incoming, offer.deal().isPresent(),
						offer.treaty().<Component>map(treaty -> Component.translatable(treaty.translationKey())).orElseGet(() -> Component.translatable("gui.kingdoms.trade.contract")),
						offer.deal().map(deal -> Commerce.describe(state, deal)).orElseGet(() -> Diplomacy.terms(offer, incoming)), Math.max(0, offer.expires() - state.lastDay())));
			}
		}

		return new DiplomacyView((int) Math.round(ledger.reputation(realm.id)), ledger.isOutcast(realm.id), ledger.balance(realm.id), known.stream().map(other -> neighbour(state, realm, other)).toList(),
				ledger.pacts().stream().filter(pact -> ids.contains(pact.first) && ids.contains(pact.second)).map(DiplomacyView::pact).toList(), offers,
				ledger.contracts().stream().flatMap(contract -> contract(state, realm, contract).stream()).toList(), ledger.shipments().stream().flatMap(shipment -> caravan(state, realm, shipment).stream()).toList(),
				ledger.roads().stream().flatMap(road -> road(state, realm, road).stream()).toList(), state.settlements().stream().filter(town -> ids.contains(town.realmId)).map(DiplomacyView::town).toList(),
				DoubleStream.of(KingdomsConfig.get().economy.prices).boxed().toList(), focus, word);
	}

	private static Neighbour neighbour(KingdomsState state, Realm me, Realm other) {
		Ledger ledger = state.diplomacy();
		Diplomat.Side mine = Diplomacy.side(state, me);
		Diplomat.Side theirs = Diplomacy.side(state, other);
		Diplomat.Bond bond = Diplomacy.bond(state, other, me);
		List<Stance> stances = new ArrayList<>();

		for (Treaty treaty : Treaty.values()) {
			double fee = treaty.isPaid() ? Diplomat.fee(treaty, theirs) : 0;
			double due = treaty.isPaid() ? Diplomat.fee(treaty, mine) : 0;
			stances.add(new Stance(other.ruler != null && ledger.canBind(me.id, other.id, treaty), other.ruler != null && ledger.canBind(other.id, me.id, treaty),
					(int) Math.round(Diplomat.weigh(treaty, false, fee, 0, theirs, mine, bond)), (int) Math.round(Diplomat.weigh(treaty, true, due, 0, theirs, mine, bond)), fee, due));
		}

		return new Neighbour(other.id, (int) Math.round(ledger.trust(me.id, other.id)), (int) Math.round(ledger.reputation(other.id)), ledger.isOutcast(other.id), (int) Diplomacy.distance(state, me, other), stances);
	}

	private static PactView pact(Pact pact) {
		return new PactView(pact.first, pact.second, pact.treaty, pact.fee, pact.notice());
	}

	private static Optional<ContractView> contract(KingdomsState state, Realm realm, TradeContract contract) {
		Settlement seller = state.settlement(contract.deal.seller());
		Settlement buyer = state.settlement(contract.deal.buyer());

		if (seller == null || buyer == null || seller.realmId != realm.id && buyer.realmId != realm.id) {
			return Optional.empty();
		}

		return Optional.of(new ContractView(contract.id, contract.deal.good(), Commerce.describe(state, contract.deal), seller.realmId == realm.id, seller.realmId == buyer.realmId, contract.left(),
				Math.max(0, contract.next - state.lastDay()), contract.missedBySeller + contract.missedByBuyer, contract.deal.penalty()));
	}

	private static Optional<CaravanView> caravan(KingdomsState state, Realm realm, Shipment shipment) {
		Settlement home = state.settlement(shipment.home);
		Settlement target = state.settlement(shipment.target);

		if (home == null || target == null || home.realmId != realm.id && target.realmId != realm.id) {
			return Optional.empty();
		}

		Route.Place place = shipment.place();
		double part = shipment.travelled / Math.max(1, shipment.route.length());
		return Optional.of(new CaravanView((shipment.back ? target : home).name, (shipment.back ? home : target).name,
				shipment.cargo.isEmpty() && shipment.coins <= 0 ? Component.translatable("gui.kingdoms.trade.empty") : Commerce.load(shipment), shipment.route.sea(), part,
				Caravans.days(state, shipment) * (1 - part), (int) place.x(), (int) place.z()));
	}

	private static Optional<RoadView> road(KingdomsState state, Realm realm, Road road) {
		Settlement from = state.settlement(road.from);
		Settlement to = state.settlement(road.to);
		return from == null || to == null || from.realmId != realm.id && to.realmId != realm.id ? Optional.empty()
				: Optional.of(new RoadView(from.name, to.name, (int) road.route.length(), Math.min(1, road.built() / Math.max(1, road.route.length()))));
	}

	private static Town town(Settlement town) {
		List<Resource> offers = new ArrayList<>();
		List<Resource> wants = new ArrayList<>();

		for (Resource resource : Resource.values()) {
			double goal = town.workforce.goal(resource, town.population) + town.works.missing().getOrDefault(resource, 0.0);
			double stock = town.stock.getOrDefault(resource, 0.0);

			if (stock > goal * 1.1 + 12) {
				offers.add(resource);
			} else if (stock < goal) {
				wants.add(resource);
			}
		}

		return new Town(town.id, town.name, town.realmId, town.site.center().getX(), town.site.center().getZ(), Construction.effects(town).harbour() > 0, offers, wants);
	}
}
