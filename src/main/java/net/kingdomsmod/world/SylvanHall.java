package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The seats of the woods: a bright hall at the foot of a tree older than the kingdom. Its roots hold the
 * house, its crown shelters it, and galleries with lanterns run around the trunk.
 */
final class SylvanHall extends CastleKit {
	private static final BlockState BARK = Blocks.DARK_OAK_WOOD.defaultBlockState();
	/** The living tree is lighter than the timber of the house, so that the two can be told apart. */
	private static final BlockState LIVING = Blocks.OAK_WOOD.defaultBlockState();
	private static final Block[] CROWN = {Blocks.OAK_LEAVES, Blocks.DARK_OAK_LEAVES, Blocks.AZALEA_LEAVES, Blocks.OAK_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES};

	SylvanHall(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, CastleDesign.Frame frame, int level) {
		super(piece, canvas, palette, frame, level);
	}

	@Override
	void draw() {
		ground(court ? 2 : 1, Blocks.GRASS_BLOCK, Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK, Blocks.GRASS_BLOCK, Blocks.PODZOL);

		if (court) {
			hedge();
			stores(Blocks.BEE_NEST, Blocks.BARREL, Blocks.PUMPKIN, Blocks.HAY_BLOCK);
		}

		shell(this::timber, BARK, 4, true);
		relief(BARK, true, true, true);
		Cover shingles = tiles(Blocks.MOSS_BLOCK.defaultBlockState(), p.roofBlock);
		int ridge = swept(hallWest - 2, hallSouth - 2, hallEast + 2, hallNorth + 2, eaves + 1.5, new int[] {6, 8, 10, 13, 14}[level], shingles);
		droop(hallWest - 2, hallSouth - 2, hallEast + 2, hallNorth + 2, eaves - 1, 22);

		for (int z = hallSouth + 5; z < hallNorth - 3 && level > 0; z += 8) {
			dormer(hallWest, z, -1, eaves + 3, shingles);
			dormer(hallEast, z + 2, 1, eaves + 3, shingles);
		}

		portal(BARK);
		furnish(p.stripped, BARK);
		porch();
		great(ridge);
		meadow();

		if (great) {
			outpost(6, 7, 13);
			outpost(width - 7, 7, 16);
			outpost(6, depth - 8, 17);
			outpost(width - 7, depth - 8, 14);
		} else if (court) {
			outpost(5, 7, 12);
		}
	}

	private void timber(int x, int y, int z) {
		if (y <= 2) {
			c.set(x, y, z, p.rampart.at(x, y, z, 0.6));
		} else {
			c.set(x, y, z, p.planks);
		}
	}

	private void great(int ridge) {
		int radius = level + 1;
		int top = new int[] {15, 21, 27, 35, 43}[level];

		for (int y = eaves + 2; y <= top; y++) {
			// Wider where the roots set out, and again under the boughs; never quite round.
			double wide = radius * (1.05 - 0.2 * (y - ridge) / Math.max(1, top - ridge)) + Math.max(0, Math.min(level == 0 ? 1 : 2, (ridge + 4 - y) * 0.25)) + Math.max(0, (y - top + 3) * 0.35);
			int reach = (int) Math.ceil(wide * 1.25);
			double turn = y * 0.12;
			int sway = (int) Math.round(Math.sin(y * 0.16) * (court ? 1 : 0));

			for (int dx = -reach; dx <= reach; dx++) {
				for (int dz = -reach; dz <= reach; dz++) {
					double edge = wide * (1 + 0.17 * Math.sin(3 * Math.atan2(dz, dx) + turn) + 0.07 * Math.sin(7 * Math.atan2(dz, dx) - turn));
					int x = mid + dx + (y > ridge + 2 ? sway : 0);

					if (dx * dx + dz * dz <= edge * edge + 0.3 && x > hallWest && x < hallEast) {
						// Grain that runs up the trunk, moss in patches, and round windows: somebody lives in there.
						int grain = roll(x, 0, heart + dz);
						BlockState wood = roll(x, y / 2, heart + dz) < 13 ? Blocks.MOSS_BLOCK.defaultBlockState() : grain < 30 ? Blocks.SPRUCE_WOOD.defaultBlockState() : LIVING;
						double off = Math.IEEEremainder(Math.atan2(dz, dx) - (Math.floorDiv(y - ridge, 6) - 1) * 2.1 + Math.PI / 2, Math.PI * 2) * wide;
						int pane = Math.floorMod(y - ridge, 6);

						if (court && y > ridge + 5 && y < top - 4 && Math.sqrt(dx * dx + dz * dz) > edge - 1.6 && pane >= 2 && pane <= 4) {
							if (Math.abs(off) < (pane == 3 ? 1.6 : 0.8)) {
								wood = GLOW;
							} else if (Math.abs(off) < 2.4) {
								wood = p.stripped;
							}
						}

						c.set(x, y, heart + dz, wood);
					}
				}
			}
		}

		for (int z = hallSouth + 4; z < hallNorth; z += court ? 9 : 7) {
			root(z, -1);
			root(Math.min(hallNorth - 2, z + 4), 1);
		}

		crown(top, radius);

		if (court) {
			gallery(mid, heart, radius + 1, ridge + 4);
		}

		if (level == 4) {
			gallery(mid, heart, radius + 1, ridge + 12);
		}
	}

	/** Boughs in all directions, each with clouds of leaves of its own size. */
	private void crown(int top, int radius) {
		double wide = width / 2.0 * (court ? 0.8 : 0.85);
		int boughs = new int[] {5, 6, 8, 10, 12}[level];
		int lift = level + 3;
		crownOfLeaves(mid, top + lift + 1, heart, wide * 0.55, 3 + level, CROWN);

		for (int i = 0; i < boughs; i++) {
			double angle = i * 2.39996;
			double far = wide * (0.55 + 0.1 * (i % 3));
			double size = wide * (0.36 + 0.05 * (i * 7 % 4));
			double x = mid + Math.cos(angle) * far;
			double z = heart + Math.sin(angle) * far;
			double y = top + (i % 3 - 1) * (1 + level * 0.6) + lift * 0.4;
			bough(mid, top - 3 - i % 2 * 2, heart, x, y, z, court ? radius * 0.42 + 0.6 : 1, LIVING);
			crownOfLeaves((int) Math.round(x), (int) Math.round(y) + 1, (int) Math.round(z), size, size * 0.55 + 1, CROWN);
			strand((int) Math.round(x + Math.cos(angle) * size * 0.5), (int) Math.round(y), (int) Math.round(z + Math.sin(angle) * size * 0.5), 3 + i % 3, i % 2 == 0);
		}
	}

	/** Trailing leaves, or a lantern on a chain. */
	private void strand(int x, int y, int z, int length, boolean lamp) {
		if (lamp) {
			c.hangingLight(x, y + 1, y - length, z, p);
		} else {
			for (int k = -1; k < length; k++) {
				c.set(x, y - k, z, foliage(Blocks.OAK_LEAVES));
			}
		}
	}

	/** Root that follows the roof down and digs itself in beside the wall. */
	private void root(int z, int side) {
		int wall = side < 0 ? hallWest : hallEast;
		double high = new int[] {6, 8, 10, 13, 14}[level];
		double steps = (hallEast - hallWest) / 2.0 + 2;

		for (int x = mid + side * 2; x != wall + side * 3; x += side) {
			double t = (side < 0 ? x - hallWest + 2 : hallEast + 2 - x) / steps;
			int y = (int) Math.round(eaves + 1.5 + high * (0.45 * t + 0.55 * t * t));
			int bend = (int) Math.round(Math.sin(x * 0.55) * 1.3);
			c.fill(x, y - 1, z + bend, x, y, z + bend, LIVING);

			if (court && t > 0.4) {
				c.set(x, y, z + bend + 1, LIVING);
			}
		}

		int foot = wall + side * 2;
		int bend = (int) Math.round(Math.sin(foot * 0.55) * 1.3);
		c.fill(foot, 0, z + bend, foot, eaves + 1, z + bend, LIVING);

		if (court) {
			// Spreads out like fingers.
			c.fill(foot, 0, z + bend + 1, foot, 5, z + bend + 1, LIVING);
			c.fill(foot, 0, z + bend - 1, foot, 3, z + bend - 1, LIVING);
			c.fill(foot + side, 0, z + bend, foot + side, 3, z + bend, LIVING);
			c.fill(foot + side, 0, z + bend + 2, foot + side, 1, z + bend + 2, LIVING);
			c.fill(foot + side * 2, 0, z + bend, foot + side * 2, 1, z + bend, LIVING);
			c.fill(foot + side * 2, 0, z + bend - 1, foot + side * 2, 1, z + bend - 1, Blocks.MOSS_BLOCK.defaultBlockState());
		}
	}

	private void gallery(int cx, int cz, int radius, int y) {
		int out = radius + 3;

		for (int dx = -out; dx <= out; dx++) {
			for (int dz = -out; dz <= out; dz++) {
				if (!inside(dx, dz, out) || inside(dx, dz, radius)) {
					continue;
				}

				c.set(cx + dx, y, cz + dz, p.planks);

				if (edge(dx, dz, out)) {
					c.set(cx + dx, y + 1, cz + dz, p.fence);

					if (dx == 0 || dz == 0) {
						c.set(cx + dx, y + 2, cz + dz, p.light);
						c.set(cx + dx, y - 1, cz + dz, p.hangingLight());
					}
				}
			}
		}
	}

	private void porch() {
		int half = great ? 4 : court ? 3 : 2;
		int high = great ? 6 : court ? 5 : 3;

		for (int side = -1; side <= 1; side += 2) {
			int x = mid + side * half;
			c.fill(x, 1, hallSouth - 2, x, high, hallSouth - 2, BARK);
			c.banner(x, high - 1, hallSouth - 3, Direction.SOUTH);
		}

		for (int dx = -half - 1; dx <= half + 1; dx++) {
			int y = high + 1 + (half + 1 - Math.abs(dx)) / 2;

			for (int z = hallSouth - 3; z < hallSouth; z++) {
				c.set(mid + dx, y, z, roll(mid + dx, y, z) < 45 ? Blocks.MOSS_BLOCK.defaultBlockState() : p.roofBlock);
			}

			if (roll(dx, 1, level) < 50) {
				c.set(mid + dx, y - 1, hallSouth - 3, leaves(dx, level));
			}
		}

		c.set(mid, high, hallSouth - 2, p.hangingLight());
		c.set(mid, high + 1, hallSouth - 2, p.pillar(Direction.Axis.Z));
	}

	/** Living wall with an arch of boughs for a gate. */
	private void hedge() {
		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				int ring = ring(x, z);

				if (ring > 1 || !c.covers(x, z) || z <= 1 && Math.abs(x - mid) <= 2) {
					continue;
				}

				int top = 3 + roll(x / 2, 2, z / 2) % 3 - ring;
				boolean post = ring == 0 && (x + z) % 7 == 0;

				for (int y = 1; y <= top; y++) {
					c.set(x, y, z, post ? BARK : leaves(x * 3 + y, z));
				}

				if (post) {
					c.set(x, top + 1, z, p.light);
				}
			}
		}

		for (int dx = -4; dx <= 4; dx++) {
			int off = Math.abs(dx);
			int y = off <= 1 ? 8 : off == 2 ? 7 : off == 3 ? 6 : 5;

			for (int z = 0; z <= 1; z++) {
				c.fill(mid + dx, off >= 3 ? 1 : y, z, mid + dx, y, z, BARK);
				c.set(mid + dx, y + 1, z, leaves(mid + dx, z));
			}
		}

		c.set(mid, 7, 1, p.hangingLight());

		for (int side = -1; side <= 1; side += 2) {
			c.set(mid + side * 2, 6, 1, p.hangingLight());
		}
	}

	private void meadow() {
		Block[] flowers = {Blocks.LILY_OF_THE_VALLEY, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.FERN, Blocks.ALLIUM, Blocks.FERN};

		for (int x = 1; x < width - 1; x++) {
			for (int z = 1; z < depth - 1; z++) {
				boolean hall = x >= hallWest - 4 && x <= hallEast + 4 && z >= hallSouth - 3 && z <= hallNorth + 1;
				int roll = roll(x, 9, z);

				if (!hall && ring(x, z) > 1 && Math.abs(x - mid) > 3 && roll < 24) {
					c.set(x, 1, z, flowers[roll % flowers.length].defaultBlockState());
				}
			}
		}
	}

	/** Lesser tree with a hut among its boughs. */
	private void outpost(int cx, int cz, int high) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (dx == 0 || dz == 0) {
					c.fill(cx + dx, 0, cz + dz, cx + dx, high + 3, cz + dz, BARK);
				} else {
					c.fill(cx + dx, 0, cz + dz, cx + dx, 2, cz + dz, BARK);
				}
			}
		}

		gallery(cx, cz, 1, high - 5);
		// Roof of the lookout, with the tree growing through it.
		pinnacle(cx, cz, 3.4, high - 1.5, 4, tiles(Blocks.MOSS_BLOCK.defaultBlockState()));

		for (int dx = -2; dx <= 2; dx += 4) {
			for (int dz = -2; dz <= 2; dz += 4) {
				c.fill(cx + dx, high - 4, cz + dz, cx + dx, high - 3, cz + dz, p.fence);
			}
		}

		c.fill(cx, high, cz, cx, high + 4, cz, BARK);
		crownOfLeaves(cx, high + 6, cz, 3.8, 3, CROWN);

		for (int i = 0; i < 5; i++) {
			double angle = i * 1.2566 + cx;
			crownOfLeaves(cx + (int) Math.round(Math.cos(angle) * 3), high + 3 + i % 2 * 2, cz + (int) Math.round(Math.sin(angle) * 3), 2.7, 2.2, CROWN);
		}

		ladder(cx, 1, high - 4, cz + 2, Direction.NORTH);
	}
}
