package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The seats of the mountain folk: blocks of dark stone stacked on each other, bound in copper. Chimneys
 * smoke day and night, light glows in slits and channels, and a winding tower stands over the shaft.
 */
final class MiningHold extends CastleKit {
	private static final BlockState COLD = Blocks.DEEPSLATE_TILES.defaultBlockState();

	MiningHold(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, CastleDesign.Frame frame, int level) {
		super(piece, canvas, palette, frame, level);
	}

	@Override
	void draw() {
		ground(court ? 2 : 1, Blocks.GRAVEL, Blocks.COBBLED_DEEPSLATE, Blocks.COARSE_DIRT, Blocks.GRAVEL);

		if (court) {
			curtain(this::masonry, 6, 2);
			arches(6, 2, p.pillar(Direction.Axis.Y), p.roofBlock, false);
			stores(Blocks.BARREL, Blocks.RAW_COPPER_BLOCK, Blocks.COAL_BLOCK, Blocks.RAW_IRON_BLOCK);
			crenels();
			corners();
			gate();
			channels();
		}

		int round = great ? 3 : 2;

		if (level > 0) {
			turrets(round, 1, eaves, this::masonry);
		}

		shell(this::masonry, p.pillar(Direction.Axis.Y), 4, true);
		buttresses();
		storeys();

		if (level > 0) {
			int top = eaves + (great ? 8 : court ? 6 : 3);
			turrets(round, eaves + 1, top, this::masonry);
			turretHelmets(round, top + 1.5);
		}

		if (court) {
			cogs();
		}

		portal(p.roofBlock);
		furnish(p.trim, p.pillar(Direction.Axis.Y));
		visor();

		switch (level) {
			case 0 -> chimney(hallEast + 1, hallNorth - 3, 1, 14);
			case 1 -> {
				chimney(hallEast + 3, hallNorth - 4, 2, 20);
				heap(3, 4);
			}
			case 2 -> {
				chimney(hallEast + 4, hallNorth - 5, 2, 24);
				winding(7, 8, 12);
				heap(width - 7, 8);
			}
			default -> {
				int top = level == 4 ? 36 : 30;
				chimney(hallEast + 5, hallNorth - 5, 2, top);
				chimney(hallWest - 5, hallNorth - 5, 2, top);
				chimney(hallEast + 5, hallSouth + 6, 2, top - 9);
				winding(9, 11, 16);
				heap(width - 10, 9);
				heap(width - 8, 14);
				rails();
			}
		}
	}

	private void masonry(int x, int y, int z) {
		if (y <= 2) {
			c.set(x, y, z, p.plinth);
		} else {
			c.set(x, y, z, p.rampart.at(x, y, z, 0.3));
		}
	}

	private void crenels() {
		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				if (ring(x, z) == 0 && !(z == 0 && Math.abs(x - mid) <= 2) && (x + z) % 4 < 2) {
					c.set(x, 7, z, COLD);
					c.set(x, 8, z, p.slab());
				}
			}
		}
	}

	private void corners() {
		int high = great ? 13 : 11;

		for (int x : new int[] {3, width - 4}) {
			for (int z : new int[] {3, depth - 4}) {
				roundTower(x, z, 3, high, this::masonry, z > heart);
				crown(x, z, 3, high, plain(COLD));

				for (int dx = -2; dx <= 2; dx++) {
					for (int dz = -2; dz <= 2; dz++) {
						if (edge(dx, dz, 2)) {
							c.fill(x + dx, high + 1, z + dz, x + dx, high + 3, z + dz, (dx + dz & 1) == 0 ? p.pillar(Direction.Axis.Y) : Palette.block("waxed_copper_grate").defaultBlockState());
						}
					}
				}

				c.set(x, high + 1, z, GLOW);
				dome(x, z, 3, high + 4, 4, copper());
				c.fill(x, high + 6, z, x, high + 8, z, p.post);
				c.set(x, high + 9, z, rod());
			}
		}
	}

	private void gate() {
		for (int side = -1; side <= 1; side += 2) {
			for (int k = 3; k <= 6; k++) {
				int x = mid + side * k;
				int top = 14 - k;

				for (int z = 0; z <= 3; z++) {
					for (int y = 0; y <= top; y++) {
						masonry(x, y, z);
					}

					c.set(x, top + 1, z, p.roofBlock);
				}
			}

			c.fill(mid + side * 4, 3, 0, mid + side * 4, 8, 0, GLOW);
			c.fill(mid + side * 4, 3, 0, mid + side * 4, 8, 0, Blocks.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.ORANGE).defaultBlockState());
			c.fill(mid + side * 4, 3, 1, mid + side * 4, 8, 1, GLOW);
			c.banner(mid + side * 5, 7, -0, Direction.SOUTH);
		}

		for (int z = 0; z <= 3; z++) {
			for (int y = 7; y <= 11; y++) {
				for (int x = mid - 2; x <= mid + 2; x++) {
					masonry(x, y, z);
				}
			}

			c.fill(mid - 2, 12, z, mid + 2, 12, z, p.roofBlock);
			c.set(mid - 2, 6, z, p.stairs(Direction.WEST, true));
			c.set(mid + 2, 6, z, p.stairs(Direction.EAST, true));
		}

		// The sign of the forge over the arch: an anvil of copper.
		c.fill(mid - 2, 10, 0, mid + 2, 10, 0, p.roofBlock);
		c.fill(mid - 1, 9, 0, mid + 1, 9, 0, p.roofBlock);
		c.fill(mid - 1, 8, 0, mid + 1, 8, 0, p.roofBlock);
		c.set(mid, 6, 2, p.hangingLight());
	}

	/** Glowing metal under glass on both sides of the way. */
	private void channels() {
		BlockState glass = Blocks.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.ORANGE).defaultBlockState();

		for (int side = -1; side <= 1; side += 2) {
			int x = mid + side * 3;
			c.fill(x, -1, 4, x, -1, hallSouth - 4, GLOW);
			c.fill(x, 0, 4, x, 0, hallSouth - 4, glass);
			c.fill(x + side, 0, 4, x + side, 0, hallSouth - 4, COLD);
		}
	}

	/** Stone props that lean against the hall. */
	private void buttresses() {
		int out = court ? 2 : 1;

		for (int z = hallSouth; z <= hallNorth; z += 4) {
			for (int side = -1; side <= 1; side += 2) {
				for (int k = 1; k <= out; k++) {
					int x = (side < 0 ? hallWest : hallEast) + side * k;
					c.footing(x, 0, z, p.plinth);

					for (int y = 1; y <= eaves - (k - 1) * 3 - 1; y++) {
						masonry(x, y, z);
					}

					c.set(x, eaves - (k - 1) * 3, z, p.stairs(side < 0 ? Direction.EAST : Direction.WEST, false));
				}
			}
		}
	}

	/** Every storey is smaller than the one below; the last one carries a steep copper roof. */
	private void storeys() {
		int floor = eaves + 2;
		int count = new int[] {0, 0, 1, 2, 2}[level];
		int high = great ? 6 : 5;
		c.fill(hallWest - 1, eaves + 1, hallSouth - 1, hallEast + 1, eaves + 1, hallSouth - 1, p.roofBlock);
		c.fill(hallWest - 1, eaves + 1, hallNorth + 1, hallEast + 1, eaves + 1, hallNorth + 1, p.roofBlock);
		c.fill(hallWest - 1, eaves + 1, hallSouth, hallWest - 1, eaves + 1, hallNorth, p.roofBlock);
		c.fill(hallEast + 1, eaves + 1, hallSouth, hallEast + 1, eaves + 1, hallNorth, p.roofBlock);

		for (int s = 0; s < count; s++) {
			int in = 3 * (s + 1) - 1;
			int x0 = hallWest + in;
			int x1 = hallEast - in;
			int z0 = hallSouth + in;
			int z1 = hallNorth - in;

			// Terrace with a parapet around it.
			for (int x = hallWest + in - 3; x <= hallEast - in + 3; x++) {
				for (int z = hallSouth + in - 3; z <= hallNorth - in + 3; z++) {
					boolean rim = x == hallWest + in - 3 || x == hallEast - in + 3 || z == hallSouth + in - 3 || z == hallNorth - in + 3;
					c.set(x, floor, z, COLD);

					if (rim) {
						c.set(x, floor + 1, z, (x + z) % 3 == 0 ? p.post : p.slab());
					}
				}
			}

			for (int x = x0; x <= x1; x++) {
				for (int z = z0; z <= z1; z++) {
					boolean side = x == x0 || x == x1;
					boolean end = z == z0 || z == z1;
					int cut = Math.min(x - x0, x1 - x) + Math.min(z - z0, z1 - z);

					// The corners are cut off.
					if (cut == 2) {
						for (int y = floor + 1; y <= floor + high; y++) {
							masonry(x, y, z);
						}

						c.set(x, floor + high, z, p.roofBlock);
						continue;
					}

					if (!side && !end || cut < 2) {
						continue;
					}

					for (int y = floor + 1; y <= floor + high; y++) {
						masonry(x, y, z);
					}

					int along = side ? z - z0 : Math.abs(x - mid);

					if (side && end || along % 4 == 0) {
						c.fill(x, floor + 1, z, x, floor + high, z, p.pillar(Direction.Axis.Y));
					} else if (along % 4 == 2) {
						int back = side ? x == x0 ? 1 : -1 : 0;
						int deep = end && !side ? z == z0 ? 1 : -1 : 0;
						c.fill(x, floor + 2, z, x, floor + high - 2, z, p.glass);
						c.fill(x + back, floor + 2, z + deep, x + back, floor + high - 2, z + deep, GLOW);
					}

					c.set(x, floor + high, z, p.roofBlock);
				}
			}

			floor += high + 1;
		}

		int in = count == 0 ? -2 : 3 * count - 3;
		int ridge = swept(hallWest + in, hallSouth + in, hallEast - in, hallNorth - in, count == 0 ? eaves + 1.5 : floor + 0.5, new int[] {6, 8, 9, 13, 14}[level], copper());

		// Ridge of spikes.
		for (int z = heart - level; z <= heart + level; z += 2) {
			c.set(mid, ridge - 1, z, p.roofBlock);
			c.set(mid, ridge, z, rod());
		}
	}

	/** Heavy copper brow over the door. */
	private void visor() {
		int half = great ? 4 : court ? 3 : 1;
		int high = great ? 7 : court ? 6 : 4;

		for (int side = -1; side <= 1; side += 2) {
			c.fill(mid + side * half, 1, hallSouth - 1, mid + side * half, high, hallSouth - 1, p.pillar(Direction.Axis.Y));
			c.banner(mid + side * half, Math.max(3, high - 2), hallSouth - 2, Direction.SOUTH);
		}

		c.fill(mid - half, high, hallSouth - 1, mid + half, high, hallSouth - 1, p.roofBlock);
		c.fill(mid - half, high + 1, hallSouth - 1, mid + half, high + 1, hallSouth - 1, p.roofSlab());

		if (court) {
			c.set(mid, high - 1, hallSouth - 1, p.hangingLight());
		}
	}

	private void chimney(int cx, int cz, int radius, int top) {
		for (int dx = -radius - 1; dx <= radius + 1; dx++) {
			for (int dz = -radius - 1; dz <= radius + 1; dz++) {
				int x = cx + dx;
				int z = cz + dz;

				if (inside(dx, dz, radius)) {
					c.footing(x, 0, z, p.plinth);

					for (int y = 1; y <= top; y++) {
						if (edge(dx, dz, radius) || y < top - 1) {
							if (y % 8 == 0) {
								c.set(x, y, z, p.roofBlock);
							} else {
								masonry(x, y, z);
							}
						}
					}

					if (!edge(dx, dz, radius) || radius == 1 && dx == 0 && dz == 0) {
						c.set(x, top - 2, z, Blocks.HAY_BLOCK.defaultBlockState());
						c.set(x, top - 1, z, Blocks.CAMPFIRE.defaultBlockState());
						c.set(x, top, z, AIR);
					}
				} else if (collar(dx, dz, radius) && radius > 1) {
					c.set(x, top - 1, z, p.roofBlock);
					c.footing(x, 0, z, p.plinth);
					c.fill(x, 1, z, x, 2, z, COLD);
				}
			}
		}
	}

	/** Timber frame with a wheel over the barred mouth of the shaft. */
	private void winding(int cx, int cz, int high) {
		BlockState beam = Blocks.DARK_OAK_LOG.defaultBlockState();
		c.fill(cx - 2, 0, cz - 2, cx + 2, 0, cz + 2, COLD);
		c.fill(cx - 1, 0, cz - 1, cx + 1, 0, cz + 1, p.trim);
		c.fill(cx - 1, 1, cz - 1, cx + 1, 1, cz + 1, p.slab());

		for (int dx = -1; dx <= 1; dx += 2) {
			for (int dz = -1; dz <= 1; dz += 2) {
				for (int y = 0; y <= high; y++) {
					int lean = y < high / 3 ? 3 : y < high * 2 / 3 ? 2 : 1;
					c.set(cx + dx * lean, y, cz + dz * 2, beam);
				}
			}
		}

		for (int y : new int[] {high / 3, high * 2 / 3, high}) {
			c.fill(cx - 2, y, cz - 2, cx + 2, y, cz - 2, p.planks);
			c.fill(cx - 2, y, cz + 2, cx + 2, y, cz + 2, p.planks);
		}

		c.fill(cx, high, cz - 2, cx, high, cz + 2, p.planks);
		c.fill(cx, 2, cz, cx, high - 1, cz, CHAIN);

		for (int dx = -3; dx <= 3; dx++) {
			for (int dy = -3; dy <= 3; dy++) {
				if (edge(dx, dy, 3)) {
					c.set(cx + dx, high + 4 + dy, cz, p.roofBlock);
				} else if (inside(dx, dy, 3) && (dx == 0 || dy == 0)) {
					c.set(cx + dx, high + 4 + dy, cz, dx == 0 && dy == 0 ? p.trim : p.fence);
				}
			}
		}
	}

	private void heap(int cx, int cz) {
		Block[] ores = {Blocks.RAW_COPPER_BLOCK, Blocks.COBBLED_DEEPSLATE, Blocks.RAW_IRON_BLOCK, Blocks.COAL_BLOCK, Blocks.COBBLED_DEEPSLATE};

		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				int high = 3 - Math.abs(dx) - Math.abs(dz) + roll(cx + dx, 1, cz + dz) % 2;

				for (int y = 1; y <= high; y++) {
					c.set(cx + dx, y, cz + dz, ores[roll(cx + dx, y, cz + dz) % ores.length].defaultBlockState());
				}
			}
		}
	}

	private void rails() {
		int x = mid - 6;

		for (int z = 5; z < hallSouth - 4; z++) {
			c.set(x, 0, z, (z & 1) == 0 ? p.planks : Blocks.GRAVEL.defaultBlockState());
			c.set(x, 1, z, Blocks.RAIL.defaultBlockState());
		}
	}

	/** Bright copper with darker plates that were hammered on later. */
	private Cover copper() {
		return tiles(Palette.block("waxed_exposed_cut_copper").defaultBlockState(), p.roofBlock);
	}

	private void turretHelmets(int radius, double base) {
		for (int cx : new int[] {hallWest, hallEast}) {
			for (int cz : new int[] {hallSouth, hallNorth}) {
				dome(cx, cz, radius + 1, base, radius + 2, copper());
				int tip = (int) Math.round(base + radius + 2);
				c.fill(cx, tip - 2, cz, cx, tip + 1, cz, p.post);
				c.set(cx, tip + 2, cz, rod());
			}
		}
	}

	/** Great wheels of copper on the front, as if they drove the whole house. */
	private void cogs() {
		int y = eaves + (great ? 2 : 1);
		cog(mid, y + (great ? 3 : 2), great ? 4 : 3);

		if (great) {
			cog(mid - 7, y - 3, 2);
			cog(mid + 7, y - 3, 2);
		}
	}

	private void cog(int cx, int cy, int radius) {
		int z = hallSouth - 2;

		for (int dx = -radius - 1; dx <= radius + 1; dx++) {
			for (int dy = -radius - 1; dy <= radius + 1; dy++) {
				if (edge(dx, dy, radius) || inside(dx, dy, radius) && (dx == 0 || dy == 0) || inside(dx, dy, 1)) {
					c.set(cx + dx, cy + dy, z, dx == 0 && dy == 0 ? GLOW : p.roofBlock);
					c.set(cx + dx, cy + dy, z + 1, COLD);
				} else if (inside(dx, dy, radius)) {
					c.set(cx + dx, cy + dy, z + 1, COLD);
				} else if (collar(dx, dy, radius) && (Math.abs(dx) <= 0 || Math.abs(dy) <= 0 || Math.abs(dx) == Math.abs(dy))) {
					c.set(cx + dx, cy + dy, z, p.roofBlock);
				}
			}
		}
	}
}
