package net.kingdomsmod.world;

import java.util.List;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * What stands in the open: lamps, market stalls, statues, and the great works of a realm. This class has the tools
 * and the parts that people walk through; what things look like is up to the peoples in {@link TownStyles}.
 */
abstract class TownArt extends CastleKit {
	final CastleDesign design;
	/** Cloth and paint in the two colours of the realm. */
	final BlockState cloth;
	final BlockState lining;
	final BlockState paint;
	final BlockState accent;

	TownArt(CastleDesign design, KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int width, int depth) {
		super(piece, canvas, palette, new CastleDesign.Frame(width, depth, 8, 1, 1, depth - 2, 4, 0, 0), 0);
		this.design = design;
		this.cloth = Blocks.WOOL.pick(heraldry.field()).defaultBlockState();
		this.lining = Blocks.WOOL.pick(heraldry.charge()).defaultBlockState();
		this.paint = Blocks.CONCRETE.pick(heraldry.field()).defaultBlockState();
		this.accent = Blocks.CONCRETE.pick(heraldry.charge()).defaultBlockState();
	}

	static TownArt of(CastleDesign design, KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int width, int depth) {
		return switch (design) {
			case ROYAL -> new TownStyles.Royal(piece, canvas, palette, width, depth);
			case NORDIC -> new TownStyles.Nordic(piece, canvas, palette, width, depth);
			case DESERT -> new TownStyles.Desert(piece, canvas, palette, width, depth);
			case MARITIME -> new TownStyles.Maritime(piece, canvas, palette, width, depth);
			case SWAMP -> new TownStyles.Swamp(piece, canvas, palette, width, depth);
			case TROPICAL -> new TownStyles.Tropical(piece, canvas, palette, width, depth);
			case SYLVAN -> new TownStyles.Sylvan(piece, canvas, palette, width, depth);
			case TRIBAL -> new TownStyles.Tribal(piece, canvas, palette, width, depth);
			case MINING -> new TownStyles.Mining(piece, canvas, palette, width, depth);
		};
	}

	@Override
	final void draw() {
		throw new UnsupportedOperationException("a town is drawn in parts");
	}

	// --- what the peoples decide ----------------------------------------------------------------

	/** Lamp on a column of its own, at most one block wider on every side. An arm, if any, points north. */
	abstract void lamp(int x, int z);

	/** Roof of a stall, its posts included. The stall is three by three, the roof may be five by five. */
	abstract void canopy(int cx, int cz, Direction open);

	/** The middle of the market, five by five. */
	abstract void centre(int cx, int cz);

	/** On a pedestal of five by five, at most ten blocks high. */
	abstract void statue(int cx, int cz);

	/** Twenty-one by thirty-one, the door in the middle of the south side. */
	abstract void cathedral();

	/** Stands on the pedestal drawn by {@link #pedestal}, its feet at height {@link #FEET}. */
	abstract void colossus();

	/** Seventeen by eleven. */
	abstract void monument();

	// --- tools ----------------------------------------------------------------------------------

	static BlockState b(String name) {
		return Palette.block(name).defaultBlockState();
	}

	static BlockState along(BlockState state, Direction.Axis axis) {
		return state.trySetValue(BlockStateProperties.AXIS, axis);
	}

	/** One skin out of several blocks, the first of them most often. */
	final Skin mix(BlockState... states) {
		return (x, y, z) -> {
			int roll = roll(x + piece.getBoundingBox().minX(), y, z);
			c.set(x, y, z, roll < 60 ? states[0] : states[roll % states.length]);
		};
	}

	/** Solid egg. */
	final void blob(double cx, double cy, double cz, double rx, double ry, double rz, Skin skin) {
		for (int x = (int) Math.floor(cx - rx); x <= Math.ceil(cx + rx); x++) {
			for (int z = (int) Math.floor(cz - rz); z <= Math.ceil(cz + rz); z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				for (int y = (int) Math.floor(cy - ry); y <= Math.ceil(cy + ry); y++) {
					double dx = (x - cx) / (rx + 0.3);
					double dy = (y - cy) / (ry + 0.3);
					double dz = (z - cz) / (rz + 0.3);

					if (dx * dx + dy * dy + dz * dz <= 1) {
						skin.put(x, y, z);
					}
				}
			}
		}
	}

	/** Arm, leg, trunk or tail: round all along, with its own thickness at both ends. */
	final void limb(double x0, double y0, double z0, double x1, double y1, double z1, double r0, double r1, Skin skin) {
		double far = Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0) + (z1 - z0) * (z1 - z0));
		int steps = Math.max(1, (int) Math.ceil(far * 2));

		for (int i = 0; i <= steps; i++) {
			double t = (double) i / steps;
			double radius = r0 + (r1 - r0) * t;
			blob(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, z0 + (z1 - z0) * t, radius, radius, radius, skin);
		}
	}

	/** Round slab of stone or a drum, {@code from} to {@code to}. */
	final void disc(int cx, int cz, double radius, int from, int to, Skin skin) {
		int reach = (int) Math.ceil(radius);

		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				if (inside(dx, dz, radius) && c.covers(cx + dx, cz + dz)) {
					for (int y = from; y <= to; y++) {
						skin.put(cx + dx, y, cz + dz);
					}
				}
			}
		}
	}

	final void ring(int cx, int cz, double radius, int from, int to, Skin skin) {
		disc(cx, cz, radius, from, to, (x, y, z) -> {
			if (edge(x - cx, z - cz, radius)) {
				skin.put(x, y, z);
			}
		});
	}

	/** Skirt of stairs around a drum. */
	final void skirt(int cx, int cz, int radius, int y, boolean upsideDown) {
		for (int dx = -radius - 1; dx <= radius + 1; dx++) {
			for (int dz = -radius - 1; dz <= radius + 1; dz++) {
				if (collar(dx, dz, radius)) {
					c.set(cx + dx, y, cz + dz, p.stairs(inward(dx, dz), upsideDown));
				}
			}
		}
	}

	/** Eyes deep under their brows, and a nose between them. */
	final void face(int x, int y, int z, BlockState nose, BlockState brows) {
		for (int side = -1; side <= 1; side += 2) {
			c.set(x + side, y, z, b("gray_terracotta"));
			c.set(x + side, y + 1, z - 1, brows);
		}

		c.fill(x, y, z - 1, x, y + 1, z - 1, nose);
	}

	final HouseArt house(int storeys) {
		return HouseArt.of(design, piece, c, p, new HouseArt.Plan(width, depth, storeys, mid, true, true, HouseArt.Trade.HOME, List.of(), ""));
	}

	static int stepX(Direction out) {
		return HouseArt.stepX(out);
	}

	static int stepZ(Direction out) {
		return HouseArt.stepZ(out);
	}

	/** Sets a block by its distance from a stall: {@code out} toward the customers, {@code side} along the counter. */
	final void by(int cx, int cz, Direction open, int out, int side, int y, BlockState state) {
		boolean alongX = open.getAxis() == Direction.Axis.Z;
		c.set(cx + stepX(open) * out + (alongX ? side : 0), y, cz + stepZ(open) * out + (alongX ? 0 : side), state);
	}

	final void posts(int cx, int cz, int front, int rear, Direction open, BlockState post) {
		for (int side = -1; side <= 1; side += 2) {
			for (int y = 1; y <= Math.max(front, rear); y++) {
				if (y <= front) {
					by(cx, cz, open, 1, side, y, post);
				}

				if (y <= rear) {
					by(cx, cz, open, -1, side, y, post);
				}
			}
		}
	}

	// --- market ---------------------------------------------------------------------------------

	/** Different goods on every stall. */
	private static final Block[][] GOODS = {
			{Blocks.MELON, Blocks.PUMPKIN, Blocks.HAY_BLOCK},
			{Blocks.DECORATED_POT, Blocks.CAKE, Blocks.DECORATED_POT},
			{Blocks.HAY_BLOCK, Blocks.MELON, Blocks.COMPOSTER},
			{Blocks.BOOKSHELF, Blocks.DECORATED_POT, Blocks.CRAFTING_TABLE},
			{Blocks.ANVIL, Blocks.GRINDSTONE, Blocks.DECORATED_POT}
	};

	final void market(int level) {
		int south = 2;
		int north = depth - 3;
		// A round square in the middle, and trodden paths between the stalls.
		disc(mid, depth / 2 - 1, 2.6, 0, 0, plain(p.floorInlay));
		centre(mid, depth / 2 - 1);
		stall(2, south, Direction.EAST, 0);
		stall(width - 3, south, Direction.WEST, 1);
		stall(2, north, Direction.EAST, 2);
		stall(width - 3, north, Direction.WEST, 3);

		if (level > 1) {
			stall(mid, depth - 3, Direction.SOUTH, 4);
		}

		// Goods that nobody has unpacked yet.
		c.set(mid + 2, 1, depth - 1, level > 1 ? AIR : barrel());
		c.set(0, 1, depth / 2, barrel());
		c.set(0, 2, depth / 2, Blocks.DECORATED_POT.defaultBlockState());
		c.set(width - 1, 1, depth / 2, Blocks.HAY_BLOCK.defaultBlockState());
	}

	private void stall(int cx, int cz, Direction open, int kind) {
		Block[] goods = GOODS[kind % GOODS.length];
		// The counter runs around three sides; whoever sells comes in from behind.
		by(cx, cz, open, 1, 0, 1, p.woodSlabTop());
		by(cx, cz, open, 0, -1, 1, barrel());
		by(cx, cz, open, 0, 1, 1, kind % 2 == 0 ? barrel() : kind == 1 ? lining : cloth);
		by(cx, cz, open, 1, 0, 2, kind == 1 ? Blocks.CAKE.defaultBlockState() : Blocks.DECORATED_POT.defaultBlockState());
		by(cx, cz, open, 0, -1, 2, goods[0].defaultBlockState());

		if (kind % 2 == 0) {
			by(cx, cz, open, 0, 1, 2, goods[1].defaultBlockState());
		}

		canopy(cx, cz, open);
	}

	// --- great works ----------------------------------------------------------------------------

	static final int FEET = 4;

	/** Three steps with rounded corners, a band of another stone, fires at the corners and the arms in front. */
	final void pedestal() {
		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				double shore = shore(x, z, 5);

				for (int y = 1; y < FEET; y++) {
					if (shore >= y - 0.6) {
						boolean rim = shore < y + 0.4;

						if (rim && y != 2 && Math.abs(x - mid) + Math.abs(z - depth / 2) > 3) {
							c.set(x, y, z, p.stairs(inward(x - mid, z - depth / 2), false));
						} else {
							c.set(x, y, z, y == 2 && rim ? new BlockMix(p.trim) : p.plinth);
						}
					}
				}
			}
		}

		for (int x : new int[] {1, width - 2}) {
			for (int z : new int[] {1, depth - 2}) {
				c.fill(x, 1, z, x, 2, z, p.rampart);
				c.set(x, 3, z, Blocks.CAMPFIRE.defaultBlockState());
			}
		}

		c.banner(mid, 2, 0, Direction.SOUTH);
	}

	/** Floor, walls with tall windows, tie beams with lamps. The roof is somebody else's business. */
	final void hall(HouseArt art, int x0, int z0, int x1, int z1, int high, int bay, BlockState post) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				boolean side = x == x0 || x == x1;
				boolean end = z == z0 || z == z1;
				c.footing(x, -1, z, p.plinth);
				c.set(x, 0, z, Math.abs(x - mid) <= 1 ? p.floorInlay : p.floor);

				if (!side && !end) {
					c.clear(x, 1, z, x, high, z);
					continue;
				}

				Direction out = x == x0 ? Direction.WEST : x == x1 ? Direction.EAST : z == z0 ? Direction.SOUTH : Direction.NORTH;
				int along = side ? z - z0 : Math.abs(x - mid);

				for (int y = 1; y <= high; y++) {
					art.skin(x, y, z, out);
				}

				if (side && (end || along % bay == 0)) {
					c.fill(x, 1, z, x, high, z, post);
				} else if (along % bay == bay / 2 && (side || along > 2)) {
					c.fill(x, 3, z, x, high - 2, z, p.glass);
				}
			}
		}

		for (int z = z0 + bay; z < z1 - 1; z += bay) {
			c.fill(x0 + 1, high, z, x1 - 1, high, z, p.pillar(Direction.Axis.X));
			c.hangingLight(mid, high - 1, high - 3, z, p);
		}
	}

	/** Opening three blocks wide with an arch and a frame around it. */
	final void archway(int z, int high, BlockState frame) {
		c.fill(mid - 2, 1, z, mid + 2, high + 1, z, frame);
		c.clear(mid - 1, 1, z, mid + 1, high, z);
		c.set(mid - 1, high, z, p.stairs(Direction.WEST, true));
		c.set(mid + 1, high, z, p.stairs(Direction.EAST, true));
	}

	/** Benches that face the altar, a carpet between them, and the altar itself. */
	final void sanctuary(int x0, int x1, int from, int altar) {
		for (int z = from; z < altar; z++) {
			c.set(mid, 1, z, Blocks.CARPET.pick(heraldry.field()).defaultBlockState());

			if ((z - from) % 2 == 1 && z < altar - 3) {
				for (int x = x0; x <= x1; x++) {
					if (Math.abs(x - mid) > 1) {
						c.set(x, 1, z, p.woodStairs(Direction.SOUTH, false));
					}
				}
			}
		}

		c.fill(mid - 3, 1, altar, mid + 3, 1, altar + 1, p.plinth);
		c.fill(mid - 3, 1, altar - 1, mid + 3, 1, altar - 1, p.stairs(Direction.NORTH, false));
		c.fill(mid - 1, 2, altar, mid + 1, 2, altar, p.trim);
		c.set(mid, 3, altar, Blocks.GOLD_BLOCK.defaultBlockState());

		for (int side = -2; side <= 2; side += 4) {
			c.set(mid + side, 2, altar, p.post);
			c.set(mid + side, 3, altar, p.light);
		}
	}

	/** Solid slender tower with a gallery near the top. */
	final void needle(int cx, int cz, int high, Skin skin, Skin band) {
		disc(cx, cz, 1, 0, high, (x, y, z) -> {
			if (y % 7 == 0 && y > 0) {
				band.put(x, y, z);
			} else {
				skin.put(x, y, z);
			}
		});
		c.footing(cx, -1, cz, p.plinth);
		skirt(cx, cz, 1, 1, false);
		skirt(cx, cz, 1, high - 5, true);
		ring(cx, cz, 2, high - 4, high - 4, plain(p.post));
	}

	/** Circle of seven posts with lamps, for squares and groves. */
	final void candles(int cx, int cz, int radius, int count) {
		for (int i = 0; i < count; i++) {
			double angle = Math.PI * 2 * (i + 0.5) / count;
			int x = cx + (int) Math.round(Math.sin(angle) * radius);
			int z = cz + (int) Math.round(Math.cos(angle) * radius);
			c.set(x, 1, z, p.post);
			c.set(x, 2, z, p.light);
		}
	}
}
