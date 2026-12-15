package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The seats of the coast: white walls under sea-green roofs around a harbour basin, with an arcade in the
 * shade, terraces full of flowers and a lighthouse in the colours of the house.
 */
final class MaritimeCastle extends CastleKit {
	MaritimeCastle(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, CastleDesign.Frame frame, int level) {
		super(piece, canvas, palette, frame, level);
	}

	@Override
	void draw() {
		ground(court ? 2 : 1, Blocks.SAND, Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.GRASS_BLOCK, Blocks.GRAVEL);

		if (court) {
			pavement();
			curtain(this::whitewash, 5, 2);
			arches(5, 2, p.wall.main(), p.trim, true);
			bastions();
			gate();
		}

		Cover tiles = tiles(Blocks.PRISMARINE_BRICKS.defaultBlockState());
		int round = great ? 3 : 2;

		if (court) {
			turrets(round, 1, eaves, this::whitewash);
		}

		shell(this::whitewash, p.pillar(Direction.Axis.Y), 4, true);
		relief(p.stripped, true, true, true);
		int ridge = swept(hallWest - 2, hallSouth - 2, hallEast + 2, hallNorth + 2, eaves + 1.5, new int[] {5, 7, 8, 11, 13}[level], tiles);

		for (int z = hallSouth + 6; z < hallNorth - 4 && level > 0; z += 7) {
			dormer(hallWest, z, -1, eaves + 3, tiles);
			dormer(hallEast, z, 1, eaves + 3, tiles);
		}

		if (court) {
			int top = eaves + (great ? 7 : 5);
			turrets(round, eaves + 1, top, this::whitewash);
			turretRoofs(round, top + 1.5, round + 4, tiles);
		}

		belvedere(ridge);
		portal(p.trim);
		furnish(p.trim, p.stripped);
		arcade();

		switch (level) {
			case 0 -> garden(1, hallSouth + 2);
			case 1 -> {
				lighthouse(width - 4, 3, 2, 14);
				garden(2, hallSouth - 2);
			}
			case 2 -> lighthouse(width - 5, 4, 3, 20);
			case 3 -> lighthouse(width - 6, 5, 4, 27);
			default -> lighthouse(width - 6, 5, 4, 33);
		}

		if (court) {
			orchard();
			stores(Blocks.BARREL, Blocks.HAY_BLOCK, Blocks.BARREL, Blocks.COMPOSTER);
		}

		if (great) {
			harbour();
			squareTower(5, depth - 6, 3, 17, this::whitewash, p.trim, false);
			swept(0, depth - 11, 10, depth - 1, 18.5, 8, tiles);
			c.set(5, 25, depth - 6, p.roofBlock);
			c.set(5, 26, depth - 6, rod());
		}
	}

	private void whitewash(int x, int y, int z) {
		if (y <= 1) {
			c.set(x, y, z, p.plinth);
		} else {
			c.set(x, y, z, p.wall);
		}
	}

	private void pavement() {
		for (int x = 2; x < width - 2; x++) {
			for (int z = 2; z < hallSouth; z++) {
				if (Math.abs(x - mid) > 2) {
					boolean joint = Math.floorMod(x - mid, 5) == 0 || z % 5 == 0;
					c.set(x, 0, z, joint ? p.floorInlay : (roll(x, 0, z) < 50 ? Blocks.SMOOTH_SANDSTONE : Blocks.CUT_SANDSTONE).defaultBlockState());
				}
			}
		}
	}

	private void bastions() {
		for (int x : new int[] {3, width - 4}) {
			for (int z : new int[] {3, depth - 4}) {
				roundTower(x, z, 3, 7, this::whitewash, z > heart ^ true);
				crown(x, z, 3, 7, plain(p.trim));
				c.set(x - 1, 8, z, p.light);
			}
		}
	}

	private void gate() {
		for (int side = -1; side <= 1; side += 2) {
			int x = mid + side * 4;
			c.fill(x - 1, 0, 0, x + 1, 8, 2, p.wall);
			c.fill(x - 1, 9, 0, x + 1, 9, 2, p.trim);
			c.fill(x, 10, 1, x, 10, 1, p.light);
			c.banner(x, 6, -0, Direction.SOUTH);
			c.set(mid + side * 2, 5, 1, p.stairs(side < 0 ? Direction.WEST : Direction.EAST, true));
		}

		c.fill(mid - 2, 6, 0, mid + 2, 7, 2, p.wall);
		c.fill(mid - 2, 8, 0, mid + 2, 8, 2, p.trim);
		c.set(mid, 5, 1, p.hangingLight());

		for (int x = mid - 2; x <= mid + 2; x++) {
			c.set(x, 9, 1, leaves(x, 1));
		}
	}

	/** Shaded walk along the front of the hall with a terrace of flowers on top. */
	private void arcade() {
		int front = hallSouth - (court ? 4 : 2);
		int high = court ? 6 : 4;

		for (int x = hallWest; x <= hallEast; x++) {
			int off = Math.abs(x - mid);
			boolean column = off == (court ? 3 : 2) || off > 3 && (off - 3) % 4 == 0 || x == hallWest || x == hallEast;
			c.set(x, high, front, p.trim);

			for (int z = front + 1; z < hallSouth; z++) {
				c.set(x, high, z, p.planks);
				c.set(x, 0, z, p.floorInlay);
			}

			if (column) {
				c.fill(x, 1, front, x, high - 1, front, p.wall);
				c.set(x, 1, front, p.trim);
				c.set(x, high + 1, front, leaves(x, front));
			} else {
				c.set(x, high + 1, front, p.fence);
			}
		}

		for (int x = hallWest + 1; x < hallEast; x++) {
			int off = Math.abs(x - mid);

			// Round the arches with a step on both sides of every column.
			if (court && off >= 2) {
				boolean after = off == 4 || off > 4 && (off - 3) % 4 == 1;
				boolean before = off == 2 || off > 4 && (off - 3) % 4 == 3;

				if (after || before) {
					c.set(x, high - 1, front, p.stairs(after == x < mid ? Direction.EAST : Direction.WEST, true));
				}
			}
		}

		c.set(mid, high - 1, front + 1, p.hangingLight());

		for (int side = -1; side <= 1; side += 2) {
			c.banner(mid + side * (court ? 3 : 2), high - 1, front - 1, Direction.SOUTH);
		}
	}

	/** Little house of glass on the ridge, to look out for ships. */
	private void belvedere(int ridge) {
		int half = great ? 3 : court ? 2 : 1;

		if (level == 1) {
			return;
		}

		for (int dx = -half; dx <= half; dx++) {
			for (int dz = -half; dz <= half; dz++) {
				boolean side = Math.abs(dx) == half;
				boolean end = Math.abs(dz) == half;
				int x = mid + dx;
				int z = heart + dz;
				c.fill(x, ridge - half, z, x, ridge + 1, z, p.wall);

				if (side && end) {
					c.fill(x, ridge + 2, z, x, ridge + 4, z, p.trim);
				} else if (side || end) {
					c.fill(x, ridge + 2, z, x, ridge + 4, z, p.glass);
				} else {
					c.fill(x, ridge + 2, z, x, ridge + 4, z, AIR);
				}
			}
		}

		c.set(mid, ridge + 2, heart, GLOW);
		int top = swept(mid - half - 1, heart - half - 1, mid + half + 1, heart + half + 1, ridge + 5.5, half + 3, tiles());
		c.set(mid, top - 1, heart, p.roofBlock);
		c.set(mid, top, heart, rod());
	}

	private void lighthouse(int cx, int cz, int radius, int top) {
		BlockState stripe = Blocks.CONCRETE.pick(heraldry.field()).defaultBlockState();
		if (radius == 4) {
			// The lower half is wider, with a gallery where it ends.
			roundTower(cx, cz, 4, 16, this::whitewash, true);
			crown(cx, cz, 4, 16, plain(p.trim));
			radius = 3;
		}

		roundTower(cx, cz, radius, top, (x, y, z) -> {
			if (y > 5 && y / 5 % 2 == 1) {
				c.set(x, y, z, stripe);
			} else {
				whitewash(x, y, z);
			}
		}, true);
		crown(cx, cz, radius, top, plain(p.trim));
		int lamp = radius - 1;

		for (int dx = -lamp; dx <= lamp; dx++) {
			for (int dz = -lamp; dz <= lamp; dz++) {
				if (edge(dx, dz, lamp) && (dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz))) {
					c.fill(cx + dx, top + 1, cz + dz, cx + dx, top + 6, cz + dz, p.post);
				}
			}
		}

		c.fill(cx, top + 1, cz, cx, top + 1, cz, p.trim);
		c.fill(cx, top + 2, cz, cx, top + 3, cz, Blocks.SEA_LANTERN.defaultBlockState());
		dome(cx, cz, radius, top + 5.5, radius + 0.5, tiles());
		c.fill(cx, top + radius + 4, cz, cx, top + radius + 6, cz, p.post);
		c.set(cx, top + radius + 7, cz, rod());
	}

	private void harbour() {
		int z0 = 10;
		int z1 = hallSouth - 7;

		for (int side = -1; side <= 1; side += 2) {
			int near = mid + side * 5;
			int far = side < 0 ? 4 : width - 5;
			pool(Math.min(near, far), z0, Math.max(near, far), z1, p.trim);
			boat((near + far) / 2, z0 + 1, side);

			for (int z = z0; z <= z1; z += 4) {
				c.set(mid + side * 4, 1, z, p.post);
				c.set(mid + side * 4, 2, z, p.light);
			}
		}
	}

	private void boat(int x, int z, int side) {
		int stern = z;
		int bow = Math.min(z + 9, hallSouth - 8);

		for (int at = stern; at <= bow; at++) {
			int half = at == bow ? 0 : at >= bow - 1 || at == stern ? 1 : 2;
			c.fill(x - Math.max(0, half - 1), 0, at, x + Math.max(0, half - 1), 0, at, p.planks);

			if (half > 0) {
				// The sides lean outward and rise toward the bow.
				c.set(x - half, 1, at, p.woodStairs(Direction.WEST, true));
				c.set(x + half, 1, at, p.woodStairs(Direction.EAST, true));
			} else {
				c.set(x, 1, at, p.woodStairs(Direction.NORTH, true));
				c.set(x, 2, at, p.woodSlab());
				c.set(x, 2, at - 1, p.woodSlab());
			}
		}

		c.set(x, 1, stern, p.woodStairs(Direction.SOUTH, true));
		c.set(x, 2, stern, p.light);
		int mast = (stern + bow) / 2 + 1;
		c.fill(x, 1, mast, x, 11, mast, p.fence);
		c.set(x, 12, mast, Blocks.WOOL.pick(heraldry.charge()).defaultBlockState());
		BlockState sail = Blocks.WOOL.pick(heraldry.field()).defaultBlockState();
		BlockState seam = Blocks.WOOL.pick(heraldry.charge()).defaultBlockState();

		// Lateen sail: a triangle along the keel.
		for (int y = 3; y <= 10; y++) {
			for (int k = 1; k <= Math.min(mast - stern, (11 - y) * 2 / 3 + 1); k++) {
				c.set(x, y, mast - k, y % 3 == 0 ? seam : sail);
			}
		}

		c.fill(x, 3, mast + 1, x, 6, mast + 1, sail);
		c.fill(x, 3, mast + 2, x, 4, mast + 2, sail);
	}

	private void garden(int x, int z) {
		c.set(x, 1, z, barrel());
		c.set(x, 1, z + 1, leaves(x, z + 1));
		c.set(width - 2, 1, hallSouth + 4, leaves(width - 2, hallSouth + 4));
		c.set(width - 2, 1, hallSouth + 5, leaves(width - 2, hallSouth + 5));
	}

	/** Round trees in the corners of the court and beside the hall. */
	private void orchard() {
		for (int side = -1; side <= 1; side += 2) {
			int x = side < 0 ? 4 : width - 5;

			for (int z = hallSouth + 6; z < hallNorth - 8; z += 9) {
				tree(x, z, 4, 2.6, p.stripped, Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES);
			}
		}
	}
}
