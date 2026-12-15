package net.kingdomsmod.progress;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.build.Effects;
import net.kingdomsmod.rule.Resource;

/**
 * Something that can happen to a town, as written in its data file (GDD ch. 17).
 *
 * @param good     whether people are glad of it
 * @param weight   how likely it is compared to the others
 * @param days     how long it lasts, 0 for things that are over at once
 * @param spread   how many days more it may last
 * @param mood     what it does to the mood the day it comes
 * @param people   part of the population that comes, or that is lost
 * @param stock    part of each good in the warehouse that is lost, or added to it
 * @param coins    paid to the treasury or lost by it, for each level of the town and one more
 * @param effects  what it does as long as it lasts
 * @param when     where it can happen
 * @param eased    technologies and buildings that make it rarer and milder
 * @param contagion daily chance that the people of another town one trades with catch it
 * @param action   what the mod itself has to do about it
 * @param remedy   what the ruler can pay to be rid of it
 */
public record Event(boolean good, double weight, int days, int spread, double mood, double people, Map<Resource, Double> stock, double coins, Effects effects, When when,
		List<String> eased, double contagion, Action action, Optional<Remedy> remedy) {
	public enum Action {
		NONE,
		/** A new deposit is found near the town. */
		DEPOSIT,
		/** Robbers come for the warehouse. */
		RAID,
		/** Somebody brings news for the scholars. */
		INSIGHT,
		/** A quarrel with a neighbour, or a kindness. */
		INCIDENT,
		GOODWILL;

		static final Codec<Action> CODEC = Codec.STRING.xmap(id -> {
			for (Action action : values()) {
				if (action.name().equalsIgnoreCase(id)) {
					return action;
				}
			}

			return NONE;
		}, action -> action.name().toLowerCase(Locale.ROOT));
	}

	/** @param room whether there has to be room for more people */
	public record When(int minLevel, int minPopulation, double minMood, double maxMood, boolean room) {
		static final When EVER = new When(0, 0, 0, 100, false);

		static final Codec<When> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.intRange(0, 4).optionalFieldOf("min_level", 0).forGetter(When::minLevel),
				Codec.intRange(0, 10000).optionalFieldOf("min_population", 0).forGetter(When::minPopulation),
				Codec.doubleRange(0, 100).optionalFieldOf("min_mood", 0.0).forGetter(When::minMood),
				Codec.doubleRange(0, 100).optionalFieldOf("max_mood", 100.0).forGetter(When::maxMood),
				Codec.BOOL.optionalFieldOf("room", false).forGetter(When::room)
		).apply(i, When::new));

		boolean allows(int level, int population, double mood, int free) {
			return level >= minLevel && population >= minPopulation && mood >= minMood && mood <= maxMood && (!room || free > 0);
		}
	}

	/** Both for each level of the town and one more. */
	public record Remedy(double coins, Map<Resource, Double> materials) {
		static final Codec<Remedy> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.doubleRange(0, 1e5).optionalFieldOf("coins", 0.0).forGetter(Remedy::coins),
				Codec.unboundedMap(Resource.CODEC, Codec.doubleRange(0, 1e5)).optionalFieldOf("materials", Map.of()).forGetter(Remedy::materials)
		).apply(i, Remedy::new));

		public Remedy at(int level) {
			Map<Resource, Double> all = new java.util.EnumMap<>(Resource.class);
			materials.forEach((resource, amount) -> all.put(resource, amount * (level + 1)));
			return new Remedy(coins * (level + 1), all);
		}

		public boolean isAffordable(double treasury, Map<Resource, Double> stock) {
			return treasury + 1e-6 >= coins && materials.entrySet().stream().allMatch(entry -> stock.getOrDefault(entry.getKey(), 0.0) >= entry.getValue());
		}
	}

	public static final MapCodec<Event> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Codec.BOOL.optionalFieldOf("good", false).forGetter(Event::good),
			Codec.doubleRange(0, 1000).fieldOf("weight").forGetter(Event::weight),
			Codec.intRange(0, 1000).optionalFieldOf("days", 0).forGetter(Event::days),
			Codec.intRange(0, 1000).optionalFieldOf("spread", 0).forGetter(Event::spread),
			Codec.doubleRange(-100, 100).optionalFieldOf("mood", 0.0).forGetter(Event::mood),
			Codec.doubleRange(-0.9, 1).optionalFieldOf("people", 0.0).forGetter(Event::people),
			Codec.unboundedMap(Resource.CODEC, Codec.doubleRange(-1, 10)).optionalFieldOf("stock", Map.of()).forGetter(Event::stock),
			Codec.doubleRange(-1e5, 1e5).optionalFieldOf("coins", 0.0).forGetter(Event::coins),
			Effects.CODEC.optionalFieldOf("effects", Effects.NONE).forGetter(Event::effects),
			When.CODEC.optionalFieldOf("when", When.EVER).forGetter(Event::when),
			Codec.STRING.listOf().optionalFieldOf("eased_by", List.of()).forGetter(Event::eased),
			Codec.doubleRange(0, 1).optionalFieldOf("contagion", 0.0).forGetter(Event::contagion),
			Action.CODEC.optionalFieldOf("action", Action.NONE).forGetter(Event::action),
			Remedy.CODEC.optionalFieldOf("remedy").forGetter(Event::remedy)
	).apply(i, Event::new));

	/** How much of it is left where people are prepared, 1 for all of it. */
	public double severity(Predicate<String> present) {
		return Math.max(0.25, Math.pow(0.6, eased.stream().filter(present).count()));
	}

	/** Likelihood in a certain town, 0 if it cannot happen there. */
	public double chance(int level, int population, double satisfaction, int room, Predicate<String> present) {
		return when.allows(level, population, satisfaction, room) ? weight * severity(present) : 0;
	}
}
