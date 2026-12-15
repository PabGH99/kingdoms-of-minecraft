package net.kingdomsmod.world;

import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.ModContent;
import net.kingdomsmod.block.ThroneBlock;
import net.kingdomsmod.heraldry.Heraldry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;

/**
 * What all castle designs share: measures, masonry, plants, lamps, the throne and the strongroom.
 *
 * <p>One instance lives for one drawing of one chunk, so unlike a piece it may keep state.
 */
abstract class CastleArt {
	static final BlockState AIR = Blocks.AIR.defaultBlockState();
	/** Put behind windows that nobody can look through, so that they shine at night. */
	static final BlockState GLOW = Blocks.SHROOMLIGHT.defaultBlockState();
	static final BlockState WATER = Blocks.WATER.defaultBlockState();
	static final BlockState CHAIN = Palette.block("iron_chain").defaultBlockState();

	final KingdomPiece piece;
	final KingdomPiece.Canvas c;
	final Palette p;
	final Heraldry heraldry;
	final int level;

	final int width;
	final int depth;
	final int mid;
	final int hallWest;
	final int hallEast;
	final int hallSouth;
	final int hallNorth;
	final int eaves;
	final int throneWall;
	final int dais;
	final boolean strongroom;

	CastleArt(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, CastleDesign.Frame frame, int level) {
		this.piece = piece;
		this.c = canvas;
		this.p = palette;
		this.heraldry = piece.heraldry();
		this.level = level;
		this.width = frame.width();
		this.depth = frame.depth();
		this.mid = frame.mid();
		this.hallWest = frame.west();
		this.hallEast = width - 1 - frame.west();
		this.hallSouth = frame.south();
		this.hallNorth = frame.north();
		this.eaves = frame.eaves();
		this.throneWall = frame.throneWall();
		this.dais = frame.dais();
		this.strongroom = frame.treasury() > 0;
	}

	abstract void draw();

	// --- measures -------------------------------------------------------------------------------

	/** Distance from the edge of the plot. */
	final int ring(int x, int z) {
		return Math.min(Math.min(x, width - 1 - x), Math.min(z, depth - 1 - z));
	}

	/** A number from 0 to 99 that is always the same for the same place. */
	static int roll(int x, int y, int z) {
		long hash = x * 341873128712L ^ z * 132897987541L ^ y * 42317861L;
		hash = (hash ^ hash >>> 29) * 0xBF58476D1CE4E5B9L;
		return (int) Math.floorMod(hash ^ hash >>> 32, 100L);
	}

	/** Way from a cell around a centre back to that centre. Local north is the high z side. */
	static Direction inward(int dx, int dz) {
		if (Math.abs(dx) >= Math.abs(dz)) {
			return dx < 0 ? Direction.EAST : Direction.WEST;
		}

		return dz < 0 ? Direction.NORTH : Direction.SOUTH;
	}

	static boolean inside(int dx, int dz, double radius) {
		return dx * dx + dz * dz <= (radius + 0.4) * (radius + 0.4);
	}

	static boolean edge(int dx, int dz, double radius) {
		return inside(dx, dz, radius) && !(inside(dx + 1, dz, radius) && inside(dx - 1, dz, radius) && inside(dx, dz + 1, radius) && inside(dx, dz - 1, radius));
	}

	/** Cells of the next larger circle that touch this one. */
	static boolean collar(int dx, int dz, int radius) {
		return inside(dx, dz, radius + 1) && !inside(dx, dz, radius);
	}

	// --- ground ---------------------------------------------------------------------------------

	/** Takes away whatever hill or plant stood on a column. */
	final void clearColumn(int x, int z) {
		for (int y = Math.max(4, c.surface(x, z) - piece.getBoundingBox().minY() + 1); y > 0; y--) {
			c.set(x, y, z, AIR);
		}
	}

	final BlockState leaves(int x, int z) {
		return (roll(x, 6, z) < 35 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
	}

	static BlockState foliage(Block block) {
		return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
	}

	// --- masonry --------------------------------------------------------------------------------

	/** Old, worn stone near the ground, clean masonry higher up. */
	void stone(int x, int y, int z) {
		if (y <= 2) {
			c.set(x, y, z, p.rampart.at(x, y, z, 0.6));
		} else if (roll(x, y, z) < 70 - y * 4) {
			c.set(x, y, z, p.rampart.at(x, y, z, 0.35));
		} else {
			c.set(x, y, z, p.wall);
		}
	}

	final void stone(int x0, int y0, int z0, int x1, int y1, int z1) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				if (c.covers(x, z)) {
					for (int y = y0; y <= y1; y++) {
						stone(x, y, z);
					}
				}
			}
		}
	}

	final void ladder(int x, int bottom, int top, int z, Direction facing) {
		c.fill(x, bottom, z, x, top, z, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, facing));
	}

	final void opening(int x, int y, int z) {
		c.fill(x, y, z, x, y + 1, z, AIR);
	}

	// --- furniture ------------------------------------------------------------------------------

	/** Carpet from the door to the steps of the throne. */
	final void runner(int fromZ) {
		BlockState carpet = Blocks.CARPET.pick(heraldry.field()).defaultBlockState();
		BlockState border = Blocks.CARPET.pick(heraldry.charge()).defaultBlockState();
		int half = level >= 2 ? 1 : 0;

		for (int z = fromZ; z < throneWall - 3 - dais; z++) {
			c.fill(mid - half, 1, z, mid + half, 1, z, carpet);

			if (half > 0) {
				c.set(mid - half - 1, 1, z, border);
				c.set(mid + half + 1, 1, z, border);
			}
		}
	}

	/** Half the width of the dais. */
	final int daisHalf() {
		return level >= 3 ? 4 : level == 2 ? 3 : 2;
	}

	/** The dais with its steps and the throne on it. */
	final void throne(BlockState block) {
		int half = daisHalf();

		for (int step = 1; step <= dais; step++) {
			int front = throneWall - 3 - (dais - step);
			c.fill(mid - half, step, front + 1, mid + half, step, throneWall - 1, block);
			c.fill(mid - half, step, front, mid + half, step, front, p.stairs(Direction.NORTH, false));
		}

		c.fill(mid - half, dais + 1, throneWall - 3, mid + half, dais + 3, throneWall - 1, AIR);
		c.fill(mid - 1, dais + 1, throneWall - 3, mid + 1, dais + 1, throneWall - 1, Blocks.CARPET.pick(heraldry.field()).defaultBlockState());
		c.set(mid, dais + 1, throneWall - 2, ModContent.THRONE.defaultBlockState().setValue(ThroneBlock.FACING, Direction.SOUTH));

		for (int side = -1; side <= 1; side += 2) {
			c.set(mid + side * half, dais + 1, throneWall - 3, p.post);
			c.set(mid + side * half, dais + 2, throneWall - 3, p.light);
		}

		if (!strongroom) {
			chest(mid - half, 1, throneWall - 4 - dais, Direction.EAST);
		}
	}

	/** Tall hanging in the colours of the house on the wall behind the throne. */
	final void hanging(int top) {
		int half = daisHalf() - 1;
		BlockState field = Blocks.WOOL.pick(heraldry.field()).defaultBlockState();
		BlockState border = Blocks.WOOL.pick(heraldry.charge()).defaultBlockState();

		// Only where there is a room behind it: wool has no business on an outer wall.
		if (strongroom) {
			for (int dx = -half; dx <= half; dx++) {
				for (int y = dais + 1; y <= top; y++) {
					c.set(mid + dx, y, throneWall, Math.abs(dx) == half || y == top ? border : field);
				}
			}
		}

		for (int side = -1; side <= 1; side += 2) {
			c.banner(mid + side * Math.min(2, half), Math.min(dais + 6, eaves - 1), throneWall - 1, Direction.SOUTH);
		}
	}

	/**
	 * Strongroom behind the throne, entered through a side door, with a lit store above it.
	 *
	 * @param x0,x1 free space between its side walls
	 */
	final void treasury(int x0, int x1) {
		int rear = hallNorth - 1;
		c.fill(x0, 5, throneWall + 1, x1, 5, rear, p.floor);
		c.door(mid + daisHalf() + 1, 1, throneWall, p.door(), Direction.NORTH, DoorHingeSide.LEFT);
		chest(mid, 1, rear, Direction.SOUTH);
		chest(mid - 2, 1, rear, Direction.SOUTH);

		for (int i = 0; i < level - 1; i++) {
			c.set(mid + 2 + i, 1, rear, Blocks.GOLD_BLOCK.defaultBlockState());
		}

		BlockState barrel = barrel();

		// Never on top of a chest: the narrow rooms only have space for some of them.
		if (x0 < mid - 2) {
			c.fill(x0, 1, rear, x0, 2, rear, barrel);
		}

		if (x0 + 1 < mid - 2) {
			c.set(x0 + 1, 1, rear, barrel);
		}

		c.set(x0, 1, throneWall + 1, p.light);
		c.set(mid, 4, throneWall + 2, p.hangingLight());

		for (int x = x0 + 1; x < x1; x += 4) {
			c.set(x, 6, throneWall + 2, p.light);
		}
	}

	static BlockState barrel() {
		return Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);
	}

	final void chest(int x, int y, int z, Direction facing) {
		c.set(x, y, z, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing));

		if (c.covers(x, z)) {
			RandomizableContainer.setBlockEntityLootTable(c.level, c.level.getRandom(), piece.worldPos(x, y, z),
					ResourceKey.create(Registries.LOOT_TABLE, Kingdoms.id("chests/treasury_" + level)));
		}
	}

	/** Tables with a bench on the side of the wall. */
	final void tables(int x0, int x1, int from, int to) {
		for (int x : new int[] {x0, x1}) {
			int wall = x < mid ? -1 : 1;

			for (int z = from; z <= to; z++) {
				if (z == (from + to) / 2) {
					continue;
				}

				c.set(x, 1, z, p.woodSlabTop());
				c.set(x + wall, 1, z, p.woodStairs(wall < 0 ? Direction.WEST : Direction.EAST, false));

				if ((z - from) % 4 == 2) {
					c.set(x, 2, z, p.light);
				}
			}
		}
	}

	/** Stone foot, wooden mast and two lanterns hanging from the crossbar. */
	final void lampPost(int x, int z) {
		c.set(x, 1, z, p.post);
		c.fill(x, 2, z, x, 3, z, p.fence);
		c.set(x, 4, z, p.pillar(Direction.Axis.Y));
		c.set(x, 5, z, p.slab());

		for (int dx = -1; dx <= 1; dx += 2) {
			c.set(x + dx, 4, z, p.fence);
			c.set(x + dx, 3, z, p.hangingLight());
		}
	}

	static BlockState rod() {
		return Blocks.LIGHTNING_ROD.weathering().unaffected().defaultBlockState();
	}

	static BlockPos entrance(CastleDesign.Frame frame) {
		return new BlockPos(frame.mid(), 1, -1);
	}
}
