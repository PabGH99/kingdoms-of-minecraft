package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The seats of the jungle: stepped pyramids of mossy stone with the throne in their heart. Stairs climb
 * to a shrine with a tall comb on its roof, and the forest grows on every terrace.
 */
final class JungleTemple extends CastleKit {
	private static final int STEP = 3;
	/** How far the terraces reach around the hall. */
	private final int spread;
	/** Height of the terrace right above the hall. */
	private final int body;
	private final int tiers;

	JungleTemple(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, CastleDesign.Frame frame, int level) {
		super(piece, canvas, palette, frame, level);
		this.spread = new int[] {1, 3, 5, 8, 8}[level];
		this.body = eaves + 2;
		this.tiers = Math.max(0, (hallEast - mid - 4) / 2);
	}

	@Override
	void draw() {
		ground(court ? 2 : 1, Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK, Blocks.PODZOL, Blocks.GRASS_BLOCK);

		if (court) {
			curtain(this::stone, 4, 2);
			arches(4, 2, Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), true);
			corners();
			stores(Blocks.MELON, Blocks.BARREL, Blocks.HAY_BLOCK, Blocks.PUMPKIN);
			gate();
		}

		pyramid();
		shell(this::stone, Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), 4, false);
		passage();
		portal(Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
		furnish(Blocks.STONE_BRICKS.defaultBlockState(), p.pillar(Direction.Axis.Y));
		torches();

		if (court) {
			stairways();
			serpents();
			masks();
			grove();
		}

		shrine();
	}

	/** Nothing but old stone, up to the last step. */
	@Override
	void stone(int x, int y, int z) {
		c.set(x, y, z, p.rampart.at(x, y, z, 0.5));
	}

	/** Height of the stone over a column, 0 outside. */
	private int terrace(int x, int z) {
		int ox = Math.max(hallWest - x, x - hallEast);
		int oz = Math.max(hallSouth - z, z - hallNorth);

		if (ox > 0 || oz > 0) {
			// Around the corners the terraces run in a curve.
			int out = ox > 0 && oz > 0 ? (int) Math.round(Math.sqrt(ox * ox + oz * oz)) : Math.max(ox, oz);
			return out > spread ? 0 : Math.min(body - 1, ((spread - out) / STEP + 1) * STEP);
		}

		int in = Math.min(-ox, -oz);

		if (tiers > 0 && -ox - oz < 5) {
			in = Math.max(0, in - 1);
		}

		return body + Math.min(in / 2, tiers) * 2;
	}

	private void pyramid() {
		for (int x = hallWest - spread; x <= hallEast + spread; x++) {
			for (int z = hallSouth - spread; z <= hallNorth + spread; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				int top = terrace(x, z);
				boolean within = x >= hallWest && x <= hallEast && z >= hallSouth && z <= hallNorth;
				boolean rim = terrace(x - 1, z) < top || terrace(x + 1, z) < top || terrace(x, z - 1) < top || terrace(x, z + 1) < top;

				for (int y = within ? eaves + 2 : 0; y < top; y++) {
					stone(x, y, z);
				}

				int roll = roll(x, top, z);

				if (rim) {
					int west = terrace(x - 1, z);
					int east = terrace(x + 1, z);
					int south = terrace(x, z - 1);
					int north = terrace(x, z + 1);
					boolean corner = Math.min(west, east) < top && Math.min(south, north) < top;
					Direction up = west < top ? Direction.EAST : east < top ? Direction.WEST : south < top ? Direction.NORTH : Direction.SOUTH;
					int along = west < top || east < top ? z : x;

					// Rounded edge over a band of reliefs; painted stones on the corners.
					if (corner) {
						c.set(x, top, z, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
						c.set(x, top + 1, z, Blocks.MOSSY_STONE_BRICK_WALL.defaultBlockState());
						continue;
					}

					c.set(x, top, z, Blocks.MOSSY_STONE_BRICK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, up));
					c.set(x, top - 1, z, along % 4 == 0 ? Blocks.CONCRETE.pick(heraldry.field()).defaultBlockState() : (along & 1) == 0 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : p.rampart.at(x, top - 1, z, 0.5));

					if (roll < 18) {
						c.set(x, top + 1, z, foliage(Blocks.JUNGLE_LEAVES));
					}
				} else {
					c.set(x, top, z, Blocks.MOSS_BLOCK.defaultBlockState());

					if (roll < 20) {
						c.set(x, top + 1, z, (roll < 10 ? foliage(Blocks.JUNGLE_LEAVES) : Blocks.FERN.defaultBlockState()));
					}
				}
			}
		}
	}

	/** Vaulted way through the terraces to the door of the hall. */
	private void passage() {
		int half = great ? 2 : 1;
		int high = great ? 5 : court ? 4 : 3;

		for (int z = hallSouth - spread; z < hallSouth; z++) {
			for (int side = -1; side <= 1; side += 2) {
				stone(mid + side * (half + 1), 1, z, mid + side * (half + 1), high + 1, z);
			}

			c.fill(mid - half, 1, z, mid + half, high, z, AIR);
			stone(mid - half, high + 1, z, mid + half, high + 1, z);
			c.set(mid - half, high, z, p.stairs(Direction.WEST, true));
			c.set(mid + half, high, z, p.stairs(Direction.EAST, true));

			if ((hallSouth - z) % 4 == 2) {
				c.set(mid, high, z, p.hangingLight());
			}
		}

		int front = hallSouth - spread;
		c.fill(mid - half - 1, high + 1, front, mid + half + 1, high + 1, front, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());

		for (int side = -1; side <= 1; side += 2) {
			c.banner(mid + side * (half + 1), 3, front - 1, Direction.SOUTH);
		}
	}

	/** No daylight gets in here. */
	private void torches() {
		for (int z = hallSouth + 2; z < hallNorth; z += 4) {
			for (int x : new int[] {hallWest, hallEast}) {
				c.set(x, Math.min(5, eaves - 1), z, GLOW);
				c.set(x, 3, z, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
			}
		}
	}

	/** Two flights from the court to the terrace over the hall and on to the shrine. */
	private void stairways() {
		int foot = hallSouth - body;
		int summit = body + tiers * 2;

		for (int side = -1; side <= 1; side += 2) {
			for (int k = 4; k <= (great ? 6 : 5); k++) {
				int x = mid + side * k;

				for (int z = foot; z <= hallSouth + tiers * 2; z++) {
					int y = z - foot + 1;

					if (y > summit || terrace(x, z) >= y) {
						if (terrace(x, z) >= y && y <= summit) {
							c.fill(x, y + 1, z, x, summit + 3, z, AIR);
							c.set(x, y, z, p.stairs(Direction.NORTH, false));
						}

						continue;
					}

					if (z < hallSouth) {
						stone(x, 1, z, x, y - 1, z);
					} else {
						stone(x, body, z, x, y - 1, z);
					}

					c.set(x, y, z, p.stairs(Direction.NORTH, false));
					c.fill(x, y + 1, z, x, y + 3, z, AIR);
				}
			}
		}
	}

	private void shrine() {
		int base = body + tiers * 2;
		int half = Math.min(3, hallEast - mid - tiers * 2 - 1);
		int back = court ? half : 2;

		for (int dx = -half; dx <= half; dx++) {
			for (int dz = -back; dz <= back; dz++) {
				int x = mid + dx;
				int z = heart + dz;
				boolean side = Math.abs(dx) == half;
				boolean end = Math.abs(dz) == back;
				c.set(x, base, z, p.floorInlay);

				if (side && end) {
					c.fill(x, base + 1, z, x, base + 4, z, p.pillar(Direction.Axis.Y));
				} else if (side || dz == back) {
					c.fill(x, base + 1, z, x, base + 4, z, p.wall);
				} else {
					c.fill(x, base + 1, z, x, base + 4, z, AIR);
				}
			}
		}

		c.set(mid, base + 1, heart, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
		c.set(mid, base + 2, heart, p.light);
		Cover reed = new Cover(new BlockMix(Blocks.BAMBOO_MOSAIC.defaultBlockState(), p.roofBlock), Palette.block("bamboo_mosaic_stairs"), Palette.block("bamboo_mosaic_slab"));
		int roof = swept(mid - half - 2, heart - back - 2, mid + half + 2, heart + back + 2, base + 5.5, half + 3, reed) - 1;

		for (int side = -1; side <= 1; side += 2) {
			c.banner(mid + side * half, base + 4, heart - back - 1, Direction.SOUTH);
			c.set(mid + side * (half - 1), base + 4, heart - back, p.woodStairs(side < 0 ? Direction.WEST : Direction.EAST, true));
		}

		BlockState colour = Blocks.CONCRETE.pick(heraldry.field()).defaultBlockState();
		int comb = great ? 8 : court ? 6 : 4;

		// The comb: a pierced wall of painted stone.
		for (int dx = -half; dx <= half; dx++) {
			for (int y = 1; y <= comb - Math.abs(dx); y++) {
				boolean hole = y > 1 && y < comb - Math.abs(dx) && (y & 1) == 1 && (dx & 1) == 0;

				if (!hole) {
					c.set(mid + dx, roof - half - 1 + y, heart, (dx + y & 1) == 0 ? colour : Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
				}
			}
		}
	}

	private void gate() {
		for (int side = -1; side <= 1; side += 2) {
			int x = mid + side * 4;

			// Carved slabs with the arms of the house.
			c.fill(x - 1, 0, 0, x + 1, 6, 1, p.rampart);
			c.fill(x - 1, 7, 0, x + 1, 7, 1, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
			c.set(x, 8, 0, Blocks.CAMPFIRE.defaultBlockState());
			c.banner(x, 5, 2, Direction.NORTH);
		}
	}

	private void grove() {
		BlockState log = p.pillar(Direction.Axis.Y);

		for (int x : new int[] {4, width - 5}) {
			tree(x, 5, 9, 3.6, log, Blocks.JUNGLE_LEAVES);

			if (great) {
				tree(x + (x < mid ? 1 : -1), depth - 8 - level, 12, 3.8, log, Blocks.JUNGLE_LEAVES);
				brazier(mid + (x < mid ? -4 : 4), 4, 2);
			}
		}

		if (great) {
			for (int side = -1; side <= 1; side += 2) {
				int far = mid + side * (level == 4 ? 14 : 12);
				int near = mid + side * 8;
				pool(Math.min(near, far), 8, Math.max(near, far), 11, Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
			}
		}
	}

	/** Feathered snakes slide down beside the stairs and rest their heads on the ground. */
	private void serpents() {
		int foot = hallSouth - body;
		BlockState scale = Blocks.CONCRETE.pick(heraldry.field()).defaultBlockState();
		BlockState stripe = Blocks.CONCRETE.pick(heraldry.charge()).defaultBlockState();

		for (int side = -1; side <= 1; side += 2) {
			int x = mid + side * (great ? 7 : 6);

			for (int z = foot + 1; z <= hallSouth + tiers * 2; z++) {
				int y = z - foot + 1;

				if (terrace(x, z) < y + 1) {
					stone(x, terrace(x, z) + 1, z, x, y, z);
				}

				c.set(x, y + 1, z, z % 3 == 0 ? stripe : p.stairs(Direction.NORTH, false));
			}

			// The head: open jaws, eyes and a crest.
			c.fill(x - 1, 1, foot - 2, x + 1, 2, foot, scale);
			c.fill(x - 1, 3, foot - 1, x + 1, 3, foot, scale);
			c.set(x, 1, foot - 3, stripe);
			c.set(x, 2, foot - 2, AIR);
			c.set(x - 1, 3, foot - 2, Blocks.BONE_BLOCK.defaultBlockState());
			c.set(x + 1, 3, foot - 2, Blocks.BONE_BLOCK.defaultBlockState());
			c.fill(x, 4, foot, x, 5, foot, stripe);
			c.set(x - 1, 4, foot, stripe);
			c.set(x + 1, 4, foot, stripe);
		}
	}

	/** Great stone faces on both flanks of the pyramid. */
	private void masks() {
		for (int side = -1; side <= 1; side += 2) {
			int x = (side < 0 ? hallWest : hallEast) + side;
			int low = body - 6;
			Direction in = side < 0 ? Direction.EAST : Direction.WEST;
			BlockState face = Blocks.CHISELED_STONE_BRICKS.defaultBlockState();

			for (int dz = -3; dz <= 3; dz++) {
				for (int y = 0; y <= 6; y++) {
					if (Math.abs(dz) + Math.max(0, 1 - y) <= 3) {
						c.set(x, low + y, heart + dz, p.rampart.at(x, low + y, heart + dz, 0.5));
					}
				}

				c.set(x + side, low + 6, heart + dz, p.stairs(in, false));
			}

			c.fill(x + side, low + 2, heart, x + side, low + 4, heart, face);
			c.set(x + side * 2, low + 2, heart, p.stairs(in, false));

			for (int dz = -1; dz <= 1; dz += 2) {
				c.set(x, low + 4, heart + dz * 2, GLOW);
				c.set(x + side, low + 5, heart + dz * 2, p.stairs(in, true));
				c.set(x + side, low + 5, heart + dz, p.stairs(in, true));
				c.set(x, low + 1, heart + dz, Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.BLACK).defaultBlockState());
				c.set(x + side, low, heart + dz, p.slab());
				c.fill(x + side, low + 2, heart + dz * 3, x + side, low + 4, heart + dz * 3, Blocks.CONCRETE.pick(heraldry.charge()).defaultBlockState());
			}

			c.set(x, low + 1, heart, Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.BLACK).defaultBlockState());
		}
	}

	/** Fire bowls on stepped pillars in the corners of the wall. */
	private void corners() {
		for (int x : new int[] {1, width - 2}) {
			for (int z : new int[] {1, depth - 2}) {
				c.fill(x - 1, 0, z - 1, x + 1, 6, z + 1, p.rampart);
				c.fill(x - 1, 5, z - 1, x + 1, 5, z + 1, Blocks.CONCRETE.pick(heraldry.field()).defaultBlockState());
				c.fill(x - 1, 4, z - 1, x + 1, 4, z + 1, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());

				for (int k = -1; k <= 1; k++) {
					c.set(x + k, 7, z - 1, p.stairs(Direction.NORTH, false));
					c.set(x + k, 7, z + 1, p.stairs(Direction.SOUTH, false));
				}

				c.set(x - 1, 7, z, p.stairs(Direction.EAST, false));
				c.set(x + 1, 7, z, p.stairs(Direction.WEST, false));
				c.set(x, 7, z, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
				c.set(x, 8, z, Blocks.CAMPFIRE.defaultBlockState());
			}
		}
	}
}
