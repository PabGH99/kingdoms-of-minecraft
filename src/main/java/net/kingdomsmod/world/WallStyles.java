package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** How each people builds its town walls. */
final class WallStyles {
	private WallStyles() {
	}

	private static BlockState block(String name) {
		return Palette.block(name).defaultBlockState();
	}

	/** Arcades of dressed stone, round towers with pointed slate roofs. */
	static final class Royal extends WallArt {
		Royal(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int size) {
			super(piece, canvas, palette, size);
		}

		@Override
		void body(int x, int y, int z) {
			// Worn at the foot, clean higher up.
			c.set(x, y, z, y <= 1 ? p.plinth : luck(x, y, z) < 75 - y * 6 ? p.rampart : p.wall);
		}

		@Override
		BlockState pier() {
			return block("polished_andesite");
		}

		@Override
		void cap(int cx, int cz, int radius, int y) {
			pinnacle(cx, cz, radius + 1, y + 0.5, radius * 3 + 1, tiles());
		}

		@Override
		void crest(int h, int back) {
			gable(h, p.slab());
			c.banner(6, h, 0, Direction.SOUTH);
		}
	}

	/** Palisade of sharpened trunks on a stone foot, square towers with steep roofs. */
	static final class Nordic extends WallArt {
		Nordic(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int size) {
			super(piece, canvas, palette, size);
		}

		@Override
		boolean round() {
			return false;
		}

		@Override
		void body(int x, int y, int z) {
			if (y <= 2) {
				c.set(x, y, z, p.rampart);
			} else {
				c.set(x, y, z, p.planks);
			}
		}

		@Override
		void towerSkin(int x, int y, int z) {
			if (y <= 3) {
				c.set(x, y, z, p.rampart);
			} else if (y % 6 == 3) {
				c.set(x, y, z, p.trim);
			} else {
				c.set(x, y, z, (x + z & 1) == 0 ? pier() : p.stripped);
			}
		}

		@Override
		void outside(int x, int h, int step, boolean pillar) {
			c.set(x, 1, 0, p.plinth);
			c.fill(x, 2, 0, x, h, 0, step == 2 ? p.stripped : pier());
		}

		@Override
		void buttress(int x, int h) {
			// Sharpened stakes against riders.
			for (int dx = -1; dx <= 1; dx += 2) {
				c.footing(x + dx, 0, -1, p.plinth);
				c.set(x + dx, 1, -1, pier());
				c.set(x + dx, 2, -2, p.fence);
				c.set(x + dx, 1, -2, p.woodStairs(Direction.NORTH, true));
			}

			c.footing(x, -1, -1, p.plinth);
			c.fill(x, 0, -1, x, h - 2, -1, pier());
			c.set(x, h - 1, -1, p.woodStairs(Direction.NORTH, false));
		}

		@Override
		void parapet(int x, int h, int z, int step) {
			// Every trunk was cut where it pleased somebody.
			int tall = 1 + luck(x, 2, z) % 2;
			c.fill(x, h + 1, z, x, h + tall, z, step == 2 ? p.stripped : pier());
			c.set(x, h + tall + 1, z, p.fence);
		}

		@Override
		void inside(int x, int h, int z, int step) {
			if (step == 0) {
				c.fill(x, 1, z, x, h, z, pier());
			} else {
				c.set(x, h, z, p.trim);
				c.set(x, h - 1, z, step == 2 ? AIR : p.woodStairs(step == 1 ? Direction.WEST : Direction.EAST, true));
			}

			c.set(x, h + 1, z, p.fence);
		}

		@Override
		void cap(int cx, int cz, int radius, int y) {
			int wide = radius > 2 ? radius + 2 : radius + 1;
			int ridge = swept(cx - wide, cz - wide, cx + wide, cz + wide, y + 0.5, radius * 3 + 2, tiles(p.planks, p.roofBlock));
			c.set(cx, ridge - 1, cz, p.roofBlock);
			c.set(cx, ridge, cz, p.trim);

			// Crossed beams like horns.
			for (int side = -1; side <= 1; side += 2) {
				c.set(cx + side, ridge, cz, p.woodStairs(side < 0 ? Direction.EAST : Direction.WEST, true));
				c.set(cx + side, ridge + 1, cz, p.fence);
			}
		}

		@Override
		void crest(int h, int back) {
			// A gabled roof over the whole passage.
			for (int x = 4; x <= 8; x++) {
				int top = h + 8 - Math.abs(x - 6) * 2;

				for (int z : new int[] {1, back}) {
					if (x == 4 || x == 8) {
						c.fill(x, h + 1, z, x, h + 3, z, pier());
					}

					c.fill(x, h + 4, z, x, top, z, p.planks);
				}
			}

			drape(2, -1, 10, back + 1, (x, z) -> x < 2 || x > 10 || z < -1 || z > back + 1
					? Double.NaN : h + 9.5 - Math.abs(x - 6) * 1.5, tiles());
			c.set(6, h + 6, 1, GLOW);
			c.set(6, h + 6, 0, p.shutter(Direction.SOUTH));

			// The ridge ends in a dragon's neck.
			c.set(6, h + 9, -1, p.trim);
			c.set(6, h + 10, -1, p.trim);
			c.set(6, h + 11, -2, p.trim);
			c.set(6, h + 10, -2, p.woodStairs(Direction.NORTH, true));
			c.banner(5, h + 5, 0, Direction.SOUTH);
			c.banner(7, h + 5, 0, Direction.SOUTH);
		}
	}

	/** Smooth walls with a band of tiles, stepped battlements and domes. */
	static final class Desert extends WallArt {
		Desert(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int size) {
			super(piece, canvas, palette, size);
		}

		@Override
		void body(int x, int y, int z) {
			c.set(x, y, z, y <= 1 ? p.plinth : p.wall);
		}

		@Override
		void towerSkin(int x, int y, int z) {
			if (y % 8 == 6) {
				c.set(x, y, z, band(x, z));
			} else if (y % 8 == 5 || y % 8 == 7) {
				c.set(x, y, z, p.trim);
			} else {
				body(x, y, z);
			}
		}

		@Override
		BlockState pier() {
			return block("smooth_sandstone");
		}

		@Override
		BlockState band(int x, int z) {
			return (x + z & 1) == 0 ? p.floorInlay : block("orange_terracotta");
		}

		@Override
		void parapet(int x, int h, int z, int step) {
			// Teeth that climb in steps.
			body(x, h + 1, z);

			if (step == 0 || step == 3) {
				body(x, h + 2, z);
				c.set(x, h + 3, z, p.slab());
			} else {
				c.set(x, h + 2, z, p.slab());
			}
		}

		@Override
		void inside(int x, int h, int z, int step) {
			c.set(x, h, z, p.trim);
			c.set(x, h + 1, z, p.post);

			if (step == 0) {
				// Ends of the beams that carry the walkway.
				c.set(x, h - 1, z, p.stripped);
			}
		}

		@Override
		void cap(int cx, int cz, int radius, int y) {
			Cover copper = new Cover(new BlockMix(p.roofBlock), Palette.block("waxed_oxidized_cut_copper_stairs"), Palette.block("waxed_oxidized_cut_copper_slab"));
			dome(cx, cz, radius, y, radius + 2, copper);
			c.fill(cx, y + radius, cz, cx, y + radius + 2, cz, p.post);
			c.set(cx, y + radius + 3, cz, rod());
		}

		@Override
		void crest(int h, int back) {
			// Tall frame with a pointed niche, all in tiles.
			for (int x = 4; x <= 8; x++) {
				for (int y = h + 1; y <= h + 6; y++) {
					boolean frame = x == 4 || x == 8 || y == h + 6;
					boolean niche = Math.abs(x - 6) <= (y <= h + 3 ? 1 : h + 4 - y);
					c.set(x, y, 1, frame ? band(x, y) : niche ? p.floorInlay : pier());
				}

				c.set(x, h + 7, 1, (x & 1) == 0 ? p.trim : p.slab());
			}

			c.banner(6, h + 3, 0, Direction.SOUTH);
		}
	}

	/** White arcades over a sea-green foot, flowers on the gate and lamps on the towers. */
	static final class Maritime extends WallArt {
		Maritime(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int size) {
			super(piece, canvas, palette, size);
		}

		@Override
		void body(int x, int y, int z) {
			c.set(x, y, z, y <= 1 ? p.plinth : p.wall);
		}

		@Override
		void towerSkin(int x, int y, int z) {
			if (y % 8 == 7) {
				c.set(x, y, z, p.trim);
			} else {
				body(x, y, z);
			}
		}

		@Override
		BlockState pier() {
			return p.wall.main();
		}

		@Override
		void parapet(int x, int h, int z, int step) {
			body(x, h + 1, z);

			if (step == 0) {
				c.set(x, h + 2, z, p.trim);
				c.set(x, h + 3, z, p.roofSlab());
			} else {
				c.set(x, h + 2, z, p.roofSlab());
			}
		}

		@Override
		BlockState roofPost() {
			return p.post;
		}

		@Override
		void cap(int cx, int cz, int radius, int y) {
			dome(cx, cz, radius, y, radius + 1, tiles(block("prismarine_bricks")));
			// A lamp for those who come in from the sea.
			c.set(cx, y + radius, cz, p.trim);
			c.set(cx, y + radius + 1, cz, block("sea_lantern"));
			c.set(cx, y + radius + 2, cz, p.trim);
			c.set(cx, y + radius + 3, cz, rod());
		}

		@Override
		void crest(int h, int back) {
			gable(h, p.trim);

			for (int x = 4; x <= 8; x++) {
				c.set(x, h, 0, p.woodStairs(Direction.NORTH, true));
				c.set(x, h + 1, 0, luck(x, 1, 0) < 70 ? leaves(x, 0) : p.fence);
			}

			c.banner(6, h + 4, 0, Direction.SOUTH);
		}
	}

	/** Mud between crooked posts, a roofed walkway and bent hats. */
	static final class Swamp extends WallArt {
		Swamp(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int size) {
			super(piece, canvas, palette, size);
		}

		@Override
		void body(int x, int y, int z) {
			c.set(x, y, z, y <= 2 ? p.rampart : p.wall);
		}

		@Override
		void towerSkin(int x, int y, int z) {
			if (y % 5 == 0 && y > 0) {
				c.set(x, y, z, p.planks);
			} else {
				body(x, y, z);
			}
		}

		@Override
		void outside(int x, int h, int step, boolean pillar) {
			if (step == 0) {
				c.fill(x, 0, 0, x, h, 0, pier());
			} else if (luck(x, 4, 0) < 25) {
				c.set(x, 1 + luck(x, 5, 0) % 3, 0, block("muddy_mangrove_roots"));
			} else if (step == 2) {
				c.set(x, 1, 0, p.stairs(Direction.NORTH, false));
			}
		}

		@Override
		void parapet(int x, int h, int z, int step) {
			c.set(x, h + 1, z, step == 0 ? pier() : p.planks);

			if (step == 0) {
				c.set(x, h + 2, z, p.slab());
			}
		}

		@Override
		void over(int length, int thickness, int h) {
			double ridge = (thickness - 1) / 2.0;

			for (int x = 0; x < length; x++) {
				if (x % 4 == 0 || x == length - 1) {
					c.fill(x, h + 1, 0, x, h + 3, 0, pier());
					c.fill(x, h + 1, thickness - 1, x, h + 3, thickness - 1, pier());
				} else if (luck(x, 7, 0) < 45) {
					c.set(x, h + 3, 0, Blocks.HANGING_ROOTS.defaultBlockState());
				}
			}

			drape(0, -1, length - 1, thickness, (x, z) -> z < -1 || z > thickness
					? Double.NaN : h + 4 + sag(x, length) + Math.max(-0.5, (ridge - Math.abs(z - ridge)) * 0.9), tiles(Blocks.MOSS_BLOCK.defaultBlockState(), p.roofBlock));
		}

		/** Old roofs hang through between their posts. */
		private static double sag(int x, int length) {
			return Math.floorMod(x, 4) == 0 || x >= length - 1 || x < 0 ? 0.5 : 0;
		}

		@Override
		void buttress(int x, int h) {
			// Crooked props of mangrove.
			c.footing(x, 0, -2, p.plinth);
			c.fill(x, 0, -2, x, 1, -2, pier());
			c.fill(x, 2, -1, x, h / 2 + 1, -1, pier());
		}

		@Override
		void cap(int cx, int cz, int radius, int y) {
			int lean = luck(cx, 3, cz) < 50 ? 1 - radius : radius - 1;
			cone(cx, cz, radius + 1.4, y, radius * 3 + 3, lean, (x, up, z) -> c.set(x, up, z, luck(x, up, z) < 14 ? Blocks.MOSS_BLOCK.defaultBlockState() : p.roofBlock));
		}

		@Override
		void crest(int h, int back) {
			// Two boughs that met above the road.
			for (int side = -1; side <= 1; side += 2) {
				bough(6 + side * 3, h + 1, 1, 6 + side, h + 5, 1, 1, block("mangrove_wood"));
				c.set(6 + side, h + 4, 1, Blocks.HANGING_ROOTS.defaultBlockState());
			}

			c.fill(5, h + 5, 1, 7, h + 5, 1, p.pillar(Direction.Axis.X));
			c.hangingLight(6, h + 4, h + 3, 1, p);
			c.banner(6, h, 0, Direction.SOUTH);
		}
	}

	/** Terraced stone with plants on the ledge, square towers with reed roofs, a face over the gate. */
	static final class Tropical extends WallArt {
		Tropical(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int size) {
			super(piece, canvas, palette, size);
		}

		private BlockState paint() {
			return Blocks.CONCRETE.pick(heraldry.field()).defaultBlockState();
		}

		@Override
		boolean round() {
			return false;
		}

		@Override
		boolean roofedTurrets() {
			return false;
		}

		@Override
		void towerSkin(int x, int y, int z) {
			if (y % 7 == 5) {
				c.set(x, y, z, (x + z & 1) == 0 ? pier() : paint());
			} else {
				c.set(x, y, z, p.rampart);
			}
		}

		@Override
		BlockState pier() {
			return block("chiseled_stone_bricks");
		}

		@Override
		BlockState band(int x, int z) {
			return Math.floorMod(x + z, 3) == 0 ? paint() : pier();
		}

		@Override
		void outside(int x, int h, int step, boolean pillar) {
			int ledge = h - 3;
			c.set(x, 1, 0, p.stairs(Direction.NORTH, false));
			c.clear(x, ledge + 1, 0, x, h - 1, 0);
			c.set(x, h - 1, 1, band(x, 1));
			c.set(x, h, 0, p.stairs(Direction.NORTH, true));

			if (step == 0) {
				c.fill(x, 1, 0, x, h, 0, pier());
			} else {
				c.set(x, ledge, 0, Blocks.GRASS_BLOCK.defaultBlockState());
				c.set(x, ledge + 1, 0, luck(x, 1, 0) < 55 ? foliage(Blocks.JUNGLE_LEAVES) : Blocks.FERN.defaultBlockState());
			}
		}

		@Override
		void parapet(int x, int h, int z, int step) {
			c.set(x, h + 1, z, p.rampart);

			if (step == 0) {
				c.set(x, h + 2, z, pier());
				c.set(x, h + 3, z, p.post);
			}
		}

		@Override
		void buttress(int x, int h) {
			super.buttress(x, h);

			for (int dx = -1; dx <= 1; dx += 2) {
				c.footing(x + dx, -1, -1, p.plinth);
				c.fill(x + dx, 0, -1, x + dx, 0, -1, Blocks.GRASS_BLOCK.defaultBlockState());
				c.set(x + dx, 1, -1, foliage(Blocks.JUNGLE_LEAVES));
			}
		}

		@Override
		void cap(int cx, int cz, int radius, int y) {
			if (radius < 3) {
				// Fire bowls on the gate.
				c.fill(cx - 1, y, cz - 1, cx + 1, y, cz + 1, pier());
				c.set(cx, y + 1, cz, Blocks.CAMPFIRE.defaultBlockState());
				return;
			}

			Cover reed = new Cover(new BlockMix(block("bamboo_mosaic")), Palette.block("bamboo_mosaic_stairs"), Palette.block("bamboo_mosaic_slab"));
			int ridge = swept(cx - radius - 1, cz - radius - 1, cx + radius + 1, cz + radius + 1, y + 0.5, radius + 2, reed);

			c.fill(cx, ridge - 2, cz, cx, ridge, cz, paint());
			c.set(cx - 1, ridge, cz, p.woodStairs(Direction.EAST, true));
			c.set(cx + 1, ridge, cz, p.woodStairs(Direction.WEST, true));
			c.fill(cx, ridge + 1, cz, cx, ridge + 2, cz, p.post);
		}

		@Override
		void crest(int h, int back) {
			for (int x = 4; x <= 8; x++) {
				c.fill(x, h + 1, 1, x, Math.abs(x - 6) < 2 ? h + 5 : h + 4, 1, p.rampart);
			}

			// Brow, eyes, nose, teeth; the passage is the mouth.
			for (int side = -1; side <= 1; side += 2) {
				c.set(6 + side, h + 3, 1, GLOW);
				c.set(6 + side, h + 4, 0, p.stairs(Direction.NORTH, true));
				c.set(6 + side * 2, h + 4, 0, p.stairs(Direction.NORTH, true));
				c.fill(6 + side * 2, h + 1, 0, 6 + side * 2, h + 2, 0, paint());
				c.set(6 + side, h, 0, Blocks.BONE_BLOCK.defaultBlockState());
			}

			c.fill(6, h + 2, 0, 6, h + 3, 0, pier());
			c.fill(5, h + 6, 1, 7, h + 6, 1, paint());
			c.set(6, h + 7, 1, paint());
		}
	}

	/** Living wall: trunks with a hedge between them, and trees for towers. */
	static final class Sylvan extends WallArt {
		private static final BlockState LIVING = Blocks.OAK_WOOD.defaultBlockState();

		Sylvan(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int size) {
			super(piece, canvas, palette, size);
		}

		private BlockState hedge(int x, int y, int z) {
			int roll = luck(x, y, z);
			return foliage(roll < 12 ? Blocks.FLOWERING_AZALEA_LEAVES : roll < 40 ? Blocks.AZALEA_LEAVES : Blocks.OAK_LEAVES);
		}

		@Override
		void towerSkin(int x, int y, int z) {
			c.set(x, y, z, luck(x, y / 2, z) < 13 ? Blocks.MOSS_BLOCK.defaultBlockState() : luck(x, 0, z) < 30 ? Blocks.SPRUCE_WOOD.defaultBlockState() : LIVING);
		}

		@Override
		BlockState pier() {
			return LIVING;
		}

		@Override
		void outside(int x, int h, int step, boolean pillar) {
			if (step == 0) {
				c.fill(x, 0, 0, x, h + 1, 0, LIVING);
				return;
			}

			for (int y = 1; y <= h; y++) {
				// Roots at the bottom, old stones that show through here and there.
				if (y == 1 && step != 2) {
					c.set(x, y, 0, LIVING);
				} else if (luck(x, y, 3) >= 18) {
					c.set(x, y, 0, hedge(x, y, 0));
				}
			}
		}

		@Override
		void parapet(int x, int h, int z, int step) {
			c.set(x, h + 1, z, step == 0 ? LIVING : hedge(x, h + 1, z));

			if (step == 0 || luck(x, 8, z) < 45) {
				c.set(x, h + 2, z, hedge(x, h + 2, z));
			}
		}

		@Override
		void inside(int x, int h, int z, int step) {
			if (step == 0) {
				c.fill(x, 1, z, x, h, z, LIVING);
			} else if (luck(x, 4, z) < 40) {
				c.set(x, h, z, Blocks.MOSS_BLOCK.defaultBlockState());
			}

			c.set(x, h + 1, z, p.fence);
		}

		@Override
		void buttress(int x, int h) {
			// Roots that come out of the wall.
			c.footing(x, -1, -1, p.plinth);
			c.fill(x, 0, -1, x, h / 2, -1, LIVING);
			c.footing(x, 0, -2, p.plinth);
			c.set(x, 1, -2, LIVING);
			c.set(x + 1, 1, -1, hedge(x + 1, 1, -1));
			c.set(x - 1, 1, -1, hedge(x - 1, 1, -1));
		}

		@Override
		void over(int length, int thickness, int h) {
			if (length < 8) {
				return;
			}

			// One trunk of every stretch grew a crown of its own.
			c.fill(4, h + 1, 0, 4, h + 4, 0, LIVING);

			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = 0; dz <= 2; dz++) {
					for (int dy = 0; dy <= 2; dy++) {
						if (dx * dx + dz * dz + dy * dy <= 5) {
							c.set(4 + dx, h + 4 + dy, dz, hedge(4 + dx, dy, dz));
						}
					}
				}
			}
		}

		@Override
		void cap(int cx, int cz, int radius, int y) {
			c.fill(cx, y + 1, cz, cx, y + 2, cz, LIVING);
			crownOfLeaves(cx, y + 2, cz, radius + (radius > 2 ? 2.3 : 1.3), radius + 1.5, Blocks.OAK_LEAVES, Blocks.OAK_LEAVES, Blocks.AZALEA_LEAVES);
			crownOfLeaves(cx + (radius > 2 ? 1 : 0), y + radius + 2, cz, radius, radius, Blocks.OAK_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES, Blocks.AZALEA_LEAVES);
		}

		@Override
		void crest(int h, int back) {
			// The crowns of both gate trees have grown together.
			for (int x = 3; x <= 9; x++) {
				int y = h + 5 - Math.abs(x - 6) / 2;
				c.set(x, y, 1, LIVING);

				for (int z = 0; z <= 2; z++) {
					c.set(x, y + 1, z, hedge(x, y + 1, z));
				}

				if (x % 2 == 0) {
					c.set(x, y - 1, 0, hedge(x, y - 1, 0));
					c.set(x, y, 0, hedge(x, y, 0));
				}
			}

			c.hangingLight(6, h + 4, h + 3, 1, p);
			c.banner(6, h, 0, Direction.SOUTH);
		}
	}

	/** Mud that rises and falls like hills, stakes, straw hats, and tusks over the gate. */
	static final class Tribal extends WallArt {
		Tribal(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int size) {
			super(piece, canvas, palette, size);
		}

		private BlockState paint() {
			return Blocks.CONCRETE.pick(heraldry.field()).defaultBlockState();
		}

		@Override
		void body(int x, int y, int z) {
			if (y > 1 && luck(x, y, z) >= 35) {
				c.set(x, y, z, block("terracotta"));
			} else {
				c.set(x, y, z, y <= 1 ? p.plinth : p.rampart);
			}
		}

		@Override
		void towerSkin(int x, int y, int z) {
			if (y % 9 == 7) {
				c.set(x, y, z, (x + z & 1) == 0 ? paint() : p.floorInlay);
			} else {
				body(x, y, z);
			}
		}

		@Override
		void outside(int x, int h, int step, boolean pillar) {
			if (!pillar) {
				// Hollows between swollen buttresses, painted inside.
				c.set(x, 2, 0, p.stairs(Direction.NORTH, false));
				c.clear(x, 3, 0, x, h - 1, 0);
				c.set(x, h - 2, 1, step == 1 ? p.floorInlay : block("yellow_terracotta"));
			}
		}

		@Override
		void parapet(int x, int h, int z, int step) {
			body(x, h + 1, z);

			if (step == 0 || step == 3) {
				body(x, h + 2, z);
			}

			if (step == 0) {
				c.set(x, h + 3, z, p.fence);
			}
		}

		@Override
		void inside(int x, int h, int z, int step) {
			if (step == 0) {
				c.fill(x, 1, z, x, h, z, p.stripped);
			}

			c.set(x, h + 1, z, p.fence);
		}

		@Override
		BlockState roofPost() {
			return p.stripped;
		}

		@Override
		void cap(int cx, int cz, int radius, int y) {
			Cover straw = new Cover(new BlockMix(Blocks.HAY_BLOCK.defaultBlockState()), Palette.block("bamboo_mosaic_stairs"), Palette.block("bamboo_mosaic_slab"));
			int high = radius * 2 + 1;
			pinnacle(cx, cz, radius + 1, y + 0.5, high, straw);
			int tip = (int) Math.round(y + 0.5 + high);
			c.fill(cx, tip, cz, cx, tip + 1, cz, p.fence);
			c.set(cx, tip + 2, cz, Blocks.BONE_BLOCK.defaultBlockState());
		}

		@Override
		void crest(int h, int back) {
			BlockState bone = Blocks.BONE_BLOCK.defaultBlockState();

			// Tusks that curve toward each other.
			for (int side = -1; side <= 1; side += 2) {
				c.fill(6 + side * 2, h + 1, 0, 6 + side * 2, h + 4, 0, bone);
				c.fill(6 + side * 2, h + 4, -1, 6 + side * 2, h + 5, -1, bone);
				c.fill(6 + side, h + 5, -1, 6 + side, h + 6, -1, bone);
			}

			// A painted mask between them.
			for (int dx = -1; dx <= 1; dx++) {
				c.fill(6 + dx, h + 1, 1, 6 + dx, h + 4, 1, paint());
				c.set(6 + dx, h + 5, 1, p.fence);
			}

			c.set(5, h + 3, 1, GLOW);
			c.set(7, h + 3, 1, GLOW);
			c.set(6, h + 2, 1, Blocks.CONCRETE.pick(heraldry.charge()).defaultBlockState());
			c.banner(6, h, 0, Direction.SOUTH);
		}
	}

	/** Dark masonry with copper bands and furnaces inside, domed towers and smoking turrets. */
	static final class Mining extends WallArt {
		Mining(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int size) {
			super(piece, canvas, palette, size);
		}

		@Override
		boolean roofedTurrets() {
			return false;
		}

		@Override
		BlockState band(int x, int z) {
			return p.roofBlock;
		}

		@Override
		void towerSkin(int x, int y, int z) {
			if (y % 7 == 6) {
				c.set(x, y, z, p.roofBlock);
			} else {
				body(x, y, z);
			}
		}

		@Override
		void outside(int x, int h, int step, boolean pillar) {
			super.outside(x, h, step, pillar);

			if (!pillar && x < 4) {
				// Something always burns in there.
				c.fill(x, 2, 1, x, h - 3, 1, Blocks.IRON_BARS.defaultBlockState());
				c.fill(x, 2, 2, x, h - 3, 2, GLOW);
			}
		}

		@Override
		void inside(int x, int h, int z, int step) {
			super.inside(x, h, z, step);

			if (step != 0) {
				// A pipe along the wall.
				c.set(x, h - 2, z, block("waxed_exposed_cut_copper"));
			}
		}

		@Override
		BlockState roofPost() {
			return block("waxed_copper_grate");
		}

		@Override
		void cap(int cx, int cz, int radius, int y) {
			if (radius < 3) {
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						boolean flue = dx == 0 && dz == 0;
						c.fill(cx + dx, y, cz + dz, cx + dx, y + 3, cz + dz, flue ? GLOW : p.rampart.main());
						c.set(cx + dx, y + 4, cz + dz, flue ? Blocks.CAMPFIRE.defaultBlockState() : p.roofSlab());
					}
				}

				return;
			}

			dome(cx, cz, radius, y, radius + 1, tiles(block("waxed_exposed_cut_copper"), p.roofBlock));
			c.fill(cx, y + radius - 1, cz, cx, y + radius + 2, cz, p.post);
			c.set(cx, y + radius + 3, cz, rod());
		}

		@Override
		void crest(int h, int back) {
			// A wheel above the road.
			for (int dx = -3; dx <= 3; dx++) {
				for (int dy = -3; dy <= 3; dy++) {
					int y = h + 4 + dy;

					if (inside(dx, dy, 2)) {
						c.set(6 + dx, y, 1, p.rampart);

						if (edge(dx, dy, 2) || dx == 0 || dy == 0) {
							c.set(6 + dx, y, 0, dx == 0 && dy == 0 ? GLOW : p.roofBlock);
						}
					} else if (Math.abs(dx) + Math.abs(dy) == 3 && (dx == 0 || dy == 0)) {
						c.set(6 + dx, y, 0, p.roofBlock);
					}
				}
			}
		}
	}
}
