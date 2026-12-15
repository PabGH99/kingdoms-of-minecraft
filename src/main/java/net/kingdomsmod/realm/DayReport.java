package net.kingdomsmod.realm;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.rule.Economy;
import net.kingdomsmod.rule.Resource;

/**
 * What yesterday looked like, kept so the ruler can see where money and mood went.
 *
 * @param upkeep paid for looking after the buildings
 * @param works  paid for building, since the report before
 * @param change difference in the warehouse, in the order of {@link Resource}
 */
public record DayReport(double foodProduced, double foodEaten, double foodMissing, double taxIncome, double wagesDue, double wagesPaid, double moodTax,
		double moodHunger, double moodWages, double moodOrder, double trade, double upkeep, double works, List<Double> change) {
	public static final Codec<DayReport> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.DOUBLE.fieldOf("food_produced").forGetter(DayReport::foodProduced),
			Codec.DOUBLE.fieldOf("food_eaten").forGetter(DayReport::foodEaten),
			Codec.DOUBLE.fieldOf("food_missing").forGetter(DayReport::foodMissing),
			Codec.DOUBLE.fieldOf("tax_income").forGetter(DayReport::taxIncome),
			Codec.DOUBLE.fieldOf("wages_due").forGetter(DayReport::wagesDue),
			Codec.DOUBLE.fieldOf("wages_paid").forGetter(DayReport::wagesPaid),
			Codec.DOUBLE.fieldOf("mood_tax").forGetter(DayReport::moodTax),
			Codec.DOUBLE.fieldOf("mood_hunger").forGetter(DayReport::moodHunger),
			Codec.DOUBLE.fieldOf("mood_wages").forGetter(DayReport::moodWages),
			Codec.DOUBLE.optionalFieldOf("mood_order", 0.0).forGetter(DayReport::moodOrder),
			Codec.DOUBLE.optionalFieldOf("trade", 0.0).forGetter(DayReport::trade),
			Codec.DOUBLE.optionalFieldOf("upkeep", 0.0).forGetter(DayReport::upkeep),
			Codec.DOUBLE.optionalFieldOf("works", 0.0).forGetter(DayReport::works),
			Codec.DOUBLE.listOf().optionalFieldOf("change", List.of()).forGetter(DayReport::change)
	).apply(i, DayReport::new));

	/**
	 * @param bands  coins paid to mercenaries
	 * @param before stock at dawn, by resource
	 */
	static DayReport of(Economy.Result result, double bands, double works, Map<Resource, Double> before) {
		List<Double> change = Arrays.stream(Resource.values()).map(resource -> result.stock().get(resource) - before.getOrDefault(resource, 0.0)).toList();
		return new DayReport(result.produced().get(Resource.FOOD), result.foodEaten(), result.foodMissing(), result.taxIncome(), result.wagesDue() + bands,
				result.wagesPaid() + bands, result.moodFromTax(), result.moodFromHunger(), result.moodFromWages(), result.moodFromOrder(), result.trade(), result.upkeepPaid(), works, change);
	}
}
