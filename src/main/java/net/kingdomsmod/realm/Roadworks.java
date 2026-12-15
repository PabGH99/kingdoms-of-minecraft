package net.kingdomsmod.realm;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.kingdomsmod.diplomacy.Road;
import net.kingdomsmod.travel.Route;
import net.kingdomsmod.world.Paving;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

/** Lays the blocks of the roads, piece by piece, where there are players to walk on them. */
public final class Roadworks {
	private static final double NEARBY = 144;
	private static final int CHUNKS_PER_PASS = 2;
	private static final double STEP = 0.5;
	/** Blocks between two lamps. */
	private static final int LAMPS = 40;

	private Roadworks() {
	}

	/** Tallest tree that gets cut down for a road. */
	private static final int TREE = 32;

	public static void tick(ServerLevel level) {
		KingdomsState state = KingdomsState.get(level.getServer());

		for (Road road : state.diplomacy().roads()) {
			if (road.built() <= 0) {
				continue;
			}

			Set<ChunkPos> open = new LinkedHashSet<>();

			for (double at = 0; at < Math.min(road.built(), road.route.length()); at += 6) {
				Route.Place place = road.route.after(at);
				ChunkPos chunk = new ChunkPos((int) Math.floor(place.x()) >> 4, (int) Math.floor(place.z()) >> 4);

				if (!road.laid.contains(chunk.pack()) && isReady(level, chunk)
						&& level.players().stream().anyMatch(player -> Math.hypot(player.getX() - place.x(), player.getZ() - place.z()) < NEARBY)) {
					open.add(chunk);
				}
			}

			for (ChunkPos chunk : open.stream().limit(CHUNKS_PER_PASS).toList()) {
				lay(level, state, road, chunk);
				state.setDirty();
			}
		}
	}

	private static boolean isReady(ServerLevel level, ChunkPos chunk) {
		return level.hasChunk(chunk.x(), chunk.z()) && level.hasChunk(chunk.x() - 1, chunk.z()) && level.hasChunk(chunk.x() + 1, chunk.z()) && level.hasChunk(chunk.x(), chunk.z() - 1)
				&& level.hasChunk(chunk.x(), chunk.z() + 1);
	}

	private static void lay(ServerLevel level, KingdomsState state, Road road, ChunkPos chunk) {
		double built = Math.min(road.built(), road.route.length());
		List<Settlement> towns = state.settlements().stream().filter(town -> town.site.center().closerThan(chunk.getMiddleBlockPosition(town.site.center().getY()), 260)).toList();
		RandomSource random = RandomSource.create(chunk.pack());
		boolean complete = true;

		for (double at = 0; at <= road.route.length(); at += STEP) {
			Route.Place place = road.route.after(at);

			if ((int) Math.floor(place.x()) >> 4 != chunk.x() || (int) Math.floor(place.z()) >> 4 != chunk.z()) {
				continue;
			}

			if (at > built) {
				complete = false;
				break;
			}

			for (int side = -1; side <= 1; side++) {
				pave(level, towns, place.x() - place.dz() * side, place.z() + place.dx() * side, side != 0 && random.nextInt(5) == 0, random);
			}

			if (at % LAMPS == 0 && at > LAMPS / 2.0) {
				light(level, towns, place);
			}
		}

		if (complete) {
			road.laid.add(chunk.pack());
		}
	}

	/** Streets inside the towns are somebody else's business. */
	private static boolean isInTown(List<Settlement> towns, BlockPos pos) {
		return towns.stream().anyMatch(town -> town.covers(pos));
	}

	private static @Nullable Settlement nearest(List<Settlement> towns, BlockPos pos) {
		return towns.stream().min(Comparator.comparingDouble(town -> town.site.center().distSqr(pos))).orElse(null);
	}

	private static BlockPos surface(ServerLevel level, double x, double z) {
		return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(x, 0, z)).below();
	}

	private static boolean isGround(BlockState state) {
		return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM) || state.is(Blocks.GRAVEL) || state.is(Blocks.SNOW_BLOCK)
				|| state.is(Blocks.MUD) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.TERRACOTTA);
	}

	/** Cuts down the tree that stands in the way, if it is one, and what hangs low over the road. Returns the ground. */
	private static BlockPos fell(ServerLevel level, BlockPos top) {
		BlockPos ground = top;

		while (top.getY() - ground.getY() < TREE && isTree(level.getBlockState(ground))) {
			ground = ground.below();

			while (top.getY() - ground.getY() < TREE && (level.getBlockState(ground).isAir() || isLeaf(level.getBlockState(ground)))) {
				ground = ground.below();
			}
		}

		if (!ground.equals(top)) {
			// A house of logs has no living leaves around it.
			if (!isGround(level.getBlockState(ground)) || BlockPos.betweenClosedStream(top.offset(-2, -2, -2), top.offset(2, 2, 2)).noneMatch(pos -> isLeaf(level.getBlockState(pos)) || isCap(level.getBlockState(pos)))) {
				return top;
			}

			for (BlockPos pos : BlockPos.betweenClosed(ground.above(), top)) {
				// The cap of a giant mushroom may stay where it is, high up.
				if (isTree(level.getBlockState(pos)) && (!isCap(level.getBlockState(pos)) || pos.getY() - ground.getY() < 5)) {
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				}
			}
		}

		for (int i = 1; i <= 4; i++) {
			if (isLeaf(level.getBlockState(ground.above(i)))) {
				level.setBlock(ground.above(i), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
		}

		return ground;
	}

	private static boolean isLeaf(BlockState state) {
		return state.is(BlockTags.LEAVES) && !state.getValueOrElse(LeavesBlock.PERSISTENT, false);
	}

	private static boolean isCap(BlockState state) {
		return state.is(Blocks.RED_MUSHROOM_BLOCK) || state.is(Blocks.BROWN_MUSHROOM_BLOCK);
	}

	private static boolean isTree(BlockState state) {
		return state.is(BlockTags.LOGS) || state.is(Blocks.MUSHROOM_STEM) || isCap(state);
	}

	private static void pave(ServerLevel level, List<Settlement> towns, double x, double z, boolean rough, RandomSource random) {
		BlockPos pos = surface(level, x, z);

		if (isInTown(towns, pos)) {
			return;
		}

		pos = fell(level, pos);
		BlockState ground = level.getBlockState(pos);

		if (level.getFluidState(pos).is(FluidTags.WATER) && !ground.is(Blocks.SPRUCE_PLANKS)) {
			// A low bridge, level with the banks.
			level.setBlock(pos, Blocks.SPRUCE_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
			return;
		}

		if (!isGround(ground)) {
			return;
		}

		BlockPos above = pos.above();

		if (!level.getBlockState(above).isAir()) {
			if (!level.getBlockState(above).canBeReplaced()) {
				return;
			}

			level.setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}

		if (!rough) {
			Settlement near = nearest(towns, pos);
			BlockState paved = near == null ? null : Paving.country(near.culture, (int) (110 - Math.sqrt(near.site.center().distSqr(pos)) * 0.6), pos);

			if (paved != null && !(paved.getBlock() instanceof FallingBlock)) {
				level.setBlock(pos, paved, Block.UPDATE_ALL);
				return;
			}

			boolean soft = ground.is(BlockTags.DIRT) || ground.is(Blocks.GRASS_BLOCK);
			level.setBlock(pos, (soft && random.nextInt(6) != 0 ? Blocks.DIRT_PATH : random.nextInt(3) == 0 ? Blocks.COBBLESTONE : Blocks.GRAVEL).defaultBlockState(), Block.UPDATE_ALL);

			// Gravel would fall into a cave below.
			if (level.getBlockState(pos).is(Blocks.GRAVEL) && level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) {
				level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
	}

	/** A lamp like those in the nearest town; a plain lantern on a pole far from all of them or where there is little room. */
	private static void light(ServerLevel level, List<Settlement> towns, Route.Place place) {
		BlockPos foot = surface(level, place.x() - place.dz() * 2.6, place.z() + place.dx() * 2.6).above();

		if (isInTown(towns, foot) || !isGround(level.getBlockState(foot.below())) || !level.getBlockState(foot).canBeReplaced() || !level.getFluidState(foot).isEmpty()) {
			return;
		}

		Settlement near = nearest(towns, foot);

		if (near != null && Paving.lamp(level, foot.below(), Direction.getApproximateNearest(place.dz(), 0, -place.dx()), near.culture, near.heraldry)) {
			return;
		}

		if (level.getBlockState(foot.above()).canBeReplaced() && level.getBlockState(foot.above(2)).canBeReplaced()) {
			level.setBlock(foot, Blocks.SPRUCE_FENCE.defaultBlockState(), Block.UPDATE_ALL);
			level.setBlock(foot.above(), Blocks.SPRUCE_FENCE.defaultBlockState(), Block.UPDATE_ALL);
			level.setBlock(foot.above(2), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false), Block.UPDATE_ALL);
		}
	}
}
