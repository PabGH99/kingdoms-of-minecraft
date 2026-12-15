package net.kingdomsmod.rule;

import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * What makes a culture what it is. Lives in datapacks, {@code data/<namespace>/kingdoms/culture/<name>.json},
 * so add-ons can bring their own.
 *
 * @param sort      place in lists, lowest first
 * @param trait     its one talent
 * @param yields    how much it gets out of the land compared to others, 1.3 for a third more
 * @param colors    dyes its coats of arms are painted in
 * @param names     what its people and places are called
 * @param faith     what most of them believe in
 * @param miners    whether a peaceful king digs rather than ploughs
 * @param materials what it builds with
 * @param castle    shape of its castles: royal, nordic or desert; nothing for a plain one
 * @param houses    what to make of the wood and stone of the vanilla houses in its villages
 */
public record CultureType(int sort, Trait trait, Map<Resource, Double> yields, List<String> colors, Names names, String faith, boolean miners, String castle, Materials materials, Houses houses) {
	/** Settlements are called by a beginning, often something in between, and an ending. */
	public record Names(List<String> start, List<String> middle, List<String> end, List<String> people, List<String> dynasties) {
		private static final Codec<List<String>> SOME = Codec.STRING.listOf(1, 1000);

		static final Codec<Names> CODEC = RecordCodecBuilder.create(i -> i.group(
				SOME.fieldOf("start").forGetter(Names::start),
				SOME.fieldOf("middle").forGetter(Names::middle),
				SOME.fieldOf("end").forGetter(Names::end),
				SOME.fieldOf("people").forGetter(Names::people),
				SOME.fieldOf("dynasties").forGetter(Names::dynasties)
		).apply(i, Names::new));
	}

	/**
	 * Blocks by name. In a list the first is the main one, the rest are sprinkled in.
	 *
	 * @param stone family with stairs, slabs and walls, such as {@code stone_brick}
	 * @param wood  family with fences and doors, such as {@code oak}
	 * @param roof  shape: gable, steep, hip or flat
	 */
	public record Materials(List<String> plinth, List<String> wall, List<String> rampart, List<String> road, String trim, String pillar, String floor, String inlay, String roofBlock,
			String roofStairs, String roofSlab, String stone, String wood, String glass, String light, String roof) {
		private static final Codec<List<String>> MIX = Codec.STRING.listOf(1, 16);

		static final Codec<Materials> CODEC = RecordCodecBuilder.create(i -> i.group(
				MIX.fieldOf("plinth").forGetter(Materials::plinth),
				MIX.fieldOf("wall").forGetter(Materials::wall),
				MIX.fieldOf("rampart").forGetter(Materials::rampart),
				MIX.fieldOf("road").forGetter(Materials::road),
				Codec.STRING.fieldOf("trim").forGetter(Materials::trim),
				Codec.STRING.fieldOf("pillar").forGetter(Materials::pillar),
				Codec.STRING.fieldOf("floor").forGetter(Materials::floor),
				Codec.STRING.fieldOf("inlay").forGetter(Materials::inlay),
				Codec.STRING.fieldOf("roof_block").forGetter(Materials::roofBlock),
				Codec.STRING.fieldOf("roof_stairs").forGetter(Materials::roofStairs),
				Codec.STRING.fieldOf("roof_slab").forGetter(Materials::roofSlab),
				Codec.STRING.fieldOf("stone").forGetter(Materials::stone),
				Codec.STRING.fieldOf("wood").forGetter(Materials::wood),
				Codec.STRING.optionalFieldOf("glass", "glass_pane").forGetter(Materials::glass),
				Codec.STRING.optionalFieldOf("light", "lantern").forGetter(Materials::light),
				Codec.STRING.optionalFieldOf("roof", "gable").forGetter(Materials::roof)
		).apply(i, Materials::new));
	}

	/**
	 * @param wood   family that takes the place of oak, or nothing
	 * @param stone  block that takes the place of cobblestone, or nothing
	 * @param family stairs, slabs and walls that go with it
	 * @param swaps  any other block for another
	 */
	public record Houses(String wood, String stone, String family, Map<String, String> swaps) {
		static final Houses VANILLA = new Houses("", "", "", Map.of());

		static final Codec<Houses> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.optionalFieldOf("wood", "").forGetter(Houses::wood),
				Codec.STRING.optionalFieldOf("stone", "").forGetter(Houses::stone),
				Codec.STRING.optionalFieldOf("stone_family", "").forGetter(Houses::family),
				Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("swaps", Map.of()).forGetter(Houses::swaps)
		).apply(i, Houses::new));
	}

	public static final Codec<CultureType> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("sort", 1000).forGetter(CultureType::sort),
			Trait.CODEC.optionalFieldOf("trait", Trait.NONE).forGetter(CultureType::trait),
			Codec.unboundedMap(Resource.CODEC, Codec.DOUBLE).optionalFieldOf("yields", Map.of()).forGetter(CultureType::yields),
			Codec.STRING.listOf(1, 16).fieldOf("colors").forGetter(CultureType::colors),
			Names.CODEC.fieldOf("names").forGetter(CultureType::names),
			Codec.STRING.optionalFieldOf("faith", "kingdoms:sun").forGetter(CultureType::faith),
			Codec.BOOL.optionalFieldOf("miners", false).forGetter(CultureType::miners),
			Codec.STRING.optionalFieldOf("castle", "").forGetter(CultureType::castle),
			Materials.CODEC.fieldOf("materials").forGetter(CultureType::materials),
			Houses.CODEC.optionalFieldOf("houses", Houses.VANILLA).forGetter(CultureType::houses)
	).apply(i, CultureType::new));
}
