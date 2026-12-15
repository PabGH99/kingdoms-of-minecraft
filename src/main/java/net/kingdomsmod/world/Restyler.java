package net.kingdomsmod.world;

import java.util.HashMap;
import java.util.Map;

import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.CultureType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Rebuilds the plains houses in the materials of cultures that have no village of their own in
 * vanilla. Runs right after a village piece is placed, before the world ever shows it.
 */
final class Restyler {
	private static final Map<Culture, Map<Block, Block>> SWAPS = new HashMap<>();

	private Restyler() {
	}

	static void apply(WorldGenLevel level, Culture culture, BoundingBox piece, BoundingBox chunk) {
		Map<Block, Block> swaps = swaps(culture);

		if (swaps.isEmpty()) {
			return;
		}

		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int x = Math.max(piece.minX(), chunk.minX()); x <= Math.min(piece.maxX(), chunk.maxX()); x++) {
			for (int z = Math.max(piece.minZ(), chunk.minZ()); z <= Math.min(piece.maxZ(), chunk.maxZ()); z++) {
				for (int y = piece.minY(); y <= piece.maxY(); y++) {
					BlockState state = level.getBlockState(pos.set(x, y, z));
					Block replacement = swaps.get(state.getBlock());

					if (replacement != null) {
						level.setBlock(pos, replacement.withPropertiesOf(state), 2);
					}
				}
			}
		}
	}

	/** Turns a part of the trodden streets into paved ones. */
	static void pave(WorldGenLevel level, Culture culture, int share, BoundingBox piece, BoundingBox chunk) {
		Palette palette = Palette.of(culture);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int x = Math.max(piece.minX(), chunk.minX()); x <= Math.min(piece.maxX(), chunk.maxX()); x++) {
			for (int z = Math.max(piece.minZ(), chunk.minZ()); z <= Math.min(piece.maxZ(), chunk.maxZ()); z++) {
				// Streets follow the land, whatever the box says.
				int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;

				for (int y = top; y >= top - 3; y--) {
					if (level.getBlockState(pos.set(x, y, z)).is(Blocks.DIRT_PATH)) {
						BlockState paved = Paving.street(palette, share, pos);

						if (paved != null) {
							level.setBlock(pos, paved, 2);
						}

						break;
					}
				}
			}
		}
	}

	private static Map<Block, Block> swaps(Culture culture) {
		synchronized (SWAPS) {
			return SWAPS.computeIfAbsent(culture, Restyler::build);
		}
	}

	static void forget() {
		synchronized (SWAPS) {
			SWAPS.clear();
		}
	}

	static void check(Culture culture) {
		swaps(culture);
	}

	private static Map<Block, Block> build(Culture culture) {
		Map<Block, Block> swaps = new HashMap<>();

		CultureType.Houses houses = culture.type().houses();

		if (!houses.wood().isEmpty()) {
			wood(swaps, houses.wood());
		}

		if (!houses.stone().isEmpty()) {
			stone(swaps, houses.stone(), houses.family().isEmpty() ? houses.stone() : houses.family());
		}

		houses.swaps().forEach((from, to) -> put(swaps, from, to));
		return swaps;
	}

	private static void wood(Map<Block, Block> swaps, String wood) {
		for (String part : new String[] {"log", "wood", "planks", "stairs", "slab", "fence", "fence_gate", "door", "trapdoor", "pressure_plate", "button"}) {
			put(swaps, "oak_" + part, wood + "_" + part);
		}

		put(swaps, "stripped_oak_log", stripped(wood) + "_log");
		put(swaps, "stripped_oak_wood", stripped(wood) + "_wood");
	}

	/** {@code example:ebony} has {@code example:stripped_ebony_log}. */
	private static String stripped(String wood) {
		int colon = wood.indexOf(':') + 1;
		return wood.substring(0, colon) + "stripped_" + wood.substring(colon);
	}

	private static void stone(Map<Block, Block> swaps, String full, String family) {
		for (String from : new String[] {"cobblestone", "mossy_cobblestone"}) {
			put(swaps, from, full);
			put(swaps, from + "_stairs", family + "_stairs");
			put(swaps, from + "_slab", family + "_slab");
			put(swaps, from + "_wall", family + "_wall");
		}
	}

	private static void put(Map<Block, Block> swaps, String from, String to) {
		if (!from.equals(to)) {
			swaps.put(Palette.block(from), Palette.block(to));
		}
	}
}
