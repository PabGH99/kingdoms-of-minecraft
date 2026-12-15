package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The seats of the marsh: houses on stilts over dark water, reached by boardwalks. Their roofs are far too
 * tall, nothing stands quite straight, and pale blue lanterns show the way.
 */
final class SwampKeep extends CastleKit {
	SwampKeep(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, CastleDesign.Frame frame, int level) {
		super(piece, canvas, palette, frame, level);
	}

	@Override
	void draw() {
		marsh();
		shell(this::daub, p.pillar(Direction.Axis.Y), 4, true);
		relief(p.pillar(Direction.Axis.Y), false, true, false);

		if (court) {
			oriels();
		}

		Cover thatch = tiles(p.roofBlock, Blocks.MOSS_BLOCK.defaultBlockState());
		// The ridge has sunk on one side and the whole roof leans with it.
		double high = new int[] {11, 14, 18, 23, 26}[level];
		int x0 = hallWest - 2;
		int x1 = hallEast + 2;
		int z0 = hallSouth - 2;
		int z1 = hallNorth + 2;
		double steps = (x1 - x0) / 2.0;
		drape(x0, z0, x1, z1, (x, z) -> {
			int in = Math.min(Math.min(x - x0, x1 - x), Math.min(z - z0, z1 - z));

			if (in < 0) {
				return Double.NaN;
			}

			double t = in / steps;
			double sag = t * 2.2 * Math.sin((z - z0) * 0.33 + 0.8);
			return eaves + 1.5 + high * (0.3 * t + 0.7 * Math.pow(t, 2.1)) + sag;
		}, thatch);
		droop(x0, z0, x1, z1, eaves - 1, 30);
		chimney(hallEast - 3, hallNorth - 5, eaves + (int) (high * 0.6) + 5);

		for (int z = hallSouth + 5; z < hallNorth - 3 && level > 0; z += 8) {
			dormer(hallWest + 1, z, -1, eaves + 3, thatch);
			dormer(hallEast - 1, z + 2, 1, eaves + 3, thatch);
		}

		portal(p.trim);
		furnish(p.trim, p.pillar(Direction.Axis.Y));
		porch();

		switch (level) {
			case 0 -> {
			}
			case 1 -> crooked(width - 4, 4, 2, 13, 2);
			case 2 -> {
				crooked(width - 5, 6, 3, 17, 3);
				mushroom(5, 8, 6);
			}
			default -> {
				crooked(width - 7, 8, 4, 22, 4);
				crooked(6, depth - 8, 3, 18, -3);
				crooked(width - 6, depth - 7, 2, 13, 2);
				mushroom(6, 9, 9);
				mushroom(width - 6, hallSouth + 6, 6);
			}
		}

		if (court) {
			for (int z = hallSouth + 4; z < hallNorth - 4; z += 11) {
				mangrove(3, z);
				mangrove(width - 4, z + 5);
			}

			gate();
		}
	}

	/** Mud, reeds and black water, with boards from the gate to the house and around it. */
	private void marsh() {
		int way = court ? 2 : 1;

		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				clearColumn(x, z);
				int out = Math.max(Math.max(hallWest - x, x - hallEast), Math.max(hallSouth - z, z - hallNorth));
				int roll = roll(x, 3, z);
				// The bank winds, and the corners are round.
				double bank = court ? 2.2 + 1.1 * Math.sin(x * 0.43 + 1) + 1.1 * Math.sin(z * 0.37) : 1;
				boolean ashore = court ? shore(x, z, 9) < Math.max(1, bank) : ring(x, z) < 1;
				boolean boards = z < hallSouth && Math.abs(x - mid) <= way || out > 0 && out <= (court ? 2 : 1);

				if (boards || out <= 0) {
					c.set(x, 0, z, p.floor);
					c.set(x, -1, z, (x + z) % 4 == 0 ? p.pillar(Direction.Axis.Y) : WATER);
					c.set(x, -2, z, Blocks.MUD.defaultBlockState());

					if (ashore) {
						c.set(x, -1, z, Blocks.MUD.defaultBlockState());
					}
				} else if (ashore) {
					c.set(x, 0, z, (roll < 40 ? Blocks.MUD : roll < 60 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK).defaultBlockState());
					c.set(x, -1, z, Blocks.MUD.defaultBlockState());

					if (roll >= 85) {
						c.set(x, 1, z, Blocks.FERN.defaultBlockState());
					} else if (roll >= 60 && roll < 68) {
						c.set(x, 1, z, Blocks.FIREFLY_BUSH.defaultBlockState());
					} else if (roll < 8) {
						c.set(x, 1, z, Blocks.MOSS_CARPET.defaultBlockState());
					}
				} else {
					// A block below the boards, so that whoever falls in can climb out.
					c.set(x, -1, z, WATER);
					c.set(x, -2, z, Blocks.MUD.defaultBlockState());
					c.set(x, 0, z, roll < 14 ? Blocks.LILY_PAD.defaultBlockState() : AIR);
				}

				c.footing(x, -3, z, p.plinth);
			}
		}

		for (int z = 2; z < hallSouth - 2; z += 4) {
			for (int side = -1; side <= 1; side += 2) {
				int x = mid + side * way;
				c.set(x, 1, z, p.fence);
				c.set(x, 2, z, p.light);
			}
		}
	}

	private void daub(int x, int y, int z) {
		if (y <= 2) {
			c.set(x, y, z, p.rampart.at(x, y, z, 0.6));
		} else {
			c.set(x, y, z, p.wall);
		}
	}

	private void gate() {
		for (int side = -1; side <= 1; side += 2) {
			int x = mid + side * 3;
			c.footing(x, 0, 1, p.plinth);
			c.fill(x, 1, 1, x, side < 0 ? 7 : 8, 1, p.pillar(Direction.Axis.Y));
			c.set(x + side, 6, 1, p.fence);
			c.set(x + side, 5, 1, p.hangingLight());
			c.banner(x, 4, 0, Direction.SOUTH);
		}

		// The beam was never level.
		c.fill(mid - 4, 7, 1, mid, 7, 1, p.stripped);
		c.fill(mid, 8, 1, mid + 4, 8, 1, p.stripped);
		c.set(mid - 1, 6, 1, p.hangingLight());
		c.set(mid + 1, 7, 1, p.hangingLight());
	}

	private void porch() {
		int half = great ? 4 : court ? 3 : 2;
		int high = court ? 5 : 3;

		for (int side = -1; side <= 1; side += 2) {
			c.fill(mid + side * half, 1, hallSouth - 2, mid + side * half, high, hallSouth - 2, p.pillar(Direction.Axis.Y));
			c.banner(mid + side * half, high, hallSouth - 3, Direction.SOUTH);
		}

		// A gable of its own, with the ridge pointing at whoever comes.
		drape(mid - half - 1, hallSouth - 4, mid + half + 1, hallSouth - 1, (x, z) -> {
			double t = 1 - Math.abs(x - mid) / (half + 1.5);
			return x < mid - half - 1 || x > mid + half + 1 || z < hallSouth - 4 || z > hallSouth - 1 ? Double.NaN : high + 1.5 + (half + 2) * (0.5 * t + 0.6 * t * t);
		}, tiles(Blocks.MOSS_BLOCK.defaultBlockState()));

		for (int dx = -half; dx <= half; dx++) {
			c.set(mid + dx, high + 1, hallSouth - 2, p.stripped);
		}

		c.set(mid, high, hallSouth - 2, p.hangingLight());
	}

	/** Rooms that hang over the water on props, each under a crooked little roof. */
	private void oriels() {
		for (int side = -1; side <= 1; side += 2) {
			int wall = side < 0 ? hallWest : hallEast;
			int z = side < 0 ? heart - 3 : heart + 3;
			int far = wall + side * 3;

			for (int dz = -2; dz <= 2; dz++) {
				for (int k = 1; k <= 3; k++) {
					int x = wall + side * k;
					boolean end = Math.abs(dz) == 2;

					// Cut off the outer corners to make it round.
					if (k == 3 && end) {
						c.fill(x, 3, z + dz, x, eaves, z + dz, AIR);
						c.fill(x, 0, z + dz, x, 2, z + dz, p.fence);
						continue;
					}

					c.set(x, 2, z + dz, p.woodStairs(side < 0 ? Direction.EAST : Direction.WEST, true));
					c.fill(x, 3, z + dz, x, eaves - 1, z + dz, end || k == 3 && dz != 0 ? p.planks : p.trim);

					if (k == 3 && Math.abs(dz) <= 1 || k == 2 && end) {
						c.fill(x, 4, z + dz, x, eaves - 2, z + dz, p.glass);
					}

					c.set(x, eaves, z + dz, p.planks);
				}
			}

			c.fill(wall + side * 2, 4, z - 1, wall + side * 2, eaves - 2, z + 1, GLOW);
			c.set(far, 2, z, p.hangingLight());
			c.fill(far, -2, z - 2, far, 2, z - 2, p.pillar(Direction.Axis.Y));
			c.fill(far, -2, z + 2, far, 2, z + 2, p.pillar(Direction.Axis.Y));
			pinnacle(wall + side * 2, z, 3, eaves + 1.5, 6, tiles(Blocks.MOSS_BLOCK.defaultBlockState()));
		}
	}

	/** Stack of mud bricks that changed its mind twice. */
	private void chimney(int cx, int cz, int top) {
		for (int y = eaves + 2; y <= top; y++) {
			int shift = y > top - 3 ? 1 : 0;
			c.fill(cx + shift, y, cz, cx + shift + 1, y, cz + 1, p.rampart);
		}

		c.fill(cx + 1, top + 1, cz, cx + 2, top + 1, cz + 1, p.slab());
		c.set(cx + 1, top + 1, cz, Blocks.CAMPFIRE.defaultBlockState());
	}

	/** Solid tower that sways on its way up, under a hat with a bent tip. */
	private void crooked(int cx, int cz, int radius, int top, int lean) {
		BlockState log = p.pillar(Direction.Axis.Y);

		for (int y = -2; y <= top; y++) {
			int shift = (int) Math.round(Math.sin(y / 5.0) * Math.signum(lean));
			boolean storey = y > 0 && y % 6 == 0;

			for (int dx = -radius; dx <= radius; dx++) {
				for (int dz = -radius; dz <= radius; dz++) {
					if (!inside(dx, dz, radius)) {
						continue;
					}

					int x = cx + dx + shift;
					int z = cz + dz;
					boolean axis = dx == 0 || dz == 0;

					if (edge(dx, dz, radius) && axis && y % 6 >= 3 && y % 6 <= 4 && y > 0) {
						c.set(x, y, z, p.glass);
					} else if (edge(dx, dz, radius)) {
						if (storey) {
							c.set(x, y, z, p.stripped);
						} else {
							daub(x, y, z);
						}
					} else {
						c.set(x, y, z, axis && y % 6 >= 3 && y % 6 <= 4 ? GLOW : log);
					}
				}
			}
		}

		int at = cx + (int) Math.round(Math.sin(top / 5.0) * Math.signum(lean));
		cone(at, cz, radius + 2, top + 1, radius * 4 + 3, lean, (x, y, z) -> c.set(x, y, z, roll(x, y, z) < 15 ? Blocks.MOSS_BLOCK.defaultBlockState() : p.roofBlock));

		for (int dx = -radius - 1; dx <= radius + 1; dx++) {
			for (int dz = -radius - 1; dz <= radius + 1; dz++) {
				if (collar(dx, dz, radius)) {
					c.set(at + dx, top, cz + dz, p.woodStairs(inward(dx, dz), true));
				}
			}
		}

		for (int side = -1; side <= 1; side += 2) {
			c.set(at + side * (radius + 2), top, cz, p.hangingLight());
			c.set(at, top, cz + side * (radius + 2), p.hangingLight());
		}
	}

	private void mangrove(int x, int z) {
		BlockState roots = Blocks.MANGROVE_ROOTS.defaultBlockState();

		for (Direction way : Direction.Plane.HORIZONTAL) {
			c.fill(x + way.getStepX(), -2, z + way.getStepZ(), x + way.getStepX(), 2, z + way.getStepZ(), roots);
		}

		tree(x, z, 8 + roll(x, 0, z) % 3, 3.4, p.pillar(Direction.Axis.Y), Blocks.MANGROVE_LEAVES);
	}

	private void mushroom(int x, int z, int high) {
		c.fill(x, -2, z, x, high, z, Blocks.MUSHROOM_STEM.defaultBlockState());

		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				if (inside(dx, dz, 3) && edge(dx, dz, 3)) {
					c.set(x + dx, high, z + dz, Blocks.RED_MUSHROOM_BLOCK.defaultBlockState());
				} else if (inside(dx, dz, 3)) {
					c.set(x + dx, high + 1, z + dz, Blocks.RED_MUSHROOM_BLOCK.defaultBlockState());
				}
			}
		}

		c.set(x + 1, high, z, GLOW);
	}
}
