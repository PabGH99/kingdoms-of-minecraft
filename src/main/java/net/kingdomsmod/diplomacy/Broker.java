package net.kingdomsmod.diplomacy;

import java.util.Map;
import java.util.Optional;
import java.util.function.ToDoubleFunction;

import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.rule.Resource;

/** What goods are worth to a town and whether a deal is any good for it. */
public final class Broker {
	/** Part of the value that goes to the customs of the buyer where there is no trade treaty. */
	public static final double DUTY = 0.2;
	private static final double CARRIAGE = 0.00004;
	/** Deliveries in a deal somebody thinks up by himself. */
	private static final int USUAL_TIMES = 6;

	/**
	 * One side of a deal.
	 *
	 * @param goal   stock the town wants to keep
	 * @param room   space in the warehouse
	 * @param change goods won or lost every day
	 * @param coins  treasury of its realm
	 */
	public record Town(Map<Resource, Double> stock, ToDoubleFunction<Resource> goal, ToDoubleFunction<Resource> room, ToDoubleFunction<Resource> change, double coins,
			Personality personality) {
		double has(Resource resource) {
			return stock.getOrDefault(resource, 0.0);
		}

		double plenty(Resource resource) {
			return has(resource) / Math.max(1, goal.applyAsDouble(resource));
		}
	}

	public enum Verdict {
		YES,
		/** The goods are not there, or will not last. */
		GOODS,
		ROOM,
		COINS,
		PRICE
	}

	private Broker() {
	}

	/** Market price, dearer for whoever needs it. */
	static double worth(Town town, Resource resource, ToDoubleFunction<Resource> price) {
		double plenty = town.plenty(resource);
		return price.applyAsDouble(resource) * (plenty < 0.25 ? 1.6 : plenty < 0.6 ? 1.35 : plenty < 1 ? 1.15 : plenty < 1.6 ? 1 : plenty < 2.5 ? 0.9 : 0.8);
	}

	/** What he wants to get for something worth one. Friends get better terms. */
	private static double margin(Town town, double trust, double distance) {
		double nature = switch (town.personality) {
			case MERCANTILE -> -0.05;
			case PEACEFUL -> -0.03;
			case OPPORTUNIST, AMBITIOUS -> 0.07;
			case ISOLATIONIST -> 0.2;
			default -> 0;
		};
		return Math.max(0.85, 1.04 + nature + Math.min(0.2, distance * CARRIAGE) - trust / 400);
	}

	/** Whether a town could hand over so much every time, until the end. */
	private static boolean canGive(Town town, Resource resource, double amount, Deal deal) {
		double spare = town.has(resource) - town.goal.applyAsDouble(resource) * 0.5;
		return spare >= amount && spare + Math.max(0, town.change.applyAsDouble(resource)) * deal.every() * deal.times() >= amount * deal.times() * 0.6;
	}

	private static double paid(Town town, Deal deal, ToDoubleFunction<Resource> price) {
		return deal.coins() + deal.barter().map(resource -> worth(town, resource, price) * deal.returned()).orElse(0.0);
	}

	/** @param duty whether the seller has to pay customs */
	public static Verdict judge(Deal deal, boolean asSeller, Town me, double trust, double distance, boolean duty, ToDoubleFunction<Resource> price) {
		double goods = worth(me, deal.good(), price) * deal.amount();
		double paid = paid(me, deal, price);

		if (asSeller) {
			if (!canGive(me, deal.good(), deal.amount(), deal)) {
				return Verdict.GOODS;
			}

			double net = paid - (duty ? price.applyAsDouble(deal.good()) * deal.amount() * DUTY : 0);
			return net >= goods * margin(me, trust, distance) ? Verdict.YES : Verdict.PRICE;
		}

		if (me.has(deal.good()) + deal.amount() > me.room.applyAsDouble(deal.good())) {
			return Verdict.ROOM;
		}

		if (me.coins < deal.coins() * Math.min(3, deal.times())) {
			return Verdict.COINS;
		}

		if (deal.barter().isPresent() && !canGive(me, deal.barter().get(), deal.returned(), deal)) {
			return Verdict.GOODS;
		}

		// Nobody buys what he is drowning in, however cheap.
		return me.plenty(deal.good()) < 3 && goods >= paid * margin(me, trust, 0) ? Verdict.YES : Verdict.PRICE;
	}

	/** The same deal, changed as little as possible so that he would sign. */
	public static Optional<Deal> haggle(Deal deal, boolean asSeller, Town me, double trust, double distance, boolean duty, ToDoubleFunction<Resource> price) {
		Deal wish = deal;

		for (int step = 0; step < 24; step++) {
			switch (judge(wish, asSeller, me, trust, distance, duty, price)) {
				case YES -> {
					return wish.equals(deal) || !wish.isSound() ? Optional.empty() : Optional.of(wish);
				}
				case PRICE -> {
					wish = repriced(wish, asSeller);

					if (wish.coins() <= 0 && wish.returned() <= 0 || wish.returned() > Deal.MAX_AMOUNT) {
						return Optional.empty();
					}
				}
				default -> {
					int less = (int) Math.floor(wish.amount() * 0.75);

					if (less < 2 || less < deal.amount() * 0.1) {
						return Optional.empty();
					}

					wish = wish.smaller(less);
				}
			}
		}

		return Optional.empty();
	}

	private static Deal repriced(Deal deal, boolean up) {
		double factor = up ? 1.08 : 0.92;

		if (deal.barter().isPresent()) {
			return deal.paying(deal.coins(), up ? Math.max(deal.returned() + 1, (int) Math.ceil(deal.returned() * factor)) : Math.min(deal.returned() - 1, (int) Math.floor(deal.returned() * factor)));
		}

		return deal.paying(up ? Math.ceil((deal.coins() * factor + 0.05) * 10) / 10 : Math.floor(deal.coins() * factor * 10) / 10, 0);
	}

	/** A deal that would do two towns good, if the first has anything for the second. */
	public static Optional<Deal> match(int sellerId, Town seller, int buyerId, Town buyer, int every, ToDoubleFunction<Resource> price) {
		Deal best = null;
		double gain = 0;

		for (Resource good : Resource.values()) {
			double spare = seller.has(good) - seller.goal.applyAsDouble(good) * 1.1;
			double missing = buyer.goal.applyAsDouble(good) * 1.1 - buyer.has(good);

			if (spare < 12 || missing < 4) {
				continue;
			}

			int amount = (int) Math.clamp(Math.min(spare / 3, missing / 2), 4, 80);
			double value = price.applyAsDouble(good) * amount;
			Deal deal = new Deal(sellerId, buyerId, good, amount, every, USUAL_TIMES, Math.ceil(value * 11.2) / 10, Optional.empty(), 0, penalty(value));

			// Goods for goods, if the other side has something to spare that is missing here.
			for (Resource other : Resource.values()) {
				int returned = (int) Math.round(value * 1.12 / Math.max(1e-6, price.applyAsDouble(other)));

				if (other != good && returned > 0 && returned <= Deal.MAX_AMOUNT && buyer.plenty(other) > 1.3 && seller.plenty(other) < 0.9
						&& buyer.has(other) - buyer.goal.applyAsDouble(other) > returned * 2) {
					deal = new Deal(sellerId, buyerId, good, amount, every, USUAL_TIMES, 0, Optional.of(other), returned, penalty(value));
				}
			}

			double use = amount * (worth(buyer, good, price) - worth(seller, good, price));

			if (use > gain) {
				gain = use;
				best = deal;
			}
		}

		return Optional.ofNullable(best);
	}

	/** The usual fine for a delivery that never came. */
	public static double penalty(double value) {
		return Math.max(1, Math.round(value * 0.5));
	}
}
