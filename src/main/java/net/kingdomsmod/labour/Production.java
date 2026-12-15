package net.kingdomsmod.labour;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

import net.kingdomsmod.rule.Resource;

/** What a day of work does to the warehouse. Nothing comes out of nowhere: goods have a source or an ingredient. */
public final class Production {
	/**
	 * @param power    sum of everybody's ability, 1 for one ordinary worker
	 * @param appetite the same for the materials they use up
	 * @param reach    units the land around can still give; infinite for trades that take nothing from it
	 */
	public record Crew(String trade, Trade terms, double power, double appetite, double reach) {
	}

	/** @param taken units each trade took from the land */
	public record Day(Map<Resource, Double> produced, Map<Resource, Double> consumed, double coins, double order, Map<String, Double> taken, Map<String, Double> busy) {
		public static Day idle() {
			return new Day(new EnumMap<>(Resource.class), new EnumMap<>(Resource.class), 0, 0, new java.util.HashMap<>(), new java.util.HashMap<>());
		}

		/** Somebody else, besides the workers, keeps watch over the place. */
		public Day guarded(double more) {
			return new Day(produced, consumed, coins, order + more, taken, busy);
		}

		/** Only part of the work gets done, and only part of the goods find a buyer. */
		public Day slowed(double work, double trade) {
			Map<Resource, Double> made = new EnumMap<>(Resource.class);
			Map<Resource, Double> used = new EnumMap<>(Resource.class);
			Map<String, Double> brought = new java.util.HashMap<>();
			produced.forEach((resource, amount) -> made.put(resource, amount * work));
			consumed.forEach((resource, amount) -> used.put(resource, amount * work));
			taken.forEach((trades, amount) -> brought.put(trades, amount * work));
			return new Day(made, used, coins * work * trade, order, brought, busy);
		}
	}

	private Production() {
	}

	/**
	 * @param keep  amounts craftsmen may not touch, set by the ruler
	 * @param goals amounts merchants leave in the warehouse
	 * @param mood  productivity of the people, 1 for ordinary
	 */
	public static Day day(List<Crew> crews, Map<Resource, Double> stock, Map<Resource, Double> keep, Map<Resource, Double> goals, ToDoubleFunction<Resource> capacity, double mood,
			ToDoubleFunction<Resource> leaning, double toolWear, ToDoubleFunction<Resource> price) {
		Map<Resource, Double> have = new EnumMap<>(Resource.class);

		for (Resource resource : Resource.values()) {
			have.put(resource, Math.max(0, stock.getOrDefault(resource, 0.0)));
		}

		Map<Resource, Double> produced = new EnumMap<>(Resource.class);
		Map<Resource, Double> consumed = new EnumMap<>(Resource.class);
		Map<String, Double> taken = new java.util.HashMap<>();
		Map<String, Double> busy = new java.util.HashMap<>();
		double coins = 0;
		double order = 0;

		// Gatherers fill the warehouse, craftsmen draw on it, merchants sell what is left over.
		List<Crew> sequence = crews.stream().sorted(Comparator.comparingInt(crew -> crew.terms.coins() > 0 ? 2 : crew.terms.consumes().isEmpty() ? 0 : 1)).toList();

		for (Crew crew : sequence) {
			Trade terms = crew.terms;
			order += terms.order() * crew.power;

			if (terms.coins() > 0) {
				double wanted = terms.coins() * crew.power * mood;
				double earned = sell(wanted, have, goals, consumed, price);
				coins += earned;
				busy.put(crew.trade, wanted > 0 ? earned / wanted : 0);
				continue;
			}

			if (terms.produces().isEmpty()) {
				busy.put(crew.trade, 1.0);
				continue;
			}

			double units = 0;
			double room = 0;

			for (Map.Entry<Resource, Double> good : terms.produces().entrySet()) {
				double made = good.getValue() * crew.power * mood * leaning.applyAsDouble(good.getKey());
				units += made;

				// A full shelf stops nobody as long as something else they bring still fits.
				if (made > 0) {
					room = Math.max(room, Math.max(0, capacity.applyAsDouble(good.getKey()) - have.get(good.getKey())) / made);
				}
			}

			double pace = units <= 0 ? 0 : Math.clamp(Math.min(room, crew.reach / units), 0, 1);

			for (Map.Entry<Resource, Double> good : terms.consumes().entrySet()) {
				double need = good.getValue() * crew.appetite * mood;
				double available = Math.max(0, have.get(good.getKey()) - keep.getOrDefault(good.getKey(), 0.0));

				if (need > 0) {
					pace = Math.min(pace, available / need);
				}
			}

			for (Map.Entry<Resource, Double> good : terms.consumes().entrySet()) {
				move(have, consumed, good.getKey(), good.getValue() * crew.appetite * mood * pace, -1);
			}

			double total = 0;

			for (Map.Entry<Resource, Double> good : terms.produces().entrySet()) {
				double made = good.getValue() * crew.power * mood * leaning.applyAsDouble(good.getKey()) * pace;
				made = Math.min(made, Math.max(0, capacity.applyAsDouble(good.getKey()) - have.get(good.getKey())));
				move(have, produced, good.getKey(), made, 1);
				total += made;
			}

			taken.merge(crew.trade, total, Double::sum);
			busy.put(crew.trade, pace);
		}

		move(have, consumed, Resource.TOOLS, Math.min(toolWear, have.get(Resource.TOOLS)), -1);
		return new Day(produced, consumed, coins, order, taken, busy);
	}

	private static void move(Map<Resource, Double> have, Map<Resource, Double> ledger, Resource resource, double amount, int sign) {
		have.merge(resource, sign * amount, Double::sum);
		ledger.merge(resource, amount, Double::sum);
	}

	/** Sells whatever exceeds its goal by the largest margin first. */
	private static double sell(double worth, Map<Resource, Double> have, Map<Resource, Double> goals, Map<Resource, Double> consumed, ToDoubleFunction<Resource> price) {
		double earned = 0;
		List<Resource> order = List.of(Resource.values()).stream()
				.sorted(Comparator.comparingDouble(resource -> -have.get(resource) / Math.max(1, goals.getOrDefault(resource, 0.0)))).toList();

		for (Resource resource : order) {
			double surplus = have.get(resource) - goals.getOrDefault(resource, 0.0);
			double each = price.applyAsDouble(resource);

			if (surplus > 0 && each > 0 && earned < worth) {
				double amount = Math.min(surplus, (worth - earned) / each);
				move(have, consumed, resource, amount, -1);
				earned += amount * each;
			}
		}

		return earned;
	}
}
