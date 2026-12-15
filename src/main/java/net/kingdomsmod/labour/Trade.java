package net.kingdomsmod.labour;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.Specialization;

/**
 * The economic side of a profession, as written in its data file. Amounts are per worker and day, at
 * ordinary skill and mood.
 *
 * @param coins          worth of surplus goods a worker can sell
 * @param order          how many inhabitants a worker keeps safe
 * @param share          how much of the workforce leans this way when nobody gives orders; 0 means only on request
 * @param places         workplaces every settlement has
 * @param placesPerLevel extra workplaces for each settlement level
 * @param building       days of building work done in a day, for trades that raise buildings; these are only staffed while there is something to build
 * @param suits          specializations that favour the trade
 */
public record Trade(Map<Resource, Double> produces, Map<Resource, Double> consumes, double coins, double order, double wage, double share, int places,
		int placesPerLevel, double building, List<Specialization> suits, Optional<Source> source, List<Specialty> specialties) {
	/**
	 * Goods taken from the land instead of being made.
	 *
	 * @param biomes     tag of the biomes that are rich in them
	 * @param richness   what a rich area holds
	 * @param everywhere fraction of that to be found around any settlement, whatever the biome
	 * @param regrowth   fraction that grows back every day
	 */
	public record Source(String biomes, double richness, double everywhere, double regrowth) {
		static final Codec<Source> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("biomes").forGetter(Source::biomes),
				Codec.doubleRange(1, 1e6).fieldOf("richness").forGetter(Source::richness),
				Codec.doubleRange(0, 1).optionalFieldOf("everywhere", 0.2).forGetter(Source::everywhere),
				Codec.doubleRange(0, 1).optionalFieldOf("regrowth", 0.0).forGetter(Source::regrowth)
		).apply(i, Source::new));
	}

	/** Something a skilled worker becomes especially good at. Every figure multiplies the ordinary one. */
	public record Specialty(String id, double output, double consumption, double travel) {
		static final Codec<Specialty> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("id").forGetter(Specialty::id),
				Codec.doubleRange(0.1, 10).optionalFieldOf("output", 1.0).forGetter(Specialty::output),
				Codec.doubleRange(0, 10).optionalFieldOf("consumption", 1.0).forGetter(Specialty::consumption),
				Codec.doubleRange(0.1, 10).optionalFieldOf("travel", 1.0).forGetter(Specialty::travel)
		).apply(i, Specialty::new));
	}

	private static final Codec<Map<Resource, Double>> GOODS = Codec.unboundedMap(Resource.CODEC, Codec.doubleRange(0, 1e4));

	public static final MapCodec<Trade> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			GOODS.optionalFieldOf("produces", Map.of()).forGetter(Trade::produces),
			GOODS.optionalFieldOf("consumes", Map.of()).forGetter(Trade::consumes),
			Codec.doubleRange(0, 1e4).optionalFieldOf("coins", 0.0).forGetter(Trade::coins),
			Codec.doubleRange(0, 1e4).optionalFieldOf("order", 0.0).forGetter(Trade::order),
			Codec.doubleRange(0, 1e4).optionalFieldOf("wage", 0.1).forGetter(Trade::wage),
			Codec.doubleRange(0, 100).optionalFieldOf("share", 0.0).forGetter(Trade::share),
			Codec.intRange(0, 1000).optionalFieldOf("places", 4).forGetter(Trade::places),
			Codec.intRange(0, 1000).optionalFieldOf("places_per_level", 2).forGetter(Trade::placesPerLevel),
			Codec.doubleRange(0, 1000).optionalFieldOf("building", 0.0).forGetter(Trade::building),
			Specialization.CODEC.listOf().optionalFieldOf("suits", List.of()).forGetter(Trade::suits),
			Source.CODEC.optionalFieldOf("source").forGetter(Trade::source),
			Specialty.CODEC.listOf().optionalFieldOf("specialties", List.of()).forGetter(Trade::specialties)
	).apply(i, Trade::new));

	public double yield(Resource resource) {
		return produces.getOrDefault(resource, 0.0);
	}

	public boolean feeds() {
		return this.yield(Resource.FOOD) > 0;
	}

	/** Everything a worker brings home in a day, in units. */
	public double totalYield() {
		return produces.values().stream().mapToDouble(Double::doubleValue).sum();
	}

	public Optional<Specialty> specialty(String id) {
		return specialties.stream().filter(specialty -> specialty.id.equals(id)).findFirst();
	}
}
