package net.kingdomsmod.rule;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.ToDoubleFunction;

import net.kingdomsmod.labour.Production;

/**
 * One day of a settlement's life, as plain arithmetic with no Minecraft types so it can be unit
 * tested. Every figure here is provisional balance, overridable from {@code config/kingdoms.json}.
 */
public final class Economy {
	/** Tunable numbers. Field names are the config keys. */
	public static final class Tuning {
		public double workforceShare = 0.6;
		public double foodPerPerson = 1.0;
		public double[] taxPerPerson = {0.0, 0.15, 0.35, 0.6, 1.0};
		public double[] taxMood = {1.5, 0.75, 0.0, -2.0, -5.0};
		public double soldierWage = 0.4;
		public double hungerMood = -6.0;
		public double unpaidMood = -4.0;
		/** Mood drifts toward this value by {@link #moodDrift} a day when nothing is wrong. */
		public double moodBaseline = 65.0;
		public double moodDrift = 1.0;
		public int warehouseCapacityPerPerson = 40;
		/** Output left to a hungry people. */
		public double hungerOutput = 0.8;
		/** Mood gained when there are enough guards for everybody. */
		public double orderMood = 1.0;
		/** Emeralds a merchant gets for a unit of food, wood, stone, iron and tools. */
		public double[] prices = {0.1, 0.06, 0.04, 0.35, 0.9};
	}

	/**
	 * @param soldiers those who eat from this warehouse
	 * @param service  pay of the whole army, 1 being that of an ordinary soldier
	 * @param work    what the workforce did today
	 * @param payroll wages of the workers, owed by the crown like those of the soldiers
	 * @param funding extra coins promised to some trades
	 * @param room    what the warehouse can hold, by resource
	 * @param comfort how much higher than usual the mood settles, thanks to buildings
	 * @param levy    extra tax income, 0.1 for a tenth more
	 * @param upkeep  price of looking after the buildings, paid last and only if there is enough
	 * @param commerce what merchants earn compared to the usual, thanks to their talent and to treaties
	 * @param patience part of the anger at high taxes that people swallow
	 */
	public record Input(
			int population,
			int soldiers,
			double service,
			double satisfaction,
			TaxLevel tax,
			double treasury,
			Map<Resource, Double> stock,
			Production.Day work,
			double payroll,
			double funding,
			ToDoubleFunction<Resource> room,
			double comfort,
			double levy,
			double upkeep,
			double commerce,
			double patience
	) {
		/** An army of ordinary soldiers, all at home. */
		public Input(int population, int soldiers, double satisfaction, TaxLevel tax, double treasury, Map<Resource, Double> stock, Production.Day work, double payroll,
				double funding, ToDoubleFunction<Resource> room, double comfort, double levy, double upkeep) {
			this(population, soldiers, soldiers, satisfaction, tax, treasury, stock, work, payroll, funding, room, comfort, levy, upkeep, 1, 0);
		}
	}

	public record Result(
			Map<Resource, Double> stock,
			Map<Resource, Double> produced,
			double foodEaten,
			double foodMissing,
			double taxIncome,
			double wagesDue,
			double wagesPaid,
			double treasury,
			double satisfaction,
			double moodFromTax,
			double moodFromHunger,
			double moodFromWages,
			double moodFromOrder,
			double trade,
			double upkeepPaid
	) {
		public boolean hungry() {
			return foodMissing > 0.001;
		}

		public boolean unpaid() {
			return wagesPaid + 0.001 < wagesDue;
		}
	}

	private Economy() {
	}

	/** Unhappy people work less: from 50% output at zero satisfaction to 110% at full. */
	public static double productivity(double satisfaction) {
		return 0.5 + 0.6 * clamp01(satisfaction / 100.0);
	}

	/** Economic leaning of a culture. It tilts production, it never locks a settlement in (GDD 4.3). */
	public static double leaning(Culture culture, Resource resource) {
		return culture.type().yields().getOrDefault(resource, 1.0);
	}

	public static double capacity(int population, Tuning tuning) {
		return Math.max(200.0, population * (double) tuning.warehouseCapacityPerPerson);
	}

	public static Result day(Input in, Tuning tuning) {
		double output = productivity(in.satisfaction());

		Map<Resource, Double> produced = new EnumMap<>(Resource.class);
		Map<Resource, Double> stock = new EnumMap<>(Resource.class);

		for (Resource resource : Resource.values()) {
			double capacity = in.room().applyAsDouble(resource);
			double before = Math.max(0.0, in.stock().getOrDefault(resource, 0.0));
			double rest = Math.max(0.0, before - in.work().consumed().getOrDefault(resource, 0.0));
			double made = in.work().produced().getOrDefault(resource, 0.0);
			// Ingredients may have been made and used up on the same day.
			double used = in.work().consumed().getOrDefault(resource, 0.0);
			double after = Math.min(Math.max(capacity, rest), Math.max(0.0, before + made - used));
			produced.put(resource, made);
			stock.put(resource, after);
		}

		double foodNeeded = (in.population() + in.soldiers()) * tuning.foodPerPerson;
		double foodEaten = Math.min(foodNeeded, stock.get(Resource.FOOD));
		double foodMissing = foodNeeded - foodEaten;
		stock.put(Resource.FOOD, stock.get(Resource.FOOD) - foodEaten);

		double taxIncome = in.population() * tuning.taxPerPerson[in.tax().ordinal()] * output * (1 + in.levy());
		double trade = in.work().coins() * in.commerce();
		double available = Math.max(0.0, in.treasury()) + taxIncome + trade;
		double wagesDue = in.service() * tuning.soldierWage + in.payroll() + in.funding();
		double wagesPaid = Math.min(wagesDue, available);

		// Unlike wages, upkeep is never owed: a poor king lets things fall into disrepair (GDD ch. 24).
		double upkeepPaid = available - wagesPaid + 1e-9 >= in.upkeep() ? in.upkeep() : 0;

		double moodFromTax = tuning.taxMood[in.tax().ordinal()];

		if (moodFromTax < 0) {
			moodFromTax *= 1 - in.patience();
		}

		double moodFromHunger = foodNeeded > 0 ? tuning.hungerMood * (foodMissing / foodNeeded) : 0.0;
		double moodFromWages = wagesDue > 0 ? tuning.unpaidMood * (1.0 - wagesPaid / wagesDue) : 0.0;
		double moodFromOrder = tuning.orderMood * clamp01(in.work().order() / Math.max(1, in.population()));
		double drift = Math.clamp(tuning.moodBaseline + in.comfort() - in.satisfaction(), -tuning.moodDrift, tuning.moodDrift);

		// People do not calm down on their own while a real grievance is ongoing.
		if (drift > 0 && moodFromTax + moodFromHunger + moodFromWages < 0) {
			drift = 0;
		}

		double satisfaction = Math.clamp(in.satisfaction() + moodFromTax + moodFromHunger + moodFromWages + moodFromOrder + drift, 0.0, 100.0);

		return new Result(stock, produced, foodEaten, foodMissing, taxIncome, wagesDue, wagesPaid, available - wagesPaid - upkeepPaid, satisfaction, moodFromTax, moodFromHunger, moodFromWages,
				moodFromOrder, trade, upkeepPaid);
	}

	private static double clamp01(double value) {
		return Math.clamp(value, 0.0, 1.0);
	}
}
