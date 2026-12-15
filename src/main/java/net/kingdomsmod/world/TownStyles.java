package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Lamps, stalls, statues and great works of each people. */
final class TownStyles {
	private static final BlockState GOLD = Blocks.GOLD_BLOCK.defaultBlockState();
	private static final BlockState BONE = Blocks.BONE_BLOCK.defaultBlockState();
	private static final BlockState FIRE = Blocks.CAMPFIRE.defaultBlockState();
	private static final BlockState EYE = Palette.block("black_concrete").defaultBlockState();

	private TownStyles() {
	}

	/** Knights: iron, stone, pointed arches. */
	static final class Royal extends TownArt {
		Royal(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int width, int depth) {
			super(CastleDesign.ROYAL, piece, canvas, palette, width, depth);
		}

		@Override
		void lamp(int x, int z) {
			lampPost(x, z);
		}

		@Override
		void canopy(int cx, int cz, Direction open) {
			posts(cx, cz, 3, 3, open, p.fence);

			// Striped cloth that comes down toward the customers, with a scalloped edge.
			for (int side = -2; side <= 2; side++) {
				BlockState stripe = (side & 1) == 0 ? cloth : lining;
				by(cx, cz, open, -2, side, 4, stripe);
				by(cx, cz, open, -1, side, 5, stripe);
				by(cx, cz, open, 0, side, 5, stripe);
				by(cx, cz, open, 1, side, 4, stripe);
				by(cx, cz, open, 2, side, 4, stripe);

				if ((side & 1) == 0) {
					by(cx, cz, open, 2, side, 3, stripe);
				}
			}

			c.set(cx, 4, cz, p.hangingLight());
		}

		@Override
		void centre(int cx, int cz) {
			// Fountain with a column.
			disc(cx, cz, 2, 1, 1, plain(p.slab()));
			ring(cx, cz, 2, 1, 1, mix(p.rampart.main(), b("mossy_stone_bricks")));
			disc(cx, cz, 1, 1, 1, plain(WATER));
			c.fill(cx, 1, cz, cx, 2, cz, p.trim);
			c.set(cx, 3, cz, p.post);
			c.set(cx, 4, cz, p.light);
		}

		@Override
		void statue(int cx, int cz) {
			// A knight who leans on his sword.
			disc(cx, cz, 1.2, 1, 2, plain(p.rampart.main()));
			skirt(cx, cz, 1, 1, false);
			c.set(cx, 2, cz - 1, p.trim);
			c.fill(cx - 1, 3, cz, cx - 1, 4, cz, p.post);
			c.fill(cx + 1, 3, cz, cx + 1, 4, cz, p.post);
			c.set(cx, 4, cz, p.stairs(Direction.SOUTH, true));
			c.fill(cx - 1, 5, cz, cx + 1, 6, cz, b("polished_andesite"));
			c.set(cx, 5, cz - 1, b("iron_bars"));
			c.fill(cx, 3, cz - 1, cx, 4, cz - 1, b("iron_bars"));
			c.set(cx - 1, 6, cz, p.stairs(Direction.EAST, false));
			c.set(cx + 1, 6, cz, p.stairs(Direction.WEST, false));
			c.set(cx, 7, cz, b("chiseled_stone_bricks"));
			c.set(cx, 8, cz, b("iron_trapdoor"));
			c.fill(cx - 1, 3, cz + 1, cx + 1, 6, cz + 1, cloth);
		}

		@Override
		void cathedral() {
			HouseArt art = house(3);
			Skin stone = (x, y, z) -> stone(x, y, z);
			int front = 5;
			int end = depth - 3;
			// Aisles with lean-to roofs first, then the nave between them.
			hall(art, 2, front, width - 3, end, 6, 4, p.pillar(Direction.Axis.Y));
			int west = 5;
			int east = width - 6;

			for (int x = 1; x < width - 1; x++) {
				for (int z = front - 1; z <= end + 1; z++) {
					if (x == 2 || x == width - 3 || z == front || z == end) {
						if (x >= 2 && x <= width - 3 && z >= front && z <= end) {
							for (int y = 1; y <= 6; y++) {
								if (!c.covers(x, z)) {
									break;
								}

								if ((z - front) % 4 != 2 || y < 3 || y > 5 || z == front || z == end) {
									stone(x, y, z);
								}
							}
						}
					}
				}
			}

			for (int z = front; z <= end; z++) {
				for (int x : new int[] {west, east}) {
					for (int y = 6; y <= 13; y++) {
						stone(x, y, z);
					}

					if ((z - front) % 4 == 0) {
						c.fill(x, 1, z, x, 13, z, p.trim);
					} else {
						c.clear(x, 1, z, x, 5, z);

						if ((z - front) % 4 == 2) {
							c.fill(x, 8, z, x, 11, z, Blocks.STAINED_GLASS.pick(z % 8 < 4 ? heraldry.field() : heraldry.charge()).defaultBlockState());
						} else {
							c.set(x, 5, z, p.stairs((z - front) % 4 == 1 ? Direction.SOUTH : Direction.NORTH, true));
						}
					}
				}

				c.clear(west + 1, 6, z, east - 1, 13, z);
			}

			for (int z : new int[] {front, end}) {
				stone(west, 1, z, east, 24, z);
			}

			Height nave = HouseArt.saddle(west - 1, front - 1, east + 1, end + 1, true, 13.5, 11);

			for (int z : new int[] {front, end}) {
				for (int x = west; x <= east; x++) {
					c.clear(x, (int) Math.floor(nave.at(x, z)), z, x, 25, z);
				}
			}

			drape(west - 1, front - 1, east + 1, end + 1, nave, tiles(b("cracked_deepslate_tiles"), b("deepslate_bricks")));
			drape(1, front, west - 1, end, (x, z) -> x < 1 || x >= west || z < front || z > end ? Double.NaN : 6.5 + (x - 1) * 0.9, tiles(b("deepslate_bricks")));
			drape(east + 1, front, width - 2, end, (x, z) -> x <= east || x > width - 2 || z < front || z > end ? Double.NaN : 6.5 + (width - 2 - x) * 0.9, tiles(b("deepslate_bricks")));

			// Flying buttresses.
			for (int z = front + 4; z < end; z += 4) {
				for (int side = -1; side <= 1; side += 2) {
					int out = side < 0 ? 0 : width - 1;
					Direction in = side < 0 ? Direction.EAST : Direction.WEST;
					c.footing(out, -1, z, p.plinth);
					stone(out, 0, z, out, 9, z);
					c.set(out, 10, z, p.stairs(in, false));
					c.set(out - side, 10, z, p.stairs(in, true));
					c.set(out - side, 11, z, p.stairs(in, false));
					c.set(out - 2 * side, 11, z, p.stairs(in, true));
					c.set(out - 2 * side, 12, z, p.slab());
					c.set(out - 3 * side, 12, z, p.rampart.main());
					c.set(out - 4 * side, 12, z, p.rampart.main());
				}
			}

			// Rose window, and tall windows behind the altar.
			for (int dx = -3; dx <= 3; dx++) {
				for (int dy = -3; dy <= 3; dy++) {
					if (inside(dx, dy, 3)) {
						boolean spoke = dx == 0 || dy == 0 || Math.abs(dx) == Math.abs(dy);
						c.set(mid + dx, 12 + dy, front, edge(dx, dy, 3) ? p.trim : Blocks.STAINED_GLASS.pick(spoke ? heraldry.charge() : heraldry.field()).defaultBlockState());
					}
				}
			}

			for (int dx = -3; dx <= 3; dx += 2) {
				c.fill(mid + dx, 5, end, mid + dx, 13 - Math.abs(dx), end, Blocks.STAINED_GLASS.pick(dx == -1 || dx == 1 ? heraldry.field() : heraldry.charge()).defaultBlockState());
			}

			archway(front, 5, p.trim);

			for (int z = front + 4; z < end - 1; z += 4) {
				c.fill(west + 1, 13, z, east - 1, 13, z, p.pillar(Direction.Axis.X));
				c.hangingLight(mid, 12, 7, z, p);
			}

			sanctuary(west + 1, east - 1, front + 1, end - 3);

			// Two towers of unequal height, and a needle over the choir.
			for (int side = -1; side <= 1; side += 2) {
				int cx = side < 0 ? 3 : width - 4;
				int top = side < 0 ? 24 : 21;
				roundTower(cx, 3, 2, top, stone, true);
				crown(cx, 3, 2, top + 1, stone);

				for (int dx = -1; dx <= 1; dx += 2) {
					c.fill(cx + dx, top + 1, 2, cx + dx, top + 3, 2, p.fence);
					c.fill(cx + dx, top + 1, 4, cx + dx, top + 3, 4, p.fence);
				}

				c.set(cx, top + 2, 3, Blocks.BELL.defaultBlockState());
				c.set(cx, top + 1, 3, p.trim);
				pinnacle(cx, 3, 3, top + 4, 13, tiles(b("deepslate_bricks")));
				c.banner(cx, 10, 0, Direction.SOUTH);
			}

			pinnacle(mid, end - 8, 2, 23, 14, tiles(b("deepslate_bricks")));
		}

		@Override
		void colossus() {
			int cz = depth / 2;
			Skin steel = mix(b("polished_andesite"), b("stone_bricks"), b("polished_andesite"), b("smooth_stone"));
			Skin mail = mix(b("light_gray_concrete"), b("iron_block"), b("polished_andesite"));

			// A king in armour: legs, skirt of mail, breastplate.
			for (int side = -1; side <= 1; side += 2) {
				limb(mid + side * 2, 4, cz, mid + side * 1.6, 12, cz, 1.2, 1.3, steel);
				blob(mid + side * 2, 4, cz - 1, 1, 0.8, 1.8, steel);
				blob(mid + side * 3.6, 20, cz, 1.6, 1.4, 1.6, steel);
			}

			limb(mid, 12, cz, mid, 14, cz, 2.6, 2.2, mail);
			blob(mid, 17.5, cz, 3, 4, 2, steel);
			c.fill(mid - 2, 14, cz - 2, mid + 2, 14, cz - 2, GOLD);
			blob(mid, 18, cz - 2, 1.2, 1.8, 0.6, plain(paint));
			c.set(mid, 18, cz - 3, accent);

			// Both hands on the hilt of a sword that stands before him.
			for (int side = -1; side <= 1; side += 2) {
				limb(mid + side * 4, 19, cz, mid + side * 3.4, 15.5, cz - 2, 1, 0.9, steel);
				limb(mid + side * 3.4, 15.5, cz - 2, mid, 15, cz - 4, 0.9, 0.7, steel);
			}

			c.fill(mid, 4, cz - 4, mid, 13, cz - 4, b("iron_block"));
			c.fill(mid - 2, 14, cz - 4, mid + 2, 14, cz - 4, GOLD);
			c.fill(mid, 15, cz - 4, mid, 17, cz - 4, GOLD);

			// Cloak that spreads toward the ground.
			for (int y = 4; y <= 20; y++) {
				int half = y < 8 ? 4 : y < 18 ? 3 : 2;
				int z = cz + (y < 7 ? 4 : 3);
				c.fill(mid - half, y, z, mid + half, y, z, cloth);
				c.set(mid - half, y, z, lining);
				c.set(mid + half, y, z, lining);
			}

			// Head with a beard and a crown.
			c.fill(mid, 21, cz, mid, 22, cz, b("white_terracotta"));
			blob(mid, 24, cz, 1.6, 2, 1.6, plain(b("white_terracotta")));
			c.fill(mid - 1, 22, cz - 2, mid + 1, 23, cz - 2, b("brown_terracotta"));
			face(mid, 24, cz - 2, b("white_terracotta"), b("brown_terracotta"));
			ring(mid, cz, 2, 26, 26, plain(GOLD));

			for (int[] at : new int[][] {{0, -2}, {0, 2}, {-2, 0}, {2, 0}, {-1, -2}, {1, 2}}) {
				if ((at[0] + at[1] & 1) == 0) {
					c.set(mid + at[0], 27, cz + at[1], GOLD);
				}
			}
		}

		@Override
		void monument() {
			// Triumphal arch, thicker below than above, under a crown.
			int z0 = 3;
			int z1 = depth - 4;
			c.fill(0, 1, 1, width - 1, 1, depth - 2, p.plinth);

			for (int x = 1; x < width - 1; x++) {
				for (int z = z0; z <= z1; z++) {
					double dx = Math.abs(x - mid) / 3.4;
					double side = Math.abs(Math.abs(x - mid) - 6) / 1.4;

					for (int y = 2; y <= 14; y++) {
						boolean gate = dx <= 1 && y <= 7 + 3 * Math.sqrt(Math.max(0, 1 - dx * dx));
						boolean niche = (z == z0 || z == z1) && side < 1 && y > 3 && y < 8;

						if (!gate && !niche) {
							stone(x, y, z);
						}
					}
				}
			}

			c.fill(mid - 3, 1, 0, mid + 3, 1, depth - 1, new BlockMix(p.floorInlay));

			for (int x : new int[] {1, mid - 4, mid + 4, width - 2}) {
				for (int z : new int[] {z0 - 1, z1 + 1}) {
					c.set(x, 2, z, p.plinth);
					c.fill(x, 3, z, x, 10, z, b("polished_andesite"));
					c.set(x, 11, z, p.trim);
					c.set(x, 13, z, p.post);
					c.set(x, 14, z, p.light);
				}
			}

			for (int z : new int[] {z0 - 1, z1 + 1}) {
				Direction in = z < mid / 2 ? Direction.NORTH : Direction.SOUTH;
				c.fill(0, 12, z, width - 1, 12, z, p.stairs(in, true));
				c.fill(2, 11, z == z0 - 1 ? z0 : z1, width - 3, 11, z == z0 - 1 ? z0 : z1, p.trim);
			}

			c.banner(mid - 6, 7, z0, Direction.SOUTH);
			c.banner(mid + 6, 7, z0, Direction.SOUTH);
			c.hangingLight(mid, 9, 7, depth / 2, p);

			// Swords crossed under a crown.
			int cz = depth / 2;
			c.fill(mid - 5, 15, z0 + 1, mid + 5, 15, z1 - 1, p.plinth);

			for (int i = 0; i < 8; i++) {
				c.set(mid - 4 + i, 16 + i, cz, i < 2 ? GOLD : b("iron_block"));
				c.set(mid + 4 - i, 16 + i, cz, i < 2 ? GOLD : b("iron_block"));
			}

			disc(mid, cz, 2, 16, 16, plain(p.trim));
			ring(mid, cz, 2, 17, 17, plain(GOLD));
			c.set(mid, 18, cz - 2, GOLD);
			c.set(mid - 2, 18, cz, GOLD);
			c.set(mid + 2, 18, cz, GOLD);
			c.set(mid, 18, cz + 2, GOLD);
		}
	}

	/** Warriors of the north: rune stones, ships, roofs upon roofs. */
	static final class Nordic extends TownArt {
		Nordic(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int width, int depth) {
			super(CastleDesign.NORDIC, piece, canvas, palette, width, depth);
		}

		@Override
		void lamp(int x, int z) {
			// Trunk with an arm and a little roof against the snow.
			c.set(x, 1, z, p.rampart);
			c.fill(x, 2, z, x, 4, z, p.stripped);
			c.set(x, 4, z + 1, p.woodStairs(Direction.SOUTH, true));
			c.set(x, 3, z + 1, p.hangingLight());
			c.set(x, 5, z, p.roofStairs(Direction.SOUTH));
			c.set(x, 5, z + 1, p.roofSlab());
		}

		@Override
		void canopy(int cx, int cz, Direction open) {
			posts(cx, cz, 3, 3, open, p.stripped);

			for (int out = -2; out <= 2; out++) {
				Direction west = open.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.NORTH;

				for (int s = 0; s <= 2; s++) {
					by(cx, cz, open, out, -2 + s, 3 + s, s == 2 ? p.roofBlock : p.roofStairs(west));
					by(cx, cz, open, out, 2 - s, 3 + s, s == 2 ? p.roofBlock : p.roofStairs(west.getOpposite()));
				}

				by(cx, cz, open, out, 0, 6, out % 2 == 0 ? p.roofSlab() : Blocks.MOSS_CARPET.defaultBlockState());
			}

			// Hides hung up in the gable, horns above it.
			by(cx, cz, open, 2, 0, 4, b("brown_wool"));
			by(cx, cz, open, 2, -1, 6, p.fence);
			by(cx, cz, open, 2, 1, 6, p.fence);
			c.set(cx, 4, cz, p.hangingLight());
		}

		@Override
		void centre(int cx, int cz) {
			// Fire that never goes out, benches of split trunks.
			ring(cx, cz, 1, 1, 1, plain(p.post));
			c.set(cx, 1, cz, Blocks.HAY_BLOCK.defaultBlockState());
			c.set(cx, 2, cz, FIRE);

			for (int side = -1; side <= 1; side++) {
				c.set(cx + side, 1, cz + 2, along(p.stripped, Direction.Axis.X));
				c.set(cx + side, 1, cz - 2, side == 0 ? AIR : p.woodSlab());
			}
		}

		@Override
		void statue(int cx, int cz) {
			// Rune stone between two smaller ones.
			Skin rock = mix(b("cobbled_deepslate"), b("polished_deepslate"), b("mossy_cobblestone"));

			for (int y = 1; y <= 8; y++) {
				int half = y < 5 ? 1 : y < 8 ? 1 : 0;

				for (int dx = -half; dx <= half; dx++) {
					if (y != 7 || dx != 1) {
						rock.put(cx + dx, y, cz);
					}
				}
			}

			c.fill(cx - 1, 1, cz + 1, cx + 1, 3, cz + 1, b("cobbled_deepslate"));
			c.fill(cx - 1, 1, cz - 1, cx + 1, 1, cz - 1, p.stairs(Direction.NORTH, false));

			for (int y = 2; y <= 6; y += 2) {
				c.set(cx, y, cz, y == 4 ? b("chiseled_deepslate") : b("sea_lantern"));
			}

			c.fill(cx - 2, 1, cz, cx - 2, 2, cz, b("mossy_cobblestone"));
			c.set(cx + 2, 1, cz, b("mossy_cobblestone"));
			c.set(cx + 2, 2, cz, p.light);
		}

		/** Head of a dragon at the end of a ridge. */
		private void dragon(int x, int y, int z, int out) {
			Direction in = out < 0 ? Direction.NORTH : Direction.SOUTH;
			c.fill(x, y, z, x, y + 1, z, p.trim);
			c.set(x, y + 2, z, p.trim);
			c.set(x, y + 2, z + out, p.woodStairs(in, true));
			c.set(x, y + 3, z, p.woodStairs(in, false));
		}

		@Override
		void cathedral() {
			HouseArt art = house(3);
			// Church of staves: three roofs, one growing out of the other, dragons on the ridges.
			int south = 4;
			int north = depth - 4;
			hall(art, 2, south, width - 3, north, 5, 4, p.stripped);
			int x0 = 5;
			int x1 = width - 6;
			int z0 = south + 3;
			int z1 = north - 3;

			for (int x = x0; x <= x1; x++) {
				for (int z = z0; z <= z1; z++) {
					boolean wall = x == x0 || x == x1 || z == z0 || z == z1;
					boolean post = wall && ((z - z0) % 4 == 0 && (x == x0 || x == x1) || (x == x0 || x == x1) && (z == z0 || z == z1));

					if (post) {
						c.fill(x, 1, z, x, 14, z, p.pillar(Direction.Axis.Y));
					} else if (wall) {
						Direction.Axis axis = x == x0 || x == x1 ? Direction.Axis.Z : Direction.Axis.X;
						c.clear(x, 1, z, x, 5, z);
						c.fill(x, 6, z, x, 14, z, p.planks);
						c.set(x, 6, z, along(p.trim, axis));
						c.set(x, 14, z, along(p.trim, axis));

						if ((z - z0) % 4 == 2 && axis == Direction.Axis.Z || Math.abs(x - mid) == 2 && axis == Direction.Axis.X) {
							c.fill(x, 11, z, x, 12, z, p.glass);
						}
					} else {
						c.clear(x, 5, z, x, 14, z);
					}
				}
			}

			Cover shingles = tiles(Blocks.MOSS_BLOCK.defaultBlockState(), p.planks, p.planks);
			drape(1, south - 1, width - 2, north + 1, (x, z) -> {
				int in = Math.min(Math.min(x - 1, width - 2 - x), Math.min(z - south + 1, north + 1 - z));
				return in < 0 || x >= x0 && x <= x1 && z >= z0 && z <= z1 ? Double.NaN : 5 + in * 1.25 + in * in * 0.1;
			}, shingles);
			Height upper = HouseArt.saddle(x0 - 1, z0 - 1, x1 + 1, z1 + 1, true, 14, 10);

			for (int z : new int[] {z0, z1}) {
				for (int x = x0; x <= x1; x++) {
					for (int y = 15; y < Math.floor(upper.at(x, z)) - 1; y++) {
						c.set(x, y, z, (x & 1) == 0 ? p.planks : p.stripped);
					}
				}

				c.fill(mid, 17, z, mid, 18, z, p.glass);
			}

			drape(x0 - 1, z0 - 1, x1 + 1, z1 + 1, upper, shingles);
			dragon(mid, 23, z0 - 1, -1);
			dragon(mid, 23, z1 + 1, 1);

			// Ridge turret with two more roofs.
			int cz = depth / 2;
			c.fill(mid - 2, 20, cz - 2, mid + 2, 27, cz + 2, p.planks);

			for (int dx = -2; dx <= 2; dx += 4) {
				for (int dz = -2; dz <= 2; dz += 4) {
					c.fill(mid + dx, 18, cz + dz, mid + dx, 27, cz + dz, p.pillar(Direction.Axis.Y));
				}

				c.fill(mid + dx, 25, cz, mid + dx, 26, cz, GLOW);
				c.fill(mid, 25, cz + dx, mid, 26, cz + dx, GLOW);
			}

			swept(mid - 4, cz - 4, mid + 4, cz + 4, 27, 5, shingles);
			c.fill(mid - 1, 31, cz - 1, mid + 1, 33, cz + 1, p.planks);
			pinnacle(mid, cz, 2.4, 33, 10, shingles);

			// Porch with a roof of its own.
			archway(south, 4, p.stripped);

			for (int side = -3; side <= 3; side += 6) {
				c.footing(mid + side, -1, 1, p.plinth);
				c.fill(mid + side, 0, 1, mid + side, 4, 1, p.stripped);
			}

			drape(mid - 4, 0, mid + 4, south, (x, z) -> Math.abs(x - mid) > 4 || z < 0 || z > south ? Double.NaN : 9.5 - Math.abs(x - mid) * 1.1, shingles);
			dragon(mid, 9, 0, -1);
			c.set(mid, 6, 1, p.hangingLight());
			c.set(mid, 7, 1, along(p.trim, Direction.Axis.X));
			sanctuary(x0 + 1, x1 - 1, south + 1, z1 - 2);
		}

		@Override
		void colossus() {
			int cz = depth / 2;
			Skin fur = mix(b("brown_wool"), b("brown_terracotta"), b("spruce_planks"));
			Skin skin = plain(b("white_terracotta"));
			Skin mail = mix(b("cobbled_deepslate"), b("polished_deepslate"), b("iron_block"));

			// A raider who has planted his axe and rests his arm on a round shield.
			for (int side = -1; side <= 1; side += 2) {
				limb(mid + side * 2.2, 4, cz, mid + side * 1.6, 11, cz, 1.5, 1.4, fur);
				blob(mid + side * 2.2, 4.3, cz - 1, 1.2, 0.8, 1.8, plain(b("dark_oak_planks")));
			}

			blob(mid, 11.5, cz, 3, 1.6, 2.2, fur);
			blob(mid, 16, cz, 3.2, 4, 2.2, mail);
			c.fill(mid - 2, 12, cz - 2, mid + 2, 12, cz - 2, GOLD);
			// Bearskin over the shoulders.
			blob(mid, 19, cz + 1, 4.2, 1.8, 2.2, fur);

			for (int y = 5; y <= 18; y++) {
				c.fill(mid - 2, y, cz + 3, mid + 2, y, cz + 3, y % 5 == 0 ? b("brown_terracotta") : b("brown_wool"));
			}

			limb(mid - 4, 18, cz, mid - 5, 14, cz - 1, 1.2, 1, skin);
			limb(mid - 5, 14, cz - 1, mid - 5, 13, cz - 3, 1, 0.8, skin);
			limb(mid + 4, 18, cz, mid + 5, 14, cz - 1, 1.2, 1, skin);
			limb(mid + 5, 14, cz - 1, mid + 4, 11, cz - 3, 1, 0.8, skin);

			// Axe taller than a house.
			c.fill(mid - 5, 4, cz - 4, mid - 5, 21, cz - 4, p.stripped);

			for (int dy = -2; dy <= 2; dy++) {
				int reach = 3 - Math.abs(dy) / 2;
				c.fill(mid - 5 - (dy == 0 ? 1 : 2), 19 + dy, cz - 4, mid - 5 + reach, 19 + dy, cz - 4, dy == 0 ? b("polished_deepslate") : b("iron_block"));
			}

			c.fill(mid - 5, 17, cz - 4, mid - 5, 21, cz - 4, p.stripped);

			// Shield with the colours.
			for (int dx = -3; dx <= 3; dx++) {
				for (int dy = -3; dy <= 3; dy++) {
					if (inside(dx, dy, 3)) {
						c.set(mid + 4 + dx, 8 + dy, cz - 4, edge(dx, dy, 3) ? b("iron_block") : dx * dy >= 0 ? paint : accent);
					}
				}
			}

			c.set(mid + 4, 8, cz - 5, GOLD);

			// Head: beard down to the belt, helmet with horns.
			blob(mid, 22.5, cz, 1.7, 2, 1.7, skin);

			for (int y = 15; y <= 22; y++) {
				int half = y > 19 ? 1 : y > 17 ? 1 : 0;
				c.fill(mid - half, y, cz - 2, mid + half, y, cz - 2, b("orange_terracotta"));
				c.set(mid, y, cz - 3, y > 17 && y < 22 ? b("orange_terracotta") : AIR);
			}

			face(mid, 23, cz - 2, b("iron_block"), b("orange_terracotta"));
			blob(mid, 25, cz, 2, 1.2, 2, mail);

			for (int side = -1; side <= 1; side += 2) {
				limb(mid + side * 2, 25, cz, mid + side * 4, 26, cz, 0.6, 0.5, plain(BONE));
				limb(mid + side * 4, 26, cz, mid + side * 4, 29, cz, 0.5, 0.2, plain(BONE));
			}
		}

		@Override
		void monument() {
			// The ship that won the war, on trestles, with the shields of the fallen along its side.
			int cz = depth / 2;
			disc(mid, cz, 4, 1, 1, mix(p.rampart.main(), b("cobbled_deepslate")));

			for (int x = 3; x <= width - 4; x += 5) {
				for (int side = -1; side <= 1; side += 2) {
					c.fill(x, 1, cz + side * 2, x, 3, cz + side * 2, p.stripped);
					c.set(x, 1, cz + side * 3, p.woodStairs(side < 0 ? Direction.NORTH : Direction.SOUTH, false));
				}
			}

			for (int x = 0; x < width; x++) {
				double t = (x - mid) / (width / 2.0);
				double half = 2.6 * Math.sqrt(Math.max(0, 1 - t * t * t * t));
				double keel = 4 + 3.5 * t * t * t * t;
				double rail = 7 + 3.5 * t * t * t * t;

				for (int dz = -3; dz <= 3; dz++) {
					for (int y = (int) Math.round(keel); y <= Math.round(rail); y++) {
						double wide = half * Math.sqrt(Math.max(0.15, (y - keel + 1) / (rail - keel + 1)));
						boolean inner = Math.abs(dz) <= wide - 1 && y > keel + 1;

						if (Math.abs(dz) <= wide && !inner) {
							c.set(x, y, cz + dz, y >= Math.round(rail) ? along(p.trim, Direction.Axis.X) : (y & 1) == 0 ? b("dark_oak_planks") : p.planks);
						}
					}
				}

				if (x > 2 && x < width - 3 && x % 2 == 1) {
					for (int side = -1; side <= 1; side += 2) {
						c.set(x, 7, cz + side * 3, x % 4 == 1 ? paint : accent);
					}
				}
			}

			// Prow and stern.
			for (int side = -1; side <= 1; side += 2) {
				int x = side < 0 ? 0 : width - 1;
				c.fill(x, 10, cz, x, 13, cz, p.trim);
				c.set(x - side, 13, cz, side < 0 ? GOLD : p.trim);
				c.set(x - side, 14, cz, p.trim);
				c.set(x, 14, cz, p.woodStairs(side < 0 ? Direction.EAST : Direction.WEST, false));
			}

			// Striped sail, swollen by the wind.
			c.fill(mid, 5, cz, mid, 22, cz, p.stripped);
			c.fill(mid, 20, cz - 4, mid, 20, cz + 4, along(p.stripped, Direction.Axis.Z));

			for (int y = 11; y <= 19; y++) {
				for (int dz = -4; dz <= 4; dz++) {
					int belly = y > 12 && y < 18 && Math.abs(dz) < 4 ? 2 : 1;
					c.set(mid + belly, y, cz + dz, Math.floorMod(dz, 4) < 2 ? cloth : lining);
				}
			}

			c.set(mid, 23, cz, p.light);
			c.banner(mid, 3, cz - 5, Direction.SOUTH);
			c.set(mid, 3, cz - 4, p.stripped);
			c.fill(mid, 1, cz - 4, mid, 2, cz - 4, p.stripped);
			candles(mid, cz, 5, 6);
		}
	}

	/** Builders of domes, sphinxes and obelisks. */
	static final class Desert extends TownArt {
		Desert(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int width, int depth) {
			super(CastleDesign.DESERT, piece, canvas, palette, width, depth);
		}

		private final BlockState sand = b("smooth_sandstone");

		private Cover copper() {
			return new Cover(new BlockMix(p.roofBlock), Palette.block("waxed_oxidized_cut_copper_stairs"), Palette.block("waxed_oxidized_cut_copper_slab"));
		}

		private BlockState tile(int x, int y) {
			return (x + y & 1) == 0 ? p.floorInlay : b("orange_terracotta");
		}

		@Override
		void lamp(int x, int z) {
			// Lantern in a little shrine.
			c.set(x, 1, z, p.trim);
			c.fill(x, 2, z, x, 3, z, p.post);
			c.set(x, 4, z, p.floorInlay);
			c.set(x, 5, z, p.light);
			c.set(x + 1, 1, z, luck(x, z) < 50 ? Blocks.DECORATED_POT.defaultBlockState() : AIR);
		}

		private int luck(int x, int z) {
			return roll(x + piece.getBoundingBox().minX(), 4, z + piece.getBoundingBox().minZ());
		}

		@Override
		void canopy(int cx, int cz, Direction open) {
			// One large cloth, high behind and low in front, that sags in the middle.
			posts(cx, cz, 3, 4, open, b("stripped_acacia_log"));

			for (int out = -2; out <= 2; out++) {
				for (int side = -2; side <= 2; side++) {
					int y = out < 0 ? 5 : 4;

					if (Math.abs(side) == 2 && out == 2) {
						by(cx, cz, open, out, side, 3, p.fence);
					} else {
						by(cx, cz, open, out, side, side == 0 && out == -1 ? 4 : y, Math.floorMod(out, 2) == 0 ? cloth : b("white_wool"));
					}
				}
			}

			by(cx, cz, open, 2, 2, 1, Blocks.DECORATED_POT.defaultBlockState());
			c.set(cx, 3, cz, p.hangingLight());
		}

		@Override
		void centre(int cx, int cz) {
			// Star-shaped basin of tiles with a palm.
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					int far = Math.abs(dx) + Math.abs(dz);

					if (far <= 3) {
						c.set(cx + dx, 0, cz + dz, tile(dx, dz));
						c.set(cx + dx, 1, cz + dz, far == 3 || far == 2 && dx * dz == 0 ? p.slab() : far == 0 ? Blocks.SAND.defaultBlockState() : WATER);
					}

					if (far == 2 && dx * dz != 0) {
						c.set(cx + dx, 1, cz + dz, p.trim);
					}
				}
			}

			c.set(cx, 1, cz, Blocks.ROOTED_DIRT.defaultBlockState());
			c.fill(cx, 2, cz, cx, 6, cz, b("jungle_wood"));

			for (Direction way : Direction.Plane.HORIZONTAL) {
				c.set(cx + stepX(way), 7, cz + stepZ(way), foliage(Blocks.JUNGLE_LEAVES));
				c.set(cx + 2 * stepX(way), 6, cz + 2 * stepZ(way), foliage(Blocks.JUNGLE_LEAVES));
			}

			c.set(cx, 7, cz, foliage(Blocks.JUNGLE_LEAVES));
		}

		@Override
		void statue(int cx, int cz) {
			obelisk(cx, cz, 10);
		}

		private void obelisk(int cx, int cz, int high) {
			disc(cx, cz, 1.2, 1, 1, plain(p.trim));
			skirt(cx, cz, 1, 1, false);
			int wide = high * 2 / 5;

			for (int y = 2; y < high; y++) {
				if (y < wide) {
					for (Direction way : Direction.Plane.HORIZONTAL) {
						c.set(cx + stepX(way), y, cz + stepZ(way), y == wide - 1 ? p.stairs(way.getOpposite(), false) : y % 3 == 0 ? p.floorInlay : sand);
					}
				}

				c.set(cx, y, cz, y % 4 == 0 ? p.trim : p.pillar(Direction.Axis.Y));
			}

			c.set(cx, high, cz, GOLD);
			c.set(cx, high + 1, cz, rod());
		}

		@Override
		void cathedral() {
			HouseArt art = house(2);
			// Court with an arcade, a tall portal, a hall under one great dome, four minarets.
			int wall = depth - 18;
			int cz = depth - 10;

			for (int x = 1; x < width - 1; x++) {
				for (int z = 2; z < wall; z++) {
					boolean rim = x == 1 || x == width - 2 || z == 2;
					boolean arcade = x == 4 || x == width - 5;
					c.set(x, 0, z, (x + z) % 4 == 0 ? p.floorInlay : p.floor);

					if (rim) {
						c.footing(x, -1, z, p.plinth);
						c.fill(x, 1, z, x, 6, z, sand);
						c.set(x, 1, z, p.plinth);
						c.set(x, 6, z, tile(x, z));
						c.set(x, 7, z, (x + z & 1) == 0 ? p.slab() : AIR);
					} else if (x < 4 || x > width - 5) {
						c.set(x, 5, z, p.slab());
					} else if (arcade) {
						if (z % 3 == 0) {
							c.fill(x, 1, z, x, 4, z, b("cut_sandstone"));
						} else {
							c.set(x, 4, z, p.stairs(z % 3 == 1 ? Direction.SOUTH : Direction.NORTH, true));
						}

						c.set(x, 5, z, tile(x, z));
					}
				}
			}

			// Portal twice as high as the wall.
			for (int dx = -4; dx <= 4; dx++) {
				for (int y = 1; y <= 12; y++) {
					boolean frame = Math.abs(dx) == 4 || y >= 11;
					boolean open = Math.abs(dx) <= 2 && y <= 9 - Math.abs(dx) - (Math.abs(dx) == 2 ? 1 : 0);
					c.set(mid + dx, y, 1, open ? AIR : frame ? tile(dx, y) : sand);
					c.set(mid + dx, y, 2, Math.abs(dx) <= 1 && y <= 4 ? AIR : open ? p.floorInlay : sand);
				}

				c.footing(mid + dx, 0, 1, p.plinth);
				c.set(mid + dx, 13, 1, (dx & 1) == 0 ? p.trim : p.slab());
			}

			// Water in the court.
			c.fill(mid - 2, 0, 6, mid + 2, 0, wall - 4, p.trim);
			c.fill(mid - 1, -1, 7, mid + 1, -1, wall - 5, p.floorInlay);
			c.fill(mid - 1, 0, 7, mid + 1, 0, wall - 5, WATER);

			hall(art, 1, wall, width - 2, depth - 2, 10, 4, b("cut_sandstone"));
			archway(wall, 6, p.floorInlay);

			for (int x = 1; x < width - 1; x++) {
				for (int z = wall; z < depth - 1; z++) {
					int dx = x - mid;
					int dz = z - cz;
					boolean rim = x == 1 || x == width - 2 || z == wall || z == depth - 2;

					if (!inside(dx, dz, 6)) {
						c.set(x, 10, z, sand);
					} else {
						c.set(x, 10, z, AIR);
					}

					if (rim) {
						c.set(x, 10, z, tile(x, z));
						c.set(x, 11, z, sand);
						c.set(x, 12, z, (x + z & 1) == 0 ? p.slab() : AIR);
					} else {
						c.set(x, 11, z, inside(dx, dz, 6) ? AIR : sand);
					}
				}
			}

			ring(mid, cz, 7, 10, 14, (x, y, z) -> c.set(x, y, z, y == 14 ? tile(x, z) : y > 11 && (x + z) % 3 == 0 ? p.glass : sand));
			dome(mid, cz, 7, 15, 9, copper());
			c.fill(mid, 23, cz, mid, 26, cz, p.post);
			c.set(mid, 27, cz, GOLD);
			c.set(mid, 28, cz, rod());
			c.hangingLight(mid, 22, 9, cz, p);

			for (int side = -1; side <= 1; side += 2) {
				for (int along = -1; along <= 1; along += 2) {
					dome(mid + side * 7, cz + along * 6, 2, 12, 3, copper());
				}
			}

			for (int x : new int[] {2, width - 3}) {
				for (int z : new int[] {2, depth - 3}) {
					int high = z == 2 ? 24 : 29;
					needle(x, z, high, plain(sand), (at, y, deep) -> c.set(at, y, deep, tile(at, deep)));
					dome(x, z, 1.6, high + 1, 3, copper());
					c.set(x, high + 4, z, rod());
				}
			}

			c.fill(2, 1, wall + 4, 2, 1, depth - 4, p.woodStairs(Direction.WEST, false));
			sanctuary(5, width - 6, wall + 1, depth - 5);
		}

		@Override
		void colossus() {
			// A sphinx, its paws toward the visitor.
			Skin rock = mix(sand, b("sandstone"), b("cut_sandstone"));
			blob(mid, 6.5, 8, 3.2, 3.4, 5, rock);
			blob(mid, 6, 11, 4, 3, 2.6, rock);
			blob(mid, 8.5, 5, 2.8, 4.2, 2.4, rock);

			for (int side = -1; side <= 1; side += 2) {
				limb(mid + side * 2.5, 5, 6, mid + side * 2.5, 4.6, 1, 1.4, 1.1, rock);
				c.fill(mid + side * 2 - 1, 4, 0, mid + side * 2 + 1, 4, 0, p.slab());
				blob(mid + side * 4, 5, 10.5, 1, 1.6, 2.6, rock);
			}

			limb(mid + 4, 4.6, 12, mid + 5, 4.6, 8, 0.6, 0.6, rock);

			// Headcloth in stripes down to the chest.
			for (int y = 9; y <= 19; y++) {
				double half = y > 17 ? 2 : 3.6 - Math.abs(y - 12) * 0.12;
				BlockState stripe = y % 2 == 0 ? GOLD : paint;
				blob(mid, y, 5.4, half, 0.3, 2, plain(stripe));
			}

			blob(mid, 15, 4, 1.9, 3, 1.6, plain(sand));
			c.fill(mid - 1, 12, 3, mid + 1, 18, 3, sand);
			c.set(mid - 1, 16, 2, EYE);
			c.set(mid + 1, 16, 2, EYE);
			c.fill(mid, 14, 2, mid, 15, 2, sand);
			c.fill(mid - 1, 13, 2, mid + 1, 13, 2, b("cut_sandstone"));
			c.fill(mid, 9, 2, mid, 12, 2, p.floorInlay);
			c.fill(mid - 2, 18, 3, mid + 2, 18, 3, GOLD);
			c.set(mid, 19, 2, GOLD);
			c.set(mid, 20, 3, GOLD);
			c.set(mid, 18, 2, b("emerald_block"));

			for (int x : new int[] {2, width - 3}) {
				c.fill(x, FEET, 2, x, FEET + 6, 2, p.pillar(Direction.Axis.Y));
				c.set(x, FEET + 3, 2, p.floorInlay);
				c.set(x, FEET + 7, 2, GOLD);
			}
		}

		@Override
		void monument() {
			int cz = depth / 2;
			pool(3, 2, width - 4, depth - 3, p.trim);
			disc(mid, cz, 3, 0, 1, plain(b("cut_sandstone")));
			skirt(mid, cz, 3, 0, false);
			c.fill(mid - 1, 1, 0, mid + 1, 1, cz, p.slab());
			c.fill(mid - 1, 0, 1, mid + 1, 0, cz, p.floorInlay);

			// Great needle with the story of the war cut into it.
			for (int y = 2; y <= 21; y++) {
				int half = y < 9 ? 2 : y < 19 ? 1 : 0;

				for (int dx = -half; dx <= half; dx++) {
					for (int dz = -half; dz <= half; dz++) {
						if (half == 2 && Math.abs(dx) == 2 && Math.abs(dz) == 2) {
							c.set(mid + dx, y, cz + dz, y < 4 ? p.post : AIR);
						} else {
							c.set(mid + dx, y, cz + dz, y % 5 == 0 ? tile(dx, dz) : (dx == 0 || dz == 0) && y % 2 == 0 ? p.trim : sand);
						}
					}
				}
			}

			disc(mid, cz, 1, 18, 18, plain(GOLD));
			c.fill(mid, 19, cz, mid, 22, cz, GOLD);
			c.set(mid, 23, cz, rod());
			c.banner(mid, 7, cz - 3, Direction.SOUTH);

			for (int x : new int[] {1, width - 2}) {
				obelisk(x, 2, 9);
				obelisk(x, depth - 3, 9);
			}
		}
	}

	/** People of the sea: white stone, hulls, tridents. */
	static final class Maritime extends TownArt {
		Maritime(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int width, int depth) {
			super(CastleDesign.MARITIME, piece, canvas, palette, width, depth);
		}

		private final BlockState white = b("calcite");

		@Override
		void lamp(int x, int z) {
			// Small mast with a yard.
			c.set(x, 1, z, p.trim);
			c.fill(x, 2, z, x, 5, z, p.fence);
			c.set(x - 1, 4, z, p.fence);
			c.set(x + 1, 4, z, p.fence);
			c.set(x - 1, 3, z, p.hangingLight());
			c.set(x + 1, 3, z, p.hangingLight());
			c.set(x, 6, z, b("sea_lantern"));
		}

		@Override
		void canopy(int cx, int cz, Direction open) {
			// An old boat turned upside down.
			posts(cx, cz, 3, 3, open, p.fence);

			for (int side = -3; side <= 3; side++) {
				int half = Math.abs(side) == 3 ? 0 : Math.abs(side) == 2 ? 1 : 2;

				for (int out = -half; out <= half; out++) {
					boolean keel = out == 0;
					Direction up = out > 0 ? open.getOpposite() : open;
					int y = keel ? 5 : Math.abs(out) == 1 ? half == 1 ? 4 : 5 : 4;
					by(cx, cz, open, out, side, half == 0 ? 4 : y, keel ? half == 2 ? p.trim : b("dark_oak_planks") : half == 1 || Math.abs(out) == 2 ? p.woodStairs(up, false) : p.planks);
				}
			}

			c.set(cx, 4, cz, p.hangingLight());
			by(cx, cz, open, 2, -2, 1, barrel());
		}

		@Override
		void centre(int cx, int cz) {
			// Basin like a shell, a jet in the middle.
			disc(cx, cz, 2, 1, 1, plain(WATER));
			ring(cx, cz, 2, 1, 1, plain(p.roofSlab()));

			for (Direction way : Direction.Plane.HORIZONTAL) {
				c.set(cx + 2 * stepX(way), 1, cz + 2 * stepZ(way), p.trim);
				c.set(cx + 2 * stepX(way), 2, cz + 2 * stepZ(way), p.light);
			}

			c.fill(cx, 1, cz, cx, 2, cz, b("prismarine_wall"));
			c.set(cx, 3, cz, b("sea_lantern"));
			c.set(cx, 4, cz, p.roofSlab());
		}

		@Override
		void statue(int cx, int cz) {
			// Anchor of the first ship.
			disc(cx, cz, 2, 1, 1, plain(p.plinth.main()));
			c.set(cx, 1, cz - 2, p.trim);
			BlockState iron = b("dark_prismarine");
			c.fill(cx, 2, cz, cx, 8, cz, iron);
			c.fill(cx - 1, 2, cz, cx + 1, 2, cz, iron);
			c.set(cx - 2, 3, cz, iron);
			c.set(cx + 2, 3, cz, iron);
			c.set(cx - 2, 4, cz, b("dark_prismarine_slab"));
			c.set(cx + 2, 4, cz, b("dark_prismarine_slab"));
			c.set(cx - 1, 7, cz, p.stripped == null ? iron : along(p.stripped, Direction.Axis.X));
			c.set(cx + 1, 7, cz, along(p.stripped, Direction.Axis.X));
			c.set(cx, 9, cz, GOLD);
			c.fill(cx + 1, 3, cz + 1, cx + 1, 6, cz + 1, CHAIN);
			c.set(cx - 1, 2, cz - 1, p.light);
		}

		@Override
		void cathedral() {
			HouseArt art = house(3);
			int south = 6;
			int north = depth - 5;
			// Platform with steps, columns all around, and a lighthouse for the god of the sea on top.
			c.fill(1, 1, 2, width - 2, 1, depth - 2, p.plinth);
			c.fill(1, 1, 1, width - 2, 1, 1, p.stairs(Direction.NORTH, false));

			for (int x = 4; x <= width - 5; x++) {
				for (int z = south; z <= north; z++) {
					c.set(x, 1, z, AIR);
				}
			}

			hall(art, 4, south, width - 5, north, 10, 3, white);
			c.fill(mid - 1, 1, 2, mid + 1, 1, south, AIR);
			c.fill(mid - 1, 0, 1, mid + 1, 0, south, p.floorInlay);
			c.fill(mid - 1, 1, 1, mid + 1, 1, 1, AIR);
			archway(south, 6, p.trim);

			for (int x = 2; x <= width - 3; x++) {
				for (int z = 3; z <= depth - 3; z++) {
					boolean side = x == 2 || x == width - 3;
					boolean end = z == 3 || z == depth - 3;

					if (!side && !end) {
						continue;
					}

					if (side && (z - 3) % 4 == 0 || end && Math.abs(x - mid) % 4 == 0 && x != mid || side && end) {
						c.set(x, 2, z, p.trim);
						c.fill(x, 3, z, x, 8, z, b("quartz_pillar"));
						c.set(x, 9, z, p.stairs(side ? x == 2 ? Direction.EAST : Direction.WEST : z == 3 ? Direction.NORTH : Direction.SOUTH, true));
					}

					c.set(x, 10, z, p.trim);
				}
			}

			Height lid = HouseArt.mound(1, 2, width - 2, depth - 2, 10.5, 9, 6, 0.9);
			drape(1, 2, width - 2, depth - 2, lid, art.cover());
			int cz = depth / 2 + 1;
			disc(mid, cz, 4, 14, 22, (x, y, z) -> {
				if (edge(x - mid, z - cz, 4)) {
					c.set(x, y, z, y == 22 || y == 18 ? p.trim : y > 18 && (x + z) % 3 == 0 ? p.glass : white);
				} else if (y == 22) {
					c.set(x, y, z, p.planks);
				}
			});
			skirt(mid, cz, 4, 22, true);
			ring(mid, cz, 5, 23, 23, plain(p.post));
			disc(mid, cz, 2, 23, 27, (x, y, z) -> {
				if (edge(x - mid, z - cz, 2)) {
					c.set(x, y, z, y == 27 ? p.trim : y == 23 ? white : b("light_blue_stained_glass"));
				} else {
					c.set(x, y, z, y > 23 ? b("sea_lantern") : white);
				}
			});
			dome(mid, cz, 3, 28, 4, art.cover());
			// Trident.
			c.fill(mid, 32, cz, mid, 37, cz, GOLD);
			c.fill(mid - 2, 34, cz, mid + 2, 34, cz, GOLD);
			c.fill(mid - 2, 35, cz, mid - 2, 36, cz, GOLD);
			c.fill(mid + 2, 35, cz, mid + 2, 36, cz, GOLD);

			for (int side = -1; side <= 1; side += 2) {
				c.set(mid + side * 4, 2, 2, p.post);
				c.set(mid + side * 4, 3, 2, p.light);
				c.banner(mid + side * 3, 7, south - 1, Direction.SOUTH);
			}

			sanctuary(6, width - 7, south + 1, north - 3);
		}

		@Override
		void colossus() {
			int cz = depth / 2;
			Skin scale = mix(b("prismarine_bricks"), b("dark_prismarine"), b("prismarine"));
			Skin skin = mix(white, b("smooth_quartz"), b("polished_diorite"));

			// The king of the sea rises out of the waves on a coiled tail.
			for (int dx = -5; dx <= 5; dx++) {
				for (int dz = -5; dz <= 5; dz++) {
					if (inside(dx, dz, 5)) {
						c.set(mid + dx, 3, cz + dz, edge(dx, dz, 5) ? p.trim : WATER);
						c.set(mid + dx, 2, cz + dz, p.plinth);
					}
				}
			}

			double px = mid + 4.2;
			double pz = cz;
			double py = 3.5;

			for (int i = 1; i <= 26; i++) {
				double turn = i * 0.42;
				double far = 4.2 * (1 - i / 26.0);
				double x = mid + Math.cos(turn) * far;
				double z = cz + Math.sin(turn) * far;
				double y = 3.5 + i * i * 0.0105;
				limb(px, py, pz, x, y, z, 1.1 + i * 0.03, 1.15 + i * 0.03, scale);
				px = x;
				pz = z;
				py = y;
			}

			// The fin comes up behind him.
			limb(mid + 4, 3, cz, mid + 5, 7, cz + 2, 1, 0.7, scale);
			blob(mid + 5, 8.5, cz + 2, 0.6, 1.8, 2.2, plain(b("dark_prismarine")));
			blob(mid, 11, cz, 2.4, 1.6, 1.9, scale);
			blob(mid, 15.5, cz, 2.8, 4, 1.9, skin);
			c.fill(mid - 2, 12, cz - 2, mid + 2, 12, cz - 2, GOLD);

			limb(mid - 3, 18, cz, mid - 5, 15, cz - 2, 1.1, 0.9, skin);
			limb(mid + 3, 18, cz, mid + 5, 14, cz, 1.1, 0.9, skin);
			limb(mid + 5, 14, cz, mid + 3, 12, cz - 2, 0.9, 0.8, skin);

			c.fill(mid - 5, 5, cz - 3, mid - 5, 25, cz - 3, GOLD);
			c.fill(mid - 7, 22, cz - 3, mid - 3, 22, cz - 3, GOLD);
			c.fill(mid - 7, 23, cz - 3, mid - 7, 24, cz - 3, GOLD);
			c.fill(mid - 3, 23, cz - 3, mid - 3, 24, cz - 3, GOLD);

			// Head, beard like surf, crown of coral.
			blob(mid, 22, cz, 1.7, 2.1, 1.7, skin);

			for (int y = 16; y <= 21; y++) {
				int half = y > 19 ? 2 : y > 17 ? 1 : 0;
				c.fill(mid - half, y, cz - 2, mid + half, y, cz - 2, b("light_blue_wool"));
				c.set(mid, y, cz - 3, b("light_blue_wool"));
			}

			face(mid, 22, cz - 2, white, b("light_blue_wool"));
			blob(mid, 23, cz + 1.2, 2, 2, 1.3, plain(b("light_blue_wool")));
			ring(mid, cz, 2, 24, 24, plain(GOLD));

			for (Direction way : Direction.Plane.HORIZONTAL) {
				c.fill(mid + 2 * stepX(way), 25, cz + 2 * stepZ(way), mid + 2 * stepX(way), 26, cz + 2 * stepZ(way), b("fire_coral_block").is(Blocks.AIR) ? GOLD : b("dead_fire_coral_block").is(Blocks.AIR) ? GOLD : paint);
			}
		}

		@Override
		void monument() {
			// Column with the prows of captured ships, in a basin.
			int cz = depth / 2;

			for (int x = 1; x < width - 1; x++) {
				for (int z = 0; z < depth; z++) {
					double dx = (x - mid) / 7.4;
					double dz = (z - cz) / 5.2;
					double far = dx * dx + dz * dz;

					if (far <= 1) {
						c.set(x, 0, z, far > 0.68 ? p.trim : WATER);
						c.set(x, -1, z, p.plinth);
						c.set(x, 1, z, far > 0.68 ? p.roofSlab() : AIR);
					}
				}
			}

			disc(mid, cz, 3, 0, 2, plain(p.plinth.main()));
			skirt(mid, cz, 2, 3, false);
			disc(mid, cz, 2, 3, 3, plain(p.trim));
			disc(mid, cz, 1.4, 4, 18, mix(white, b("polished_diorite")));

			for (int y : new int[] {4, 11, 18}) {
				disc(mid, cz, 1.4, y, y, plain(p.trim));
			}

			for (int y : new int[] {7, 14}) {
				for (int side = -1; side <= 1; side += 2) {
					for (int i = 2; i <= 5; i++) {
						int x = mid + side * i;
						int half = i < 5 ? 1 : 0;

						for (int dz = -half; dz <= half; dz++) {
							c.set(x, y + (i > 4 ? 1 : 0), cz + dz, dz == 0 ? b("dark_oak_planks") : p.planks);
							c.set(x, y + 1 + (i > 4 ? 1 : 0), cz + dz, dz == 0 && i < 5 ? p.trim : p.woodStairs(side < 0 ? Direction.WEST : Direction.EAST, false));
						}
					}

					c.set(mid + side * 6, y + 2, cz, GOLD);
					c.set(mid + side * 2, y + 2, cz, p.light);
				}
			}

			skirt(mid, cz, 1, 18, true);
			disc(mid, cz, 2, 19, 19, plain(p.trim));
			c.fill(mid, 20, cz, mid, 25, cz, GOLD);
			c.fill(mid - 2, 22, cz, mid + 2, 22, cz, GOLD);
			c.fill(mid - 2, 23, cz, mid - 2, 24, cz, GOLD);
			c.fill(mid + 2, 23, cz, mid + 2, 24, cz, GOLD);
			c.banner(mid, 2, cz - 4, Direction.SOUTH);
		}
	}

	/** Nothing is straight in the swamp, and the mushrooms are larger than the people. */
	static final class Swamp extends TownArt {
		Swamp(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int width, int depth) {
			super(CastleDesign.SWAMP, piece, canvas, palette, width, depth);
		}

		private final BlockState root = b("mangrove_roots");
		private final BlockState wood = b("mangrove_wood");

		/** Mushroom of any size. */
		private void mushroom(int cx, int cz, int stem, int radius, BlockState cap) {
			c.fill(cx, 1, cz, cx, stem, cz, b("mushroom_stem"));
			disc(cx, cz, radius, stem + 1, stem + 1, plain(cap));
			disc(cx, cz, Math.max(0, radius - 1), stem + 2, stem + 2, plain(cap));

			if (radius > 1) {
				ring(cx, cz, radius, stem, stem, (x, y, z) -> {
					if (roll(x, y, z) < 55) {
						c.set(x, y, z, cap);
					}
				});
			}
		}

		@Override
		void lamp(int x, int z) {
			// A crooked stick with something blue at its end.
			c.fill(x, 1, z, x, 3, z, p.fence);
			c.set(x + 1, 3, z, p.fence);
			c.set(x + 1, 4, z, p.fence);
			c.set(x + 1, 5, z, p.roofSlab());
			c.set(x + 1, 5, z + 1, p.roofSlab());
			c.set(x + 1, 4, z + 1, p.hangingLight());
		}

		@Override
		void canopy(int cx, int cz, Direction open) {
			// Whoever has no roof looks for a large mushroom.
			BlockState cap = b(roll(cx, 1, cz) < 50 ? "red_mushroom_block" : "brown_mushroom_block");
			by(cx, cz, open, -1, 1, 1, b("mushroom_stem"));

			for (int y = 2; y <= 4; y++) {
				by(cx, cz, open, -1, y > 3 ? 0 : 1, y, b("mushroom_stem"));
			}

			disc(cx, cz, 2, 5, 5, plain(cap));
			disc(cx, cz, 1, 6, 6, plain(cap));
			ring(cx, cz, 2, 4, 4, (x, y, z) -> {
				if (Math.abs(x - cx) == 2 && z == cz || Math.abs(z - cz) == 2 && x == cx) {
					c.set(x, y, z, AIR);
				} else {
					c.set(x, y, z, cap);
				}
			});
			by(cx, cz, open, 1, 1, 4, p.hangingLight());
			by(cx, cz, open, 1, -1, 4, p.hangingLight());
		}

		@Override
		void centre(int cx, int cz) {
			// Kettle over a fire, hung from three poles.
			for (int[] at : new int[][] {{-2, -1}, {2, -1}, {0, 2}}) {
				c.fill(cx + at[0], 1, cz + at[1], cx + at[0], 2, cz + at[1], p.fence);
				c.set(cx + at[0] / 2, 3, cz + at[1] / 2 + (at[1] == -1 ? -1 : 0), p.fence);
			}

			c.fill(cx - 1, 4, cz, cx + 1, 4, cz, p.woodSlab());
			c.set(cx, 4, cz, p.stripped);
			c.set(cx, 3, cz, CHAIN);
			c.set(cx, 1, cz, b("soul_campfire"));
			c.set(cx, 2, cz, Blocks.CAULDRON.defaultBlockState());
			c.set(cx - 2, 1, cz + 1, Blocks.BROWN_MUSHROOM.defaultBlockState());
			c.set(cx + 2, 1, cz + 1, along(wood, Direction.Axis.X));
		}

		@Override
		void statue(int cx, int cz) {
			// A toad of moss on a stump.
			disc(cx, cz, 1.5, 1, 1, plain(wood));
			Skin moss = mix(b("moss_block"), b("green_terracotta"), b("mossy_cobblestone"));
			blob(cx, 3, cz, 2, 1.2, 1.8, moss);
			blob(cx, 4.4, cz - 1, 1.2, 0.6, 1, moss);

			for (int side = -1; side <= 1; side += 2) {
				c.set(cx + side, 5, cz - 1, b("yellow_terracotta"));
				c.set(cx + side, 2, cz - 2, b("green_terracotta"));
			}

			c.fill(cx - 1, 3, cz - 2, cx + 1, 3, cz - 2, b("brown_terracotta"));
			c.set(cx, 5, cz + 1, Blocks.RED_MUSHROOM.defaultBlockState());
			c.set(cx, 4, cz + 1, b("moss_block"));
		}

		@Override
		void cathedral() {
			HouseArt art = house(2);
			int south = 5;
			int north = depth - 5;
			hall(art, 4, south, width - 5, north, 8, 4, p.pillar(Direction.Axis.Y));
			Cover shingles = art.cover();

			// Roots that hold the house up, or pull it down.
			for (int z = south + 1; z <= north; z += 5) {
				for (int side = -1; side <= 1; side += 2) {
					double wall = side < 0 ? 4 : width - 5;
					int lean = roll(z, 2, side + 3) % 4 - 2;
					limb(wall, 8, z, wall + side * 2.5, 5, z + lean * 0.5, 0.6, 0.6, plain(wood));
					limb(wall + side * 2.5, 5, z + lean * 0.5, wall + side * 3.5, 0, z + lean, 0.6, 0.9, plain(wood));
				}
			}

			// Hat of a roof, with its tip off centre and bent.
			double tip = mid + 2.5;
			int cz = depth / 2 + 2;
			drape(2, south - 2, width - 3, north + 2, (x, z) -> {
				if (x < 2 || z < south - 2 || x > width - 3 || z > north + 2) {
					return Double.NaN;
				}

				double dx = x < tip ? (tip - x) / (tip - 1.3) : (x - tip) / (width - 2.3 - tip);
				double dz = z < cz ? (cz - z) / (cz - south + 2.7) : (z - cz) / (north + 2.7 - cz);
				double t = 1 - Math.pow(Math.pow(dx, 4) + Math.pow(dz, 4), 0.25);
				return t < -0.14 ? Double.NaN : 8 + 15 * (0.6 * Math.max(0, t) + 0.4 * t * t);
			}, shingles);
			Skin tile = mix(p.roofBlock, p.roofBlock, b("moss_block"), p.stripped);
			cone((int) tip, cz, 4.6, 18, 21, -5, tile);
			c.set((int) tip - 5, 38, cz, p.fence);
			c.set((int) tip - 5, 37, cz, p.hangingLight());

			// Dormers that look at you.
			for (int side = -1; side <= 1; side += 2) {
				int x = (int) tip + side * 3;
				blob(x, 17, cz - 6, 1.6, 1.6, 1.6, plain(p.planks));
				c.set(x, 17, cz - 8, b("yellow_stained_glass"));
				c.set(x, 17, cz - 7, GLOW);
			}

			archway(south, 5, p.stripped);

			// The jaws of the porch.
			for (int side = -1; side <= 1; side += 2) {
				limb(mid + side * 4, 0, 2, mid + side * 2.5, 6, 3, 0.9, 0.6, plain(wood));
				limb(mid + side * 2.5, 6, 3, mid, 8, 3, 0.6, 0.6, plain(wood));
				c.set(mid + side * 2, 5, 3, p.hangingLight());
			}

			mushroom(1, 2, 5, 1, b("red_mushroom_block"));
			mushroom(width - 3, 2, 3, 2, b("brown_mushroom_block"));
			mushroom(2, depth - 3, 4, 2, b("red_mushroom_block"));

			for (int x = 2; x <= width - 3; x++) {
				for (int z = south - 2; z <= north + 2; z++) {
					if ((x == 2 || x == width - 3 || z == south - 2 || z == north + 2) && Math.abs(x - mid) > 3 && roll(x, 7, z) < 40) {
						c.set(x, 6, z, Blocks.HANGING_ROOTS.defaultBlockState());
					}
				}
			}

			sanctuary(6, width - 7, south + 1, north - 3);
		}

		@Override
		void colossus() {
			// An enormous toad that has been sitting here since before there were kings.
			int cz = depth / 2;
			Skin hide = mix(b("moss_block"), b("green_terracotta"), b("green_concrete"), b("mossy_cobblestone"));
			Skin belly = mix(b("lime_terracotta"), b("yellow_terracotta"), b("lime_terracotta"));
			blob(mid, 9, cz + 1, 5, 5.2, 5, hide);
			blob(mid, 8.5, cz - 0.6, 4.2, 4, 4.2, belly);
			blob(mid, 15, cz - 1.5, 4.2, 2.8, 3.6, hide);

			// Mouth from ear to ear.
			for (int dx = -4; dx <= 4; dx++) {
				for (int z = 0; z < cz; z++) {
					if (inside(dx, z - cz + 1, 4) && edge(dx, z - cz + 1, 4)) {
						c.set(mid + dx, 14, z, b("brown_terracotta"));
					}
				}
			}

			for (int side = -1; side <= 1; side += 2) {
				// Bulging eyes.
				blob(mid + side * 2.7, 18.3, cz - 2, 1.4, 1.5, 1.4, hide);
				c.fill(mid + side * 3 - (side > 0 ? 1 : 0), 18, cz - 4, mid + side * 3 + (side < 0 ? 1 : 0), 19, cz - 4, b("yellow_concrete"));
				c.set(mid + side * 3 - (side > 0 ? 1 : 0), 18, cz - 4, EYE);
				// Folded hind legs, front legs under the chin.
				blob(mid + side * 5, 7, cz + 2.5, 1.8, 3, 3, hide);
				limb(mid + side * 5, 4.6, cz + 2, mid + side * 5.4, 4.4, cz - 3, 1, 0.8, hide);
				limb(mid + side * 3, 10, cz - 3, mid + side * 3.6, 4.5, cz - 4.5, 1.1, 0.9, hide);
				c.fill(mid + side * 4 - 1, 4, cz - 6, mid + side * 4 + 1, 4, cz - 6, b("green_terracotta"));
			}

			// What grows on his back.
			for (int[] at : new int[][] {{-2, 3, 14, 2}, {2, 4, 13, 1}, {0, 1, 18, 1}}) {
				int x = mid + at[0];
				int z = cz + at[1];
				c.fill(x, at[2] - 2, z, x, at[2] + 2, z, b("mushroom_stem"));
				disc(x, z, at[3], at[2] + 3, at[2] + 3, plain(b(at[3] > 1 ? "red_mushroom_block" : "brown_mushroom_block")));
				disc(x, z, at[3] - 1, at[2] + 4, at[2] + 4, plain(b(at[3] > 1 ? "red_mushroom_block" : "brown_mushroom_block")));
			}

			// A crown somebody was brave enough to put on him.
			ring(mid, cz - 1, 1, 18, 18, plain(GOLD));
			c.set(mid, 19, cz - 2, GOLD);
			c.set(mid - 1, 19, cz - 1, GOLD);
			c.set(mid + 1, 19, cz - 1, GOLD);
			c.set(mid, 3, 1, Blocks.LILY_PAD.defaultBlockState().isAir() ? AIR : p.trim);
		}

		@Override
		void monument() {
			// Standing stones that lean against each other around a blue fire.
			int cz = depth / 2;
			Skin rock = mix(b("mossy_cobblestone"), b("mossy_stone_bricks"), b("mud_bricks"));
			disc(mid, cz, 5, 0, 0, mix(b("moss_block"), b("mud"), b("packed_mud")));

			for (int i = 0; i < 8; i++) {
				double angle = Math.PI * 2 * i / 8 + 0.4;
				double x = mid + Math.sin(angle) * 6.6;
				double z = cz + Math.cos(angle) * 4;
				double high = 7 + roll(i, 3, 1) % 5;
				double lean = (roll(i, 5, 2) % 5 - 2) * 0.5;
				limb(x, 0, z, x + lean, high, z, 1, 0.8, rock);

				// Every other pair carries a lintel.
				if (i % 4 == 1) {
					double next = Math.PI * 2 * (i + 1) / 8 + 0.4;
					limb(x + lean, high, z, mid + Math.sin(next) * 6.6, high, cz + Math.cos(next) * 4, 0.9, 0.9, rock);
					limb(mid + Math.sin(next) * 6.6, 0, cz + Math.cos(next) * 4, mid + Math.sin(next) * 6.6, high, cz + Math.cos(next) * 4, 1, 0.9, rock);
				}
			}

			disc(mid, cz, 1.4, 1, 1, plain(b("mud_bricks")));
			c.set(mid, 1, cz, b("soul_soil"));
			c.set(mid, 2, cz, b("soul_campfire"));

			// The staff of the enemy, hung with trophies.
			limb(mid, 2, cz + 2, mid + 1, 13, cz + 2, 0.5, 0.4, plain(wood));
			c.fill(mid - 1, 13, cz + 2, mid + 3, 13, cz + 2, along(wood, Direction.Axis.X));
			c.set(mid - 1, 12, cz + 2, p.hangingLight());
			c.set(mid + 3, 12, cz + 2, p.hangingLight());
			c.set(mid + 1, 14, cz + 2, GOLD);
			c.fill(mid, 10, cz + 1, mid + 2, 12, cz + 1, cloth);
			c.fill(mid, 9, cz + 1, mid + 1, 9, cz + 1, lining);
			mushroom(mid - 4, cz, 4, 2, b("red_mushroom_block"));
			mushroom(mid + 4, cz - 1, 2, 1, b("brown_mushroom_block"));
		}
	}

	/** Stepped temples, painted idols, feathered serpents. */
	static final class Tropical extends TownArt {
		Tropical(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int width, int depth) {
			super(CastleDesign.TROPICAL, piece, canvas, palette, width, depth);
		}

		private Cover thatch() {
			return new Cover(new BlockMix(b("bamboo_mosaic"), b("bamboo_planks")), Palette.block("bamboo_mosaic_stairs"), Palette.block("bamboo_mosaic_slab"));
		}

		@Override
		void lamp(int x, int z) {
			// Painted post with leaves around the fire.
			c.set(x, 1, z, p.rampart);
			c.set(x, 2, z, p.stripped);
			c.set(x, 3, z, paint);
			c.set(x, 4, z, p.stripped);
			c.set(x, 5, z, p.light);

			for (Direction way : Direction.Plane.HORIZONTAL) {
				c.set(x + stepX(way), 4, z + stepZ(way), p.shutter(way));
			}
		}

		@Override
		void canopy(int cx, int cz, Direction open) {
			posts(cx, cz, 3, 3, open, b("bamboo_fence"));
			drape(cx - 2, cz - 2, cx + 2, cz + 2, (x, z) -> {
				int in = 2 - Math.max(Math.abs(x - cx), Math.abs(z - cz));
				boolean corner = Math.abs(x - cx) == 2 && Math.abs(z - cz) == 2;
				return in < 0 || corner ? Double.NaN : 4 + in * 1.3;
			}, thatch());
			c.set(cx, 7, cz, paint);
			c.set(cx, 4, cz, p.hangingLight());
			by(cx, cz, open, 2, 2, 1, Blocks.MELON.defaultBlockState());
			by(cx, cz, open, 2, -2, 1, foliage(Blocks.JUNGLE_LEAVES));
		}

		/** A face on the south side of a block three wide: eyes, nose, teeth. */
		private void face(int cx, int y, int z, BlockState skin, boolean grin) {
			c.fill(cx - 1, y, z, cx + 1, y + 2, z, skin);
			c.set(cx - 1, y + 2, z, b("white_concrete"));
			c.set(cx + 1, y + 2, z, b("white_concrete"));
			c.set(cx, y + 1, z - 1, p.woodStairs(Direction.NORTH, true));
			c.set(cx, y, z, grin ? b("white_concrete") : EYE);
			c.set(cx - 1, y, z, grin ? EYE : skin);
			c.set(cx + 1, y, z, grin ? EYE : skin);
		}

		@Override
		void centre(int cx, int cz) {
			statue(cx, cz);
		}

		@Override
		void statue(int cx, int cz) {
			// Totem of three beasts.
			skirt(cx, cz, 1, 1, false);
			c.fill(cx - 1, 1, cz, cx + 1, 9, cz, p.stripped);
			c.fill(cx - 1, 1, cz + 1, cx + 1, 8, cz + 1, p.pillar(Direction.Axis.Y));
			face(cx, 1, cz - 1 + 1, b("stripped_jungle_wood"), false);
			face(cx, 4, cz, paint, true);
			face(cx, 7, cz, b("orange_terracotta"), false);

			// Wings and a crest.
			c.set(cx - 2, 8, cz, accent);
			c.set(cx + 2, 8, cz, accent);
			c.set(cx - 2, 9, cz, p.woodStairs(Direction.EAST, false));
			c.set(cx + 2, 9, cz, p.woodStairs(Direction.WEST, false));
			c.fill(cx - 1, 10, cz, cx + 1, 10, cz, accent);
			c.set(cx, 11, cz, paint);
			c.set(cx - 1, 1, cz - 2, p.light);
		}

		@Override
		void cathedral() {
			// Step pyramid with a hall inside, two stairways and a temple on top.
			for (int tier = 0; tier < 4; tier++) {
				int x0 = tier * 2;
				int x1 = width - 1 - tier * 2;
				int z0 = 2 + tier * 4;
				int z1 = depth - 1 - tier * 2;

				for (int x = x0; x <= x1; x++) {
					for (int z = z0; z <= z1; z++) {
						if (!c.covers(x, z)) {
							continue;
						}

						boolean side = x == x0 || x == x1;
						boolean end = z == z0 || z == z1;

						for (int y = tier * 4 + 1; y <= tier * 4 + 4; y++) {
							if (y == tier * 4 + 4 && (side || end)) {
								// Projecting ledge with paint under it.
								c.set(x, y, z, p.trim == null ? p.rampart.main() : b("chiseled_stone_bricks"));
							} else if (y == tier * 4 + 3 && (side || end) && (x + z) % 3 == 0) {
								c.set(x, y, z, (x + z) % 2 == 0 ? paint : accent);
							} else {
								c.set(x, y, z, p.rampart);
							}
						}

						if ((side || end) && roll(x, tier, z) < 16) {
							c.set(x, tier * 4 + 5, z, foliage(Blocks.JUNGLE_LEAVES));
						}
					}
				}
			}

			// The hall under the mountain.
			int x0 = 5;
			int x1 = width - 6;
			int z0 = 9;
			int z1 = depth - 5;

			for (int x = x0; x <= x1; x++) {
				for (int z = z0; z <= z1; z++) {
					c.set(x, 0, z, Math.abs(x - mid) <= 1 ? p.floorInlay : b("mossy_stone_bricks"));
					c.clear(x, 1, z, x, 6, z);

					if ((x == x0 || x == x1) && z % 4 == 0) {
						c.fill(x, 1, z, x, 6, z, b("chiseled_stone_bricks"));
						c.set(x, 4, z, GLOW);
						c.set(x, 3, z, paint);
					} else if ((x == x0 || x == x1) && roll(x, 1, z) < 50) {
						c.set(x, 1, z, foliage(Blocks.JUNGLE_LEAVES));
					}
				}
			}

			for (int z = z0 + 3; z < z1; z += 4) {
				c.hangingLight(mid, 6, 4, z, p);
			}

			// Way in, through the mouth of a god.
			c.clear(mid - 1, 1, 2, mid + 1, 4, z0 - 1);
			c.fill(mid - 1, 0, 0, mid + 1, 0, z0, p.floorInlay);

			for (int dx = -3; dx <= 3; dx++) {
				for (int y = 1; y <= 8; y++) {
					if (Math.abs(dx) > 1 || y > 4) {
						c.set(mid + dx, y, 1, y > 6 && Math.abs(dx) == 3 ? AIR : b("mossy_stone_bricks"));
					}
				}

				c.footing(mid + dx, 0, 1, p.plinth);
			}

			for (int side = -1; side <= 1; side += 2) {
				c.fill(mid + side * 2, 6, 1, mid + side * 2, 7, 1, b("white_concrete"));
				c.set(mid + side * 2, 6, 0, accent);
				c.set(mid + side, 4, 1, b("quartz_stairs").setValue(net.minecraft.world.level.block.StairBlock.FACING, side < 0 ? Direction.WEST : Direction.EAST).setValue(net.minecraft.world.level.block.StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
				c.fill(mid + side * 3, 1, 0, mid + side * 3, 2, 0, p.rampart);
				c.set(mid + side * 3, 3, 0, FIRE);
			}

			c.fill(mid, 5, 0, mid, 6, 0, paint);
			c.fill(mid - 2, 9, 1, mid + 2, 9, 1, accent);
			c.set(mid, 10, 1, paint);

			// Stairways on both sides.
			for (int y = 1; y <= 16; y++) {
				for (int side = -1; side <= 1; side += 2) {
					int from = mid + side * 5 - 1;
					int z = y;
					c.footing(from, -1, z, p.plinth);

					for (int x = from; x <= from + 2; x++) {
						c.fill(x, 1, z, x, y - 1, z, p.rampart);

						if (y <= 12 || Math.abs(x - mid) <= 6 - 2) {
							c.set(x, y, z, p.stairs(Direction.NORTH, false));
							c.clear(x, y + 1, z, x, y + 3, z);
						}
					}
				}
			}

			// The temple.
			int cz = depth - 12;

			for (int dx = -4; dx <= 4; dx++) {
				for (int dz = -3; dz <= 3; dz++) {
					boolean side = Math.abs(dx) == 4;
					boolean end = Math.abs(dz) == 3;

					if (side && end || side && dz == 0) {
						c.fill(mid + dx, 17, cz + dz, mid + dx, 21, cz + dz, p.stripped);
					} else if ((side || end) && !(dz == -3 && Math.abs(dx) <= 1)) {
						c.fill(mid + dx, 17, cz + dz, mid + dx, 18, cz + dz, b("mossy_stone_bricks"));
						c.set(mid + dx, 21, cz + dz, (dx + dz & 1) == 0 ? paint : accent);
					}
				}
			}

			c.set(mid, 17, cz, p.trim);
			c.set(mid, 18, cz, FIRE);
			HouseArt art = house(1);
			art.roof(mid - 6, cz - 5, mid + 6, cz + 5, 21);
			int peak = (int) Math.ceil(art.lid(mid - 6, cz - 5, mid + 6, cz + 5, 21.5).at(mid, cz));

			for (int dz = -2; dz <= 2; dz++) {
				c.fill(mid, peak - 2 - Math.abs(dz), cz + dz, mid, peak + 2 - Math.abs(dz), cz + dz, (dz & 1) == 0 ? paint : accent);
			}

			sanctuary(x0 + 1, x1 - 1, z0, z1 - 2);
		}

		@Override
		void colossus() {
			// Idol that squats, with a head as large as the rest of it and a fan of feathers.
			int cz = depth / 2;
			Skin rock = mix(b("stone_bricks"), b("mossy_stone_bricks"), b("cobblestone"));
			blob(mid, 8, cz, 3.6, 4, 2.8, rock);

			for (int side = -1; side <= 1; side += 2) {
				blob(mid + side * 4, 5.6, cz - 1.5, 1.6, 1.8, 2.8, rock);
				limb(mid + side * 4, 11, cz, mid + side * 5, 8, cz - 1.5, 1.2, 1, rock);
				limb(mid + side * 5, 8, cz - 1.5, mid + side * 2, 7.5, cz - 3.5, 1, 0.9, rock);
				c.fill(mid + side * 4 - 1, 4, cz - 5, mid + side * 4 + 1, 4, cz - 5, p.slab());
			}

			// Bowl of fire in his hands.
			c.fill(mid - 1, 7, cz - 4, mid + 1, 7, cz - 4, GOLD);
			c.set(mid, 8, cz - 4, FIRE);
			c.fill(mid - 2, 10, cz - 3, mid + 2, 10, cz - 3, GOLD);
			c.set(mid, 9, cz - 3, b("emerald_block"));

			// Head: square jaw, round eyes, teeth.
			for (int y = 12; y <= 20; y++) {
				int half = y < 13 || y > 19 ? 3 : 4;
				c.fill(mid - half, y, cz - 2, mid + half, y, cz + 2, rock(y));
			}

			c.fill(mid - 4, 18, cz - 3, mid + 4, 18, cz - 3, b("mossy_stone_bricks"));
			c.fill(mid - 1, 15, cz - 3, mid + 1, 15, cz - 3, b("stone_bricks"));
			c.fill(mid, 16, cz - 3, mid, 17, cz - 3, b("stone_bricks"));
			c.fill(mid - 3, 13, cz - 3, mid + 3, 14, cz - 3, paint);

			for (int x = mid - 2; x <= mid + 2; x++) {
				c.set(x, (x & 1) == 0 ? 13 : 14, cz - 3, b("white_concrete"));
			}

			for (int side = -1; side <= 1; side += 2) {
				c.fill(mid + side * 3 - (side > 0 ? 1 : 0), 16, cz - 2, mid + side * 3 + (side < 0 ? 1 : 0), 17, cz - 2, GLOW);
				c.fill(mid + side * 5, 14, cz, mid + side * 5, 17, cz, GOLD);
				c.set(mid + side * 5, 13, cz, b("emerald_block"));
			}

			// Feathers.
			for (int i = -4; i <= 4; i++) {
				double angle = i * 0.36;
				double far = 7.4 - Math.abs(i) * 0.25;
				BlockState feather = i % 2 == 0 ? paint : accent;
				limb(mid + Math.sin(angle) * 3, 19 + Math.cos(angle) * 2, cz + 1, mid + Math.sin(angle) * Math.min(far, 7), 20 + Math.cos(angle) * far, cz + 1, 0.5, 0.6, plain(feather));
				int x = (int) Math.round(mid + Math.sin(angle) * Math.min(far, 7));
				int y = (int) Math.round(20 + Math.cos(angle) * far);
				c.set(x, y, cz + 1, GOLD);
			}

			c.fill(mid - 4, 20, cz - 3, mid + 4, 20, cz - 3, GOLD);
			c.set(mid, 21, cz - 3, b("emerald_block"));
		}

		private BlockMix rock(int y) {
			return new BlockMix(b(y % 4 == 0 ? "mossy_stone_bricks" : "stone_bricks"), b("cobblestone"), b("mossy_cobblestone"));
		}

		@Override
		void monument() {
			// Feathered serpent that rises from the ground, arches over the road and looks at whoever comes.
			int cz = depth / 2;
			Skin scales = mix(b("green_terracotta"), b("lime_terracotta"), b("moss_block"), b("green_concrete"));
			disc(mid, cz, 4, 0, 0, plain(p.floorInlay));
			double px = 2;
			double py = 0;
			double pz = cz + 2;

			for (int i = 1; i <= 40; i++) {
				double t = i / 40.0;
				double x = 2 + 12.5 * t;
				double y = 15 * Math.sin(Math.PI * Math.min(1, t * 0.94)) + (t > 0.85 ? (t - 0.85) * 16 : 0);
				double z = cz + 2 - 4.5 * t * t;
				limb(px, py, pz, x, y, z, 1.5, 1.5, scales);

				if (i % 3 == 0) {
					// Feathers along the back.
					c.fill((int) Math.round(x), (int) Math.round(y) + 2, (int) Math.round(z), (int) Math.round(x), (int) Math.round(y) + 3, (int) Math.round(z), i % 2 == 0 ? paint : accent);
				}

				px = x;
				py = y;
				pz = z;
			}

			int hx = (int) Math.round(px);
			int hy = (int) Math.round(py) + 1;
			int hz = 2;
			blob(hx, hy, hz + 1, 1.8, 1.6, 2, scales);
			c.fill(hx - 1, hy - 1, 0, hx + 1, hy - 1, 0, b("white_concrete"));
			c.fill(hx - 1, hy, 0, hx + 1, hy, 1, b("green_terracotta"));
			c.set(hx, hy - 1, 0, b("red_concrete"));
			c.set(hx - 1, hy + 1, 1, b("yellow_concrete"));
			c.set(hx + 1, hy + 1, 1, b("yellow_concrete"));

			for (int dx = -2; dx <= 2; dx++) {
				c.fill(hx + dx, hy + 1, hz + 2, hx + dx, hy + 4 - Math.abs(dx), hz + 2, (dx & 1) == 0 ? paint : accent);
			}

			// Captured arms under the arch.
			skirt(mid, cz, 1, 1, false);
			c.fill(mid, 1, cz, mid, 2, cz, p.rampart);
			c.set(mid, 3, cz, FIRE);

			for (int x : new int[] {1, width - 2}) {
				c.fill(x, 1, depth - 2, x, 3, depth - 2, p.rampart);
				c.set(x, 4, depth - 2, FIRE);
			}
		}
	}

	/** Elves, or something like them: everything is still alive. */
	static final class Sylvan extends TownArt {
		private static final BlockState LIVING = Blocks.OAK_WOOD.defaultBlockState();
		private static final Block[] LEAVES = {Blocks.OAK_LEAVES, Blocks.OAK_LEAVES, Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES};

		Sylvan(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int width, int depth) {
			super(CastleDesign.SYLVAN, piece, canvas, palette, width, depth);
		}

		@Override
		void lamp(int x, int z) {
			// Sapling that has been taught to hold a light.
			c.fill(x, 1, z, x, 4, z, p.fence);
			c.set(x, 5, z, foliage(Blocks.FLOWERING_AZALEA_LEAVES));
			c.set(x, 5, z + 1, foliage(Blocks.OAK_LEAVES));
			c.set(x + 1, 5, z, foliage(Blocks.OAK_LEAVES));
			c.set(x - 1, 4, z, foliage(Blocks.OAK_LEAVES));
			c.set(x, 4, z + 1, p.hangingLight());
		}

		@Override
		void canopy(int cx, int cz, Direction open) {
			// Four young trees whose crowns have met.
			posts(cx, cz, 3, 3, open, b("birch_log"));
			crownOfLeaves(cx, 5, cz, 2.6, 1.6, LEAVES);

			for (int side = -2; side <= 2; side++) {
				if (roll(cx + side, 2, cz) < 60) {
					by(cx, cz, open, 2, side, 4, foliage(Blocks.FLOWERING_AZALEA_LEAVES));
				}
			}

			by(cx, cz, open, 1, 0, 3, p.hangingLight());
			c.set(cx, 4, cz, LIVING);
		}

		@Override
		void centre(int cx, int cz) {
			// Old oak with a bench all around.
			c.fill(cx, 0, cz, cx, 6, cz, LIVING);

			for (Direction way : Direction.Plane.HORIZONTAL) {
				c.set(cx + stepX(way), 1, cz + stepZ(way), p.woodStairs(way.getOpposite(), false));
			}

			crownOfLeaves(cx, 7, cz, 3, 2, LEAVES);
			c.set(cx + 2, 5, cz, p.hangingLight());
			c.set(cx - 2, 5, cz, p.hangingLight());
		}

		@Override
		void statue(int cx, int cz) {
			// Stag of white wood, flowers in his antlers.
			BlockState white = b("stripped_birch_wood");
			disc(cx, cz, 2, 1, 1, plain(b("moss_block")));

			for (int dx = -1; dx <= 1; dx += 2) {
				c.fill(cx + dx, 2, cz - 1, cx + dx, 3, cz - 1, b("birch_fence"));
				c.fill(cx + dx, 2, cz + 1, cx + dx, 3, cz + 1, b("birch_fence"));
			}

			c.fill(cx - 1, 4, cz - 1, cx + 1, 4, cz + 1, white);
			c.fill(cx, 5, cz - 1, cx, 5, cz + 1, white);
			c.fill(cx, 5, cz - 1, cx, 6, cz - 1, white);
			c.set(cx, 7, cz - 1, white);
			c.set(cx, 7, cz - 2, p.woodStairs(Direction.NORTH, true));
			c.set(cx, 5, cz + 2, p.woodSlab());

			for (int side = -1; side <= 1; side += 2) {
				c.fill(cx + side, 8, cz - 1, cx + side, 9, cz - 1, b("birch_fence"));
				c.set(cx + side * 2, 9, cz - 1, b("birch_fence"));
				c.set(cx + side * 2, 10, cz - 1, foliage(Blocks.FLOWERING_AZALEA_LEAVES));
			}

			c.set(cx, 8, cz - 1, b("birch_fence"));
			c.set(cx + 2, 2, cz, p.light);
			c.set(cx - 2, 2, cz, Blocks.LILY_OF_THE_VALLEY.defaultBlockState().isAir() ? AIR : Blocks.FERN.defaultBlockState());
		}

		@Override
		void cathedral() {
			HouseArt art = house(2);
			int south = 4;
			int trunk = depth - 10;
			hall(art, 4, south, width - 5, trunk, 8, 4, LIVING);

			// Ribs that are roots, from the ground over the roof and down again.
			art.roof(2, south - 2, width - 3, trunk + 1, 8);

			for (int z = south; z < trunk - 3; z += 4) {
				for (int side = -1; side <= 1; side += 2) {
					limb(mid + side * 9, 0, z, mid + side * 7.6, 7, z, 1, 0.7, plain(LIVING));
					limb(mid + side * 7.6, 7, z, mid + side * 4, 14, z, 0.7, 0.6, plain(LIVING));
					limb(mid + side * 4, 14, z, mid, 17, z, 0.6, 0.6, plain(LIVING));
				}

				c.set(mid, 18, z, foliage(Blocks.FLOWERING_AZALEA_LEAVES));
			}

			// The tree of which all others are children.
			Skin bark = mix(LIVING, b("dark_oak_wood"), b("moss_block"));

			for (int y = 0; y <= 30; y++) {
				double radius = 3.2 + 3.2 * Math.pow(1 - y / 30.0, 3);
				int reach = (int) Math.ceil(radius);

				for (int dx = -reach; dx <= reach; dx++) {
					for (int dz = -reach; dz <= reach; dz++) {
						if (inside(dx, dz, radius)) {
							// Hollow at the foot: there is the altar.
							if (y > 0 && y < 9 && inside(dx, dz, radius - 1.8) || y > 0 && y < 7 && Math.abs(dx) < 3 && dz < 0) {
								c.set(mid + dx, y, trunk + dz, AIR);
							} else if (y > 0) {
								bark.put(mid + dx, y, trunk + dz);
							} else {
								c.set(mid + dx, 0, trunk + dz, p.floorInlay);
							}
						}
					}
				}
			}

			for (int i = 0; i < 7; i++) {
				double angle = Math.PI * 2 * i / 7;
				double x = mid + Math.sin(angle) * 7;
				double z = trunk + Math.cos(angle) * 7;
				limb(mid, 24 + i % 3 * 2, trunk, x, 30 + i % 3 * 2, z, 1.5, 0.8, plain(LIVING));
				crownOfLeaves((int) Math.round(x), 32 + i % 3 * 2, (int) Math.round(z), 4.4, 3, LEAVES);

				// Roots, but not across the nave.
				if (Math.cos(angle + 0.4) > -0.6) {
					limb(mid + Math.sin(angle + 0.4) * 5, 4, trunk + Math.cos(angle + 0.4) * 5, mid + Math.sin(angle + 0.4) * 9, 0, trunk + Math.cos(angle + 0.4) * 9, 1.1, 0.6, plain(LIVING));
				}
			}

			crownOfLeaves(mid, 37, trunk, 7, 5, LEAVES);

			for (int[] at : new int[][] {{-6, 27}, {6, 28}, {-4, 26}, {5, 25}}) {
				c.hangingLight(mid + at[0], at[1] + 3, at[1], trunk - 5, p);
			}

			c.clear(mid - 2, 1, trunk - 8, mid + 2, 5, trunk - 3);
			archway(south, 5, LIVING);

			for (int side = -1; side <= 1; side += 2) {
				limb(mid + side * 4, 0, 1, mid + side * 3, 7, 2, 0.8, 0.6, plain(LIVING));
				limb(mid + side * 3, 7, 2, mid, 10, 2, 0.6, 0.6, plain(LIVING));
				c.set(mid + side * 2, 7, 2, p.hangingLight());
			}

			crownOfLeaves(mid, 11, 2, 2.5, 1.5, Blocks.FLOWERING_AZALEA_LEAVES, Blocks.AZALEA_LEAVES);
			sanctuary(6, width - 7, south + 1, trunk - 1);
			c.fill(mid - 3, 1, trunk - 2, mid - 3, 1, trunk, AIR);
			c.fill(mid + 3, 1, trunk - 2, mid + 3, 1, trunk, AIR);
		}

		@Override
		void colossus() {
			// A tree that got up and walked, and stopped here.
			int cz = depth / 2;
			Skin bark = mix(LIVING, b("dark_oak_wood"), b("oak_log"), b("moss_block"));

			limb(mid - 2, 4, cz - 2, mid - 2, 9, cz - 1.4, 1.5, 1.4, bark);
			limb(mid - 2, 9, cz - 1.4, mid - 1, 13, cz, 1.4, 1.7, bark);
			limb(mid + 2.4, 4, cz + 2, mid + 2, 9, cz + 1.4, 1.6, 1.4, bark);
			limb(mid + 2, 9, cz + 1.4, mid + 1, 13, cz, 1.4, 1.7, bark);

			// Toes are roots.
			for (int[] at : new int[][] {{-4, -4}, {-2, -5}, {0, -4}, {5, 1}, {4, 4}, {1, 4}}) {
				limb(mid + (at[0] < 1 && at[1] < 0 ? -2 : 2.4), 4.6, cz + (at[1] < 0 ? -2 : 2), mid + at[0], 4, cz + at[1], 0.8, 0.5, bark);
			}

			limb(mid, 12, cz, mid, 21, cz, 2.3, 2.9, bark);

			// One arm points into the distance, the other holds a lantern.
			limb(mid - 2.5, 20, cz, mid - 5.6, 18, cz - 1, 1.2, 0.9, bark);
			limb(mid - 5.6, 18, cz - 1, mid - 5.6, 13, cz - 3, 0.9, 0.6, bark);
			c.hangingLight(mid - 6, 12, 10, cz - 4, p);
			c.set(mid - 6, 13, cz - 4, LIVING);
			limb(mid + 2.5, 20, cz, mid + 5.6, 22, cz - 2, 1.2, 0.9, bark);
			limb(mid + 5.6, 22, cz - 2, mid + 6, 23, cz - 6, 0.8, 0.5, bark);

			// Face: deep eyes, a nose like a knot, a beard of moss.
			c.fill(mid - 2, 20, cz - 3, mid + 2, 20, cz - 3, b("dark_oak_wood"));
			c.set(mid - 1, 19, cz - 3, GLOW);
			c.set(mid + 1, 19, cz - 3, GLOW);
			c.fill(mid, 17, cz - 3, mid, 19, cz - 3, LIVING);
			c.set(mid, 17, cz - 4, LIVING);

			for (int dx = -2; dx <= 2; dx++) {
				c.fill(mid + dx, 13 + Math.abs(dx), cz - 3, mid + dx, 16, cz - 3, b("moss_block"));
			}

			c.fill(mid - 1, 15, cz - 4, mid + 1, 15, cz - 4, Blocks.AZALEA_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true));

			// Crown.
			for (int i = 0; i < 5; i++) {
				double angle = Math.PI * 2 * i / 5 + 0.3;
				limb(mid, 21, cz, mid + Math.sin(angle) * 4, 26, cz + Math.cos(angle) * 4, 1, 0.5, bark);
				crownOfLeaves((int) Math.round(mid + Math.sin(angle) * 4), 27, (int) Math.round(cz + Math.cos(angle) * 4), 3, 2.2, LEAVES);
			}

			crownOfLeaves(mid, 29, cz, 4, 2.6, LEAVES);
		}

		@Override
		void monument() {
			// Two trees that have grown into a ring around a crystal.
			int cz = depth / 2;
			disc(mid, cz, 4, 0, 0, plain(b("moss_block")));
			Skin bark = mix(LIVING, b("birch_wood"), b("moss_block"));
			double px = mid;
			double py = 0.5;

			for (int side = -1; side <= 1; side += 2) {
				px = mid + side * 4;
				py = 0;

				for (int i = 1; i <= 16; i++) {
					double t = Math.PI * (0.78 * i / 16.0 + 0.22);
					double x = mid + side * Math.sin(t) * 7;
					double y = 10 - Math.cos(t) * 8;
					limb(px, py, cz, x, y, cz, 1.3 - i * 0.03, 1.3 - i * 0.03, bark);
					px = x;
					py = y;
				}

				// Roots and blossoms.
				limb(mid + side * 4, 1, cz, mid + side * 5, 0, cz - 3, 0.9, 0.6, bark);
				limb(mid + side * 4, 1, cz, mid + side * 6, 0, cz + 3, 0.9, 0.6, bark);
				crownOfLeaves(mid + side * 6, 13, cz, 2.5, 2, LEAVES);
				crownOfLeaves(mid + side * 3, 18, cz, 3, 2, LEAVES);
				c.hangingLight(mid + side * 4, 14, 12, cz, p);
			}

			crownOfLeaves(mid, 20, cz, 3, 2, Blocks.FLOWERING_AZALEA_LEAVES, Blocks.OAK_LEAVES);

			// The crystal hangs in the middle.
			c.fill(mid, 14, cz, mid, 17, cz, CHAIN);
			blob(mid, 11, cz, 1, 2.4, 1, plain(b("amethyst_block")));
			c.set(mid, 14, cz, b("amethyst_block"));
			c.set(mid, 8, cz, b("amethyst_block"));
			c.fill(mid, 10, cz, mid, 12, cz, GLOW);
			c.set(mid, 1, cz, p.trim);
			c.set(mid, 2, cz, p.light);
			c.banner(mid, 1, cz - 1, Direction.SOUTH);
			candles(mid, cz, 4, 6);
		}
	}

	/** Hunters of the savanna: straw, bones, drums. */
	static final class Tribal extends TownArt {
		Tribal(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int width, int depth) {
			super(CastleDesign.TRIBAL, piece, canvas, palette, width, depth);
		}

		private Cover straw() {
			return new Cover(new BlockMix(Blocks.HAY_BLOCK.defaultBlockState(), b("bamboo_mosaic")), Palette.block("bamboo_mosaic_stairs"), Palette.block("bamboo_mosaic_slab"));
		}

		private void hat(int cx, int cz, double radius, double base, double high) {
			int reach = (int) Math.ceil(radius);
			drape(cx - reach, cz - reach, cx + reach, cz + reach, (x, z) -> {
				double far = Math.sqrt((x - cx) * (x - cx) + (z - cz) * (z - cz)) / (radius + 0.5);
				return far > 1 ? Double.NaN : base + high * (1 - far) * (0.75 + 0.25 * (1 - far));
			}, straw());
		}

		@Override
		void lamp(int x, int z) {
			// Bowl of embers on three legs, a skull to keep the lions away.
			c.set(x, 1, z, p.post);
			c.set(x, 2, z, p.post);
			c.set(x, 3, z, paint);
			c.set(x, 4, z, FIRE);
			c.set(x - 1, 1, z, p.fence);
			c.set(x + 1, 1, z, p.fence);
			c.set(x + 1, 2, z, BONE);
		}

		@Override
		void canopy(int cx, int cz, Direction open) {
			// One pole, one large straw hat.
			by(cx, cz, open, -1, 0, 1, p.stripped);

			for (int y = 2; y <= 5; y++) {
				by(cx, cz, open, -1, 0, y, p.stripped);
			}

			hat(cx, cz, 2.4, 4, 3);
			c.set(cx, 7, cz, p.fence);
			c.set(cx, 8, cz, lining);
			by(cx, cz, open, 1, 1, 3, p.hangingLight());
			by(cx, cz, open, 1, 1, 4, b("bamboo_mosaic"));
			by(cx, cz, open, 2, -2, 1, cloth);
		}

		@Override
		void centre(int cx, int cz) {
			// The great fire, and drums around it.
			ring(cx, cz, 1, 1, 1, plain(p.slab()));
			c.set(cx, 1, cz, Blocks.HAY_BLOCK.defaultBlockState());
			c.set(cx, 2, cz, FIRE);

			for (int dx = -2; dx <= 2; dx += 4) {
				c.set(cx + dx, 1, cz, b("stripped_acacia_log"));
				c.set(cx + dx, 2, cz, b("white_carpet"));
				c.set(cx + dx, 1, cz + 1, p.woodSlab());
			}

			c.set(cx, 1, cz + 2, paint);
			c.set(cx, 2, cz + 2, b("white_carpet"));
		}

		@Override
		void statue(int cx, int cz) {
			// Mask of an ancestor between two tusks.
			disc(cx, cz, 1.4, 1, 1, plain(p.plinth.main()));
			c.fill(cx, 1, cz + 1, cx, 8, cz + 1, p.stripped);

			for (int y = 2; y <= 8; y++) {
				int half = y == 2 || y == 8 ? 0 : 1;

				for (int dx = -half; dx <= half; dx++) {
					boolean eye = y == 6 && dx != 0;
					boolean mouth = y == 3;
					c.set(cx + dx, y, cz, eye ? EYE : mouth ? b("white_concrete") : dx == 0 ? accent : paint);
				}
			}

			c.set(cx, 5, cz - 1, p.woodStairs(Direction.NORTH, true));

			for (int side = -1; side <= 1; side += 2) {
				c.fill(cx + side * 2, 1, cz, cx + side * 2, 4, cz, BONE);
				c.set(cx + side * 2, 5, cz, b("bone_block"));
				c.set(cx + side * 2, 7, cz, p.fence);
				c.set(cx + side, 9, cz, p.fence);
			}

			c.set(cx, 9, cz, lining);
			c.set(cx - 1, 2, cz - 1, p.light);
		}

		@Override
		void cathedral() {
			// The largest hut of all, with another one on its head, and small ones around it like chicks.
			int cz = depth - 12;
			int radius = 8;

			for (int dx = -radius; dx <= radius; dx++) {
				for (int dz = -radius; dz <= radius; dz++) {
					int x = mid + dx;
					int z = cz + dz;

					if (!inside(dx, dz, radius) || !c.covers(x, z)) {
						continue;
					}

					boolean rim = edge(dx, dz, radius);
					c.footing(x, -1, z, p.plinth);
					c.set(x, 0, z, rim ? p.plinth.main() : edge(dx, dz, 5) ? p.floorInlay : b("packed_mud"));

					for (int y = 1; y <= 7; y++) {
						if (!rim) {
							c.set(x, y, z, AIR);
						} else if (y == 4 || y == 7) {
							c.set(x, y, z, (dx + dz & 1) == 0 ? paint : accent);
						} else if (y >= 5 && y <= 6 && (dx + dz * 2) % 4 == 0) {
							c.set(x, y, z, p.fence);
						} else {
							c.set(x, y, z, p.wall);
						}
					}
				}
			}

			// Poles carry the upper hut.
			for (int i = 0; i < 8; i++) {
				double angle = Math.PI * 2 * (i + 0.5) / 8;
				int x = mid + (int) Math.round(Math.sin(angle) * 4.3);
				int z = cz + (int) Math.round(Math.cos(angle) * 4.3);
				c.fill(x, 1, z, x, 15, z, p.stripped);
				c.set(x, 4, z, (i & 1) == 0 ? paint : accent);
			}

			drape(mid - 10, cz - 10, mid + 10, cz + 10, (x, z) -> {
				double far = Math.sqrt((x - mid) * (x - mid) + (z - cz) * (z - cz));
				return far > 10.4 || far < 3.6 ? Double.NaN : 6.5 + (10.4 - far) * 1.25;
			}, straw());
			ring(mid, cz, 4, 14, 19, (x, y, z) -> c.set(x, y, z, y == 19 || y == 16 ? (x + z & 1) == 0 ? paint : b("white_terracotta") : y > 16 && (x + z) % 3 == 0 ? p.fence : p.wall.main()));
			hat(mid, cz, 6.4, 18.5, 11);
			c.fill(mid, 29, cz, mid, 33, cz, p.fence);
			c.set(mid, 34, cz, GOLD);

			for (int side = -1; side <= 1; side += 2) {
				limb(mid, 31, cz, mid + side * 2, 32, cz, 0.4, 0.3, plain(BONE));
				c.fill(mid + side * 2, 32, cz, mid + side * 2, 33, cz, BONE);
			}

			c.hangingLight(mid, 18, 8, cz, p);

			// Way in between tusks.
			c.clear(mid - 1, 1, cz - radius, mid + 1, 4, cz - radius);

			for (int i = 0; i < 2; i++) {
				int z = 3 + i * 4;

				for (int side = -1; side <= 1; side += 2) {
					limb(mid + side * 4, 0, z, mid + side * 5, 5 + i, z, 0.9, 0.8, plain(BONE));
					limb(mid + side * 5, 5 + i, z, mid + side * 2, 10 + i, z, 0.7, 0.3, plain(BONE));
				}
			}

			c.fill(mid - 1, 0, 0, mid + 1, 0, cz - radius, b("packed_mud"));

			for (int side = -1; side <= 1; side += 2) {
				int x = mid + side * 8;
				ring(x, 4, 2, 1, 3, (at, y, z) -> c.set(at, y, z, y == 3 ? paint : p.wall.main()));
				c.clear(x - side * 2, 1, 4, x - side * 2, 2, 4);
				hat(x, 4, 3, 3.5, 5);
				c.set(x, 9, 4, lining);
				c.set(mid + side * 3, 1, 1, p.post);
				c.set(mid + side * 3, 2, 1, FIRE);
			}

			// Fire in the middle, altar behind it.
			ring(mid, cz, 1, 1, 1, plain(p.slab()));
			c.set(mid, 1, cz, FIRE);
			c.fill(mid - 2, 1, cz + 5, mid + 2, 1, cz + 6, p.plinth);
			c.fill(mid - 1, 2, cz + 6, mid + 1, 2, cz + 6, p.trim);
			c.set(mid, 3, cz + 6, GOLD);

			for (int side = -1; side <= 1; side += 2) {
				c.fill(mid + side * 2, 2, cz + 6, mid + side * 2, 4, cz + 6, BONE);
				c.set(mid + side * 2, 2, cz + 5, p.light);
			}
		}

		@Override
		void colossus() {
			// The oldest of the elephants, dressed for a feast.
			Skin hide = mix(b("brown_terracotta"), b("packed_mud"), b("terracotta"), b("mud_bricks"));
			int cz = 8;
			blob(mid, 13, cz, 3.8, 3.9, 5, hide);

			for (int side = -1; side <= 1; side += 2) {
				for (int at : new int[] {cz - 3, cz + 3}) {
					limb(mid + side * 2.5, 12, at, mid + side * 2.6, 4, at, 1.5, 1.4, hide);
					c.fill(mid + side * 3 - 1, 4, at - 2, mid + side * 3 + 1, 4, at - 2, b("bone_block"));
				}
			}

			// Head, ears, trunk that curls up, tusks.
			blob(mid, 17, cz - 5, 2.6, 2.8, 2.2, hide);

			for (int side = -1; side <= 1; side += 2) {
				blob(mid + side * 4.6, 16.5, cz - 4, 2, 3, 0.7, hide);
				blob(mid + side * 4.6, 16.5, cz - 4.6, 1.2, 2, 0.4, plain(b("pink_terracotta")));
				c.set(mid + side * 2, 18, cz - 7, EYE);
				limb(mid + side * 1.8, 15, cz - 6, mid + side * 2.2, 12, cz - 7.6, 0.6, 0.5, plain(BONE));
				limb(mid + side * 2.2, 12, cz - 7.6, mid + side * 1.6, 13, cz - 8, 0.5, 0.3, plain(BONE));
			}

			limb(mid, 16, cz - 7, mid, 9, cz - 7.4, 1.1, 0.8, hide);
			limb(mid, 9, cz - 7.4, mid, 8, cz - 8, 0.8, 0.6, hide);
			limb(mid, 14, cz + 5, mid, 8, cz + 6, 0.4, 0.4, hide);

			// Blanket over the back, with a border, and a little house on it.
			for (int dx = -5; dx <= 5; dx++) {
				for (int z = cz - 1; z <= cz + 3; z++) {
					double lift = 1 - dx * dx / 18.0;

					if (Math.abs(dx) <= 4) {
						int y = (int) Math.round(13 + 4.3 * Math.sqrt(Math.max(0, lift)));
						c.set(mid + dx, y, z, z == cz - 1 || z == cz + 3 ? lining : cloth);
					}
				}

				if (Math.abs(dx) == 4) {
					c.fill(mid + dx, 10, cz - 1, mid + dx, 15, cz + 3, cloth);
					c.fill(mid + dx, 10, cz - 1, mid + dx, 10, cz + 3, lining);
				}
			}

			for (int dx = -2; dx <= 2; dx += 4) {
				c.fill(mid + dx, 17, cz - 1, mid + dx, 21, cz - 1, p.fence);
				c.fill(mid + dx, 17, cz + 3, mid + dx, 21, cz + 3, p.fence);
			}

			c.fill(mid - 2, 18, cz - 1, mid + 2, 18, cz + 3, p.planks);
			hat(mid, cz + 1, 3.6, 21.5, 5);
			c.set(mid, 26, cz + 1, p.fence);
			c.set(mid, 27, cz + 1, GOLD);
			c.fill(mid - 1, 20, cz - 6, mid + 1, 20, cz - 5, GOLD);
			c.set(mid, 19, cz - 7, b("red_concrete"));
		}

		@Override
		void monument() {
			// Two tusks as high as a tower, the shield of the tribe between them.
			int cz = depth / 2;
			disc(mid, cz, 5, 0, 1, plain(b("packed_mud")));
			skirt(mid, cz, 5, 1, false);

			for (int side = -1; side <= 1; side += 2) {
				double px = mid + side * 3;
				double py = 1;

				for (int i = 1; i <= 14; i++) {
					double t = i / 14.0;
					double x = mid + side * (3 + 4.6 * Math.sin(t * 2.75));
					double y = 1 + 20 * t;
					limb(px, py, cz, x, y, cz, 1.5 - t * 1.1, 1.5 - t * 1.15, plain(BONE));
					px = x;
					py = y;
				}

				for (int y : new int[] {4, 6, 11}) {
					double t = (y - 1) / 20.0;
					blob(mid + side * (3 + 4.6 * Math.sin(t * 2.75)), y, cz, 1.6 - t, 0.3, 1.6 - t, plain(y == 6 ? accent : paint));
				}

				// Drums.
				int x = mid + side * 4;
				disc(x, 1, 1, 1, 2, plain(b("stripped_acacia_wood")));
				disc(x, 1, 1, 3, 3, plain(b("white_wool")));
			}

			// Long shield with a pattern, spears crossed behind it.
			for (int i = -6; i <= 6; i++) {
				c.set(mid + i / 2, 9 + i, cz + 1, p.fence);
				c.set(mid - i / 2, 9 + i, cz + 1, p.fence);
			}

			for (int dx = -2; dx <= 2; dx++) {
				for (int dy = -4; dy <= 4; dy++) {
					if (dx * dx / 5.0 + dy * dy / 18.0 <= 1) {
						boolean rim = (Math.abs(dx) + 1) * (Math.abs(dx) + 1) / 5.0 + dy * dy / 18.0 > 1 && Math.abs(dx) > 0;
						c.set(mid + dx, 9 + dy, cz, rim ? b("brown_terracotta") : dx == 0 ? b("white_concrete") : (dx + dy & 1) == 0 ? paint : accent);
					}
				}
			}

			c.fill(mid, 2, cz, mid, 4, cz, p.stripped);
			c.set(mid + 3, 16, cz + 1, b("iron_block"));
			c.set(mid - 3, 16, cz + 1, b("iron_block"));
			c.set(mid, 2, cz - 2, FIRE);
			c.banner(mid, 4, cz - 1, Direction.SOUTH);
		}
	}

	/** Smiths below the mountain: copper, cogs, furnaces. */
	static final class Mining extends TownArt {
		Mining(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int width, int depth) {
			super(CastleDesign.MINING, piece, canvas, palette, width, depth);
		}

		private final BlockState dark = b("polished_deepslate");
		private final BlockState copper = b("waxed_cut_copper");

		private static BlockState bulb() {
			return b("waxed_copper_bulb").setValue(BlockStateProperties.LIT, true);
		}

		private static BlockState grate() {
			return b("waxed_copper_grate");
		}

		@Override
		void lamp(int x, int z) {
			// Bulb on a pipe.
			c.set(x, 1, z, dark);
			c.fill(x, 2, z, x, 3, z, p.post);
			c.set(x, 4, z, bulb());
			c.set(x, 5, z, p.roofSlab());

			for (int side = -1; side <= 1; side += 2) {
				c.set(x + side, 1, z, p.stairs(side < 0 ? Direction.EAST : Direction.WEST, false));
			}
		}

		@Override
		void canopy(int cx, int cz, Direction open) {
			// Barrel vault of copper sheets.
			posts(cx, cz, 3, 3, open, p.post);
			boolean alongX = open.getAxis() == Direction.Axis.X;
			Direction up = alongX ? Direction.NORTH : Direction.EAST;

			for (int out = -2; out <= 2; out++) {
				by(cx, cz, open, out, -2, 4, p.roofStairs(up));
				by(cx, cz, open, out, 2, 4, p.roofStairs(up.getOpposite()));

				for (int side = -1; side <= 1; side++) {
					by(cx, cz, open, out, side, 5, Math.abs(out) == 2 ? dark : copper);
				}
			}

			c.set(cx, 4, cz, p.hangingLight());
			by(cx, cz, open, 2, 2, 1, b("raw_copper_block"));
			by(cx, cz, open, 2, -2, 1, b("coal_block"));
		}

		/** Cogwheel that stands upright and faces south. */
		private void cog(int cx, int cy, int z, int radius, BlockState metal, BlockState heart) {
			for (int dx = -radius - 1; dx <= radius + 1; dx++) {
				for (int dy = -radius - 1; dy <= radius + 1; dy++) {
					if (edge(dx, dy, radius)) {
						c.set(cx + dx, cy + dy, z, metal);
					} else if (inside(dx, dy, radius)) {
						c.set(cx + dx, cy + dy, z, dx == 0 || dy == 0 || Math.abs(dx) == Math.abs(dy) && radius > 2 ? metal : heart);
					} else if (dx == 0 || dy == 0 || Math.abs(dx) == Math.abs(dy) && Math.abs(dx) == (int) Math.ceil(radius * 0.8)) {
						c.set(cx + dx, cy + dy, z, metal);
					}
				}
			}
		}

		@Override
		void centre(int cx, int cz) {
			// The first ore they found, on chains.
			disc(cx, cz, 2, 0, 0, plain(copper));
			skirt(cx, cz, 1, 1, false);
			disc(cx, cz, 1, 1, 1, plain(dark));
			blob(cx, 3, cz, 0.9, 1.2, 0.9, mix(b("raw_copper_block"), b("raw_gold_block"), b("raw_iron_block")));
			c.set(cx, 5, cz, b("raw_gold_block"));

			for (int dx = -1; dx <= 1; dx += 2) {
				for (int dz = -1; dz <= 1; dz += 2) {
					c.set(cx + dx, 2, cz + dz, dx == dz ? p.light : AIR);
				}
			}
		}

		@Override
		void statue(int cx, int cz) {
			// A pick stuck in an anvil of stone.
			disc(cx, cz, 2, 1, 1, plain(dark));
			c.fill(cx - 1, 2, cz, cx + 1, 2, cz, b("deepslate_bricks"));
			c.fill(cx - 2, 3, cz, cx + 1, 3, cz, dark);
			c.set(cx + 2, 3, cz, p.stairs(Direction.WEST, true));
			c.fill(cx, 4, cz, cx, 9, cz, b("stripped_dark_oak_log"));
			c.fill(cx - 1, 9, cz, cx + 1, 9, cz, copper);
			c.set(cx, 10, cz, p.roofSlab());
			c.set(cx - 2, 8, cz, p.roofStairs(Direction.EAST));
			c.set(cx + 2, 8, cz, p.roofStairs(Direction.WEST));
			c.set(cx, 4, cz - 1, b("raw_gold_block"));
			c.set(cx + 1, 4, cz, p.light);
			c.set(cx, 2, cz - 1, p.stairs(Direction.NORTH, false));
		}

		@Override
		void cathedral() {
			HouseArt art = house(3);
			int south = 4;
			int north = depth - 4;
			hall(art, 3, south, width - 4, north, 11, 4, dark);
			Height vault = art.lid(2, south - 1, width - 3, north + 1, 11.5);

			for (int z : new int[] {south, north}) {
				for (int x = 3; x <= width - 4; x++) {
					for (int y = 12; y < Math.floor(vault.at(x, z)); y++) {
						c.set(x, y, z, p.wall);
					}
				}
			}

			drape(2, south - 1, width - 3, north + 1, vault, art.cover());

			// Ribs over the vault that end in piers.
			for (int z = south; z <= north; z += 4) {
				for (int x = 2; x <= width - 3; x++) {
					int y = (int) Math.ceil(vault.at(x, z));
					c.set(x, y - 1, z, dark);
					c.set(x, y, z, p.slab());
				}

				for (int side = -1; side <= 1; side += 2) {
					int x = side < 0 ? 2 : width - 3;
					c.footing(x, -1, z, p.plinth);
					c.fill(x, 0, z, x, 11, z, dark);
					c.footing(x + side, -1, z, p.plinth);
					c.fill(x + side, 0, z, x + side, 6, z, p.rampart);
					c.set(x + side, 7, z, p.stairs(side < 0 ? Direction.EAST : Direction.WEST, false));
				}
			}

			// The wheel of the world over the door, fire behind it.
			for (int dx = -4; dx <= 4; dx++) {
				for (int dy = -4; dy <= 4; dy++) {
					if (inside(dx, dy, 4)) {
						c.set(mid + dx, 13 + dy, south, GLOW);
						c.set(mid + dx, 13 + dy, south + 1, p.wall.main());
					}
				}
			}

			cog(mid, 13, south - 1, 4, copper, grate());
			c.set(mid, 13, south - 2, GOLD);
			archway(south, 5, copper);

			for (int side = -1; side <= 1; side += 2) {
				cog(mid + side * 6, 8, south - 1, 2, dark, grate());
				c.fill(mid + side * 4, 1, 2, mid + side * 4, 4, 2, p.post);
				c.footing(mid + side * 4, 0, 2, p.plinth);
				c.set(mid + side * 4, 5, 2, bulb());
			}

			// Furnaces of the gods: two stacks behind the altar.
			for (int side = -1; side <= 1; side += 2) {
				int cx = mid + side * 7;
				int cz = depth - 3;
				disc(cx, cz, 2, 0, 12, mix(b("deepslate_bricks"), b("cobbled_deepslate"), b("cracked_deepslate_bricks")));
				disc(cx, cz, 1.4, 13, 30 + side, mix(b("deepslate_bricks"), b("cracked_deepslate_bricks")));
				skirt(cx, cz, 1, 13, false);

				for (int y : new int[] {12, 20, 27}) {
					disc(cx, cz, y == 12 ? 2 : 1.4, y, y, plain(copper));
				}

				disc(cx, cz, 1, 31 + side, 31 + side, plain(FIRE));
				c.fill(cx, 2, cz - 2, cx, 3, cz - 2, GLOW);
				c.fill(cx, 2, cz - 3, cx, 3, cz - 3, b("iron_bars"));
			}

			// Lantern turret on the ridge.
			int cz = depth / 2;
			int ridge = (int) Math.ceil(vault.at(mid, cz));
			disc(mid, cz, 2, ridge - 1, ridge + 4, (x, y, z) -> c.set(x, y, z, edge(x - mid, z - cz, 2) ? y == ridge + 4 || y < ridge + 1 ? dark : grate() : GLOW));
			dome(mid, cz, 3, ridge + 5, 4, art.cover());
			c.fill(mid, ridge + 9, cz, mid, ridge + 10, cz, p.post);
			c.set(mid, ridge + 11, cz, GOLD);
			sanctuary(5, width - 6, south + 1, north - 5);
		}

		@Override
		void colossus() {
			// The iron smith: a furnace for a heart, a hammer in his hand.
			int cz = depth / 2;
			Skin plate = mix(copper, b("waxed_exposed_cut_copper"), copper, b("waxed_weathered_cut_copper"));
			Skin joint = plain(b("polished_basalt"));
			Skin iron = mix(dark, b("deepslate_tiles"), b("deepslate_bricks"));

			for (int side = -1; side <= 1; side += 2) {
				blob(mid + side * 2.6, 4.4, cz - 0.6, 1.7, 1, 2.4, iron);
				limb(mid + side * 2.6, 5, cz, mid + side * 2.4, 8, cz, 1.3, 1.5, plate);
				blob(mid + side * 2.3, 9, cz, 1.1, 0.8, 1.1, joint);
				limb(mid + side * 2.2, 10, cz, mid + side * 1.8, 12, cz, 1.5, 1.5, plate);
				blob(mid + side * 5, 19.5, cz, 2, 2, 2, plate);
			}

			blob(mid, 12.5, cz, 3, 1.2, 2.2, iron);
			blob(mid, 17, cz, 4, 4.3, 2.8, plate);

			// The furnace door.
			for (int dx = -2; dx <= 2; dx++) {
				for (int dy = -2; dy <= 2; dy++) {
					if (inside(dx, dy, 2)) {
						c.set(mid + dx, 16 + dy, cz - 3, edge(dx, dy, 2) ? dark : b("iron_bars"));

						if (!edge(dx, dy, 2)) {
							c.set(mid + dx, 16 + dy, cz - 2, GLOW);
						}
					}
				}
			}

			// Left arm hangs, right arm holds the hammer up.
			limb(mid - 5.4, 18, cz, mid - 5.6, 15, cz, 1, 1, joint);
			limb(mid - 5.6, 15, cz, mid - 5.6, 11, cz - 1, 1.5, 1.4, plate);
			blob(mid - 5.6, 9.6, cz - 1.4, 1.2, 1, 1.2, iron);
			limb(mid + 5.4, 19, cz, mid + 5.6, 17, cz - 2, 1, 1, joint);
			limb(mid + 5.6, 17, cz - 2, mid + 5.6, 20, cz - 4.6, 1.4, 1.3, plate);
			c.fill(mid + 5, 15, cz - 5, mid + 5, 27, cz - 5, b("stripped_dark_oak_log"));
			c.fill(mid + 3, 25, cz - 6, mid + 7, 28, cz - 4, iron(27));
			c.fill(mid + 3, 25, cz - 6, mid + 3, 28, cz - 4, copper);
			c.fill(mid + 7, 25, cz - 6, mid + 7, 28, cz - 4, copper);

			// Head like a helmet, with a visor of light and two exhausts.
			blob(mid, 23.5, cz, 2, 2, 2, iron);
			c.fill(mid - 1, 24, cz - 2, mid + 1, 24, cz - 2, bulb());
			c.fill(mid - 2, 22, cz - 2, mid + 2, 22, cz - 2, copper);
			c.fill(mid - 1, 20, cz - 3, mid + 1, 21, cz - 3, copper);
			c.fill(mid, 26, cz, mid, 27, cz, copper);
			c.set(mid, 28, cz, rod());

			for (int side = -1; side <= 1; side += 2) {
				c.fill(mid + side * 3, 20, cz + 2, mid + side * 3, 26, cz + 2, p.post);
				c.set(mid + side * 3, 27, cz + 2, FIRE);
			}

			// The anvil he works at.
			c.fill(mid + 4, 4, cz - 5, mid + 6, 5, cz - 5, iron(5));
			c.fill(mid + 3, 6, cz - 6, mid + 7, 6, cz - 4, dark);
		}

		private BlockMix iron(int y) {
			return new BlockMix(dark, b("deepslate_tiles"), b("deepslate_bricks"));
		}

		@Override
		void monument() {
			// The hammer that broke the enemy, still on the anvil.
			int cz = depth / 2;
			Skin iron = mix(dark, b("deepslate_tiles"), b("deepslate_bricks"));
			c.fill(1, 1, 1, width - 2, 1, depth - 2, p.plinth);

			for (int x = 1; x < width - 1; x++) {
				c.set(x, 1, 0, Math.abs(x - mid) < 3 ? p.stairs(Direction.NORTH, false) : AIR);
			}

			// Anvil: foot, waist, face and horn.
			for (int y = 2; y <= 8; y++) {
				int half = y == 2 ? 5 : y == 3 ? 4 : y < 6 ? 2 : 5;
				int deep = y == 2 ? 3 : y < 6 && y > 3 ? 1 : 2;

				for (int dx = -half; dx <= half; dx++) {
					for (int dz = -deep; dz <= deep; dz++) {
						iron.put(mid + dx, y, cz + dz);
					}
				}

				if (y >= 6) {
					limb(mid + 5, 7, cz, mid + 8, 7.5, cz, 1.2, 0.4, iron);
				}
			}

			c.fill(mid - 5, 8, cz - 2, mid + 5, 8, cz + 2, copper);

			// Glow of the blow.
			disc(mid - 1, cz, 2, 8, 8, plain(GLOW));
			c.fill(mid - 2, 8, cz - 1, mid, 8, cz + 1, b("magma_block"));

			// Hammer, leaning a little.
			c.fill(mid - 4, 9, cz - 2, mid + 2, 13, cz + 2, iron(1));

			for (int x : new int[] {mid - 4, mid + 2}) {
				c.fill(x, 9, cz - 2, x, 13, cz + 2, copper);
			}

			c.fill(mid - 1, 11, cz - 3, mid - 1, 11, cz + 3, GOLD);
			limb(mid - 1, 13, cz, mid + 2, 24, cz, 0.7, 0.6, plain(b("stripped_dark_oak_wood")));
			blob(mid + 2, 24.5, cz, 1, 0.7, 1, plain(copper));
			c.banner(mid, 5, cz - 2, Direction.SOUTH);

			for (int x : new int[] {2, width - 3}) {
				for (int z : new int[] {2, depth - 3}) {
					c.fill(x, 2, z, x, 4, z, p.post);
					c.set(x, 5, z, bulb());
					c.set(x, 6, z, p.roofSlab());
				}
			}
		}
	}
}
