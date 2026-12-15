package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;

/**
 * The seats of the north: mead halls of dark timber on a stone foot. The roofs are as steep as the snow
 * demands and end in crossed beams; the greatest halls carry one little house on top of another, like a
 * stave church. Around them a palisade with watchtowers, and in the yard of the mightiest a longship.
 */
final class NordicCastle extends CastleArt {
	private static final int BAY = 4;

	/** Width of the low aisles on either side of the nave. */
	private final int aisle;
	private final int naveWest;
	private final int naveEast;
	private final int naveHalf;
	/** Where the steep roof of the nave begins. */
	private final int line;
	private final int ridge;
	private final boolean fenced;
	private final int stakes;

	NordicCastle(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, CastleDesign.Frame frame, int level) {
		super(piece, canvas, palette, frame, level);
		this.aisle = level >= 2 ? level + 1 : 0;
		this.naveWest = hallWest + aisle;
		this.naveEast = hallEast - aisle;
		this.naveHalf = mid - naveWest;
		this.line = aisle > 0 ? eaves + aisle + (level == 2 ? 2 : 3) : eaves;
		this.ridge = line + 2 * (naveHalf + 1);
		this.fenced = level >= 2;
		this.stakes = level >= 4 ? 7 : 6;
	}

	@Override
	void draw() {
		ground();

		if (fenced) {
			palisade();
		}

		hall();

		if (aisle > 0) {
			aisles();
		}

		roof(mid, naveHalf, line, 2, hallSouth - 1, hallNorth + 1, level >= 2 ? 3 : 2);
		gables();

		if (level >= 3) {
			steeple();
		}

		entrance();
		interior();
		throne(p.trim);
		hanging(aisle > 0 ? line - 2 : eaves - 1);

		if (strongroom) {
			treasury(hallWest + 1, hallEast - 1);
		}

		if (fenced) {
			gate();
			int far = width - 5;
			watchtower(4, 4, 11, 1);
			watchtower(far, 4, 11, 1);

			if (level >= 3) {
				watchtower(4, depth - 5, 14, -1);
				watchtower(far, depth - 5, 14, -1);
			}
		} else if (level == 1) {
			watchtower(3, 9, 13, -1);
		}

		yard();
	}

	private void ground() {
		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				clearColumn(x, z);
				int roll = roll(x, 3, z);

				if (Math.abs(x - mid) <= (level >= 2 ? 2 : 1) && z < hallSouth) {
					c.set(x, 0, z, p.road.at(x, 0, z, 0.5));
				} else {
					c.set(x, 0, z, (roll < 25 ? Blocks.COARSE_DIRT : roll < 40 ? Blocks.PODZOL : Blocks.GRASS_BLOCK).defaultBlockState());

					if (roll >= 92 && ring(x, z) > 2) {
						c.set(x, 1, z, Blocks.FERN.defaultBlockState());
					}
				}

				c.footing(x, -1, z, p.plinth);
			}
		}
	}

	private BlockState log() {
		return p.pillar(Direction.Axis.Y);
	}

	private void planks(int x, int y0, int z, int y1) {
		for (int y = y0; y <= y1; y++) {
			c.set(x, y, z, p.wall);
		}
	}

	// --- palisade -------------------------------------------------------------------------------

	private void palisade() {
		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				int ring = ring(x, z);

				if (ring > 2 || !c.covers(x, z) || z <= 2 && Math.abs(x - mid) <= 2) {
					continue;
				}

				if (ring == 0) {
					// Trunks of uneven length, sharpened at the top.
					c.footing(x, 0, z, p.plinth);
					stone(x, 0, z, x, 1, z);
					int top = stakes + roll(x, 1, z) % 2;
					// Some of them were replaced not long ago.
					c.fill(x, 2, z, x, top, z, roll(x, 2, z) < 35 ? p.stripped : log());
					c.set(x, top + 1, z, p.fence);
				} else {
					c.set(x, 4, z, p.woodSlabTop());

					if (ring == 2 && (x + z) % 4 == 0) {
						c.fill(x, 1, z, x, 4, z, log());
					}
				}
			}
		}

		for (int x : new int[] {3, width - 4}) {
			ladder(x, 1, 4, hallSouth + 2, x < mid ? Direction.EAST : Direction.WEST);
			int post = x < mid ? x - 1 : x + 1;
			c.fill(post, 1, hallSouth + 2, post, 4, hallSouth + 2, log());
		}
	}

	private void gate() {
		for (int side = -1; side <= 1; side += 2) {
			for (int x : new int[] {mid + side * 3, mid + side * 4}) {
				stone(x, 1, 1, x, 3, 3);
				c.fill(x, 4, 1, x, 9, 3, log());
			}

			c.banner(mid + side * 3, 6, 0, Direction.SOUTH);
			c.set(mid + side * 2, 4, 1, p.hangingLight());
			c.set(mid + side * 2, 5, 1, p.woodStairs(side < 0 ? Direction.WEST : Direction.EAST, true));
			c.set(mid + side * 5, 7, 2, p.pillar(Direction.Axis.X));
		}

		c.fill(mid - 2, 6, 1, mid + 2, 6, 3, p.floor);
		c.fill(mid - 5, 9, 1, mid + 5, 9, 1, p.pillar(Direction.Axis.X));
		c.fill(mid - 2, 7, 1, mid + 2, 7, 1, p.fence);
		c.fill(mid - 2, 7, 3, mid + 2, 7, 3, p.fence);
		c.set(mid, 7, 2, p.light);
		opening(mid - 3, 7, 2);
		opening(mid + 3, 7, 2);
		roof(mid, 4, 10, 1, 0, 4, 2);

		for (int z : new int[] {1, 3}) {
			for (int s = 1; s <= 4; s++) {
				c.fill(mid - 4 + s, 10, z, mid - 4 + s, 9 + s, z, p.wall);
				c.fill(mid + 4 - s, 10, z, mid + 4 - s, 9 + s, z, p.wall);
			}

			c.fill(mid, 10, z, mid, 13, z, p.stripped);
		}
	}

	/** Timber tower on a stone foot with braced walls and an open lookout. */
	private void watchtower(int cx, int cz, int top, int in) {
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				int x = cx + dx;
				int z = cz + dz;
				boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
				boolean wall = Math.abs(dx) == 2 || Math.abs(dz) == 2;
				c.footing(x, -1, z, p.plinth);
				c.set(x, 0, z, p.floorInlay);

				if (!wall) {
					c.fill(x, 1, z, x, top + 3, z, AIR);
					c.set(x, 5, z, p.floor);
					c.set(x, top, z, p.floor);
					continue;
				}

				stone(x, 1, z, x, 3, z);

				if (corner) {
					c.fill(x, 4, z, x, top + 3, z, log());
					c.set(x, 4, z, p.trim);
				} else {
					int off = Math.abs(dx) == 2 ? dz : dx;

					for (int y = 4; y < top; y++) {
						// A cross of pale beams on every storey.
						boolean brace = (y & 1) == 0 ? off != 0 : off == 0;
						c.set(x, y, z, brace ? p.stripped : p.planks);
					}

					c.set(x, top, z, p.pillar(Math.abs(dx) == 2 ? Direction.Axis.Z : Direction.Axis.X));
					c.set(x, top + 1, z, p.fence);
					c.fill(x, top + 2, z, x, top + 3, z, AIR);
				}

				c.set(x, top + 4, z, p.pillar(Math.abs(dz) == 2 ? Direction.Axis.X : Direction.Axis.Z));
			}
		}

		roof(cx, 2, top + 4, 2, cz - 3, cz + 3, 1);

		for (int dz : new int[] {-2, 2}) {
			c.fill(cx - 1, top + 5, cz + dz, cx + 1, top + 6, cz + dz, p.floor);
			c.fill(cx, top + 5, cz + dz, cx, top + 8, cz + dz, log());
		}

		c.set(cx, top + 4, cz, p.pillar(Direction.Axis.X));
		c.set(cx, top + 3, cz, p.hangingLight());
		c.set(cx - 1, 1, cz - in, p.light);
		ladder(cx, 1, top, cz - in, in > 0 ? Direction.NORTH : Direction.SOUTH);

		// Door at the foot and one to the walkway.
		opening(cx, 1, cz + 2 * in);

		if (fenced) {
			opening(cx + (cx < mid ? 2 : -2), 5, cz - in);
			opening(cx - (cx < mid ? 1 : -1), 5, cz + 2 * in);
		}
	}

	// --- roofs ----------------------------------------------------------------------------------

	/**
	 * Pitched roof with a pale verge and crossed beams at both ends.
	 *
	 * @param half  half the width of the walls below
	 * @param low   height of the eaves
	 * @param rise  blocks it climbs with every step, 1 or 2
	 * @param horns length of the crossed beams
	 */
	private void roof(int cx, int half, int low, int rise, int z0, int z1, int horns) {
		int steps = half + 1;

		for (int z = z0; z <= z1; z++) {
			boolean verge = z == z0 || z == z1;
			BlockState filling = verge ? p.stripped : p.roofBlock;

			for (int s = 0; s < steps; s++) {
				int y = low + rise * s;

				for (int side = -1; side <= 1; side += 2) {
					int x = cx + side * (steps - s);
					c.set(x, y, z, p.roofStairs(side < 0 ? Direction.EAST : Direction.WEST));

					if (s > 0) {
						c.set(x, y - 1, z, filling);
					} else if (verge) {
						c.set(x, y - 1, z, p.woodStairs(side < 0 ? Direction.EAST : Direction.WEST, true));
					}
				}
			}

			int top = low + rise * steps;
			c.fill(cx, top - rise, z, cx, top - 1, z, filling);
			c.set(cx, top, z, verge ? p.stripped : p.roofSlab());
		}

		for (int z : new int[] {z0, z1}) {
			int top = low + rise * steps;

			for (int side = -1; side <= 1; side += 2) {
				for (int k = 1; k <= horns; k++) {
					c.set(cx + side * k, top + k - 1, z, p.stripped);
				}

				if (horns > 1) {
					c.set(cx + side * (horns + 1), top + horns, z, p.fence);
				}
			}
		}
	}

	/** Underside of the roofs over a column of the hall. */
	private int roofAt(int x) {
		int off = Math.abs(x - mid);

		if (off <= naveHalf + 1 && (aisle == 0 || off <= naveHalf)) {
			return off == 0 ? ridge : line + 2 * (naveHalf + 1 - off);
		}

		return eaves + hallEast + 1 - mid - off;
	}

	// --- the hall -------------------------------------------------------------------------------

	private void hall() {
		for (int x = hallWest; x <= hallEast; x++) {
			for (int z = hallSouth; z <= hallNorth; z++) {
				boolean border = x == hallWest + 1 || x == hallEast - 1 || z == hallSouth + 1 || z == hallNorth - 1;
				c.set(x, 0, z, border ? p.floorInlay : p.floor);
				c.fill(x, 1, z, x, roofAt(x) - 1, z, AIR);

				if (x != hallWest && x != hallEast) {
					continue;
				}

				int bay = (z - hallSouth) % BAY;
				int out = x == hallWest ? -1 : 1;
				stone(x, 1, z, x, 2, z);

				if (bay == 0 || z == hallNorth) {
					c.fill(x, 1, z, x, eaves, z, log());

					if (z > hallSouth && z < hallNorth) {
						// Raking props against the weight of the roof.
						c.set(x + out, 1, z, p.post);
						c.set(x + out, 2, z, p.fence);
						c.footing(x + out, 0, z, p.plinth);
					}
				} else {
					planks(x, 3, z, eaves);

					if (bay == 2) {
						c.fill(x, 3, z, x, eaves - 1, z, p.glass);
					}
				}

				c.set(x, eaves, z, p.pillar(Direction.Axis.Z));
			}
		}
	}

	/** Low roofs over the aisles and the window wall of the nave above them. */
	private void aisles() {
		for (int z = hallSouth - 1; z <= hallNorth + 1; z++) {
			boolean verge = z == hallSouth - 1 || z == hallNorth + 1;

			for (int side = -1; side <= 1; side += 2) {
				Direction up = side < 0 ? Direction.EAST : Direction.WEST;

				for (int s = 0; s <= aisle; s++) {
					int x = side < 0 ? hallWest - 1 + s : hallEast + 1 - s;
					c.set(x, eaves + s, z, p.roofStairs(up));

					if (s > 0) {
						c.set(x, eaves + s - 1, z, verge ? p.stripped : p.roofBlock);
					}
				}

				if (verge) {
					continue;
				}

				int x = side < 0 ? naveWest : naveEast;
				int bay = (z - hallSouth) % BAY;
				int foot = eaves + aisle;
				boolean post = bay == 0 || z == hallNorth;
				c.set(x, foot, z, p.pillar(Direction.Axis.Z));

				if (post) {
					c.fill(x, 1, z, x, line, z, log());
				} else {
					planks(x, foot + 1, z, line);

					if (bay == 2) {
						c.fill(x, foot + 1, z, x, line - 1, z, p.glass);
					} else {
						c.set(x, foot - 1, z, p.woodStairs(bay == 1 ? Direction.SOUTH : Direction.NORTH, true));
					}
				}
			}
		}
	}

	/** Timbered front and back, filled up to the roofs, and the wall behind the throne. */
	private void gables() {
		for (int x = hallWest; x <= hallEast; x++) {
			int off = Math.abs(x - mid);
			int top = roofAt(x) - 1;

			for (int z : new int[] {hallSouth, hallNorth}) {
				stone(x, 1, z, x, 2, z);
				planks(x, 3, z, top);

				if (off % 3 == 0 || off == naveHalf) {
					c.fill(x, 1, z, x, top, z, log());
				}

				for (int y : new int[] {eaves, line, line + 5}) {
					if (y <= top) {
						c.set(x, y, z, p.pillar(Direction.Axis.X));
					}
				}

				// Braces that follow the slope of the roof.
				if (off > 0 && off < naveHalf && line + off < top && off % 3 != 0) {
					c.set(x, line + off, z, p.stripped);
				}
			}

			if (strongroom) {
				planks(x, 1, throneWall, top);

				if (off % 4 == 0) {
					c.fill(x, 1, throneWall, x, top, throneWall, log());
				}
			}
		}

		// Windows high in the gables, lit from inside.
		for (int z : new int[] {hallSouth, hallNorth}) {
			c.fill(mid, line + 1, z, mid, line + 3, z, p.glass);

			for (int side = -1; side <= 1; side += 2) {
				c.fill(mid + side, line + 1, z, mid + side, line + 2, z, p.glass);

				if (aisle > 0) {
					c.fill(mid + side * (naveHalf + 2), 3, z, mid + side * (naveHalf + 2), 4, z, p.glass);
				}
			}
		}
	}

	/** One little house on top of another, each with its own skirt of roof, up to a needle. */
	private void steeple() {
		int cz = (hallSouth + throneWall) / 2;
		int half = level == 4 ? 4 : 3;
		int bottom = ridge - 2 * half;
		int y = ridge + 1;

		for (int size = half; size >= 2; size -= level == 4 ? 1 : 2) {
			for (int dx = -size; dx <= size; dx++) {
				for (int dz = -size; dz <= size; dz++) {
					if (Math.abs(dx) != size && Math.abs(dz) != size) {
						continue;
					}

					int x = mid + dx;
					int off = Math.abs(dx) == size ? dz : dx;

					for (int h = size == half ? bottom : y - 2; h <= y; h++) {
						if (h <= roofAt(x)) {
							continue;
						}

						boolean corner = Math.abs(off) == size;
						boolean window = off == 0 && h >= y - 1;
						c.set(x, h, cz + dz, corner ? log() : window ? p.glass : p.wall.at(x, h, cz + dz));

						if (window) {
							c.set(mid + dx - Integer.signum(dx) * (Math.abs(dx) == size ? 1 : 0), h, cz + dz - Integer.signum(dz) * (Math.abs(dz) == size && Math.abs(dx) != size ? 1 : 0), GLOW);
						}
					}
				}
			}

			// Skirt: wide eaves that climb to the next, smaller house.
			int next = size - (level == 4 ? 1 : 2);
			int rise = next >= 2 ? size - next + 1 : 0;

			for (int s = 0; s < rise; s++) {
				CastlePiece.hipLayer(c, p, mid - size - 1 + s, cz - size - 1 + s, mid + size + 1 - s, cz + size + 1 - s, y + 1 + s);
			}

			corners(mid, cz, size + 1, y + 1);
			y += rise + (next >= 2 ? 3 : 1);

			if (next < 2) {
				// Last roof, twice as steep as the others.
				for (int s = 0; s <= size; s++) {
					int r = size + 1 - s;
					CastlePiece.hipLayer(c, p, mid - r, cz - r, mid + r, cz + r, y + 2 * s);
					c.fill(mid - r + 1, y + 2 * s + 1, cz - r + 1, mid + r - 1, y + 2 * s + 1, cz + r - 1, p.roofBlock);
				}

				int tip = y + 2 * size + 2;
				c.fill(mid, tip, cz, mid, tip + 2, cz, p.trim);
				c.fill(mid, tip + 3, cz, mid, tip + 4, cz, p.fence);
				c.set(mid, tip + 5, cz, rod());
				break;
			}
		}
	}

	/** Upturned tips on the corners of a roof. */
	private void corners(int cx, int cz, int size, int y) {
		for (int dx : new int[] {-size, size}) {
			for (int dz : new int[] {-size, size}) {
				c.set(cx + dx, y, cz + dz, p.stripped);
				c.set(cx + dx, y + 1, cz + dz, p.fence);
			}
		}
	}

	private void entrance() {
		int half = level >= 3 ? 2 : level == 2 ? 1 : 0;
		int high = level >= 3 ? 5 : level == 2 ? 4 : 2;
		c.fill(mid - half - 1, 1, hallSouth, mid + half + 1, high + 1, hallSouth, p.trim);
		c.fill(mid - half, 1, hallSouth, mid + half, high, hallSouth, AIR);

		if (half == 0) {
			c.door(mid, 1, hallSouth, p.door(), Direction.NORTH, DoorHingeSide.LEFT);
		} else {
			c.set(mid - half, high, hallSouth, p.woodStairs(Direction.WEST, true));
			c.set(mid + half, high, hallSouth, p.woodStairs(Direction.EAST, true));
		}

		// Gabled porch on carved posts.
		int wide = half + 2;
		int reach = level >= 3 ? 4 : level == 2 ? 3 : 2;
		int roof = high + 1;

		for (int side = -1; side <= 1; side += 2) {
			int x = mid + side * wide;
			c.set(x, 1, hallSouth - reach, p.plinth);
			c.fill(x, 2, hallSouth - reach, x, roof - 1, hallSouth - reach, p.stripped);
			c.set(x, roof, hallSouth - reach, p.pillar(Direction.Axis.Z));
			c.fill(x, roof, hallSouth - reach, x, roof, hallSouth - 1, p.pillar(Direction.Axis.Z));
			c.set(x - side, roof - 1, hallSouth - reach, p.woodStairs(side < 0 ? Direction.WEST : Direction.EAST, true));
			c.banner(x, Math.max(3, roof - 2), hallSouth - reach - 1, Direction.SOUTH);
		}

		if (level > 0) {
			roof(mid, wide, roof + 1, 1, hallSouth - reach - 1, hallSouth - 1, level >= 2 ? 2 : 1);
			int z = hallSouth - reach;

			for (int dx = -wide; dx <= wide; dx++) {
				c.fill(mid + dx, roof + 1, z, mid + dx, roof + wide + 1 - Math.abs(dx), z, p.wall);
			}

			c.fill(mid - wide, roof + 1, z, mid + wide, roof + 1, z, p.pillar(Direction.Axis.X));
			c.fill(mid, roof + 2, z, mid, roof + wide, z, p.stripped);
		} else {
			c.fill(mid - wide, roof + 1, hallSouth - 2, mid + wide, roof + 1, hallSouth - 1, p.roofSlab());
		}

		c.set(mid, roof, hallSouth - 1, p.hangingLight());
	}

	private void interior() {
		runner(hallSouth + 1);
		int beam = aisle > 0 ? line : eaves + 1;

		for (int z = hallSouth + BAY; z < throneWall - 2; z += BAY) {
			c.fill(naveWest + 1, beam, z, naveEast - 1, beam, z, p.pillar(Direction.Axis.X));
			c.fill(mid, beam + 1, z, mid, ridge - 3, z, log());
			c.hangingLight(mid, beam - 1, aisle > 0 ? 6 : beam - 2, z, p);

			if (aisle == 0) {
				continue;
			}

			for (int side = -1; side <= 1; side += 2) {
				int x = side < 0 ? naveWest : naveEast;
				c.banner(x - side, 5, z, side < 0 ? Direction.EAST : Direction.WEST);
				c.set(x - side, beam - 1, z, p.woodStairs(side < 0 ? Direction.WEST : Direction.EAST, true));
				c.set(x, 1, z, p.trim);

				// Fires stand high enough that nobody walks into them.
				if (z < throneWall - 9) {
					int fire = mid + side * 4;
					stone(fire, 1, z + 2, fire, 1, z + 2);
					c.set(fire, 2, z + 2, Blocks.CAMPFIRE.defaultBlockState());
				}
			}
		}

		if (aisle > 0) {
			tables(hallWest + 2, hallEast - 2, hallSouth + 2, throneWall - 6);
		} else {
			for (int z = throneWall - 8; z < throneWall - 3; z++) {
				c.set(hallWest + 1, 1, z, p.woodStairs(Direction.WEST, false));
				c.set(hallEast - 1, 1, z, p.woodStairs(Direction.EAST, false));
			}
		}

		for (int side = -1; side <= 1; side += 2) {
			int x = mid + side * daisHalf();

			if (aisle > 0) {
				c.fill(x, dais + 1, throneWall - 1, x, line - 1, throneWall - 1, p.trim);
				c.set(x - side, line - 1, throneWall - 1, p.woodStairs(side < 0 ? Direction.WEST : Direction.EAST, true));
			}
		}
	}

	// --- yard -----------------------------------------------------------------------------------

	private void yard() {
		switch (level) {
			case 0 -> woodpile(1, 5, 9);
			case 1 -> {
				firePit(17, 6);
				woodpile(5, 17, 21);
			}
			case 2 -> {
				firePit(mid - 7, 9);
				runestone(mid + 6, 9);
				woodpile(hallEast + 2, 18, 24);
			}
			case 3 -> {
				firePit(mid - 8, 12);
				runestone(mid + 6, 13);
				runestone(mid + 9, 11);
				woodpile(hallEast + 2, 26, 33);
				lampPost(mid - 5, 6);
				lampPost(mid + 5, 6);
			}
			default -> {
				firePit(mid - 9, 13);
				runestone(mid + 6, 15);
				runestone(mid + 9, 13);
				runestone(mid + 12, 15);
				lampPost(mid - 5, 6);
				lampPost(mid + 5, 6);
				longship(hallEast + 5, 34);
				woodpile(hallWest - 2, 28, 38);
			}
		}
	}

	private void firePit(int x, int z) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				c.set(x + dx, 1, z + dz, dx == 0 && dz == 0 ? Blocks.CAMPFIRE.defaultBlockState() : p.slab());
			}
		}

		c.fill(x - 1, 1, z + 3, x + 1, 1, z + 3, p.pillar(Direction.Axis.X));
		c.fill(x - 3, 1, z - 1, x - 3, 1, z + 1, p.pillar(Direction.Axis.Z));
	}

	/** Weathered standing stone with a carved face. */
	private void runestone(int x, int z) {
		c.fill(x - 1, 1, z, x + 1, 1, z, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
		c.fill(x, 2, z, x, 3, z, Blocks.CHISELED_DEEPSLATE.defaultBlockState());
		c.set(x, 4, z, p.slab());
		c.set(x - 1, 2, z, p.stairs(Direction.EAST, false));
		c.set(x + 1, 2, z, p.stairs(Direction.WEST, false));
	}

	private void woodpile(int x, int from, int to) {
		for (int z = from; z <= to; z++) {
			c.set(x, 1, z, p.pillar(Direction.Axis.X));

			if (z > from && z < to) {
				c.set(x, 2, z, p.pillar(Direction.Axis.X));
			}
		}
	}

	/** A longship drawn up on props, waiting for spring. */
	private void longship(int x, int z) {
		Block striped = Blocks.WOOL.pick(heraldry.field());
		Block pale = Blocks.WOOL.pick(heraldry.charge());

		for (int k = -8; k <= 8; k++) {
			int far = Math.abs(k);
			int half = far <= 4 ? 2 : far <= 6 ? 1 : 0;
			int lift = far <= 4 ? 0 : far <= 6 ? 1 : far == 7 ? 2 : 4;
			c.fill(x - half, 2 + lift, z + k, x + half, 2 + lift, z + k, p.roofBlock);

			for (int side = -1; side <= 1; side += 2) {
				int edge = x + side * half;
				Direction in = side < 0 ? Direction.EAST : Direction.WEST;

				if (half > 0) {
					c.set(edge, 2 + lift, z + k, p.woodStairs(in, true));
					c.set(edge, 3 + lift, z + k, p.planks);

					// A row of shields along the rail.
					if (far <= 4 && (k & 1) == 0) {
						c.banner(edge + side, 3 + lift, z + k, in.getOpposite());
					}
				}
			}

			if (far == 7) {
				c.fill(x, 2 + lift, z + k, x, 5 + lift, z + k, p.trim);
			} else if (far == 8) {
				Direction ahead = k < 0 ? Direction.NORTH : Direction.SOUTH;
				c.fill(x, 2 + lift, z + k, x, 5 + lift, z + k, p.trim);
				c.set(x, 6 + lift, z + k, p.woodStairs(ahead, false));
			} else if (far % 3 == 0) {
				c.fill(x, 1, z + k, x, 1 + lift, z + k, log());
			}
		}

		c.fill(x, 3, z, x, 13, z, log());
		c.fill(x - 2, 12, z, x + 2, 12, z, p.pillar(Direction.Axis.X));

		for (int dx = -2; dx <= 2; dx++) {
			c.fill(x + dx, 6, z - 1, x + dx, 12, z - 1, ((dx & 1) == 0 ? striped : pale).defaultBlockState());
		}
	}
}
