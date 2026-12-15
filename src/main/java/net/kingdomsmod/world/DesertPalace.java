package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;

/**
 * The palaces of the desert: flat roofs with battlements, a great dome over the throne, slender minarets,
 * tall pointed portals and a court with long pools, palms and shady galleries.
 */
final class DesertPalace extends CastleArt {
	/** Red stone for foundations and bands, against the pale walls. */
	private static final BlockState BAND = Blocks.POLISHED_GRANITE.defaultBlockState();

	/** Middle of the dome. */
	private final int domeZ;
	private final int domeRadius;
	private final boolean court;
	/** Height of the outer wall. */
	private final int wall;

	DesertPalace(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, CastleDesign.Frame frame, int level) {
		super(piece, canvas, palette, frame, level);
		this.domeZ = (hallSouth + throneWall) / 2;
		this.domeRadius = switch (level) {
			case 0 -> 3;
			case 1 -> 5;
			case 2 -> 6;
			case 3 -> 8;
			default -> 9;
		};
		this.court = level >= 2;
		this.wall = 4 + level;
	}

	@Override
	void draw() {
		ground();

		if (court) {
			outerWall();
			galleries();
			pools();
		}

		hall();
		roof();
		portal();
		interior();
		throne(p.trim);
		hanging(level >= 3 ? eaves - 1 : eaves - 2);

		if (strongroom) {
			treasury(hallWest + 1, hallEast - 1);
		}

		switch (level) {
			case 0 -> {
				c.set(width - 1, 1, hallSouth + 3, barrel());
				c.set(width - 1, 1, hallSouth + 4, Blocks.HAY_BLOCK.defaultBlockState());
			}
			case 1 -> {
				minaret(hallEast, hallSouth + 2, 18);
				opening(hallEast - 2, 1, hallSouth + 2);
				palm(2, 2, 6, 1);
			}
			case 2 -> {
				minaret(hallWest, hallSouth + 1, 24);
				opening(hallWest + 2, 1, hallSouth + 2);
			}
			default -> {
				minaret(hallWest, hallSouth + 1, level == 4 ? 38 : 31);
				minaret(hallEast, hallSouth + 1, level == 4 ? 38 : 31);
				opening(hallWest + 2, 1, hallSouth + 2);
				opening(hallEast - 2, 1, hallSouth + 2);
			}
		}

		if (court) {
			gate();
			garden();
		}
	}

	private void ground() {
		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				clearColumn(x, z);
				int away = Math.abs(x - mid);

				if (away <= 2 && z < hallSouth) {
					c.set(x, 0, z, away == 2 || (z & 3) == 0 ? BAND : p.floor);
				} else if (court) {
					c.set(x, 0, z, (x + z) % 2 == 0 ? p.road.at(x, 0, z) : p.floor);
				} else {
					c.set(x, 0, z, p.road.at(x, 0, z));
				}

				c.footing(x, -1, z, p.plinth);
			}
		}
	}

	// --- pieces of architecture -----------------------------------------------------------------

	/** Smooth wall on a red foot. */
	private void plaster(int x0, int z0, int x1, int z1, int top) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				if (c.covers(x, z)) {
					c.fill(x, 1, z, x, 2, z, BAND);

					for (int y = 3; y <= top; y++) {
						c.set(x, y, z, p.wall);
					}
				}
			}
		}
	}

	/** Ends of the roof beams that stick out of a wall. */
	private void beamEnd(int x, int y, int z, Direction out) {
		c.set(x, y, z, Blocks.DARK_OAK_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, out));
	}

	/** Battlements around a rectangle. */
	private void battlements(int x0, int z0, int x1, int z1, int y) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				if (x != x0 && x != x1 && z != z0 && z != z1) {
					continue;
				}

				boolean corner = (x == x0 || x == x1) && (z == z0 || z == z1);
				int step = x == x0 || x == x1 ? z - z0 : x - x0;
				c.set(x, y, z, p.pillar(Direction.Axis.Y));

				if (corner) {
					c.set(x, y + 1, z, p.pillar(Direction.Axis.Y));
					c.set(x, y + 2, z, p.slab());
				} else if (step % 3 != 0) {
					c.set(x, y + 1, z, p.slab());
				}
			}
		}
	}

	/** Pointed arch through a wall, {@code half} wide on either side and {@code high} in the middle. */
	private void arch(int cx, int z, int half, int high) {
		for (int dx = -half; dx <= half; dx++) {
			int off = Math.abs(dx);
			int top = high - off * (off + 1) / 2;
			c.fill(cx + dx, 1, z, cx + dx, top, z, AIR);

			if (off > 0) {
				c.set(cx + dx, top, z, p.stairs(dx < 0 ? Direction.WEST : Direction.EAST, true));
			}
		}
	}

	private static double bulge(int y, double height, double radius) {
		double t = y / height;
		return t >= 1 ? -1 : radius * Math.pow(1 - Math.pow(t, 2.2), 0.8) + (t > 0.08 && t < 0.4 ? radius * 0.07 : 0);
	}

	/** Onion dome with a spire. A hollow one is open below. */
	private void dome(int cx, int cz, int base, int radius, boolean hollow) {
		int height = radius <= 3 ? radius * 2 + 1 : radius * 4 / 3 + 1;

		for (int y = 0; y < height; y++) {
			double here = bulge(y, height, radius);
			double above = bulge(y + 1, height, radius);

			for (int dx = -radius - 1; dx <= radius + 1; dx++) {
				for (int dz = -radius - 1; dz <= radius + 1; dz++) {
					if (!inside(dx, dz, here)) {
						continue;
					}

					if (hollow && inside(dx, dz, here - 1.3) && inside(dx, dz, above)) {
						c.set(cx + dx, base + y, cz + dz, AIR);
					} else {
						// Pale ribs run up to the point.
						boolean rib = radius >= 5 && (dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz));
						c.set(cx + dx, base + y, cz + dz, rib ? p.pillar(Direction.Axis.Y) : p.roofBlock);
					}
				}
			}
		}

		int spire = radius >= 8 ? 3 : radius >= 5 ? 2 : 1;
		c.fill(cx, base + height, cz, cx, base + height + spire - 1, cz, p.post);
		c.set(cx, base + height + spire, cz, rod());
	}

	/** Square foot, round shaft, a balcony for the caller and a little dome on an open lantern. */
	private void minaret(int cx, int cz, int top) {
		int foot = eaves + 3;

		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				int x = cx + dx;
				int z = cz + dz;
				boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 2;
				boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
				c.footing(x, -1, z, p.plinth);
				c.set(x, 0, z, BAND);

				if (!rim) {
					c.fill(x, 1, z, x, top + 4, z, AIR);
					c.set(x, top, z, p.floor);
					continue;
				}

				plaster(x, z, x, z, foot);

				if (corner) {
					c.fill(x, 3, z, x, foot, z, p.pillar(Direction.Axis.Y));
					c.set(x, foot + 1, z, p.slab());
					continue;
				}

				// Above the foot the corners fall away and the shaft is round.
				for (int y = foot + 1; y <= top; y++) {
					c.set(x, y, z, y % 8 == 2 ? BAND : y % 8 == 3 ? p.trim : p.wall.at(x, y, z));
				}

				if (Math.min(Math.abs(dx), Math.abs(dz)) == 0) {
					for (int y = foot + 3; y < top - 3; y += 6) {
						c.set(x, y, z, p.glass);
						c.set(x - Integer.signum(dx), y, z - Integer.signum(dz), GLOW);
					}
				}
			}
		}

		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				if (collar(dx, dz, 2)) {
					c.set(cx + dx, top, cz + dz, p.stairs(inward(dx, dz), true));
					c.set(cx + dx, top + 1, cz + dz, p.post);
				} else if (edge(dx, dz, 2)) {
					c.fill(cx + dx, top + 1, cz + dz, cx + dx, top + 3, cz + dz, AIR);
				}
			}
		}

		for (int dx = -1; dx <= 1; dx += 2) {
			for (int dz = -1; dz <= 1; dz += 2) {
				c.fill(cx + dx, top + 1, cz + dz, cx + dx, top + 3, cz + dz, p.pillar(Direction.Axis.Y));
			}
		}

		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (inside(dx, dz, 2)) {
					c.set(cx + dx, top + 4, cz + dz, BAND);
				}
			}
		}

		c.set(cx, top + 3, cz, p.hangingLight());
		dome(cx, cz, top + 5, 2, false);
		ladder(cx, 1, top, cz + 1, Direction.SOUTH);
		c.fill(cx, 1, cz + 2, cx, top - 1, cz + 2, p.wall);
		c.set(cx - 1, 1, cz - 1, p.light);
	}

	// --- court ----------------------------------------------------------------------------------

	private void outerWall() {
		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				int ring = ring(x, z);

				if (ring > 1 || !c.covers(x, z)) {
					continue;
				}

				plaster(x, z, x, z, wall);

				if (ring == 1) {
					c.set(x, wall, z, p.slab());
					continue;
				}

				// Shallow bays with a tile in each.
				int along = x == 0 || x == width - 1 ? Math.abs(z - depth / 2) : Math.abs(x - mid);
				c.set(x, wall, z, p.trim);

				if (along % 6 == 0) {
					c.fill(x, 3, z, x, wall, z, p.pillar(Direction.Axis.Y));
				} else if (along % 6 == 3) {
					c.fill(x, 3, z, x, wall - 3, z, p.glass);
					c.set(x, wall - 2, z, p.floorInlay);
				} else {
					c.set(x, wall - 2, z, BAND);
				}

				c.set(x, wall + 1, z, p.pillar(Direction.Axis.Y));

				if ((x + z) % 3 != 0) {
					c.set(x, wall + 2, z, p.slab());
				}
			}
		}

		// Domed corner towers.
		int half = level >= 3 ? 3 : 2;

		for (int cx : new int[] {half, width - 1 - half}) {
			for (int cz : new int[] {half, depth - 1 - half}) {
				int top = wall + 4;

				for (int dx = -half; dx <= half; dx++) {
					for (int dz = -half; dz <= half; dz++) {
						boolean rim = Math.abs(dx) == half || Math.abs(dz) == half;
						boolean corner = Math.abs(dx) == half && Math.abs(dz) == half;
						int x = cx + dx;
						int z = cz + dz;

						if (rim) {
							plaster(x, z, x, z, top);
						} else {
							c.fill(x, 1, z, x, top, z, AIR);
						}

						if (corner) {
							c.fill(x, 3, z, x, top, z, p.pillar(Direction.Axis.Y));
						} else if (rim && (dx == 0 || dz == 0)) {
							c.fill(x, top - 3, z, x, top - 2, z, p.glass);
							c.set(x - Integer.signum(dx), top - 3, z - Integer.signum(dz), GLOW);
						}

						c.set(x, top + 1, z, p.floor);
					}
				}

				battlements(cx - half, cz - half, cx + half, cz + half, top + 2);
				dome(cx, cz, top + 3, half - 1, false);

				for (int dx = -half + 1; dx < half; dx++) {
					for (int dz = -half + 1; dz < half; dz++) {
						if (inside(dx, dz, half - 1)) {
							c.set(cx + dx, top + 2, cz + dz, p.floorInlay);
						}
					}
				}

				int inX = cx < mid ? 1 : -1;
				int inZ = cz < depth / 2 ? 1 : -1;
				opening(cx, 1, cz + inZ * half);
				opening(cx + inX * half, wall + 1, cz - inZ * (half - 1));
			}
		}
	}

	/** Shady walk on columns along both sides of the court. */
	private void galleries() {
		int from = level >= 3 ? 8 : 6;
		int to = hallSouth - 4;
		int high = wall - 1;

		for (int side = -1; side <= 1; side += 2) {
			int row = side < 0 ? 5 : width - 6;

			for (int z = from; z <= to; z++) {
				int step = (z - from) % 4;
				c.fill(Math.min(row, row + 3 * side), high, z, Math.max(row, row + 3 * side), high, z, p.floor);
				c.set(row - side, high, z, p.roofStairs(side < 0 ? Direction.WEST : Direction.EAST));
				c.set(row, high - 1, z, p.trim);

				if (step == 0) {
					c.set(row, 1, z, BAND);
					c.fill(row, 2, z, row, high - 2, z, p.post);
				} else if (step == 2) {
					c.set(row + side, high - 1, z, p.hangingLight());
				} else {
					c.set(row, high - 2, z, p.stairs(step == 1 ? Direction.SOUTH : Direction.NORTH, true));
				}
			}
		}
	}

	/** Two long pools on either side of the way to the throne. */
	private void pools() {
		int near = 4;
		int far = level == 2 ? 6 : level == 3 ? 8 : 9;
		int from = level >= 3 ? 9 : 7;
		int to = hallSouth - 6;

		for (int side = -1; side <= 1; side += 2) {
			for (int off = near; off <= far; off++) {
				for (int z = from; z <= to; z++) {
					int x = mid + side * off;

					if (off == near || off == far || z == from || z == to) {
						c.fill(x, -2, z, x, 0, z, BAND);
						c.set(x, 1, z, p.slab());
						continue;
					}

					c.set(x, -2, z, p.floorInlay);
					c.footing(x, -3, z, p.plinth);
					c.fill(x, -1, z, x, 0, z, WATER);

					if (roll(x, 1, z) < 10) {
						c.set(x, 1, z, Blocks.LILY_PAD.defaultBlockState());
					}
				}
			}
		}
	}

	/** Tall portal in the outer wall with a tiled frame around the arch. */
	private void gate() {
		int half = level >= 3 ? 5 : 4;
		int top = wall + (level >= 3 ? 5 : 3);
		plaster(mid - half, 0, mid + half, 3, top);
		tiledFrame(1, half - 1, top);
		int high = level >= 3 ? 8 : 6;

		for (int z = 0; z <= 3; z++) {
			arch(mid, z, 2, high);
		}

		battlements(mid - half, 0, mid + half, 3, top + 1);
		c.set(mid, high, 2, p.hangingLight());

		for (int side = -1; side <= 1; side += 2) {
			c.banner(mid + side * (half - 1), high - 1, 0, Direction.SOUTH);
			opening(mid + side * half, wall + 1, 1);
		}

		// The front is set back a little so that arms and tiles have something to hang on.
		for (int dx = -half + 1; dx < half; dx++) {
			for (int y = 1; y < top; y++) {
				if (Math.abs(dx) != half - 1 || y != high - 1) {
					c.set(mid + dx, y, 0, AIR);
				}
			}
		}
	}

	/** Band of glazed tiles up the sides and across the top of a portal. */
	private void tiledFrame(int z, int half, int top) {
		for (int dx = -half; dx <= half; dx++) {
			c.set(mid + dx, top - 1, z, p.floorInlay);
		}

		for (int side = -1; side <= 1; side += 2) {
			c.fill(mid + side * half, 3, z, mid + side * half, top - 1, z, p.floorInlay);
		}

		c.fill(mid - half + 1, top - 2, z, mid + half - 1, top - 2, z, p.trim);
	}

	private void garden() {
		int north = depth - 8;

		for (int side = -1; side <= 1; side += 2) {
			int yard = side < 0 ? hallWest / 2 + 1 : width - 2 - hallWest / 2;

			if (level >= 3) {
				palm(mid + side * 11, hallSouth - 4, 8, side);
				palm(mid + side * 4, 6, 7, side);
				bed(yard, hallSouth + 9, side);
				bed(yard, north - 8, side);
				palm(yard, hallSouth + 9, 8, side);
				palm(yard, north - 8, 9, -side);
			} else {
				palm(mid + side * 8, hallSouth - 4, 6, side);
			}

			for (int z = hallSouth + 15; level >= 3 && z <= hallSouth + 17; z++) {
				awning(yard, z, side);
			}
		}
	}

	/** Patch of green kept alive by much carrying of water. */
	private void bed(int cx, int cz, int side) {
		BlockState[] plants = {Blocks.SHORT_GRASS.defaultBlockState(), Blocks.FERN.defaultBlockState(), Blocks.ALLIUM.defaultBlockState(), Blocks.ORANGE_TULIP.defaultBlockState()};

		for (int x = cx - 1; x <= cx + 1; x++) {
			for (int z = cz - 3; z <= cz + 3; z++) {
				c.set(x, 0, z, Blocks.GRASS_BLOCK.defaultBlockState());
				int roll = roll(x, 2, z);

				if (roll < 25) {
					c.set(x, 1, z, foliage(Blocks.JUNGLE_LEAVES));
				} else if (roll < 85) {
					c.set(x, 1, z, plants[roll % plants.length]);
				}
			}
		}
	}

	private void awning(int x, int z, int side) {
		for (int dx = -1; dx <= 1; dx++) {
			c.set(x + dx, 4, z, Blocks.WOOL.pick((z & 1) == 0 ? heraldry.field() : heraldry.charge()).defaultBlockState());
		}

		if ((z - hallSouth - 16) != 0) {
			c.fill(x - 1, 1, z, x - 1, 3, z, p.fence);
			c.fill(x + 1, 1, z, x + 1, 3, z, p.fence);
		} else {
			c.set(x, 1, z, barrel());
			c.set(x, 3, z, p.hangingLight());
		}
	}

	/** Date palm with a bent trunk and lamps under the crown. */
	private void palm(int x, int z, int high, int lean) {
		BlockState trunk = Blocks.JUNGLE_LOG.defaultBlockState();
		BlockState leaf = foliage(Blocks.JUNGLE_LEAVES);
		c.set(x, 0, z, Blocks.GRASS_BLOCK.defaultBlockState());
		int bend = high / 2;
		c.fill(x, 1, z, x, bend, z, trunk);
		c.fill(x + lean, bend, z, x + lean, high, z, trunk);
		int cx = x + lean;

		for (int[] way : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
			c.set(cx + way[0], high + 1, z + way[1], leaf);
			c.set(cx + 2 * way[0], high + 1, z + 2 * way[1], leaf);
			c.set(cx + 3 * way[0], high, z + 3 * way[1], leaf);
		}

		for (int dx = -1; dx <= 1; dx += 2) {
			for (int dz = -1; dz <= 1; dz += 2) {
				c.set(cx + dx, high + 1, z + dz, leaf);
				c.set(cx + 2 * dx, high, z + 2 * dz, leaf);
			}

			c.set(cx + dx, high, z, p.hangingLight());
		}

		c.set(cx, high + 1, z, leaf);
		c.set(cx, high + 2, z, leaf);
	}

	// --- the palace -----------------------------------------------------------------------------

	private void hall() {
		for (int x = hallWest; x <= hallEast; x++) {
			for (int z = hallSouth; z <= hallNorth; z++) {
				boolean border = x == hallWest + 2 || x == hallEast - 2 || z == hallSouth + 2 || z == hallNorth - 2;
				c.set(x, 0, z, border ? p.floorInlay : (x + z) % 2 == 0 ? p.floor : BAND);

				if (x == hallWest || x == hallEast || z == hallSouth || z == hallNorth) {
					plaster(x, z, x, z, eaves);
				} else {
					c.fill(x, 1, z, x, eaves, z, AIR);
				}
			}
		}

		if (strongroom) {
			plaster(hallWest + 1, throneWall, hallEast - 1, throneWall, eaves);
		}

		int bay = level >= 3 ? 6 : 5;

		for (int side = -1; side <= 1; side += 2) {
			int x = side < 0 ? hallWest : hallEast;
			Direction out = side < 0 ? Direction.WEST : Direction.EAST;

			for (int z = hallSouth; z <= hallNorth; z++) {
				int step = (z - hallSouth) % bay;

				if (step == 0 || z == hallNorth) {
					c.fill(x, 3, z, x, eaves, z, p.pillar(Direction.Axis.Y));
				} else if (step == bay / 2) {
					// Narrow windows with a carved lintel and a tile above.
					c.fill(x, 3, z, x, eaves - 3, z, p.glass);
					c.set(x, eaves - 2, z, p.trim);
					c.set(x, eaves - 1, z, p.floorInlay);
				}

				if ((z - hallSouth) % 2 == 1 && x + side >= 0 && x + side < width) {
					beamEnd(x + side, eaves, z, out);
				}
			}
		}

		for (int x = hallWest; x <= hallEast; x++) {
			int off = Math.abs(x - mid);

			for (int z : new int[] {hallSouth, hallNorth}) {
				if (off > 0 && off % bay == 0 || x == hallWest || x == hallEast) {
					c.fill(x, 3, z, x, eaves, z, p.pillar(Direction.Axis.Y));
				} else if (off > bay && off % bay == bay / 2) {
					c.fill(x, 3, z, x, eaves - 3, z, p.glass);
					c.set(x, eaves - 2, z, p.trim);
				}
			}
		}
	}

	private void roof() {
		int top = eaves + 1;

		for (int x = hallWest; x <= hallEast; x++) {
			for (int z = hallSouth; z <= hallNorth; z++) {
				c.set(x, top, z, inside(x - mid, z - domeZ, domeRadius - 1) ? AIR : x == hallWest || x == hallEast || z == hallSouth || z == hallNorth ? BAND : p.floor);
			}
		}

		battlements(hallWest, hallSouth, hallEast, hallNorth, top + 1);

		// Drum with a ring of windows, and the dome on it.
		int drum = level >= 2 ? 3 : 1;

		for (int dx = -domeRadius; dx <= domeRadius; dx++) {
			for (int dz = -domeRadius; dz <= domeRadius; dz++) {
				int x = mid + dx;
				int z = domeZ + dz;

				if (!inside(dx, dz, domeRadius)) {
					continue;
				}

				if (!edge(dx, dz, domeRadius)) {
					c.fill(x, top + 1, z, x, top + drum, z, AIR);
					continue;
				}

				// Panes only hold on to a straight wall: where the ring turns they would leave gaps.
				boolean straight = edge(dx - 1, dz, domeRadius) && edge(dx + 1, dz, domeRadius) || edge(dx, dz - 1, domeRadius) && edge(dx, dz + 1, domeRadius);

				for (int y = top + 1; y <= top + drum; y++) {
					boolean window = drum > 1 && y == top + 2 && straight && (dx + dz & 1) == 0;
					c.set(x, y, z, window ? p.glass : y == top + drum ? p.floorInlay : p.wall.at(x, y, z));
				}
			}
		}

		dome(mid, domeZ, top + drum + 1, domeRadius, true);

		// Lesser domes on the corners of the roof.
		if (level >= 3) {
			int small = level == 4 ? 3 : 2;

			for (int x : new int[] {hallWest + small + 1, hallEast - small - 1}) {
				for (int dx = -small; dx <= small; dx++) {
					for (int dz = -small; dz <= small; dz++) {
						if (inside(dx, dz, small)) {
							c.set(x + dx, top + 1, hallNorth - small - 1 + dz, BAND);
							c.set(x + dx, top + 2, hallNorth - small - 1 + dz, p.wall);
						}
					}
				}

				dome(x, hallNorth - small - 1, top + 3, small, false);
			}
		}
	}

	/** The front of the palace: a portal taller than the roof around a deep pointed arch. */
	private void portal() {
		int half = level >= 3 ? 6 : level == 2 ? 5 : 2;
		int top = eaves + (level >= 2 ? 5 : 2);
		int front = hallSouth - (level >= 2 ? 2 : 1);
		plaster(mid - half, front, mid + half, hallSouth, top);

		for (int x : new int[] {mid - half, mid + half}) {
			c.fill(x, 3, front, x, top, front, p.pillar(Direction.Axis.Y));
		}

		if (level < 2) {
			c.fill(mid - 1, 1, front, mid + 1, 3, front, AIR);
			c.set(mid - 1, 4, front, p.floorInlay);
			c.set(mid, 4, front, AIR);
			c.set(mid + 1, 4, front, p.floorInlay);
			c.set(mid, 5, front, p.trim);
			c.door(mid, 1, hallSouth, p.door(), Direction.NORTH, DoorHingeSide.LEFT);
			c.set(mid, 4, front, p.hangingLight());
			battlements(mid - half, front, mid + half, hallSouth, top + 1);
			c.banner(mid - half, 4, front - 1, Direction.SOUTH);
			c.banner(mid + half, 4, front - 1, Direction.SOUTH);
			return;
		}

		tiledFrame(front, half - 1, top);

		for (int z = front; z < hallSouth; z++) {
			arch(mid, z, 3, top - 4);
		}

		int door = level >= 3 ? 2 : 1;
		c.fill(mid - 2, 7, hallSouth, mid + 2, 7, hallSouth, p.floorInlay);
		c.fill(mid - 1, 8, hallSouth, mid + 1, top - 6, hallSouth, p.glass);
		arch(mid, hallSouth, door, level >= 3 ? 6 : 4);
		c.set(mid, top - 4, front, p.hangingLight());
		battlements(mid - half, front, mid + half, hallSouth, top + 1);

		for (int side = -1; side <= 1; side += 2) {
			c.banner(mid + side * (half - 1), eaves - 1, front - 1, Direction.SOUTH);
			c.set(mid + side * (half - 1), 1, front - 1, BAND);
			c.set(mid + side * (half - 1), 2, front - 1, p.light);
		}
	}

	private void interior() {
		runner(hallSouth + 1);
		int pier = switch (level) {
			case 4 -> 7;
			case 3 -> 6;
			case 2 -> 5;
			default -> 0;
		};

		if (pier > 0) {
			for (int side = -1; side <= 1; side += 2) {
				int x = mid + side * pier;
				Direction in = side < 0 ? Direction.EAST : Direction.WEST;

				for (int z : new int[] {domeZ - pier, domeZ + pier}) {
					if (z >= throneWall - 1 || z <= hallSouth + 1) {
						continue;
					}

					c.fill(x, 1, z, x, 2, z, BAND);
					c.fill(x, 3, z, x, eaves, z, p.pillar(Direction.Axis.Y));
					c.set(x, eaves - 1, z, p.floorInlay);
					c.banner(x - side, 6, z, in);
					c.set(x + side, eaves, z, p.stairs(in, true));
				}

				// Divans along the walls.
				for (int z = domeZ - 4; z <= domeZ + 4; z++) {
					c.set(side < 0 ? hallWest + 1 : hallEast - 1, 1, z, p.woodStairs(side < 0 ? Direction.WEST : Direction.EAST, false));

					if (z % 4 == 0) {
						c.set(side < 0 ? hallWest + 3 : hallEast - 3, 1, z, p.woodSlabTop());
						c.set(side < 0 ? hallWest + 3 : hallEast - 3, 2, z, p.light);
					}
				}
			}
		}

		// Lamps hang from the dome on a long chain.
		int peak = eaves + (level >= 2 ? 4 : 2) + domeRadius;
		int low = level >= 2 ? 7 : 5;
		c.fill(mid, low + 1, domeZ, mid, peak, domeZ, CHAIN);
		c.set(mid, low, domeZ, p.hangingLight());

		if (level >= 2) {
			c.set(mid, low + 1, domeZ, p.planks);

			for (int[] arm : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
				for (int k = 1; k <= (level >= 3 ? 2 : 1); k++) {
					c.set(mid + arm[0] * k, low + 1, domeZ + arm[1] * k, p.fence);
					c.set(mid + arm[0] * k, low, domeZ + arm[1] * k, p.hangingLight());
				}
			}
		}

		for (int x : new int[] {hallWest + 1, hallEast - 1}) {
			c.set(x, 1, hallSouth + (level >= 2 ? 5 : 1), p.light);
			c.set(x, 1, throneWall - 1, p.light);
		}
	}
}
