package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;

/**
 * The castles of the royal culture. The greatest have a moat with a timber bridge, a curtain wall with
 * round towers and a gatehouse, and behind the courtyard a steep-roofed hall between towers of uneven
 * height. Smaller ones lose the moat first, then the wall, down to a manor with a turret.
 */
final class RoyalCastle extends CastleArt {
	private static final int BAY = 5;

	private enum Cap {
		/** Battlements on corbels. */
		CROWN,
		/** A wider top room under a tall pointed roof. */
		CONE,
		/** A low lookout room no wider than the shaft. */
		TURRET,
		/** The same, with a stone needle growing out of the roof. */
		SPIRE
	}

	private enum Side {
		FRONT(Direction.NORTH),
		REAR(Direction.SOUTH),
		LEFT(Direction.EAST),
		RIGHT(Direction.WEST);

		final Direction inward;

		Side(Direction inward) {
			this.inward = inward;
		}
	}

	private final boolean moat;
	private final boolean walled;
	/** Rings of the outer and inner face of the curtain wall, counted from the edge of the plot. */
	private final int face;
	private final int back;
	private final int walk;
	/** First z of the steps up to the wall walk. */
	private final int steps;

	RoyalCastle(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, CastleDesign.Frame frame, int level) {
		super(piece, canvas, palette, frame, level);
		this.moat = level >= 3;
		this.walled = level >= 2;
		this.face = moat ? 5 : 1;
		this.back = moat ? 7 : 2;
		this.walk = moat ? 8 : 5;
		this.steps = hallSouth + 6;
	}

	@Override
	void draw() {
		ground();

		if (walled) {
			curtain();
		}

		hall();
		hallRoof();

		if (level >= 3) {
			facade();
		} else {
			porch();
		}

		// The towers of the hall rise to different heights, as if each king had added his own.
		switch (level) {
			case 0 -> {
				tower(9, hallSouth + 2, 2, 11, Cap.TURRET, 1, false);
				opening(7, 1, hallSouth + 2);
			}
			case 1 -> {
				tower(hallWest, hallSouth + 3, 3, 15, Cap.TURRET, 1, false);
				opening(hallWest + 3, 1, hallSouth + 3);
			}
			case 2 -> {
				tower(hallWest, hallNorth - 3, 3, 25, Cap.SPIRE, 1, false);
				opening(hallWest + 3, 1, hallNorth - 3);
			}
			case 3 -> {
				tower(hallWest + 1, hallSouth, 3, 24, Cap.CONE, 1, false);
				tower(hallEast - 1, hallSouth, 3, 30, Cap.SPIRE, 1, false);
				tower(hallWest, hallNorth - 4, 4, 35, Cap.SPIRE, 1, false);
				opening(hallWest + 4, 1, hallSouth + 1);
				opening(hallEast - 4, 1, hallSouth + 1);
				opening(hallWest + 4, 1, hallNorth - 4);
			}
			default -> {
				tower(hallWest + 1, hallSouth, 4, 28, Cap.CONE, 1, false);
				tower(hallEast - 1, hallSouth, 4, 35, Cap.SPIRE, 1, false);
				tower(hallWest, hallNorth - 4, 5, 40, Cap.SPIRE, 1, false);
				tower(hallEast, hallNorth - 3, 3, 27, Cap.CONE, -1, false);
				opening(hallWest + 5, 1, hallSouth + 1);
				opening(hallEast - 5, 1, hallSouth + 1);
				opening(hallWest + 5, 1, hallNorth - 4);
				opening(hallEast - 3, 1, hallNorth - 3);
			}
		}

		if (level >= 3) {
			for (int y : new int[] {14, 9}) {
				c.banner(hallWest + 1, y, hallSouth - level - 1, Direction.SOUTH);
				c.banner(hallEast - 1, y, hallSouth - level - 1, Direction.SOUTH);
			}
		}

		if (walled) {
			int near = moat ? 8 : 4;
			int radius = moat ? 4 : 3;
			tower(near, near, radius, moat ? 15 : 9, Cap.CROWN, 1, true);
			tower(width - 1 - near, near, radius, moat ? 17 : 9, moat ? Cap.TURRET : Cap.CROWN, 1, true);
			tower(near, depth - 1 - near, radius, moat ? 20 : 14, Cap.TURRET, -1, true);
			tower(width - 1 - near, depth - 1 - near, radius, moat ? 15 : 9, Cap.CROWN, -1, true);
			walkDoors(near, radius);
		}

		if (moat) {
			gatehouse();
			bridge();
		} else if (walled) {
			gate();
		}

		interior();
		throne(p.trim);
		hanging(level >= 3 ? eaves + 2 : eaves - 1);

		if (level >= 3) {
			canopy();
		}

		if (strongroom) {
			switch (level) {
				case 2 -> treasury(hallWest + 4, hallEast - 1);
				case 3 -> treasury(hallWest + 5, hallEast - 1);
				default -> treasury(hallWest + 6, hallEast - 4);
			}
		}

		courtyard();
	}

	// --- ground and water -----------------------------------------------------------------------

	private void ground() {
		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				clearColumn(x, z);
				int ring = ring(x, z);

				if (moat && ring >= 1 && ring < face) {
					c.set(x, 0, z, AIR);
					c.fill(x, -3, z, x, -1, z, WATER);
					c.set(x, -4, z, roll(x, 1, z) < 40 ? Blocks.GRAVEL.defaultBlockState() : Blocks.MUD.defaultBlockState());
					c.footing(x, -5, z, p.plinth);

					if (roll(x, 2, z) < 18) {
						c.set(x, -3, z, Blocks.SEAGRASS.defaultBlockState());
					}

					if (roll(x, 0, z) < 7) {
						c.set(x, 0, z, Blocks.LILY_PAD.defaultBlockState());
					}

					continue;
				}

				// Solid banks, or the moat would drain into the first cave next to it.
				if (moat && (ring == 0 || ring == face)) {
					for (int y = -4; y <= 0; y++) {
						stone(x, y, z);
					}

					c.footing(x, -5, z, p.plinth);

					if (ring == 0) {
						rim(x, z);
					}

					continue;
				}

				int away = Math.abs(x - mid);
				boolean path = switch (level) {
					case 0, 1 -> away <= 1;
					case 2 -> away <= 2 || z >= 4 && z <= 13 && away + Math.abs(z - 9) <= 7;
					default -> away <= 3 || z >= 10 && z <= 23 && away + Math.abs(z - 16) <= 11;
				};

				if (path || ring == 0) {
					c.set(x, 0, z, p.rampart.at(x, 0, z, 0.6));
				} else {
					c.set(x, 0, z, roll(x, 3, z) < 25 ? p.road.at(x, 0, z) : Blocks.GRASS_BLOCK.defaultBlockState());
				}

				c.footing(x, -1, z, p.plinth);

				if (ring == 0 && !walled) {
					rim(x, z);
				}
			}
		}
	}

	/** A knee-high wall keeps the townsfolk out of the water. */
	private void rim(int x, int z) {
		if (z == 0 && Math.abs(x - mid) <= 2) {
			return;
		}

		c.set(x, 1, z, p.post);

		if ((x + z) % 10 == 3) {
			c.set(x, 2, z, p.light);
		} else if (roll(x, 5, z) < 22) {
			c.set(x, 1, z, leaves(x, z));
		}
	}

	// --- curtain wall ---------------------------------------------------------------------------

	private int length(Side side) {
		return side == Side.FRONT || side == Side.REAR ? width : depth;
	}

	private int sideX(Side side, int along, int ring) {
		return switch (side) {
			case FRONT, REAR -> along;
			case LEFT -> ring;
			case RIGHT -> width - 1 - ring;
		};
	}

	private int sideZ(Side side, int along, int ring) {
		return switch (side) {
			case LEFT, RIGHT -> along;
			case FRONT -> ring;
			case REAR -> depth - 1 - ring;
		};
	}

	private void curtain() {
		int corner = moat ? 8 : 7;

		for (Side side : Side.values()) {
			int end = length(side) - 1 - face;

			for (int along = face; along <= end; along++) {
				for (int ring = face; ring <= back; ring++) {
					stone(sideX(side, along, ring), 1, sideZ(side, along, ring), sideX(side, along, ring), walk, sideZ(side, along, ring));
				}

				parapet(side, along);

				int middle = Math.abs(along - length(side) / 2);
				boolean clear = along > face + corner && along < end - corner;

				if (clear && (side != Side.FRONT || middle > (moat ? 11 : 5))) {
					if (middle % 6 == 3) {
						buttress(side, along);
					} else if (middle % 6 == 0) {
						int x = sideX(side, along, face);
						int z = sideZ(side, along, face);
						c.fill(x, 3, z, x, 4, z, Blocks.IRON_BARS.defaultBlockState());
					}
				}

				if (moat && side != Side.REAR && clear) {
					arcade(side, along, middle);
				}
			}
		}

		if (moat) {
			hoarding(Side.LEFT, hallSouth + 1, hallSouth + 13);
			hoarding(Side.RIGHT, hallSouth + 1, hallSouth + 13);
		}

		// Flights of steps up to the wall walk, one in each side yard.
		for (int x : new int[] {back + 1, back + 2, width - 3 - back, width - 2 - back}) {
			for (int i = 0; i < walk; i++) {
				if (i > 0) {
					stone(x, 1, steps + i, x, i, steps + i);
				}

				c.set(x, i + 1, steps + i, p.stairs(Direction.NORTH, false));
			}

			stone(x, 1, steps + walk, x, walk, steps + 1 + walk);
		}
	}

	/** Walkway edge on corbels, one block out over the moat. */
	private void parapet(Side side, int along) {
		int x = sideX(side, along, face - 1);
		int z = sideZ(side, along, face - 1);
		c.set(x, walk, z, p.stairs(side.inward, true));
		stone(x, walk + 1, z, x, walk + 1, z);

		if (along % 4 < 2) {
			stone(x, walk + 2, z, x, walk + 2, z);
			c.set(x, walk + 3, z, p.slab());
		}

		if (along % 4 == 1) {
			c.set(x, walk - 1, z, p.stairs(side.inward, true));
		}
	}

	private void buttress(Side side, int along) {
		int x = sideX(side, along, face - 1);
		int z = sideZ(side, along, face - 1);
		stone(x, -4, z, x, walk - 3, z);
		c.set(x, walk - 2, z, p.stairs(side.inward, false));
		c.footing(x, -5, z, p.plinth);

		// Greenery that has taken hold of the old stones.
		for (int step = -1; step <= 1; step += 2) {
			int bx = sideX(side, along + step, face - 1);
			int bz = sideZ(side, along + step, face - 1);

			for (int y = 1 + roll(bx, 7, bz) % 3; y <= 3 + roll(bx, 8, bz) % 4; y++) {
				c.set(bx, y, bz, leaves(bx, bz + y));
			}
		}
	}

	/** Blind arches on the side of the courtyard. */
	private void arcade(Side side, int along, int middle) {
		int x = sideX(side, along, back);
		int z = sideZ(side, along, back);
		int bay = middle % 4;

		if (bay == 2) {
			c.fill(x, 1, z, x, walk - 1, z, p.pillar(Direction.Axis.Y));
			return;
		}

		c.fill(x, 1, z, x, walk - 4, z, AIR);

		if (bay == 0) {
			c.set(x, walk - 3, z, p.hangingLight());
		}
	}

	/** Roofed timber gallery on top of the wall. */
	private void hoarding(Side side, int from, int to) {
		Direction outward = side.inward.getOpposite();

		for (int along = from; along <= to; along++) {
			int x = sideX(side, along, face - 1);
			int z = sideZ(side, along, face - 1);
			boolean post = (along - from) % 4 == 0;
			c.fill(x, walk + 1, z, x, walk + 3, z, post ? p.pillar(Direction.Axis.Y) : p.floor);

			if ((along - from) % 4 == 2) {
				c.set(x, walk + 2, z, AIR);
			}

			if (post) {
				c.fill(sideX(side, along, back), walk + 1, sideZ(side, along, back), sideX(side, along, back), walk + 3, sideZ(side, along, back), p.fence);
				c.set(sideX(side, along, face - 2), walk + 1, sideZ(side, along, face - 2), p.woodStairs(side.inward, true));
			}
		}

		for (int along = from - 1; along <= to + 1; along++) {
			for (int s = 0; s < 3; s++) {
				c.set(sideX(side, along, face - 2 + s), walk + 4 + s, sideZ(side, along, face - 2 + s), p.woodStairs(side.inward, false));
				c.set(sideX(side, along, back + 1 - s), walk + 4 + s, sideZ(side, along, back + 1 - s), p.woodStairs(outward, false));
			}

			if ((along - from) % 8 == 4) {
				c.set(sideX(side, along, face), walk + 5, sideZ(side, along, face), p.planks);
				c.set(sideX(side, along, face), walk + 4, sideZ(side, along, face), p.hangingLight());
			}
		}
	}

	// --- round towers ---------------------------------------------------------------------------

	/**
	 * @param top       height of the last row of the shaft
	 * @param ladder    side the ladder stands on, +1 for north and -1 for south
	 * @param waterside true for towers that stand with one foot in the moat
	 */
	private void tower(int cx, int cz, int radius, int top, Cap cap, int ladder, boolean waterside) {
		int room = cap == Cap.CROWN ? top : cap == Cap.TURRET ? top - 4 : top - 5;
		int reach = radius + 2;

		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				int x = cx + dx;
				int z = cz + dz;

				if (!c.covers(x, z)) {
					continue;
				}

				if (inside(dx, dz, radius)) {
					boolean wall = edge(dx, dz, radius);
					c.footing(x, waterside ? -5 : -1, z, p.plinth);

					if (waterside) {
						stone(x, -4, z, x, 0, z);
					}

					c.set(x, 0, z, wall ? p.trim : p.floorInlay);

					if (wall) {
						stone(x, 1, z, x, top, z);
					} else {
						for (int y = 1; y <= top; y++) {
							c.set(x, y, z, y % 8 == 0 || y == room ? p.floor : AIR);
						}
					}
				} else if (collar(dx, dz, radius)) {
					// A sloping foot, a moulding halfway up, and corbels under the wider top.
					Direction in = inward(dx, dz);

					if (waterside && ring(x, z) < face) {
						stone(x, -4, z, x, 1, z);
						c.set(x, 2, z, p.stairs(in, false));
						c.footing(x, -5, z, p.plinth);
					}

					if (top > 20) {
						int band = room * 2 / 3;
						c.set(x, band, z, p.stairs(in, true));
						c.set(x, band + 1, z, p.stairs(in, false));
					}

					c.set(x, room, z, p.stairs(in, true));

					if (cap == Cap.TURRET) {
						c.set(x, room + 1, z, p.slab());
					}
				}
			}
		}

		slits(cx, cz, radius, room, ladder);

		if (cap == Cap.CROWN) {
			crown(cx, cz, radius + 1, top + 1);
		} else {
			int head = cap == Cap.TURRET ? radius : radius + 1;
			topRoom(cx, cz, head, room + 1, top);
			cone(cx, cz, top + 1, head + 1, cap == Cap.SPIRE);

			for (Direction way : Direction.Plane.HORIZONTAL) {
				c.set(cx + way.getStepX() * (head + 1), top, cz + way.getStepZ() * (head + 1), p.hangingLight());
			}
		}

		// The ladder goes in last, through every floor.
		int lz = cz + ladder * (radius - 1);
		ladder(cx, 1, room, lz, ladder > 0 ? Direction.SOUTH : Direction.NORTH);

		for (int y = 1; y <= room + 1; y += 8) {
			int level = y > room ? room + 1 : y;
			c.set(cx + 1, level, cz - ladder * (radius - 2), p.light);
		}

		c.set(cx - 1, room + 1, cz - ladder * (radius - 2), p.light);
	}

	/** Narrow windows that climb around the tower. */
	private void slits(int cx, int cz, int radius, int room, int ladder) {
		if (radius < 3) {
			return;
		}

		int turn = 0;

		for (int y = room > 16 ? 11 : 4; y + 2 < room; y += 5, turn++) {
			for (Direction way : new Direction[] {Direction.WEST, Direction.EAST, ladder > 0 ? Direction.SOUTH : Direction.NORTH}) {
				// Local south is the low z side.
				int dx = way == Direction.WEST ? -radius : way == Direction.EAST ? radius : 0;
				int dz = way == Direction.SOUTH ? -radius : way == Direction.NORTH ? radius : 0;

				if ((turn + (dx == 0 ? 1 : 0)) % 2 == 0) {
					c.fill(cx + dx, y, cz + dz, cx + dx, y + 2, cz + dz, p.glass);
					c.set(cx + dx - Integer.signum(dx), y + 1, cz + dz - Integer.signum(dz), GLOW);
					c.set(cx + dx, y + 3, cz + dz, p.trim);
					c.set(cx + dx, y - 1, cz + dz, p.trim);
				}
			}
		}
	}

	private void crown(int cx, int cz, int radius, int y) {
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				if (!edge(dx, dz, radius)) {
					continue;
				}

				stone(cx + dx, y, cz + dz, cx + dx, y, cz + dz);

				if (Math.floorMod((int) Math.round(Math.atan2(dz, dx) / Math.PI * 8), 2) == 0) {
					stone(cx + dx, y + 1, cz + dz, cx + dx, y + 1, cz + dz);
					c.set(cx + dx, y + 2, cz + dz, p.slab());
				}
			}
		}
	}

	/** Timber-framed room with windows all around. */
	private void topRoom(int cx, int cz, int radius, int bottom, int top) {
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				int x = cx + dx;
				int z = cz + dz;

				if (!inside(dx, dz, radius)) {
					continue;
				}

				if (!edge(dx, dz, radius)) {
					c.fill(x, bottom, z, x, top, z, AIR);
					continue;
				}

				int off = Math.min(Math.abs(dx), Math.abs(dz));

				if (off == 1) {
					c.fill(x, bottom, z, x, top, z, p.pillar(Direction.Axis.Y));
				} else if (off == 0) {
					c.set(x, bottom, z, p.floor);
					c.fill(x, bottom + 1, z, x, top - 1, z, p.glass);
					c.set(x, top, z, p.pillar(dx == 0 ? Direction.Axis.X : Direction.Axis.Z));
				} else {
					stone(x, bottom, z, x, top, z);
				}
			}
		}
	}

	/** Pointed roof: a wide flared brim that narrows quickly, shingle by shingle. */
	private void cone(int cx, int cz, int base, int radius, boolean spire) {
		int height = radius * 5 / 2 - (spire ? 1 : 0);

		for (int y = 0; y <= height; y++) {
			double here = taper(y, height, radius);
			double above = taper(y + 1, height, radius);

			for (int dx = -radius; dx <= radius; dx++) {
				for (int dz = -radius; dz <= radius; dz++) {
					if (!inside(dx, dz, here)) {
						continue;
					}

					Direction in = inward(dx, dz);
					boolean rim = !inside(dx - in.getStepX(), dz + in.getStepZ(), here);

					if (rim && !inside(dx, dz, above) && here > 0.7) {
						c.set(cx + dx, base + y, cz + dz, p.woodStairs(in, false));
					} else if (!inside(dx, dz, here - 1.8) || here < 2) {
						c.set(cx + dx, base + y, cz + dz, p.planks);
					} else {
						c.set(cx + dx, base + y, cz + dz, AIR);
					}
				}
			}
		}

		int tip = base + height;

		if (spire) {
			// Thick where it breaks through the shingles, then thinner twice, with a ledge at each step.
			int from = base + height * 2 / 5;
			int wide = base + height * 3 / 4;
			int thin = tip + 4;

			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					int far = dx * dx + dz * dz;

					if (far <= 5 && far > 1) {
						c.fill(cx + dx, from, cz + dz, cx + dx, wide, cz + dz, p.wall);
						c.set(cx + dx, wide + 1, cz + dz, p.stairs(inward(dx, dz), false));
					} else if (far == 1) {
						c.fill(cx + dx, from, cz + dz, cx + dx, thin, cz + dz, p.wall);
						c.set(cx + dx, thin + 1, cz + dz, p.stairs(inward(dx, dz), false));
					} else if (far == 0) {
						c.fill(cx, from, cz, cx, thin + 3, cz, p.wall);
					}
				}
			}

			tip = thin + 3;
		}

		c.fill(cx, tip + 1, cz, cx, tip + 2, cz, p.post);
		c.set(cx, tip + 3, cz, rod());
	}

	private static double taper(int y, int height, int radius) {
		if (y > height) {
			return -1;
		}

		double left = 1 - (double) y / height;
		return (radius - 0.9) * left + 0.9 * left * left * left * left;
	}

	/** Openings from the wall walk into the corner towers. */
	private void walkDoors(int near, int radius) {
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				int ring = Math.min(near + dx, near + dz);

				if (!edge(dx, dz, radius) || ring <= face || ring > back || Math.max(dx, dz) < 2) {
					continue;
				}

				for (int x : new int[] {near + dx, width - 1 - near - dx}) {
					opening(x, walk + 1, near + dz);
					opening(x, walk + 1, depth - 1 - near - dz);
				}
			}
		}
	}

	// --- gatehouse and bridge -------------------------------------------------------------------

	private void gatehouse() {
		tower(mid - 6, 7, 3, 18, Cap.CROWN, 1, true);
		tower(mid + 6, 7, 3, 18, Cap.CROWN, 1, true);

		int x0 = mid - 3;
		int x1 = mid + 3;
		stone(x0, 1, 5, x1, 12, 9);

		// The gateway itself, with a raised portcullis.
		for (int z = 4; z <= 10; z++) {
			for (int x = mid - 2; x <= mid + 2; x++) {
				c.set(x, 0, z, p.rampart.at(x, 0, z, 0.6));
			}
		}

		c.fill(mid - 2, 1, 3, mid + 2, 6, 10, AIR);

		for (int z : new int[] {5, 9}) {
			c.set(mid - 2, 6, z, p.stairs(Direction.WEST, true));
			c.set(mid + 2, 6, z, p.stairs(Direction.EAST, true));
		}

		BlockState bars = Blocks.IRON_BARS.defaultBlockState();
		c.fill(mid - 2, 5, 6, mid + 2, 6, 6, bars);

		for (int dx = -2; dx <= 2; dx += 2) {
			c.set(mid + dx, 4, 6, bars);
		}

		c.set(mid, 6, 8, p.hangingLight());

		// Guard room above the gate, open to the walk on both sides.
		c.fill(x0 + 1, walk, 6, x1 - 1, walk, 8, p.floor);
		c.fill(x0 + 1, walk + 1, 5, x1 - 1, walk + 3, 8, AIR);

		for (int x : new int[] {mid - 9, mid - 3, mid + 3, mid + 9}) {
			c.fill(x, walk + 1, 7, x, walk + 2, 7, AIR);
		}

		// Timber oriel hanging over the bridge.
		c.fill(x0, walk, 3, x1, walk, 4, p.floor);

		for (int x = x0; x <= x1; x++) {
			c.set(x, walk - 1, 4, p.stairs(Direction.NORTH, true));
			boolean post = (x - mid) % 3 == 0;
			c.set(x, walk, 3, p.pillar(Direction.Axis.X));
			c.fill(x, walk + 1, 3, x, walk + 3, 3, post ? p.pillar(Direction.Axis.Y) : p.floor);

			if (!post) {
				c.set(x, walk + 2, 3, p.glass);
			}
		}

		c.fill(x0, walk + 1, 4, x0, walk + 3, 4, p.floor);
		c.fill(x1, walk + 1, 4, x1, walk + 3, 4, p.floor);
		c.fill(x0 + 1, walk + 1, 4, x1 - 1, walk + 3, 4, AIR);
		c.set(mid - 2, walk + 1, 8, p.light);
		c.set(mid + 2, walk + 1, 8, p.light);

		loft(walk + 4, 2, 10);
		c.banner(mid, walk + 6, 2, Direction.SOUTH);
		c.banner(mid - 6, 13, 3, Direction.SOUTH);
		c.banner(mid + 6, 13, 3, Direction.SOUTH);
	}

	/** Steep little roof over the house on top of a gate, with timbered gables. */
	private void loft(int line, int front, int rear) {
		for (int s = 0; s <= 4; s++) {
			int west = mid - 4 + s;
			int east = mid + 4 - s;

			for (int z = front; z <= rear; z++) {
				if (west == east) {
					c.set(west, line + 2 * s - 2, z, p.planks);
					c.set(west, line + 2 * s - 1, z, p.woodSlab());
					continue;
				}

				int y = line + 2 * s - Math.min(s, 1);
				c.set(west, y, z, p.woodStairs(Direction.EAST, false));
				c.set(east, y, z, p.woodStairs(Direction.WEST, false));

				if (s > 0) {
					c.set(west, y - 1, z, p.planks);
					c.set(east, y - 1, z, p.planks);
				}
			}

			if (s > 0 && west < east) {
				for (int z : new int[] {front + 1, rear - 1}) {
					for (int x = west + 1; x < east; x++) {
						c.fill(x, line + 2 * s - 3, z, x, line + 2 * s - 1, z, p.floor);
					}
				}
			}
		}

		for (int z : new int[] {front + 1, rear - 1}) {
			c.fill(mid - 2, line, z, mid + 2, line, z, p.pillar(Direction.Axis.X));
		}

		c.fill(mid, line + 1, front + 1, mid, line + 4, front + 1, p.pillar(Direction.Axis.Y));
	}

	/** The gate of a castle without a moat: two piers with a timber guard house across them. */
	private void gate() {
		stone(mid - 3, 1, 0, mid + 3, walk, 3);
		c.fill(mid - 1, 1, 0, mid + 1, 4, 3, AIR);

		for (int z : new int[] {0, 3}) {
			c.set(mid - 1, 4, z, p.stairs(Direction.WEST, true));
			c.set(mid + 1, 4, z, p.stairs(Direction.EAST, true));
		}

		c.set(mid, 4, 2, p.hangingLight());

		for (int x = mid - 3; x <= mid + 3; x++) {
			boolean post = (x - mid) % 3 == 0;

			for (int z = 1; z <= 3; z++) {
				boolean end = Math.abs(x - mid) == 3;

				if (z == 1 || z == 3 || end) {
					c.fill(x, walk + 1, z, x, walk + 3, z, post && z != 2 ? p.pillar(Direction.Axis.Y) : p.floor);
				} else {
					c.fill(x, walk + 1, z, x, walk + 3, z, AIR);
				}
			}

			c.fill(x, walk + 1, 0, x, walk + 3, 0, AIR);

			if (!post) {
				c.set(x, walk + 2, 1, p.glass);
			}
		}

		opening(mid - 3, walk + 1, 2);
		opening(mid + 3, walk + 1, 2);
		c.set(mid, walk + 1, 2, p.light);
		loft(walk + 4, 0, 4);
		c.banner(mid, walk + 6, 0, Direction.SOUTH);

		for (int side = -1; side <= 1; side += 2) {
			c.set(mid + side * 2, walk, 0, p.stairs(Direction.NORTH, true));
			c.set(mid + side * 4, 1, 0, p.post);
			c.set(mid + side * 4, 2, 0, p.light);
		}
	}

	private void bridge() {
		for (int z = 0; z < face - 1; z++) {
			c.fill(mid - 2, 0, z, mid + 2, 0, z, p.floor);

			for (int x : new int[] {mid - 3, mid + 3}) {
				c.set(x, 0, z, p.pillar(Direction.Axis.Z));
				c.set(x, 1, z, p.fence);
			}
		}

		c.fill(mid - 2, 1, 0, mid + 2, 3, 3, AIR);

		for (int x : new int[] {mid - 3, mid + 3}) {
			c.fill(x, 1, 0, x, 2, 0, p.pillar(Direction.Axis.Y));
			c.set(x, 3, 0, p.light);
			// Piles in the water.
			c.fill(x, -3, 2, x, -1, 2, p.pillar(Direction.Axis.Y));
		}
	}

	// --- the hall -------------------------------------------------------------------------------

	private void hall() {
		c.fill(hallWest - 1, 1, hallSouth, hallEast + 1, eaves + 1, hallNorth, AIR);
		int beam = eaves - 2;

		for (int x = hallWest; x <= hallEast; x++) {
			for (int z = hallSouth; z <= hallNorth; z++) {
				boolean border = x <= hallWest + 1 || x >= hallEast - 1 || z <= hallSouth + 1 || z >= hallNorth - 1;
				boolean tile = level >= 2 && (x - mid) % 4 == 0 && (z - hallSouth) % 4 == 0;
				c.set(x, 0, z, border || tile ? p.floorInlay : p.floor);

				if (x == hallWest || x == hallEast || z == hallSouth || z == hallNorth) {
					stone(x, 1, z, x, beam - 1, z);
				}
			}
		}

		if (strongroom) {
			stone(hallWest + 1, 1, throneWall, hallEast - 1, eaves, throneWall);
		}

		BlockState post = p.pillar(Direction.Axis.Y);

		for (int x : new int[] {hallWest, hallEast}) {
			int out = x == hallWest ? -1 : 1;
			Direction toWall = out < 0 ? Direction.EAST : Direction.WEST;

			for (int z = hallSouth; z <= hallNorth; z++) {
				int bay = (z - hallSouth) % BAY;
				c.set(x, beam, z, p.pillar(Direction.Axis.Z));
				c.fill(x, beam + 1, z, x, eaves, z, bay == 0 ? post : p.floor);

				if (bay == 0 && z > hallSouth && z < hallNorth) {
					if (level >= 2) {
						stone(x + out, 1, z, x + out, beam - 3, z);
						c.set(x + out, beam - 2, z, p.stairs(toWall, false));
						c.footing(x + out, 0, z, p.plinth);
					}

					c.set(x + out, beam, z, p.pillar(Direction.Axis.X));
				} else if (bay == 2 || bay == 3) {
					if (level >= 2) {
						c.fill(x, level >= 3 ? 4 : 3, z, x, beam - 2, z, p.glass);
						c.set(x, beam - 1, z, p.stairs(bay == 2 ? Direction.SOUTH : Direction.NORTH, true));
						c.set(x, level >= 3 ? 3 : 2, z, p.trim);
						c.set(x, beam + 1, z, p.glass);
					} else {
						c.fill(x, 2, z, x, beam - 1, z, p.glass);
					}
				}
			}
		}

		for (int x = hallWest; x <= hallEast; x++) {
			for (int z : new int[] {hallSouth, hallNorth}) {
				c.set(x, beam, z, p.pillar(Direction.Axis.X));
				c.fill(x, beam + 1, z, x, eaves, z, (x - mid) % 3 == 0 || x == hallWest || x == hallEast ? post : p.floor);
			}
		}
	}

	/** Height of the roof a number of steps in from the eaves: gentle at first, then steep. */
	private int pitch(int step) {
		return eaves + (step <= 2 ? step : step + (step - 1) / 2);
	}

	private void hallRoof() {
		int half = mid - hallWest + 1;

		for (int s = 0; s <= half; s++) {
			int west = hallWest - 1 + s;
			int east = hallEast + 1 - s;
			int y = pitch(s);
			int below = s == 0 ? y : pitch(s - 1) + 1;

			for (int z = hallSouth - 1; z <= hallNorth + 1; z++) {
				boolean verge = z == hallSouth - 1 || z == hallNorth + 1;

				for (int x : new int[] {west, east}) {
					c.fill(x, Math.min(below, y), z, x, y, z, verge ? p.pillar(Direction.Axis.Z) : p.planks);
					c.set(x, y, z, p.woodStairs(x == west ? Direction.EAST : Direction.WEST, false));
				}

				if (west == east) {
					c.set(west, y, z, p.planks);
					c.set(west, y + 1, z, z % 2 == 0 ? p.woodSlab() : p.fence);
				}
			}

			// Timber-framed gables, and a full wall behind the throne.
			for (int x = west + 1; x < east; x++) {
				for (int high = y; high <= pitch(s + 1) && s < half; high++) {
					boolean beam = (x - mid) % 3 == 0;
					boolean rail = high == eaves + 1 || high == eaves + 7 || high == eaves + 12;
					BlockState frame = rail ? p.pillar(Direction.Axis.X) : beam ? p.pillar(Direction.Axis.Y) : p.floor;

					if (high < pitch(Math.min(x - (hallWest - 1), hallEast + 1 - x))) {
						c.set(x, high, hallSouth, frame);
						c.set(x, high, hallNorth, frame);

						if (high > eaves && strongroom) {
							stone(x, high, throneWall, x, high, throneWall);
						}
					}
				}
			}
		}

		if (level >= 2) {
			for (int z : level == 2 ? new int[] {hallSouth + 10} : new int[] {hallSouth + 8, hallSouth + (level == 4 ? 17 : 15)}) {
				dormer(hallWest - 1, 1, z);
				dormer(hallEast + 1, -1, z);
			}
		}

		// Kitchen chimney.
		int from = throneWall - 3;
		int top = eaves + half;
		stone(hallEast - 3, pitch(3), from, hallEast - 2, top, from + 1);
		c.fill(hallEast - 3, top + 1, from, hallEast - 2, top + 1, from + 1, p.slab());
		c.set(hallEast - 3, top + 1, from, Blocks.CAMPFIRE.defaultBlockState());
		c.set(hallEast - 2, top + 1, from + 1, Blocks.CAMPFIRE.defaultBlockState());
	}

	/** Small gabled window that looks out of the roof. */
	private void dormer(int eave, int in, int z) {
		int ridge = eaves + 7;

		for (int s = 1; s <= 8; s++) {
			int x = eave + in * s;
			int roof = pitch(s);

			for (int dz = -2; dz <= 2; dz++) {
				int y = ridge - Math.abs(dz);

				if (y > roof) {
					c.set(x, y, z + dz, dz == 0 ? p.woodSlab() : p.woodStairs(dz < 0 ? Direction.NORTH : Direction.SOUTH, false));

					if (dz == 0 && y - 1 > roof) {
						c.set(x, y - 1, z, p.planks);
					}
				}

				if (s >= 2 && Math.abs(dz) == 1) {
					c.fill(x, roof + 1, z + dz, x, ridge - 2, z + dz, s == 2 ? p.pillar(Direction.Axis.Y) : p.floor);
				}
			}

			if (s == 2) {
				c.fill(x, roof + 1, z, x, ridge - 3, z, p.glass);
				c.set(x, ridge - 2, z, p.floor);
				c.fill(x + in, roof + 1, z, x + in, ridge - 3, z, GLOW);
			}
		}

		c.set(eave + in, eaves + 2, z, p.woodStairs(in > 0 ? Direction.WEST : Direction.EAST, true));
	}

	/** The front of a great hall: an arched door under a timber balcony and a great window. */
	private void facade() {
		int wing = level;
		c.fill(mid - 3, 1, hallSouth, mid + 3, 6, hallSouth, p.trim);
		c.fill(mid - 2, 1, hallSouth, mid + 2, 5, hallSouth, AIR);
		c.set(mid - 2, 5, hallSouth, p.stairs(Direction.WEST, true));
		c.set(mid + 2, 5, hallSouth, p.stairs(Direction.EAST, true));

		c.fill(mid - wing, 6, hallSouth - 3, mid + wing, 6, hallSouth - 1, p.floor);

		for (int x = mid - wing; x <= mid + wing; x++) {
			c.set(x, 6, hallSouth - 3, p.pillar(Direction.Axis.X));
			c.set(x, 7, hallSouth - 3, p.fence);
		}

		for (int side = -1; side <= 1; side += 2) {
			int x = mid + side * wing;
			c.fill(x, 1, hallSouth - 3, x, 5, hallSouth - 3, p.pillar(Direction.Axis.Y));
			c.set(x, 1, hallSouth - 3, p.trim);
			c.fill(x, 7, hallSouth - 2, x, 7, hallSouth - 1, p.fence);
			c.set(x, 8, hallSouth - 3, p.light);
			c.set(x - side, 5, hallSouth - 3, p.woodStairs(side < 0 ? Direction.WEST : Direction.EAST, true));
			c.set(mid + side * 2, 5, hallSouth - 2, p.hangingLight());
		}

		// Great window, stepped to a point.
		for (int dx = -2; dx <= 2; dx++) {
			int high = 16 - Math.abs(dx) * 2;
			c.fill(mid + dx, 8, hallSouth, mid + dx, high, hallSouth, p.glass);
			c.set(mid + dx, high + 1, hallSouth, p.trim);
		}

		for (int side = -1; side <= 1; side += 2) {
			c.fill(mid + side * 3, 8, hallSouth, mid + side * 3, 13, hallSouth, p.trim);
			c.banner(mid + side * 3, 11, hallSouth - 1, Direction.SOUTH);
		}
	}

	/** The front of a smaller one: a door under a gabled porch and a window in the gable. */
	private void porch() {
		c.fill(mid - 1, 1, hallSouth, mid + 1, 3, hallSouth, p.trim);
		c.door(mid, 1, hallSouth, p.door(), Direction.NORTH, DoorHingeSide.LEFT);

		for (int side = -1; side <= 1; side += 2) {
			c.set(mid + side * 2, 1, hallSouth - 2, p.trim);
			c.fill(mid + side * 2, 2, hallSouth - 2, mid + side * 2, 3, hallSouth - 2, p.pillar(Direction.Axis.Y));
			c.banner(mid + side * 2, 3, hallSouth - 3, Direction.SOUTH);
		}

		for (int z = hallSouth - 3; z < hallSouth; z++) {
			for (int s = 0; s < 3; s++) {
				c.set(mid - 3 + s, 4 + s, z, p.woodStairs(Direction.EAST, false));
				c.set(mid + 3 - s, 4 + s, z, p.woodStairs(Direction.WEST, false));
			}

			c.set(mid, 6, z, p.planks);
			c.set(mid, 7, z, p.woodSlab());
		}

		c.fill(mid - 2, 4, hallSouth - 2, mid + 2, 4, hallSouth - 2, p.pillar(Direction.Axis.X));
		c.fill(mid - 1, 5, hallSouth - 2, mid + 1, 5, hallSouth - 2, p.floor);
		c.set(mid, 3, hallSouth - 2, p.hangingLight());

		int sill = eaves + 2;
		c.fill(mid - 1, sill, hallSouth, mid + 1, sill + 1, hallSouth, p.glass);
		c.set(mid, sill + 2, hallSouth, p.glass);
	}

	private void interior() {
		runner(hallSouth + 1);
		int aisle = level == 4 ? 6 : 5;

		for (int z = hallSouth + BAY; z < throneWall - 2; z += BAY) {
			c.fill(hallWest + 1, eaves + 1, z, hallEast - 1, eaves + 1, z, p.pillar(Direction.Axis.X));
			c.fill(mid, eaves + 2, z, mid, pitch(mid - hallWest + 1) - 1, z, p.pillar(Direction.Axis.Y));

			if (level < 3) {
				c.hangingLight(mid, eaves, eaves - 1, z, p);
				continue;
			}

			for (int side = -1; side <= 1; side += 2) {
				int x = mid + side * aisle;
				Direction out = side < 0 ? Direction.WEST : Direction.EAST;
				c.set(x, 1, z, p.trim);
				c.fill(x, 2, z, x, eaves, z, p.pillar(Direction.Axis.Y));
				c.set(x - side, eaves, z, p.woodStairs(out, true));
				c.set(x + side, eaves, z, p.woodStairs(out.getOpposite(), true));
				c.banner(x - side, 6, z, out.getOpposite());
			}

			chandelier(z);
		}

		if (level >= 2) {
			tables(hallWest + 2, hallEast - 2, hallSouth + (level == 2 ? 7 : 6), hallSouth + (level == 2 ? 10 : 14));
		} else {
			// Benches along the walls.
			for (int z = throneWall - 8; z < throneWall - 3; z++) {
				c.set(hallWest + 1, 1, z, p.woodStairs(Direction.WEST, false));
				c.set(hallEast - 1, 1, z, p.woodStairs(Direction.EAST, false));
			}
		}
	}

	private void chandelier(int z) {
		c.fill(mid, 9, z, mid, eaves, z, CHAIN);
		c.set(mid, 8, z, p.planks);

		for (int[] arm : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
			c.set(mid + arm[0], 8, z + arm[1], p.fence);
			c.set(mid + arm[0], 7, z + arm[1], p.hangingLight());
		}
	}

	/** Timber roof on two posts over the dais. */
	private void canopy() {
		int half = daisHalf();

		for (int side = -1; side <= 1; side += 2) {
			int x = mid + side * half;
			c.fill(x, dais + 1, throneWall - 1, x, eaves - 1, throneWall - 1, p.pillar(Direction.Axis.Y));
			c.set(mid + side * 2, eaves - 1, throneWall - 2, p.hangingLight());
		}

		c.fill(mid - half, eaves, throneWall - 2, mid + half, eaves, throneWall - 1, p.planks);
		c.fill(mid - half, eaves, throneWall - 3, mid + half, eaves, throneWall - 3, p.woodStairs(Direction.NORTH, true));
	}

	// --- courtyard ------------------------------------------------------------------------------

	private void courtyard() {
		flowerBeds();

		switch (level) {
			case 0 -> {
				c.set(1, 1, hallNorth - 2, barrel());
				c.set(1, 1, hallNorth - 3, Blocks.HAY_BLOCK.defaultBlockState());
			}
			case 1 -> {
				well(width - 4, 9);
				lampPost(mid + 4, 2);
			}
			case 2 -> {
				well(6, 11);
				lampPost(mid + 4, 8);
				stores(hallSouth + 15);
			}
			default -> {
				well(level == 4 ? mid - 9 : 11, 16);
				tree(level == 4 ? mid + 10 : 29, 16);
				lampPost(mid - 5, 20);
				lampPost(mid + 5, 20);
				stores(hallSouth + (level == 4 ? 17 : 18));

				if (level == 4) {
					lampPost(11, hallSouth + 19);
					lampPost(width - 12, hallSouth + 6);
				}
			}
		}
	}

	/** Flowers between the buttresses of the hall. */
	private void flowerBeds() {
		BlockState[] flowers = {
				Blocks.POPPY.defaultBlockState(), Blocks.CORNFLOWER.defaultBlockState(), Blocks.OXEYE_DAISY.defaultBlockState(),
				Blocks.ALLIUM.defaultBlockState(), Blocks.FERN.defaultBlockState()
		};

		for (int z = hallSouth + 6; z < hallNorth - (level >= 2 ? 9 : 1); z++) {
			if ((z - hallSouth) % BAY == 0) {
				continue;
			}

			for (int x : new int[] {hallWest - 1, hallEast + 1}) {
				// Towers and posts of the hall may already stand here.
				c.set(x, 0, z, Blocks.GRASS_BLOCK.defaultBlockState());
				int roll = roll(x, 9, z);
				c.set(x, 1, z, roll < 35 ? leaves(x, z) : flowers[roll % flowers.length]);
			}
		}
	}

	private void well(int x, int z) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				stone(x + dx, -2, z + dz, x + dx, 1, z + dz);

				if (dx != 0 && dz != 0) {
					c.fill(x + dx, 2, z + dz, x + dx, 3, z + dz, p.fence);
				}
			}
		}

		c.fill(x, -1, z, x, 0, z, WATER);
		c.set(x, 1, z, AIR);

		for (int dz = -2; dz <= 2; dz++) {
			c.set(x - 2, 4, z + dz, p.woodStairs(Direction.EAST, false));
			c.set(x + 2, 4, z + dz, p.woodStairs(Direction.WEST, false));
			c.set(x - 1, 5, z + dz, p.woodStairs(Direction.EAST, false));
			c.set(x + 1, 5, z + dz, p.woodStairs(Direction.WEST, false));
			c.set(x, 6, z + dz, p.woodSlab());
		}

		for (int dz = -1; dz <= 1; dz += 2) {
			c.fill(x - 1, 4, z + dz, x + 1, 4, z + dz, p.pillar(Direction.Axis.X));
			c.set(x, 5, z + dz, p.planks);
		}

		c.set(x, 5, z, p.planks);
		c.set(x, 4, z, CHAIN);
		c.set(x, 3, z, p.hangingLight());
	}

	/** An old tree in a stone ring with a bench around it. */
	private void tree(int x, int z) {
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;

				if (Math.max(Math.abs(dx), Math.abs(dz)) == 2) {
					if (!corner) {
						c.set(x + dx, 1, z + dz, p.stairs(inward(dx, dz), false));
					}
				} else {
					c.set(x + dx, 1, z + dz, Blocks.GRASS_BLOCK.defaultBlockState());

					if (dx != 0 || dz != 0) {
						c.set(x + dx, 2, z + dz, roll(x + dx, 4, z + dz) < 50 ? Blocks.FERN.defaultBlockState() : Blocks.POPPY.defaultBlockState());
					}
				}
			}
		}

		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				for (int dy = -2; dy <= 2; dy++) {
					double far = dx * dx + dz * dz + dy * dy * 2.2;

					if (far <= 9.5 && (far < 6 || roll(x + dx, dy, z + dz) < 75)) {
						c.set(x + dx, 8 + dy, z + dz, foliage(Blocks.OAK_LEAVES));
					}
				}
			}
		}

		c.fill(x, 2, z, x, 8, z, Blocks.OAK_LOG.defaultBlockState());
	}

	/** Lean-to against the eastern wall with fodder and barrels. */
	private void stores(int z0) {
		int wall = width - 1 - back;

		for (int z = z0; z <= z0 + 4; z++) {
			c.set(wall - 1, 5, z, p.woodSlabTop());
			c.set(wall - 2, 5, z, p.woodSlab());
			c.set(wall - 3, 4, z, p.woodSlabTop());
		}

		for (int z : new int[] {z0, z0 + 4}) {
			c.fill(wall - 3, 1, z, wall - 3, 3, z, p.fence);
		}

		BlockState hay = Blocks.HAY_BLOCK.defaultBlockState();
		BlockState barrel = barrel();
		c.fill(wall - 1, 1, z0, wall - 1, 2, z0 + 1, hay);
		c.set(wall - 2, 1, z0, hay);
		c.set(wall - 1, 1, z0 + 3, barrel);
		c.set(wall - 1, 1, z0 + 4, barrel);
		c.set(wall - 1, 2, z0 + 4, barrel);
		c.set(wall - 2, 1, z0 + 4, Blocks.CRAFTING_TABLE.defaultBlockState());
		c.set(wall - 1, 4, z0 + 2, p.hangingLight());
	}
}
