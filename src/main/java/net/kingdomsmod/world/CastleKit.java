package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;

/** Building parts that several castle designs put together in their own way: halls, towers, roofs, walls, trees. */
abstract class CastleKit extends CastleArt {
	/** Decides which block goes where in a wall. */
	interface Skin {
		void put(int x, int y, int z);
	}

	/** Large enough for a court with a wall around it. */
	final boolean court;
	final boolean great;
	/** Middle of the hall, front to back. */
	final int heart;

	CastleKit(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, CastleDesign.Frame frame, int level) {
		super(piece, canvas, palette, frame, level);
		this.court = level >= 2;
		this.great = level >= 3;
		this.heart = (hallSouth + hallNorth) / 2;
	}

	final Skin plain(BlockState state) {
		return (x, y, z) -> c.set(x, y, z, state);
	}

	// --- ground ---------------------------------------------------------------------------------

	/** Clears the plot and lays the soil, with a way from the gate to the door. */
	final void ground(int way, Block... soil) {
		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				if (c.covers(x, z)) {
					clearColumn(x, z);

					if (Math.abs(x - mid) <= way && z < hallSouth) {
						c.set(x, 0, z, p.road.at(x, 0, z, 0.5));
					} else {
						c.set(x, 0, z, soil[roll(x, 3, z) * soil.length / 100].defaultBlockState());
					}

					c.footing(x, -1, z, p.plinth);
				}
			}
		}
	}

	/** Water one or two blocks deep inside a stone rim. */
	final void pool(int x0, int z0, int x1, int z1, BlockState rim) {
		c.fill(x0 - 1, 0, z0 - 1, x1 + 1, 0, z1 + 1, rim);
		c.fill(x0, -1, z0, x1, -1, z1, p.floorInlay);
		c.fill(x0, 0, z0, x1, 0, z1, WATER);
	}

	// --- the hall -------------------------------------------------------------------------------

	/** Floor, walls with posts and windows, and a ceiling. The wall behind the throne as well. */
	final void shell(Skin wall, BlockState post, int bay, boolean windows) {
		for (int x = hallWest; x <= hallEast; x++) {
			for (int z = hallSouth; z <= hallNorth; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				boolean side = x == hallWest || x == hallEast;
				boolean end = z == hallSouth || z == hallNorth;
				boolean border = x == hallWest + 1 || x == hallEast - 1 || z == hallSouth + 1 || z == hallNorth - 1;
				c.set(x, 0, z, border ? p.floorInlay : p.floor);
				c.footing(x, -1, z, p.plinth);

				if (!side && !end) {
					c.fill(x, 1, z, x, eaves, z, AIR);
					c.set(x, eaves + 1, z, p.planks);

					if (strongroom && z == throneWall) {
						for (int y = 1; y <= eaves; y++) {
							wall.put(x, y, z);
						}
					}

					continue;
				}

				int along = side ? z - hallSouth : Math.abs(x - mid);

				for (int y = 1; y <= eaves; y++) {
					wall.put(x, y, z);
				}

				if (side && end || along % bay == 0 && along > 0) {
					c.fill(x, 1, z, x, eaves, z, post);
				} else if (windows && along % bay == bay / 2 && (side || along > 3)) {
					c.fill(x, 3, z, x, eaves - 2, z, p.glass);
				}

				c.set(x, eaves + 1, z, p.trim);
			}
		}
	}

	/** Way into the hall. Small houses have a door, the others a tall opening. */
	final void portal(BlockState frame) {
		int half = great ? 2 : court ? 1 : 0;
		int high = great ? 5 : court ? 4 : 2;
		c.fill(mid - half - 1, 1, hallSouth, mid + half + 1, high + 1, hallSouth, frame);
		c.fill(mid - half, 1, hallSouth, mid + half, high, hallSouth, AIR);

		if (half == 0) {
			c.door(mid, 1, hallSouth, p.door(), Direction.NORTH, DoorHingeSide.LEFT);
		} else {
			c.set(mid - half, high, hallSouth, p.stairs(Direction.WEST, true));
			c.set(mid + half, high, hallSouth, p.stairs(Direction.EAST, true));
		}
	}

	/** Throne, carpet, tables, columns and lights. */
	final void furnish(BlockState steps, BlockState column) {
		runner(hallSouth + 1);
		int half = daisHalf();

		for (int z = hallSouth + 4; z < throneWall - 3; z += 4) {
			c.fill(hallWest + 1, eaves, z, hallEast - 1, eaves, z, p.pillar(Direction.Axis.X));
			c.hangingLight(mid, eaves - 1, Math.max(3, eaves - 3), z, p);

			if (court) {
				for (int side = -1; side <= 1; side += 2) {
					int x = mid + side * half;
					c.fill(x, 1, z, x, eaves, z, column);
					c.set(x - side, eaves - 1, z, p.woodStairs(side < 0 ? Direction.WEST : Direction.EAST, true));
					c.banner(x - side, 4, z, side < 0 ? Direction.EAST : Direction.WEST);
				}
			}
		}

		if (court) {
			tables(hallWest + 2, hallEast - 2, hallSouth + 2, throneWall - 6);
		} else {
			for (int z = throneWall - 8; z < throneWall - 4; z++) {
				c.set(hallWest + 1, 1, z, p.woodStairs(Direction.WEST, false));
				c.set(hallEast - 1, 1, z, p.woodStairs(Direction.EAST, false));
			}
		}

		throne(steps);
		hanging(Math.min(eaves - 1, dais + 7));

		if (strongroom) {
			treasury(hallWest + 1, hallEast - 1);
		}
	}

	// --- roofs ----------------------------------------------------------------------------------

	/** Roof that slopes to all four sides. Returns the height of its ridge. */
	final int hip(int x0, int z0, int x1, int z1, int y, int rise, BlockMix filling) {
		int steps = Math.min(x1 - x0, z1 - z0) / 2;

		for (int s = 0; s <= steps; s++) {
			int top = y + rise * s + rise - 1;

			for (int x = x0 + s; x <= x1 - s; x++) {
				for (int z = z0 + s; z <= z1 - s; z++) {
					boolean west = x == x0 + s;
					boolean east = x == x1 - s;
					boolean south = z == z0 + s;
					boolean north = z == z1 - s;

					if (!west && !east && !south && !north) {
						continue;
					}

					for (int low = y + rise * s; low < top; low++) {
						c.set(x, low, z, filling.at(x, low, z));
					}

					if (s == steps) {
						c.set(x, top, z, p.roofSlab());
					} else if ((west || east) && (south || north)) {
						c.set(x, top, z, filling.at(x, top, z));
					} else {
						c.set(x, top, z, p.roofStairs(west ? Direction.EAST : east ? Direction.WEST : south ? Direction.NORTH : Direction.SOUTH));
					}
				}
			}
		}

		return y + rise * steps + rise - 1;
	}

	/** Round pointed roof whose tip may lean to one side. */
	final void cone(int cx, int cz, double radius, int base, int high, int lean, Skin skin) {
		for (int y = 0; y < high; y++) {
			double here = radius * Math.pow(1 - (double) y / high, 1.45);
			int shift = (int) Math.round(lean * Math.pow((double) y / high, 2));
			int reach = (int) Math.ceil(here);

			for (int dx = -reach; dx <= reach; dx++) {
				for (int dz = -reach; dz <= reach; dz++) {
					if (inside(dx, dz, here)) {
						skin.put(cx + dx + shift, base + y, cz + dz);
					}
				}
			}
		}
	}

	// --- towers and walls -----------------------------------------------------------------------

	/** Hollow round tower with floors, a ladder, and an opening to the south or north at its foot. */
	final void roundTower(int cx, int cz, int radius, int top, Skin skin, boolean south) {
		int in = south ? 1 : -1;

		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				int x = cx + dx;
				int z = cz + dz;

				if (!inside(dx, dz, radius) || !c.covers(x, z)) {
					continue;
				}

				c.footing(x, -1, z, p.plinth);
				c.set(x, 0, z, p.floorInlay);

				for (int y = 1; y <= top; y++) {
					if (!edge(dx, dz, radius)) {
						c.set(x, y, z, y == top || y % 6 == 0 ? p.planks : AIR);
					} else if ((dx == 0 || dz == 0) && (y % 6 == 3 || y % 6 == 4) && y < top - 1) {
						c.set(x, y, z, p.glass);
					} else {
						skin.put(x, y, z);
					}
				}
			}
		}

		for (int dx = -radius - 1; dx <= radius + 1; dx++) {
			for (int dz = -radius - 1; dz <= radius + 1; dz++) {
				if (collar(dx, dz, radius) && !(Math.abs(dx) <= 1 && dz * in < 0)) {
					c.footing(cx + dx, 0, cz + dz, p.plinth);
					c.set(cx + dx, 1, cz + dz, p.stairs(inward(dx, dz), false));
				}
			}
		}

		ladder(cx, 1, top, cz + in * (radius - 1), south ? Direction.SOUTH : Direction.NORTH);

		for (int y = 1; y < top; y++) {
			skin.put(cx, y, cz + in * radius);
		}

		opening(cx, 1, cz - in * radius);
		c.set(cx + 1, 1, cz, p.light);
	}

	/** Parapet that juts out around the top of a round tower. */
	final void crown(int cx, int cz, int radius, int y, Skin skin) {
		for (int dx = -radius - 1; dx <= radius + 1; dx++) {
			for (int dz = -radius - 1; dz <= radius + 1; dz++) {
				if (collar(dx, dz, radius)) {
					c.set(cx + dx, y - 1, cz + dz, p.stairs(inward(dx, dz), true));
					skin.put(cx + dx, y, cz + dz);

					if ((dx + dz & 1) == 0) {
						skin.put(cx + dx, y + 1, cz + dz);
						c.set(cx + dx, y + 2, cz + dz, p.slab());
					}
				}
			}
		}
	}

	final void squareTower(int cx, int cz, int half, int top, Skin skin, BlockState corner, boolean south) {
		for (int dx = -half; dx <= half; dx++) {
			for (int dz = -half; dz <= half; dz++) {
				int x = cx + dx;
				int z = cz + dz;

				if (!c.covers(x, z)) {
					continue;
				}

				boolean side = Math.abs(dx) == half;
				boolean end = Math.abs(dz) == half;
				c.footing(x, -1, z, p.plinth);
				c.set(x, 0, z, p.floorInlay);

				for (int y = 1; y <= top; y++) {
					if (side && end) {
						c.set(x, y, z, corner);
					} else if (!side && !end) {
						c.set(x, y, z, y == top || y % 6 == 0 ? p.planks : AIR);
					} else if ((dx == 0 || dz == 0) && (y % 6 == 3 || y % 6 == 4) && y < top - 1) {
						c.set(x, y, z, p.glass);
					} else {
						skin.put(x, y, z);
					}
				}
			}
		}

		int in = south ? 1 : -1;

		for (int y = 1; y < top; y++) {
			skin.put(cx, y, cz + in * half);
		}

		ladder(cx, 1, top, cz + in * (half - 1), south ? Direction.SOUTH : Direction.NORTH);
		opening(cx, 1, cz - in * half);
		c.set(cx + 1, 1, cz, p.light);
	}

	/** Wall around the plot with a walk behind its parapet and ladders up to it. */
	final void curtain(Skin skin, int high, int gap) {
		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				int ring = ring(x, z);

				if (ring > 1 || !c.covers(x, z) || z <= 1 && Math.abs(x - mid) <= gap) {
					continue;
				}

				for (int y = 0; y <= high - ring; y++) {
					skin.put(x, y, z);
				}
			}
		}

		ladder(2, 1, high - 1, hallSouth + 3, Direction.EAST);
		ladder(width - 3, 1, high - 1, hallSouth + 3, Direction.WEST);
	}

	// --- trees ----------------------------------------------------------------------------------

	/** Cloud of leaves, hollow when it is large. */
	final void crownOfLeaves(int cx, int cy, int cz, double radius, double high, Block... kinds) {
		int reach = (int) Math.ceil(radius);
		int tall = (int) Math.ceil(high);

		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				if (!c.covers(cx + dx, cz + dz)) {
					continue;
				}

				for (int dy = -tall; dy <= tall; dy++) {
					double far = (dx * dx + dz * dz) / (radius * radius) + dy * dy / (high * high);
					int roll = roll(cx + dx, cy + dy, cz + dz);

					// Flat below, like a real crown, and frayed at the edge.
					if (far <= 1 && (dy > -tall / 2.0 || high < 3) && (radius <= 4 || far > 0.5) && (far < 0.75 || roll >= 22)) {
						c.set(cx + dx, cy + dy, cz + dz, foliage(kinds[roll % kinds.length]));
					}
				}
			}
		}
	}

	final void tree(int x, int z, int high, double radius, BlockState wood, Block... kinds) {
		c.footing(x, 0, z, p.plinth);
		crownOfLeaves(x, high + 1, z, radius, Math.max(2, radius * 0.65), kinds);
		c.fill(x, 1, z, x, high + 1, z, wood);
	}

	/** Basin of embers on a stone foot. */
	final void brazier(int x, int z, int high) {
		stone(x, 1, z, x, high, z);
		c.set(x, high + 1, z, Blocks.CAMPFIRE.defaultBlockState());
	}

	// --- soft shapes ----------------------------------------------------------------------------

	/** What a roof is made of. */
	record Cover(BlockMix full, Block stairs, Block slab) {
	}

	/** Height of a surface over a column, or not a number where there is none. */
	interface Height {
		double at(int x, int z);
	}

	final Cover tiles(BlockState... old) {
		return new Cover(new BlockMix(p.roofBlock, old), p.roofStairs(Direction.NORTH).getBlock(), p.roofSlab().getBlock());
	}

	/**
	 * Lays a roof over any curved surface. Stairs and slabs take the edge off every step, and steep places
	 * are closed down to their lowest neighbour.
	 */
	final void drape(int x0, int z0, int x1, int z1, Height height, Cover cover) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				double here = halves(height.at(x, z));

				if (Double.isNaN(here)) {
					continue;
				}

				double west = beside(height, x - 1, z, here);
				double east = beside(height, x + 1, z, here);
				double south = beside(height, x, z - 1, here);
				double north = beside(height, x, z + 1, here);
				Direction up;

				if (Math.abs(east - west) >= Math.abs(north - south)) {
					up = east >= west ? Direction.EAST : Direction.WEST;
				} else {
					up = north >= south ? Direction.NORTH : Direction.SOUTH;
				}

				double above = up == Direction.EAST ? east : up == Direction.WEST ? west : up == Direction.NORTH ? north : south;
				double below = up == Direction.EAST ? west : up == Direction.WEST ? east : up == Direction.NORTH ? south : north;
				int floor = (int) Math.floor(here);
				int bottom = Math.min(floor - 1, (int) Math.floor(Math.min(Math.min(west, east), Math.min(south, north))));

				for (int y = bottom; y < floor; y++) {
					c.set(x, y, z, cover.full.at(x, y, z, 0.25));
				}

				BlockState step = cover.stairs.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, up);

				if (here > floor) {
					c.set(x, floor, z, above >= here + 0.5 ? step : cover.slab.defaultBlockState());
				} else if (below <= here - 1 && above >= here) {
					c.set(x, floor - 1, z, step);
				}
			}
		}
	}

	private static double halves(double height) {
		return Double.isNaN(height) ? height : Math.round(height * 2) / 2.0;
	}

	private static double beside(Height height, int x, int z, double here) {
		double there = halves(height.at(x, z));
		return Double.isNaN(there) ? here - 1 : there;
	}

	/** Hipped roof that starts almost flat at the eaves and grows steep toward the ridge. Returns the height of the ridge. */
	final int swept(int x0, int z0, int x1, int z1, double eave, double high, Cover cover) {
		double steps = Math.min(x1 - x0, z1 - z0) / 2.0;
		drape(x0, z0, x1, z1, (x, z) -> {
			int in = Math.min(Math.min(x - x0, x1 - x), Math.min(z - z0, z1 - z));

			if (in < 0) {
				return Double.NaN;
			}

			double t = in / steps;
			// The corners turn up a little.
			boolean corner = Math.min(x - x0, x1 - x) + Math.min(z - z0, z1 - z) <= 1;
			return eave + high * (0.45 * t + 0.55 * t * t) + (corner ? 0.5 : 0);
		}, cover);
		return (int) Math.round(eave + high);
	}

	/** Pointed roof of a round tower, with a wide brim. */
	final void pinnacle(int cx, int cz, double radius, double base, double high, Cover cover) {
		int reach = (int) Math.ceil(radius);
		drape(cx - reach, cz - reach, cx + reach, cz + reach, (x, z) -> {
			double far = Math.sqrt((x - cx) * (x - cx) + (z - cz) * (z - cz));
			double t = 1 - far / (radius + 0.6);
			return far > radius + 0.4 ? Double.NaN : base + high * (0.5 * t + 0.5 * t * t * t);
		}, cover);
		c.set(cx, (int) Math.round(base + high) - 1, cz, cover.full.main());
		c.set(cx, (int) Math.round(base + high), cz, rod());
	}

	/** Dome that bulges a little. */
	final void dome(int cx, int cz, double radius, double base, double high, Cover cover) {
		int reach = (int) Math.ceil(radius);
		drape(cx - reach, cz - reach, cx + reach, cz + reach, (x, z) -> {
			double far = Math.sqrt((x - cx) * (x - cx) + (z - cz) * (z - cz)) / (radius + 0.6);
			return far >= 1 ? Double.NaN : base + high * Math.pow(1 - far * far, 0.6);
		}, cover);

		// A dome is steep at the rim: close it down to what it stands on.
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				double far = Math.sqrt(dx * dx + dz * dz) / (radius + 0.6);
				boolean rim = far < 1 && Math.sqrt((Math.abs(dx) + 1) * (Math.abs(dx) + 1) + dz * dz) / (radius + 0.6) >= 1
						|| far < 1 && Math.sqrt(dx * dx + (Math.abs(dz) + 1) * (Math.abs(dz) + 1)) / (radius + 0.6) >= 1;

				if (rim) {
					int top = (int) Math.floor(halves(base + high * Math.pow(1 - far * far, 0.6))) - 2;

					for (int y = (int) Math.floor(base); y <= top; y++) {
						c.set(cx + dx, y, cz + dz, cover.full.at(cx + dx, y, cz + dz, 0.25));
					}
				}
			}
		}
	}

	/** Half the width of the front that belongs to the door and its porch. */
	final int doorway() {
		return great ? 4 : court ? 3 : 2;
	}

	/**
	 * Gives the flat walls of the hall some depth: a sloping foot, posts, sills, shutters and corbels
	 * below the eaves.
	 */
	final void relief(BlockState post, boolean foot, boolean shutters, boolean flowers) {
		for (int z = hallSouth; z <= hallNorth; z++) {
			int along = z - hallSouth;

			for (int side = -1; side <= 1; side += 2) {
				face((side < 0 ? hallWest : hallEast) + side, z, side < 0 ? Direction.WEST : Direction.EAST, along % 4 == 0 || z == hallNorth, along % 4, post, foot, shutters && along / 4 % 2 == 0, flowers);
			}
		}

		for (int x = hallWest; x <= hallEast; x++) {
			int along = Math.abs(x - mid);
			boolean corner = x == hallWest || x == hallEast;
			int bay = along > 3 ? along % 4 : -1;
			face(x, hallNorth + 1, Direction.NORTH, corner || along % 4 == 0 && along > 0, bay, post, foot, shutters && along / 4 % 2 == 1, flowers);

			if (along > doorway()) {
				face(x, hallSouth - 1, Direction.SOUTH, corner || along % 4 == 0, bay, post, foot, shutters && along / 4 % 2 == 1, flowers);
			}
		}
	}

	private void face(int x, int z, Direction out, boolean pillar, int bay, BlockState post, boolean foot, boolean shutters, boolean flowers) {
		Direction in = out.getOpposite();

		if (foot) {
			c.footing(x, 0, z, p.plinth);
			c.set(x, 1, z, pillar ? p.plinth.at(x, 1, z, 0.5) : p.stairs(in, false));
		}

		c.set(x, eaves, z, p.woodStairs(in, true));

		if (pillar) {
			c.fill(x, foot ? 2 : 0, z, x, eaves - 1, z, post);
		} else if (bay == 2) {
			c.set(x, 2, z, p.woodStairs(in, true));
			c.set(x, eaves - 1, z, p.woodStairs(in, true));

			if (flowers && roll(x, 2, z) < 70) {
				c.set(x, 3, z, leaves(x, z));
			}
		} else if (bay > 0 && shutters) {
			c.fill(x, 3, z, x, eaves - 2, z, p.shutter(out));
		}
	}

	/** Little gabled window in a long side of the roof. {@code x} is the wall it stands over. */
	final void dormer(int x, int z, int side, int y, Cover cover) {
		int deep = great ? 5 : 4;

		for (int k = -1; k < deep; k++) {
			int at = x - side * k;

			if (k >= 0) {
				c.fill(at, y - 1, z - 1, at, y + 1, z + 1, p.planks);
			}

			c.set(at, y + 1, z - 2, stairs(cover, Direction.NORTH));
			c.set(at, y + 1, z + 2, stairs(cover, Direction.SOUTH));
			c.set(at, y + 2, z - 1, stairs(cover, Direction.NORTH));
			c.set(at, y + 2, z + 1, stairs(cover, Direction.SOUTH));
			c.set(at, y + 2, z, cover.full.main());
			c.set(at, y + 3, z, cover.slab.defaultBlockState());
		}

		c.fill(x, y, z, x, y + 1, z, p.glass);
		c.fill(x - side, y, z, x - side, y + 1, z, GLOW);
		c.set(x + side, y - 1, z, p.woodStairs(side < 0 ? Direction.EAST : Direction.WEST, true));
		c.set(x, y, z - 1, p.stripped);
		c.set(x, y, z + 1, p.stripped);
	}

	static BlockState stairs(Cover cover, Direction up) {
		return cover.stairs.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, up);
	}

	/** Round turrets on the corners of the hall. Draw them before the hall up to the eaves, and the rest after its roof. */
	final void turrets(int radius, int from, int to, Skin skin) {
		for (int cx : new int[] {hallWest, hallEast}) {
			for (int cz : new int[] {hallSouth, hallNorth}) {
				int west = cx == hallWest ? -1 : 1;
				int south = cz == hallSouth ? -1 : 1;

				for (int dx = -radius - 1; dx <= radius + 1; dx++) {
					for (int dz = -radius - 1; dz <= radius + 1; dz++) {
						int x = cx + dx;
						int z = cz + dz;

						if (!c.covers(x, z)) {
							continue;
						}

						if (inside(dx, dz, radius)) {
							c.footing(x, 0, z, p.plinth);

							for (int y = from; y <= to; y++) {
								boolean slit = (dx == 0 && dz == radius * south || dz == 0 && dx == radius * west) && y % 6 >= 3 && y % 6 <= 4;
								boolean lit = (dx == 0 && dz == (radius - 1) * south || dz == 0 && dx == (radius - 1) * west) && y % 6 >= 3 && y % 6 <= 4;

								if (slit) {
									c.set(x, y, z, p.glass);
								} else if (lit) {
									c.set(x, y, z, GLOW);
								} else {
									skin.put(x, y, z);
								}
							}
						} else if (collar(dx, dz, radius)) {
							Direction in = inward(dx, dz);

							if (from <= 1) {
								c.footing(x, 0, z, p.plinth);
								c.set(x, 1, z, p.stairs(in, false));
							}

							c.set(x, to, z, p.stairs(in, true));
						}
					}
				}
			}
		}
	}

	final void turretRoofs(int radius, double base, double high, Cover cover) {
		for (int cx : new int[] {hallWest, hallEast}) {
			for (int cz : new int[] {hallSouth, hallNorth}) {
				pinnacle(cx, cz, radius + 1, base, high, cover);
			}
		}
	}

	/** Roots and mosses that hang from the edge of a roof. */
	final void droop(int x0, int z0, int x1, int z1, int y, int share) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				if ((x == x0 || x == x1 || z == z0 || z == z1) && roll(x, y, z) < share) {
					c.set(x, y, z, Blocks.HANGING_ROOTS.defaultBlockState());
				}
			}
		}
	}

	/** Bough that rises in a curve and gets thinner on the way. */
	final void bough(double x0, double y0, double z0, double x1, double y1, double z1, double thick, BlockState wood) {
		double far = Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0) + (z1 - z0) * (z1 - z0));
		int steps = (int) Math.ceil(far * 1.5);

		for (int i = 0; i <= steps; i++) {
			double t = (double) i / steps;
			double radius = thick * (1 - t * 0.75);
			int x = (int) Math.round(x0 + (x1 - x0) * t);
			int z = (int) Math.round(z0 + (z1 - z0) * t);
			int y = (int) Math.round(y0 + (y1 - y0) * Math.pow(t, 1.6));
			int reach = (int) Math.ceil(radius) - 1;

			for (int dx = -reach; dx <= reach; dx++) {
				for (int dy = -reach; dy <= reach; dy++) {
					for (int dz = -reach; dz <= reach; dz++) {
						if (dx * dx + dy * dy + dz * dz <= radius * radius) {
							c.set(x + dx, y + dy, z + dz, wood);
						}
					}
				}
			}
		}
	}

	/**
	 * Takes the outer layer of a curtain wall apart: a sloping foot, pillars, blind arches with a slit and a
	 * band of another stone below the top.
	 */
	final void arches(int high, int gap, BlockState pillar, BlockState band, boolean merlons) {
		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				if (ring(x, z) != 0 || !c.covers(x, z) || z == 0 && Math.abs(x - mid) <= gap) {
					continue;
				}

				boolean side = x == 0 || x == width - 1;
				boolean corner = side && (z == 0 || z == depth - 1);
				int along = Math.floorMod(side ? z - heart : x - mid, 6);
				Direction in = side ? x == 0 ? Direction.EAST : Direction.WEST : z == 0 ? Direction.NORTH : Direction.SOUTH;
				c.set(x, high - 1, z, band);

				if (corner || along == 0) {
					c.fill(x, 1, z, x, high - 2, z, pillar);
					c.set(x, high + 1, z, pillar);
					c.set(x, high + 2, z, p.slab());
					continue;
				}

				c.set(x, 1, z, p.stairs(in, false));
				c.fill(x, 2, z, x, high - 2, z, AIR);

				if (along == 1 || along == 5) {
					Direction to = side ? along == 1 ? Direction.SOUTH : Direction.NORTH : along == 1 ? Direction.WEST : Direction.EAST;
					c.set(x, high - 2, z, p.stairs(to, true));
				} else if (along == 3 && high > 4) {
					c.fill(x + in.getStepX(), 2, z + in.getStepZ(), x + in.getStepX(), high - 3, z + in.getStepZ(), p.glass);
				}

				if (merlons && along == 3) {
					c.set(x, high + 1, z, p.slab());
				}
			}
		}
	}

	/** Things that lie about along the inside of the wall: every few blocks something else. */
	final void stores(Block... goods) {
		for (int side = -1; side <= 1; side += 2) {
			int x = side < 0 ? 2 : width - 3;

			for (int z = hallSouth + 7; z < depth - 10; z += 6) {
				int kind = roll(x, 9, z);
				Block first = goods[kind % goods.length];
				Block second = goods[(kind / 3 + 1) % goods.length];
				c.set(x, 1, z, first.defaultBlockState());
				c.set(x, 1, z + 1, second.defaultBlockState());

				if (kind < 55) {
					c.set(x, 2, z, second.defaultBlockState());
					c.set(x, 2, z + 1, p.light);
				} else {
					c.set(x, 1, z + 2, first.defaultBlockState());
					c.set(x, 2, z + 1, p.woodSlab());
				}
			}
		}
	}

	/** Distance to the edge of the plot, with the corners rounded off. */
	final double shore(int x, int z, double round) {
		double a = Math.min(x, width - 1 - x);
		double b = Math.min(z, depth - 1 - z);
		return a < round && b < round ? round - Math.sqrt((round - a) * (round - a) + (round - b) * (round - b)) : Math.min(a, b);
	}
}
