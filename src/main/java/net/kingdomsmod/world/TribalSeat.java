package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The seats of the savanna: a great hall under one huge roof of straw, inside walls of mud with wooden
 * stakes in them. Round huts, carved posts and an open fire fill the yard.
 */
final class TribalSeat extends CastleKit {
	TribalSeat(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, CastleDesign.Frame frame, int level) {
		super(piece, canvas, palette, frame, level);
	}

	@Override
	void draw() {
		ground(court ? 2 : 1, Blocks.COARSE_DIRT, Blocks.GRASS_BLOCK, Blocks.COARSE_DIRT, Blocks.PACKED_MUD, Blocks.GRASS_BLOCK);

		if (court) {
			wall();
		}

		shell(this::mud, p.pillar(Direction.Axis.Y), 4, true);
		straw();
		portal(p.trim);
		furnish(p.floorInlay, p.stripped);
		front();

		switch (level) {
			case 0 -> totem(1, 2, 5);
			case 1 -> {
				hut(width - 4, 4, 2);
				totem(3, 3, 7);
			}
			case 2 -> {
				hut(6, 8, 3);
				hut(width - 7, 8, 3);
				totem(mid - 5, 5, 8);
				totem(mid + 5, 5, 8);
			}
			default -> {
				hut(7, 9, 3);
				hut(width - 8, 9, 3);
				hut(6, hallSouth - 3, 2);
				hut(width - 7, hallSouth - 3, 2);
				totem(mid - 5, 5, 10);
				totem(mid + 5, 5, 10);
				fire(mid - 6, 13);
				fire(mid + 6, 13);
				spire(5, depth - 6, 2, level == 4 ? 25 : 20);
				spire(width - 6, depth - 6, 2, level == 4 ? 25 : 20);
			}
		}
	}

	private void mud(int x, int y, int z) {
		c.set(x, y, z, y <= 2 ? p.rampart.at(x, y, z, 0.6) : p.wall.at(x, y, z, 0.3));
	}

	/** One roof for the whole hall, rounded like a hill. */
	private void straw() {
		int half = hallEast - mid;
		int z0 = hallSouth + half;
		int z1 = hallNorth - half;
		double over = half + 2.6;
		double high = new double[] {7, 9, 11, 14, 15}[level];
		Height hill = (x, z) -> {
			double dx = Math.abs(x - mid);
			double dz = z < z0 ? z0 - z : z > z1 ? z - z1 : 0;
			double far = Math.pow(Math.pow(dx, 3.4) + Math.pow(dz, 3.4), 1 / 3.4) / over;
			// Swells in the middle and runs out flat over the veranda.
			return far > 1 ? Double.NaN : eaves + 0.5 + high * (1 - far) * (0.75 + 0.5 * far * (1.4 - far));
		};
		Cover straw = strawCover();
		drape(mid - half - 3, hallSouth - 3, mid + half + 3, hallNorth + 3, hill, straw);

		// Rows of darker straw hold it together.
		for (int x = mid - half - 3; x <= mid + half + 3; x++) {
			for (int z = hallSouth - 3; z <= hallNorth + 3; z++) {
				double here = hill.at(x, z);
				double part = (here - eaves) / high;

				if (!Double.isNaN(here) && (Math.abs(part - 0.33) < 0.035 || Math.abs(part - 0.68) < 0.035)) {
					c.set(x, (int) Math.floor(here), z, p.woodSlab());
				}
			}
		}

		int ridge = (int) Math.round(eaves + 0.5 + high * 0.75);

		for (int z = Math.min(z0, z1) - 1; z <= Math.max(z0, z1) + 1; z++) {
			c.set(mid, ridge, z, p.pillar(Direction.Axis.Z));

			if (Math.floorMod(z - z0, 3) == 0) {
				// Crossed poles along the ridge.
				c.set(mid - 1, ridge + 1, z, p.fence);
				c.set(mid + 1, ridge + 1, z, p.fence);
				c.set(mid, ridge + 1, z, p.trim);
				c.set(mid - 1, ridge + 2, z, p.fence);
				c.set(mid + 1, ridge + 2, z, p.fence);
			}
		}

		// Posts of the veranda under the edge of the roof.
		for (int z = hallSouth + 3; z < hallNorth - 2 && level > 0; z += 4) {
			for (int side = -1; side <= 1; side += 2) {
				int x = (side < 0 ? hallWest : hallEast) + side * 2;
				c.footing(x, 0, z, p.plinth);
				c.set(x, 1, z, p.rampart);
				c.fill(x, 2, z, x, eaves - 1, z, p.stripped);
				c.set(x, eaves - 1, z - 1, p.woodStairs(Direction.NORTH, true));
				c.set(x, eaves - 1, z + 1, p.woodStairs(Direction.SOUTH, true));
				c.set(x - side, eaves - 1, z, p.pillar(Direction.Axis.X));
			}
		}
	}

	private Cover strawCover() {
		return new Cover(new BlockMix(Blocks.HAY_BLOCK.defaultBlockState()), Palette.block("bamboo_mosaic_stairs"), Palette.block("bamboo_mosaic_slab"));
	}

	/** Two fat pinnacles beside the door with shields between them. */
	private void front() {
		int off = great ? 5 : court ? 4 : 2;

		for (int side = -1; side <= 1; side += 2) {
			if (court) {
				spire(mid + side * off, hallSouth - 2, 1, eaves + (great ? 9 : 7));
				c.banner(mid + side * off, 5, hallSouth - 4, Direction.SOUTH);
			} else {
				c.fill(mid + side * off, 1, hallSouth - 1, mid + side * off, eaves - 1, hallSouth - 1, p.stripped);
				c.banner(mid + side * off, 4, hallSouth - 2, Direction.SOUTH);
			}
		}

		c.set(mid, great ? 6 : court ? 5 : 4, hallSouth - 1, p.hangingLight());
	}

	/** Tower of mud that narrows upward, with stakes sticking out to climb on. */
	private void spire(int cx, int cz, int half, int high) {
		for (int y = 0; y <= high; y++) {
			double t = (double) y / high;
			// Swollen at the foot like a termite mound.
			double radius = (half + 0.45) * Math.pow(1 - t, 0.62) * (1 + 0.1 * Math.cos(y * 1.1));

			for (int dx = -half - 1; dx <= half + 1; dx++) {
				for (int dz = -half - 1; dz <= half + 1; dz++) {
					double far = Math.sqrt(dx * dx + dz * dz);

					if (far <= radius) {
						mud(cx + dx, y, cz + dz);
					} else if (far <= radius + 0.5 && y > 0 && y < high - 2) {
						c.set(cx + dx, y, cz + dz, p.post);
					}
				}
			}
		}

		for (int y = 4; y < high - 4; y += 3) {
			int out = (int) Math.round((half + 0.45) * Math.pow(1 - (double) y / high, 0.62)) + 1;

			for (int side = -1; side <= 1; side += 2) {
				c.set(cx + side * out, y, cz, p.pillar(Direction.Axis.X));

				if (cz + side * out != hallSouth) {
					c.set(cx, y + 1, cz + side * out, p.pillar(Direction.Axis.Z));
				}
			}
		}

		c.set(cx, high + 1, cz, p.post);
		c.set(cx, high + 2, cz, Blocks.BONE_BLOCK.defaultBlockState());
	}

	private void wall() {
		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				int ring = ring(x, z);

				if (ring > 1 || !c.covers(x, z) || z <= 1 && Math.abs(x - mid) <= 2) {
					continue;
				}

				// The top goes up and down like a row of hills.
				int wave = Math.abs((x + z) % 6 - 3);

				for (int y = 0; y <= (ring == 0 ? 4 + wave / 2 : 3); y++) {
					mud(x, y, z);
				}

				if (ring == 0 && wave == 3) {
					c.set(x, 6, z, p.fence);
				}
			}
		}

		stores(Blocks.HAY_BLOCK, Blocks.BARREL, Blocks.MELON, Blocks.BONE_BLOCK);
		ladder(2, 1, 3, hallSouth + 3, Direction.EAST);
		ladder(width - 3, 1, 3, hallSouth + 3, Direction.WEST);

		for (int x : new int[] {2, width - 3}) {
			for (int z : new int[] {2, depth - 3}) {
				if (!great || z < mid) {
					spire(x, z, 2, 13);
				}
			}
		}

		for (int side = -1; side <= 1; side += 2) {
			spire(mid + side * 4, 1, 1, 12);
			c.banner(mid + side * 3, 4, 3, Direction.NORTH);
		}

		c.fill(mid - 3, 7, 1, mid + 3, 7, 1, p.trim);
		c.fill(mid - 3, 9, 1, mid + 3, 9, 1, p.trim);

		for (int x = mid - 2; x <= mid + 2; x++) {
			c.set(x, 8, 1, (x - mid & 1) == 0 ? Blocks.BONE_BLOCK.defaultBlockState() : p.fence);
		}

		c.set(mid, 6, 1, p.hangingLight());
	}

	private void hut(int cx, int cz, int radius) {
		roundTower(cx, cz, radius, 4, this::mud, false);
		c.fill(cx, 1, cz - radius + 1, cx, 4, cz - radius + 1, AIR);
		c.set(cx, 4, cz - radius + 1, p.planks);
		pinnacle(cx, cz, radius + 1.4, 5, radius * 2.4 + 1, strawCover());
		c.fill(cx, (int) Math.round(radius * 2.4 + 6), cz, cx, (int) Math.round(radius * 2.4 + 8), cz, p.fence);
	}

	private void totem(int x, int z, int high) {
		BlockState[] parts = {p.pillar(Direction.Axis.Y), Blocks.BONE_BLOCK.defaultBlockState(), p.floorInlay, p.trim, Blocks.CONCRETE.pick(heraldry.field()).defaultBlockState()};

		for (int y = 0; y <= high; y++) {
			c.set(x, y, z, parts[y % parts.length]);
		}

		for (int side = -1; side <= 1; side += 2) {
			c.set(x + side, high - 1, z, p.woodStairs(side < 0 ? Direction.EAST : Direction.WEST, true));

			if (high > 6) {
				c.set(x + side * 2, high, z, p.fence);
				c.set(x + side, high, z, p.woodSlab());
			}
		}

		c.set(x, high + 1, z, p.light);
	}

	private void fire(int x, int z) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				c.set(x + dx, 1, z + dz, dx == 0 && dz == 0 ? Blocks.CAMPFIRE.defaultBlockState() : p.slab());
			}
		}
	}
}
