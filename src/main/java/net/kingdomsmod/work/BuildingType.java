package net.kingdomsmod.work;

import java.util.List;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.build.Blueprint;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Something a settlement can build, read from {@code data/<namespace>/kingdoms/building/<name>.json}.
 * Like professions, the mod's own buildings are such files, so add-ons work on equal terms.
 *
 * <p>Names come from the language file: {@code building.<namespace>.<name>} and the same plus
 * {@code .description}.
 *
 * @param sort place in the register, lowest first
 */
public record BuildingType(int sort, Item icon, Look look, Blueprint blueprint) {
	/** Outline of a building. Every culture builds it with its own materials. */
	public enum Shape implements StringRepresentable {
		/** A house of any size, with a storey more for each level. */
		HALL("hall"),
		/** Fenced fields with irrigation. */
		FARM("farm"),
		/** A paved square with stalls. */
		MARKET("market"),
		/** A headframe among heaps of rock. */
		MINE("mine"),
		/** A watchtower, taller at each level. */
		TOWER("tower"),
		/** Stalls under a roof, facing a paddock. */
		STABLES("stables"),
		/** A yard with straw dummies and targets. */
		YARD("yard"),
		/** A quay and a pier, half on land and half over the sea. */
		HARBOUR("harbour"),
		/** A palisade around a platform, a tent and a fire. */
		OUTPOST("outpost"),
		/** A nave between two towers. */
		CATHEDRAL("cathedral"),
		/** The sovereign in stone, several times as tall as himself. */
		COLOSSUS("colossus"),
		/** A keep within a wall with four towers. */
		FORTRESS("fortress"),
		/** An arch with a crown of banners. */
		MONUMENT("monument");

		static final Codec<Shape> CODEC = StringRepresentable.fromEnum(Shape::values);
		private final String id;

		Shape(String id) {
			this.id = id;
		}

		@Override
		public String getSerializedName() {
			return id;
		}
	}

	/**
	 * @param width      blocks along the front, odd
	 * @param depth      blocks from front to back, odd
	 * @param storeys    floors at the first level, for halls
	 * @param banners    whether the colours of the realm fly by the door
	 * @param furnishing blocks put along the walls of every floor, for halls
	 */
	public record Look(Shape shape, int width, int depth, int storeys, boolean banners, List<BlockState> furnishing) {
		private static final Codec<BlockState> FURNITURE = Codec.either(BuiltInRegistries.BLOCK.byNameCodec(), BlockState.CODEC)
				.xmap(either -> either.map(Block::defaultBlockState, state -> state), Either::right);

		static final Codec<Look> CODEC = RecordCodecBuilder.create(i -> i.group(
				Shape.CODEC.fieldOf("shape").forGetter(Look::shape),
				Codec.intRange(7, 33).optionalFieldOf("width", 9).forGetter(Look::width),
				Codec.intRange(7, 33).optionalFieldOf("depth", 9).forGetter(Look::depth),
				Codec.intRange(1, 4).optionalFieldOf("storeys", 1).forGetter(Look::storeys),
				Codec.BOOL.optionalFieldOf("banners", false).forGetter(Look::banners),
				FURNITURE.listOf().optionalFieldOf("furnishing", List.of()).forGetter(Look::furnishing)
		).apply(i, Look::new));

		/** A roof has its ridge in the middle, so sizes are rounded up to odd numbers. */
		public Look {
			width |= 1;
			depth |= 1;
		}
	}

	public static final ResourceKey<Registry<BuildingType>> REGISTRY = ResourceKey.createRegistryKey(Kingdoms.id("building"));

	public static final Codec<BuildingType> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("sort", 1000).forGetter(BuildingType::sort),
			BuiltInRegistries.ITEM.byNameCodec().fieldOf("icon").forGetter(BuildingType::icon),
			Look.CODEC.fieldOf("look").forGetter(BuildingType::look),
			Blueprint.CODEC.forGetter(BuildingType::blueprint)
	).apply(i, BuildingType::new));

	public static void register() {
		DynamicRegistries.registerSynced(REGISTRY, CODEC);
	}

	private static String key(String id) {
		Identifier name = Identifier.tryParse(id);
		return name == null ? "building.kingdoms.unknown" : name.toLanguageKey("building");
	}

	public static Component name(String id) {
		return Component.translatable(key(id));
	}

	/** The name as a word of the chronicle, which keeps keys and not texts. */
	static String word(String id) {
		return "@" + key(id);
	}

	public static Component description(String id) {
		return Component.translatable(key(id) + ".description");
	}
}
