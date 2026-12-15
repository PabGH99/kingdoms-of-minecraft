package net.kingdomsmod.world;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.CultureType;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Building materials and roof shape of a culture. Blocks are looked up by name once, on first use. */
public final class Palette {
	public enum Roof {
		GABLE,
		STEEP,
		HIP,
		FLAT
	}

	private static final Map<Culture, Palette> BY_CULTURE = new HashMap<>();

	public final BlockMix plinth;
	public final BlockMix wall;
	public final BlockMix rampart;
	public final BlockMix road;
	public final BlockState trim;
	public final BlockState floor;
	public final BlockState floorInlay;
	public final BlockState glass;
	public final BlockState light;
	public final BlockState roofBlock;
	public final Roof roof;
	private final Block pillar;
	private final Block roofStairs;
	private final Block roofSlab;
	private final Block stoneStairs;
	private final Block stoneSlab;
	public final BlockState post;
	public final BlockState fence;
	private final Block door;
	public final BlockState planks;
	/** Peeled trunk, the palest wood of the culture; the trim where its wood has none. */
	public final BlockState stripped;
	private final Block woodStairs;
	private final Block shutter;
	private final Block woodSlab;

	private Palette(CultureType.Materials spec) {
		this.plinth = mix(spec.plinth());
		this.wall = mix(spec.wall());
		this.rampart = mix(spec.rampart());
		this.road = mix(spec.road());
		this.trim = state(spec.trim());
		this.floor = state(spec.floor());
		this.floorInlay = state(spec.inlay());
		this.glass = state(spec.glass());
		this.light = state(spec.light());
		this.roofBlock = state(spec.roofBlock());
		this.roof = Roof.valueOf(spec.roof().toUpperCase(Locale.ROOT));
		this.pillar = block(spec.pillar());
		this.roofStairs = block(spec.roofStairs());
		this.roofSlab = block(spec.roofSlab());
		this.stoneStairs = block(spec.stone() + "_stairs");
		this.stoneSlab = block(spec.stone() + "_slab");
		this.post = state(spec.stone() + "_wall");
		this.fence = state(spec.wood() + "_fence");
		this.door = block(spec.wood() + "_door");
		this.planks = state(spec.wood() + "_planks");
		Identifier peeled = Identifier.parse(spec.wood()).withPrefix("stripped_").withSuffix("_log");
		this.stripped = BuiltInRegistries.BLOCK.containsKey(peeled) ? BuiltInRegistries.BLOCK.getValue(peeled).defaultBlockState() : trim;
		this.woodStairs = block(spec.wood() + "_stairs");
		this.shutter = block(spec.wood() + "_trapdoor");
		this.woodSlab = block(spec.wood() + "_slab");
	}

	/** Called while the game loads so that a misspelt block fails at startup, not during world generation. */
	public static void loadAll() {
		synchronized (BY_CULTURE) {
			BY_CULTURE.clear();
		}

		Restyler.forget();

		for (Culture culture : Culture.values()) {
			try {
				of(culture);
				CastleDesign.of(culture);
				Restyler.check(culture);
			} catch (IllegalArgumentException | IllegalStateException problem) {
				throw new IllegalStateException("The files of the culture " + culture + " are wrong: " + problem.getMessage(), problem);
			}
		}
	}

	public static Palette of(Culture culture) {
		synchronized (BY_CULTURE) {
			return BY_CULTURE.computeIfAbsent(culture, key -> new Palette(key.type().materials()));
		}
	}

	public BlockState pillar(Direction.Axis axis) {
		BlockState state = pillar.defaultBlockState();
		return state.hasProperty(BlockStateProperties.AXIS) ? state.setValue(BlockStateProperties.AXIS, axis) : state;
	}

	public BlockState roofStairs(Direction facing) {
		return roofStairs.defaultBlockState().setValue(StairBlock.FACING, facing);
	}

	public BlockState roofSlab() {
		return roofSlab.defaultBlockState();
	}

	public BlockState stairs(Direction facing, boolean upsideDown) {
		return stoneStairs.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, upsideDown ? Half.TOP : Half.BOTTOM);
	}

	public BlockState slab() {
		return stoneSlab.defaultBlockState();
	}

	public BlockState woodStairs(Direction facing, boolean upsideDown) {
		return woodStairs.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, upsideDown ? Half.TOP : Half.BOTTOM);
	}

	/** Open shutter flat against the wall behind it; {@code out} points away from that wall. */
	public BlockState shutter(Direction out) {
		return shutter.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out).setValue(BlockStateProperties.OPEN, true);
	}

	public BlockState woodSlab() {
		return woodSlab.defaultBlockState();
	}

	public BlockState woodSlabTop() {
		return woodSlab.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
	}

	public Block door() {
		return door;
	}

	public BlockState hangingLight() {
		return light.hasProperty(BlockStateProperties.HANGING) ? light.setValue(BlockStateProperties.HANGING, true) : light;
	}

	private static BlockMix mix(List<String> names) {
		return new BlockMix(state(names.getFirst()), names.stream().skip(1).map(Palette::state).toArray(BlockState[]::new));
	}

	private static BlockState state(String name) {
		return block(name).defaultBlockState();
	}

	static Block block(String name) {
		Block block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(name));

		if (block == Blocks.AIR) {
			throw new IllegalStateException("there is no block called " + name);
		}

		return block;
	}
}
