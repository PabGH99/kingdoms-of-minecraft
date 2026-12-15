package net.kingdomsmod.work;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import net.kingdomsmod.realm.Garrison;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.realm.Sites;
import net.kingdomsmod.work.Profession.Work;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Finds things to do for visible workers. Each search looks at a handful of random columns instead
 * of sweeping the area, so a whole town of workers costs next to nothing.
 */
public final class Workplaces {
	private static final int COLUMNS = 70;
	private static final int TREE_LIMIT = 48;

	/**
	 * @param target the block being worked on
	 * @param stand  where the worker stands meanwhile
	 */
	public record Spot(BlockPos target, BlockPos stand) {
	}

	private Workplaces() {
	}

	public static @Nullable Spot find(ServerLevel level, Settlement settlement, Work work) {
		BlockPos center = settlement.site.center();
		int town = Math.clamp(Math.max(settlement.site.area().getXSpan(), settlement.site.area().getZSpan()) / 2, 24, 72);

		return switch (work.activity()) {
			case HARVEST -> sample(level, center, town, column -> crop(level, column));
			case FELL -> sample(level, center, town + 24, column -> trunk(level, column));
			case HEW -> {
				Spot rock = sample(level, center, town + 24, column -> rock(level, work, column));
				yield rock != null ? rock : station(level, center, town, work);
			}
			case FISH -> sample(level, center, town + 24, column -> shore(level, column));
			case TEND -> animal(level, center, town);
			case CRAFT -> station(level, center, town, work);
			case BUILD -> Sites.spot(level, settlement);
			case PATROL, STROLL -> stroll(level, settlement);
		};
	}

	public static @Nullable Spot stroll(ServerLevel level, Settlement settlement) {
		BlockPos center = settlement.site.center();
		return sample(level, center, 36, column -> Math.abs(column.getY() - center.getY()) <= 6 && Garrison.canStand(level, column) ? new Spot(column.above(), column) : null);
	}

	/** Passes the first free block above random columns to {@code test} until it likes one. */
	private static @Nullable Spot sample(ServerLevel level, BlockPos center, int radius, Function<BlockPos, @Nullable Spot> test) {
		RandomSource random = level.getRandom();

		for (int i = 0; i < COLUMNS; i++) {
			int x = center.getX() + random.nextIntBetweenInclusive(-radius, radius);
			int z = center.getZ() + random.nextIntBetweenInclusive(-radius, radius);

			if (!level.hasChunk(x >> 4, z >> 4)) {
				continue;
			}

			BlockPos column = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			Spot spot = level.isPositionEntityTicking(column) ? test.apply(column) : null;

			if (spot != null) {
				return spot;
			}
		}

		return null;
	}

	private static @Nullable Spot crop(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getBlock() instanceof CropBlock ? new Spot(pos, pos) : null;
	}

	private static @Nullable Spot rock(ServerLevel level, Work work, BlockPos above) {
		BlockPos rock = above.below();

		// Two blocks deep, to tell the ground from somebody's floor.
		return level.getBlockState(rock).is(work.blocks()) && level.getBlockState(rock.below()).is(work.blocks()) ? beside(level, rock) : null;
	}

	private static @Nullable Spot shore(ServerLevel level, BlockPos above) {
		BlockPos water = above.below();

		if (!level.getFluidState(water).is(FluidTags.WATER) || !level.getFluidState(water).isSource()) {
			return null;
		}

		for (Direction direction : Direction.Plane.HORIZONTAL) {
			for (int distance = 1; distance <= 5; distance++) {
				BlockPos side = water.relative(direction, distance);

				if (!level.getFluidState(side).isEmpty()) {
					continue;
				}

				for (int dy = 0; dy <= 1; dy++) {
					if (distance >= 2 && Garrison.canStand(level, side.above(dy))) {
						return new Spot(water, side.above(dy));
					}
				}

				break;
			}
		}

		return null;
	}

	private static @Nullable Spot animal(ServerLevel level, BlockPos center, int radius) {
		// Sheep, cows, pigs and chickens; nothing that bites or belongs to somebody.
		List<Animal> herd = level.getEntitiesOfClass(Animal.class, new AABB(center).inflate(radius, 16, radius), animal -> animal.isAlive() && animal.getMaxHealth() <= 12);

		if (herd.isEmpty()) {
			return null;
		}

		BlockPos pos = herd.get(level.getRandom().nextInt(herd.size())).blockPosition();
		return new Spot(pos, pos);
	}

	private static @Nullable Spot station(ServerLevel level, BlockPos center, int radius, Work work) {
		List<BlockPos> stations = level.getPoiManager().getInSquare(type -> true, center, radius, PoiManager.Occupancy.ANY).map(PoiRecord::getPos)
				.filter(pos -> level.isLoaded(pos) && level.getBlockState(pos).is(work.blocks())).toList();

		for (int i = 0; i < Math.min(4, stations.size()); i++) {
			Spot spot = beside(level, stations.get(level.getRandom().nextInt(stations.size())));

			if (spot != null) {
				return spot;
			}
		}

		return null;
	}

	/** A place to stand next to a block, at its height or one off. */
	public static @Nullable Spot beside(ServerLevel level, BlockPos target) {
		for (Direction direction : Direction.Plane.HORIZONTAL.shuffledCopy(level.getRandom())) {
			for (int dy : new int[] {0, 1, -1}) {
				BlockPos stand = target.relative(direction).above(dy);

				if (Garrison.canStand(level, stand)) {
					return new Spot(target, stand);
				}
			}
		}

		return null;
	}

	/** Somewhere to sleep, or null in a town without beds. */
	public static @Nullable BlockPos bedside(ServerLevel level, Settlement settlement) {
		List<BlockPos> beds = level.getPoiManager().getInSquare(type -> type.is(PoiTypes.HOME), settlement.site.center(), 72, PoiManager.Occupancy.ANY)
				.map(PoiRecord::getPos).filter(level::isLoaded).toList();

		for (int i = 0; i < Math.min(5, beds.size()); i++) {
			Spot spot = beside(level, beds.get(level.getRandom().nextInt(beds.size())));

			if (spot != null && level.isPositionEntityTicking(spot.stand)) {
				return spot.stand;
			}
		}

		return null;
	}

	// --- trees ----------------------------------------------------------------------------------

	private static @Nullable Spot trunk(ServerLevel level, BlockPos above) {
		BlockPos pos = above.below();

		if (!level.getBlockState(pos).is(BlockTags.LOGS)) {
			return null;
		}

		while (level.getBlockState(pos.below()).is(BlockTags.LOGS)) {
			pos = pos.below();
		}

		return tree(level, pos).isEmpty() ? null : beside(level, pos);
	}

	/** Logs of the natural tree standing on {@code base}, or nothing if it looks like part of a building. */
	private static Set<BlockPos> tree(ServerLevel level, BlockPos base) {
		BlockState log = level.getBlockState(base);

		if (!log.is(BlockTags.LOGS) || !level.getBlockState(base.below()).is(BlockTags.SUBSTRATE_OVERWORLD)) {
			return Set.of();
		}

		Set<BlockPos> logs = new HashSet<>();
		Deque<BlockPos> open = new ArrayDeque<>(List.of(base));
		int leaves = 0;

		while (!open.isEmpty()) {
			BlockPos pos = open.poll();

			if (!logs.add(pos)) {
				continue;
			}

			if (logs.size() > TREE_LIMIT) {
				return Set.of();
			}

			for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
				BlockState state = level.getBlockState(near);

				if (state.is(log.getBlock())) {
					if (near.getY() >= base.getY() && !logs.contains(near)) {
						open.add(near.immutable());
					}
				} else if (state.getBlock() instanceof LeavesBlock) {
					if (state.getValue(LeavesBlock.PERSISTENT)) {
						return Set.of();
					}

					leaves++;
				} else if (near.getY() > base.getY() && state.isCollisionShapeFullBlock(level, near) && !state.is(BlockTags.SUBSTRATE_OVERWORLD)) {
					// Planks, stone, another kind of log: somebody lives here.
					return Set.of();
				}
			}
		}

		return leaves >= 6 && logs.size() >= 3 ? logs : Set.of();
	}

	/** Cuts the tree down and plants a new one. The wood is already in the books, so nothing drops. */
	public static void fell(ServerLevel level, BlockPos base) {
		BlockState log = level.getBlockState(base);
		Set<BlockPos> logs = tree(level, base);

		if (logs.isEmpty()) {
			return;
		}

		List<BlockPos> roots = new ArrayList<>();

		for (BlockPos pos : logs) {
			if (pos.getY() == base.getY() && level.getBlockState(pos.below()).is(BlockTags.SUBSTRATE_OVERWORLD)) {
				roots.add(pos);
			}

			level.levelEvent(2001, pos, Block.getId(log));
			level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}

		Identifier name = BuiltInRegistries.BLOCK.getKey(log.getBlock());
		BlockState sapling = BuiltInRegistries.BLOCK.getValue(name.withPath(path -> path.replace("stripped_", "").replace("_log", "_sapling"))).defaultBlockState();

		if (!sapling.isAir()) {
			roots.stream().filter(pos -> sapling.canSurvive(level, pos)).forEach(pos -> level.setBlockAndUpdate(pos, sapling));
		}
	}
}
