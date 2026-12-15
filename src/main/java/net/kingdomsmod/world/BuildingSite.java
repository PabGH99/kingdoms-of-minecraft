package net.kingdomsmod.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import net.kingdomsmod.build.Plot;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.work.Atlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Finds free, natural ground for a new building in a town that already stands. Anything that looks
 * made by somebody, villager or player, is left alone.
 */
public final class BuildingSite {
	/** How far from the centre a town may spread. */
	private static final int REACH = 104;
	/** Where the land is cramped the great works stand outside. */
	private static final int FAR_REACH = 152;
	private static final int SHORE_REACH = 150;
	/** A pier needs this much water in front of it, and the sea no further than this. */
	private static final int SEA_ROOM = 24;
	private static final int OPEN_SEA = 120;
	/** Nobody wants to leave the castle and walk into a wall. */
	private static final int APPROACH = 8;

	/** Differences in height to put up with: level ground if there is any, a hillside otherwise. */
	private static final int[] SLOPES = {3, 6, 9};
	/** The greatest buildings may dig themselves in a bit deeper. */
	private static final int[] GREAT_SLOPES = {4, 8, 12};
	private static final int GREAT = 300;
	/** Out in the country people are less fussy, and look around less. */
	private static final int[] ROUGH_SLOPES = {2, 4, 7, 11, 16};
	private static final int WILDS = 84;

	/** Climbing is worse than walking: what lies higher or lower than this counts as further away. */
	private static final int CLIMB = 6;
	private static final double STEEP = 3;
	/** Nobody carries his shopping that far up from outside the town. */
	private static final double CLIFF = 24 * STEEP;

	private static final int TALLEST_TREE = 32;

	/** Free ground kept around a building. */
	private static final int MARGIN = 2;

	private record Candidate(int minX, int minZ, int sizeX, int sizeZ, Direction orientation, double distance) {
	}

	private BuildingSite() {
	}

	/** Builds the settlement's warehouse if there is room for it somewhere. */
	public static @Nullable StorehousePiece raiseStorehouse(ServerLevel level, Settlement settlement) {
		Plot plot = find(level, settlement, StorehousePiece.WIDTH, StorehousePiece.DEPTH, List.of());

		if (plot == null) {
			return null;
		}

		StorehousePiece piece = new StorehousePiece(plot.x(), plot.y(), plot.z(), Direction.from2DDataValue(plot.facing()), settlement.culture, settlement.heraldry);
		piece.raise(level);
		return piece;
	}

	/**
	 * Nearest suitable plot to the town centre, with its front turned toward it. Town ground comes first, then the land around.
	 *
	 * @param taken plots promised to somebody else
	 */
	public static @Nullable Plot find(ServerLevel level, Settlement settlement, int width, int depth, List<BoundingBox> taken) {
		Plot near = find(level, settlement, width, depth, taken, 0, REACH, 2);
		return near != null ? near : find(level, settlement, width, depth, taken, REACH, FAR_REACH, 4);
	}

	/** @param from nothing closer than this, along both axes */
	private static @Nullable Plot find(ServerLevel level, Settlement settlement, int width, int depth, List<BoundingBox> taken, int from, int reach, int step) {
		BlockPos center = settlement.site.center();
		BoundingBox area = settlement.site.area();
		List<Candidate> candidates = new ArrayList<>();

		for (int dx = -reach; dx <= reach; dx += step) {
			for (int dz = -reach; dz <= reach; dz += step) {
				if (Math.max(Math.abs(dx), Math.abs(dz)) < from) {
					continue;
				}

				boolean alongZ = Math.abs(dz) >= Math.abs(dx);
				Direction orientation = alongZ ? dz > 0 ? Direction.SOUTH : Direction.NORTH : dx > 0 ? Direction.EAST : Direction.WEST;
				int sizeX = alongZ ? width : depth;
				int sizeZ = alongZ ? depth : width;
				int minX = center.getX() + dx - sizeX / 2;
				int minZ = center.getZ() + dz - sizeZ / 2;

				boolean inTown = minX > area.minX() + 8 && minZ > area.minZ() + 8 && minX + sizeX < area.maxX() - 8 && minZ + sizeZ < area.maxZ() - 8;
				// On the edge there may be walls: rather a bit further out than right under them.
				boolean outside = minX > area.maxX() || minZ > area.maxZ() || minX + sizeX < area.minX() || minZ + sizeZ < area.minZ();

				double climb = climb(level, center, minX + sizeX / 2, minZ + sizeZ / 2);

				if ((inTown || outside) && (from == 0 || climb <= CLIFF) && isFree(settlement, taken, minX, minZ, sizeX, sizeZ)) {
					candidates.add(new Candidate(minX, minZ, sizeX, sizeZ, orientation, Math.hypot(dx, dz) + climb + (inTown ? 0 : 1000)));
				}
			}
		}

		candidates.sort(Comparator.comparingDouble(Candidate::distance));

		for (int slope : width * depth > GREAT ? GREAT_SLOPES : SLOPES) {
			for (Candidate candidate : candidates) {
				int ground = survey(level, candidate, slope);

				if (ground != Integer.MIN_VALUE) {
					return new Plot(candidate.minX, ground, candidate.minZ, candidate.orientation.get2DDataValue());
				}
			}
		}

		return null;
	}

	private static double climb(ServerLevel level, BlockPos center, int x, int z) {
		return level.hasChunk(x >> 4, z >> 4) ? STEEP * Math.max(0, Math.abs(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - center.getY()) - CLIMB) : 0;
	}

	/** Level ground in open country, as close to a place as possible. */
	public static @Nullable Plot findNear(ServerLevel level, BlockPos place, int width, int depth) {
		List<Candidate> candidates = new ArrayList<>();

		for (int dx = -WILDS; dx <= WILDS; dx += 3) {
			for (int dz = -WILDS; dz <= WILDS; dz += 3) {
				Direction orientation = Direction.from2DDataValue(Math.floorMod(dx * 31 + dz * 17, 4));
				boolean alongZ = orientation.getAxis() == Direction.Axis.Z;
				int sizeX = alongZ ? width : depth;
				int sizeZ = alongZ ? depth : width;
				candidates.add(new Candidate(place.getX() + dx - sizeX / 2, place.getZ() + dz - sizeZ / 2, sizeX, sizeZ, orientation, Math.hypot(dx, dz)));
			}
		}

		candidates.sort(Comparator.comparingDouble(Candidate::distance));

		for (int slope : ROUGH_SLOPES) {
			for (Candidate candidate : candidates) {
				// Among rivers and cliffs a footing in the water is better than nothing.
				int ground = survey(level, candidate, slope, slope == ROUGH_SLOPES[ROUGH_SLOPES.length - 1]);

				if (ground != Integer.MIN_VALUE) {
					return new Plot(candidate.minX, ground, candidate.minZ, candidate.orientation.get2DDataValue());
				}
			}
		}

		return null;
	}

	/** A stretch of shore where a harbour fits: its front on land, its pier in the water. The nearest to the town, turned whichever way the sea is. */
	public static @Nullable Plot findShore(ServerLevel level, Settlement settlement, int width, int depth, List<BoundingBox> taken) {
		BlockPos center = settlement.site.center();
		List<Candidate> candidates = new ArrayList<>();

		for (int dx = -SHORE_REACH; dx <= SHORE_REACH; dx += 3) {
			for (int dz = -SHORE_REACH; dz <= SHORE_REACH; dz += 3) {
				for (Direction orientation : Direction.Plane.HORIZONTAL) {
					boolean alongZ = orientation.getAxis() == Direction.Axis.Z;
					int sizeX = alongZ ? width : depth;
					int sizeZ = alongZ ? depth : width;
					int minX = center.getX() + dx;
					int minZ = center.getZ() + dz;

					if (isFree(settlement, taken, minX, minZ, sizeX, sizeZ)) {
						candidates.add(new Candidate(minX, minZ, sizeX, sizeZ, orientation, Math.hypot(dx + sizeX / 2.0, dz + sizeZ / 2.0)));
					}
				}
			}
		}

		candidates.sort(Comparator.comparingDouble(Candidate::distance));
		int sea = level.getSeaLevel();

		for (Candidate candidate : candidates) {
			if (isShore(level, candidate, sea) && isOpen(level, candidate, sea)) {
				return new Plot(candidate.minX, sea, candidate.minZ, candidate.orientation.get2DDataValue());
			}
		}

		return null;
	}

	/** Looks at a few places only: land under the front, deep enough water under the pier. */
	private static boolean isShore(ServerLevel level, Candidate plot, int sea) {
		Direction out = plot.orientation;
		boolean alongZ = out.getAxis() == Direction.Axis.Z;
		int depth = alongZ ? plot.sizeZ : plot.sizeX;
		int width = alongZ ? plot.sizeX : plot.sizeZ;

		for (int row : new int[] {depth - 1, depth - 5, 0, 2}) {
			for (int side : new int[] {0, width / 2, width - 1}) {
				int x = alongZ ? plot.minX + side : out == Direction.EAST ? plot.minX + row : plot.minX + plot.sizeX - 1 - row;
				int z = alongZ ? out == Direction.SOUTH ? plot.minZ + row : plot.minZ + plot.sizeZ - 1 - row : plot.minZ + side;

				if (!level.hasChunk(x >> 4, z >> 4)) {
					return false;
				}

				BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);

				if (row > 4 ? top.getY() != sea - 1 || !level.getFluidState(top).is(FluidTags.WATER) || !level.getFluidState(top.below()).is(FluidTags.WATER)
						: top.getY() < sea - 1 || top.getY() > sea + 2 || !isNatural(level.getBlockState(top))) {
					return false;
				}
			}
		}

		return true;
	}

	/** Whether a ship leaving the pier gets to the sea: a pond will not do. */
	private static boolean isOpen(ServerLevel level, Candidate plot, int sea) {
		Direction out = plot.orientation;
		int depth = out.getAxis() == Direction.Axis.Z ? plot.sizeZ : plot.sizeX;
		BlockPos middle = new BlockPos(plot.minX + plot.sizeX / 2, sea - 1, plot.minZ + plot.sizeZ / 2);

		for (int way = depth / 2 + 2; way <= OPEN_SEA; way += 4) {
			BlockPos pos = middle.relative(out, way);

			// What nobody has seen yet is taken to be what the biome promises.
			if (level.hasChunkAt(pos) && (level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) > sea + 1 || !level.getFluidState(pos).is(FluidTags.WATER))) {
				return false;
			}

			if (way > SEA_ROOM && Atlas.isSea(pos)) {
				return true;
			}
		}

		return false;
	}

	private static boolean isFree(Settlement settlement, List<BoundingBox> taken, int minX, int minZ, int sizeX, int sizeZ) {
		BoundingBox ground = new BoundingBox(minX, -64, minZ, minX + sizeX - 1, 320, minZ + sizeZ - 1);
		List<BlockPos> doors = new ArrayList<>(settlement.site.gates().stream().map(BoundingBox::getCenter).toList());
		settlement.site.palace().ifPresent(palace -> doors.add(palace.entrance()));

		if (settlement.storehouse != null) {
			doors.add(settlement.storehouse.desk());
		}

		return taken.stream().noneMatch(box -> ground.inflatedBy(MARGIN).intersects(box)) && doors.stream().noneMatch(door -> ground.inflatedBy(APPROACH).isInside(door));
	}

	/** Height to build at, or MIN_VALUE if something is in the way. */
	private static int survey(ServerLevel level, Candidate plot, int maxSlope) {
		return survey(level, plot, maxSlope, false);
	}

	private static int survey(ServerLevel level, Candidate plot, int maxSlope, boolean wet) {
		int[] heights = new int[(plot.sizeX + 2 * MARGIN) * (plot.sizeZ + 2 * MARGIN)];
		int count = 0;
		int low = Integer.MAX_VALUE;
		int high = Integer.MIN_VALUE;

		for (int x = plot.minX - MARGIN; x < plot.minX + plot.sizeX + MARGIN; x++) {
			for (int z = plot.minZ - MARGIN; z < plot.minZ + plot.sizeZ + MARGIN; z++) {
				if (!level.hasChunk(x >> 4, z >> 4)) {
					return Integer.MIN_VALUE;
				}

				int y = ground(level, x, z);
				low = Math.min(low, y);
				high = Math.max(high, y);

				BlockState top = level.getBlockState(new BlockPos(x, y, z));

				if (high - low > maxSlope || !isNatural(top) && !(wet && (top.is(Blocks.WATER) || top.is(BlockTags.ICE)))) {
					return Integer.MIN_VALUE;
				}

				heights[count++] = y;
			}
		}

		AABB space = new AABB(plot.minX - 2, low - 2, plot.minZ - 2, plot.minX + plot.sizeX + 2, high + 12, plot.minZ + plot.sizeZ + 2);

		// Nobody likes a wall through the head, sheep included.
		if (!level.getEntitiesOfClass(LivingEntity.class, space).isEmpty()) {
			return Integer.MIN_VALUE;
		}

		Arrays.sort(heights);
		return heights[heights.length / 2];
	}

	/** The ground of a column, below the tree if there is one. Trees can be felled, log cabins cannot. */
	private static int ground(ServerLevel level, int x, int z) {
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);

		if (!isTrunk(level, pos)) {
			return y;
		}

		for (int down = 0; down < TALLEST_TREE; down++) {
			BlockState state = level.getBlockState(pos.setY(y - down));

			if (!state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && !state.canBeReplaced()) {
				return y - down;
			}
		}

		return y;
	}

	/** Whether a log is part of a tree that has grown: nobody puts up leaves that would wither. */
	public static boolean isTrunk(ServerLevel level, BlockPos pos) {
		if (!level.getBlockState(pos).is(BlockTags.LOGS)) {
			return false;
		}

		for (int up = 0; up < TALLEST_TREE; up++) {
			BlockPos at = pos.above(up);

			if (up > 0 && !level.getBlockState(at).is(BlockTags.LOGS)) {
				return withers(level.getBlockState(at));
			}

			for (Direction side : Direction.Plane.HORIZONTAL) {
				if (withers(level.getBlockState(at.relative(side)))) {
					return true;
				}
			}
		}

		return false;
	}

	private static boolean withers(BlockState state) {
		return state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT);
	}

	static boolean isNatural(BlockState state) {
		return state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SNOW)
				|| state.is(BlockTags.TERRACOTTA) || state.is(Blocks.GRAVEL);
	}
}
