package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** How each people builds its houses. */
final class HouseStyles {
	private HouseStyles() {
	}

	private static BlockState block(String name) {
		return Palette.block(name).defaultBlockState();
	}

	private static BlockState paint(HouseArt art) {
		return Blocks.CONCRETE.pick(art.heraldry.field()).defaultBlockState();
	}

	/** Stone below, plaster between dark beams above, an overhanging upper floor and a steep slate roof. */
	static final class Royal extends HouseArt {
		Royal(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, Plan plan) {
			super(piece, canvas, palette, plan);
		}

		@Override
		void skin(int x, int y, int z, Direction out) {
			Direction.Axis along = out.getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z;
			int bay = bay(x, z, out);

			if (y <= (storeys > 1 && grand ? 3 : 1)) {
				c.set(x, y, z, p.rampart);
			} else if (y % STOREY == 0) {
				c.set(x, y, z, beam(along));
			} else if (bay % 3 == 0) {
				c.set(x, y, z, post());
			} else {
				c.set(x, y, z, block(luck(x, y, z) < 12 ? "smooth_sandstone" : "white_terracotta"));
			}
		}

		@Override
		Height lid(int x0, int z0, int x1, int z1, double eave) {
			double half = half(x0, z0, x1, z1);
			return saddle(x0, z0, x1, z1, x1 - x0 <= z1 - z0, eave, Math.min(11, half * 1.5));
		}

		@Override
		Cover cover() {
			return tiles(block("cracked_deepslate_tiles"), block("deepslate_bricks"));
		}

		@Override
		void window(int x, int y, int z, Direction out) {
			super.window(x, y, z, out);
			dress(x, y, z, out, width > 8 && luck(x, y, z) < 60, luck(z, y, x) < 60);
		}

		@Override
		void porch() {
			awning(p.fence, 3, p.roofStairs(Direction.EAST), p.roofBlock, p.roofStairs(Direction.WEST));
			c.set(door, 4, 0, p.roofSlab());
			c.set(door + 1, 2, 0, p.fence);
		}

		@Override
		void ornaments() {
			boolean front = width <= depth;

			if (front) {
				// A window under the gable, and the beam that carries the ridge.
				int ridge = above(mid, 1);
				c.set(mid, Math.min(top + 2, ridge - 3), 1, p.glass);
				c.set(mid, ridge - 2, 0, p.woodStairs(Direction.NORTH, true));
			} else if (width > 10) {
				dormer(Math.max(3, mid - 3));
				dormer(Math.min(right - 2, mid + 3));
			}

			if (storeys > 1) {
				// The upper floor leans out on brackets.
				for (int x = 1; x <= right; x++) {
					if (Math.abs(x - door) > 1) {
						c.set(x, STOREY, 0, p.woodStairs(Direction.NORTH, true));
					}
				}
			}

			int z = Math.max(3, back - 3);
			int side = fate(1) < 50 ? -1 : 1;
			chimney(side, z, (front ? above(1, z) : above(mid, depth / 2)) + (front ? (int) half(0, 0, width - 1, 0 + depth - 1) : 0) + 1, p.rampart);
			hedge(35, leaves(1, 1), Blocks.FERN.defaultBlockState(), Blocks.OXEYE_DAISY.defaultBlockState(), Blocks.POPPY.defaultBlockState());
		}

		private void dormer(int x) {
			int y = top + 2;

			for (int z = 1; z <= 3; z++) {
				c.fill(x, y, z, x, y + 1, z, z == 1 ? p.glass : p.planks);
				c.fill(x - 1, y, z, x - 1, y, z, p.planks);
				c.fill(x + 1, y, z, x + 1, y, z, p.planks);
				c.set(x - 1, y + 1, z, p.roofStairs(Direction.EAST));
				c.set(x + 1, y + 1, z, p.roofStairs(Direction.WEST));
				c.set(x, y + 2, z, p.roofSlab());
			}
		}
	}

	/** Long log house under a roof that nearly reaches the ground, with turf and crossed gable beams. */
	static final class Nordic extends HouseArt {
		Nordic(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, Plan plan) {
			super(piece, canvas, palette, plan);
		}

		@Override
		void skin(int x, int y, int z, Direction out) {
			Direction.Axis along = out.getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z;

			if (y <= 1) {
				c.set(x, y, z, p.rampart);
			} else if (y > top) {
				// Boards in the gable.
				c.set(x, y, z, (x & 1) == 0 ? p.planks : p.stripped.trySetValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.Y));
			} else {
				c.set(x, y, z, y % STOREY == 0 ? p.trim.trySetValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, along) : p.pillar(along));
			}
		}

		@Override
		Height lid(int x0, int z0, int x1, int z1, double eave) {
			double half = half(x0, z0, x1, z1);
			return saddle(x0, z0, x1, z1, true, eave - 0.5, Math.min(12, (x1 - x0) / 2.0 * (half > 5 ? 1.5 : 1.9)));
		}

		@Override
		Cover cover() {
			return tiles(Blocks.MOSS_BLOCK.defaultBlockState(), p.planks);
		}

		@Override
		void window(int x, int y, int z, Direction out) {
			c.set(x, y + 1, z, p.glass);
			c.set(x + stepX(out), y + 1, z + stepZ(out), AIR);

			if (out.getAxis() == Direction.Axis.Z) {
				dress(x, y + 1, z, out, false, false);
				c.set(x - 1, y + 1, z + stepZ(out), p.shutter(out));
				c.set(x + 1, y + 1, z + stepZ(out), p.shutter(out));
			}
		}

		@Override
		void porch() {
			for (int side = -1; side <= 1; side += 2) {
				c.footing(door + side * 2, 0, 0, p.plinth);
				c.fill(door + side * 2, 1, 0, door + side * 2, 3, 0, p.stripped);
			}

			for (int x = door - 2; x <= door + 2; x++) {
				c.set(x, 4, 0, x == door ? p.roofBlock : p.roofStairs(x < door ? Direction.EAST : Direction.WEST));
			}

			c.set(door, 5, 0, p.roofSlab());
			c.set(door + 1, 3, 0, p.hangingLight());
		}

		@Override
		void ornaments() {
			int ridge = above(mid, 0);

			for (int z : new int[] {0, depth - 1}) {
				// Beams that cross above the ridge, like horns.
				c.set(mid, ridge - 1, z, p.trim);
				c.set(mid - 1, ridge, z, p.fence);
				c.set(mid + 1, ridge, z, p.fence);
				c.set(mid, ridge, z, p.woodSlab());
				c.set(mid - 1, ridge - 1, z, p.trim);
				c.set(mid + 1, ridge - 1, z, p.trim);

				for (int side = -1; side <= 1; side += 2) {
					c.set(mid + side, ridge - 2, z, p.planks);
				}
			}

			c.set(mid, top + 2, 1, p.glass);

			if (top + 2 < ridge - 4) {
				c.banner(mid, top + 4, 0, Direction.SOUTH);
			}

			// Smoke from the hearth, right through the roof.
			int hearth = Math.max(3, back - 2);
			c.fill(mid, ridge - 3, hearth, mid, ridge, hearth, p.rampart);
			c.set(mid, ridge + 1, hearth, Blocks.CAMPFIRE.defaultBlockState());

			// Firewood under the eaves.
			for (int z = 2; z < back; z++) {
				if (isFree(0, z) && luck(0, 2, z) < 55) {
					c.set(0, 1, z, p.pillar(Direction.Axis.X));

					if (luck(0, 4, z) < 40) {
						c.set(0, 2, z, p.pillar(Direction.Axis.X));
					}
				}
			}

			hedge(18, Blocks.FERN.defaultBlockState(), block("sweet_berry_bush"), foliage(Blocks.SPRUCE_LEAVES));
		}
	}

	/** Smooth walls, beams that stick out, roof terraces with awnings, domes where people gather. */
	static final class Desert extends HouseArt {
		Desert(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, Plan plan) {
			super(piece, canvas, palette, plan);
		}

		private boolean domed() {
			return grand || trade == Trade.HEAL || trade == Trade.LEARN || trade == Trade.BATH || fate(2) < 60;
		}

		@Override
		int cut() {
			return width > 8 && depth > 8 ? 2 : 1;
		}

		@Override
		BlockState post() {
			return block("smooth_sandstone");
		}

		@Override
		BlockState soil() {
			return Blocks.SAND.defaultBlockState();
		}

		private BlockState tile(int x, int z) {
			return (x + z & 1) == 0 ? p.floorInlay : block("orange_terracotta");
		}

		@Override
		void skin(int x, int y, int z, Direction out) {
			if (y <= 1) {
				c.set(x, y, z, p.plinth);
			} else if (y == top && (grand || fate(3) < 50)) {
				c.set(x, y, z, tile(x, z));
			} else {
				c.set(x, y, z, p.wall);
			}
		}

		@Override
		Height lid(int x0, int z0, int x1, int z1, double eave) {
			return (x, z) -> x < x0 || z < z0 || x > x1 || z > z1 ? Double.NaN : eave + 0.5;
		}

		@Override
		Cover cover() {
			return new Cover(new BlockMix(p.roofBlock), Palette.block("waxed_oxidized_cut_copper_stairs"), Palette.block("waxed_oxidized_cut_copper_slab"));
		}

		@Override
		void roof(int x0, int z0, int x1, int z1, int y) {
			// A floor with a rounded parapet; teeth at the corners.
			for (int x = x0 + 1; x < x1; x++) {
				for (int z = z0 + 1; z < z1; z++) {
					boolean rim = x == x0 + 1 || x == x1 - 1 || z == z0 + 1 || z == z1 - 1;
					int corner = Math.min(x - x0 - 1, x1 - 1 - x) + Math.min(z - z0 - 1, z1 - 1 - z);

					if (corner < cut()) {
						continue;
					}

					c.set(x, y, z, rim ? p.wall.main() : p.floor);

					if (rim) {
						c.set(x, y + 1, z, corner <= cut() + 1 ? p.wall.main() : p.slab());

						if (corner == cut()) {
							c.set(x, y + 2, z, p.slab());
						}
					}
				}
			}

			if (x1 - x0 < 4 || z1 - z0 < 4) {
				return;
			}

			// Ends of the palm trunks that carry it.
			for (int x = x0 + 2; x < x1 - 1; x += 2) {
				c.set(x, y, z0, p.fence);
				c.set(x, y, z1, p.fence);
			}
		}

		@Override
		void window(int x, int y, int z, Direction out) {
			super.window(x, y, z, out);
			int ox = x + stepX(out);
			int oz = z + stepZ(out);

			if (luck(x, y, z) < 45) {
				// Striped cloth against the sun.
				c.set(ox, y + 2, oz, Palette.block("smooth_sandstone_slab").defaultBlockState());
				c.set(ox, y + 1, oz, p.shutter(out));
			} else {
				c.set(ox, y - 1, oz, p.stairs(out.getOpposite(), true));
			}
		}

		@Override
		void porch() {
			// Arch of tiles around the door.
			for (int side = -1; side <= 1; side += 2) {
				c.fill(door + side, 1, 1, door + side, 3, 1, tile(door + side, 1));
				c.set(door + side, 3, 0, p.stairs(side < 0 ? Direction.WEST : Direction.EAST, true));
				c.fill(door + side, 1, 0, door + side, 2, 0, p.post);
				c.footing(door + side, 0, 0, p.plinth);
			}

			c.set(door, 3, 1, p.floorInlay);
			c.set(door, 3, 0, p.slab().setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
			c.set(door - 1, 4, 0, p.light);
		}

		@Override
		void ornaments() {
			int radius = Math.min(6, (Math.min(width, depth) - 3) / 2);

			if (domed() && radius >= 2) {
				int cx = mid;
				int cz = depth / 2;

				for (int dx = -radius; dx <= radius; dx++) {
					for (int dz = -radius; dz <= radius; dz++) {
						if (edge(dx, dz, radius)) {
							c.set(cx + dx, top + 1, cz + dz, tile(dx, dz));
							c.set(cx + dx, top + 2, cz + dz, dx == 0 || dz == 0 ? p.glass : p.wall.main());
						}
					}
				}

				dome(cx, cz, radius, top + 3, radius + 1, cover());
				c.fill(cx, top + 3 + radius, cz, cx, top + 5 + radius, cz, p.post);
				c.set(cx, top + 6 + radius, cz, rod());
			} else {
				// People sleep up here when it is hot.
				int x0 = 2;
				int z0 = back - 3;

				for (int x : new int[] {x0, x0 + 2}) {
					for (int z : new int[] {z0, z0 + 2}) {
						c.fill(x, top + 1, z, x, top + 2 + (z == z0 ? 0 : 1), z, p.fence);
					}
				}

				for (int x = x0 - 1; x <= x0 + 3; x++) {
					Block wool = Blocks.WOOL.pick((x & 1) == 0 ? heraldry.field() : net.minecraft.world.item.DyeColor.WHITE);
					c.set(x, top + 3, z0, wool.defaultBlockState());
					c.set(x, top + 3, z0 - 1, AIR);
					c.set(x, top + 4, z0 + 1, wool.defaultBlockState());
					c.set(x, top + 4, z0 + 2, wool.defaultBlockState());
				}

				c.set(x0 + 1, top + 1, z0 + 1, Blocks.HAY_BLOCK.defaultBlockState());
				c.set(right - 1, top + 1, 3, Blocks.DECORATED_POT.defaultBlockState());
			}

			if (!domed() && width > 8 && (fate(4) < 70 || trade == Trade.FORGE)) {
				windCatcher();
			}

			// Mud walls are thick at the foot.
			for (int x = 0; x < width; x++) {
				for (int z = 0; z < depth; z++) {
					Direction in = within(x + 1, z) ? Direction.EAST : within(x - 1, z) ? Direction.WEST : within(x, z + 1) ? Direction.NORTH : within(x, z - 1) ? Direction.SOUTH : null;

					if (in != null && isFree(x, z) && Math.abs(x - door) + z > 2 && luck(x, 1, z) < 80) {
						c.footing(x, 0, z, p.plinth);
						c.set(x, 1, z, p.stairs(in, false));
					}
				}
			}

			hedge(16, Blocks.DEAD_BUSH.defaultBlockState(), Blocks.DECORATED_POT.defaultBlockState(), Blocks.CACTUS.defaultBlockState());
		}

		/** Tower that catches the wind and leads it down into the rooms. */
		private void windCatcher() {
			int x = fate(5) < 50 ? 3 : right - 2;
			int z = back - 2;

			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					boolean corner = dx != 0 && dz != 0;

					for (int y = top + 1; y <= top + 5; y++) {
						if (dx != 0 || dz != 0) {
							c.set(x + dx, y, z + dz, y > top + 2 && y < top + 5 && !corner ? p.fence : y == top + 5 ? p.trim : p.wall.main());
						}
					}

					c.set(x + dx, top + 6, z + dz, dx == 0 && dz == 0 ? p.trim : p.slab());
				}
			}
		}
	}

	/** White walls, blue-green hipped roofs, balconies with flowers. */
	static final class Maritime extends HouseArt {
		Maritime(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, Plan plan) {
			super(piece, canvas, palette, plan);
		}

		@Override
		int cut() {
			return width > 8 && depth > 8 ? 1 : 0;
		}

		@Override
		BlockState post() {
			return p.wall.main();
		}

		@Override
		void skin(int x, int y, int z, Direction out) {
			if (y <= 1) {
				c.set(x, y, z, p.plinth);
			} else if (y % STOREY == 0 && y < top) {
				c.set(x, y, z, p.trim);
			} else {
				c.set(x, y, z, p.wall);
			}
		}

		@Override
		Height lid(int x0, int z0, int x1, int z1, double eave) {
			return mound(x0, z0, x1, z1, eave, Math.min(9, half(x0, z0, x1, z1) * 1.25), 6, 0.85);
		}

		@Override
		Cover cover() {
			return tiles(block("prismarine_bricks"));
		}

		@Override
		void window(int x, int y, int z, Direction out) {
			super.window(x, y, z, out);
			c.set(x + stepX(out), y - 1, z + stepZ(out), p.woodStairs(out.getOpposite(), true));

			if (luck(x, y, z) < 75) {
				c.set(x + stepX(out), y, z + stepZ(out), leaves(x, z));
			}
		}

		@Override
		void porch() {
			if (storeys > 1) {
				balcony(Math.max(1, door - 3), Math.min(right, door + 3));
				return;
			}

			// Two arches of sea stone.
			for (int side = -1; side <= 1; side += 2) {
				c.footing(door + side, 0, 0, p.plinth);
				c.fill(door + side, 1, 0, door + side, 2, 0, p.post);
				c.set(door + side, 3, 0, p.stairs(side < 0 ? Direction.WEST : Direction.EAST, true));
			}

			c.set(door, 3, 0, p.roofSlab().setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
		}

		private void balcony(int from, int to) {
			for (int x = from; x <= to; x++) {
				boolean post = x == from || x == to;
				c.set(x, STOREY, 0, p.woodSlabTop());
				c.set(x, STOREY + 1, 0, (x - from) % 3 == 1 ? leaves(x, 0) : p.fence);

				if (post) {
					c.footing(x, 0, 0, p.plinth);
					c.fill(x, 1, 0, x, STOREY - 1, 0, p.pillar(Direction.Axis.Y));
					c.set(x, STOREY + 2, 0, p.light);
				}
			}
		}

		@Override
		void ornaments() {
			int cz = depth / 2;
			int peak = above(mid, cz);

			if (grand || trade == Trade.LEARN) {
				// Little lantern house on top, visible from the ships.
				c.fill(mid - 1, peak - 2, cz - 1, mid + 1, peak - 1, cz + 1, p.wall.main());

				for (int dx = -1; dx <= 1; dx += 2) {
					for (int dz = -1; dz <= 1; dz += 2) {
						c.fill(mid + dx, peak, cz + dz, mid + dx, peak + 1, cz + dz, p.fence);
					}
				}

				c.set(mid, peak, cz, block("sea_lantern"));
				c.set(mid, peak + 1, cz, block("sea_lantern"));
				c.fill(mid - 1, peak + 2, cz - 1, mid + 1, peak + 2, cz + 1, p.roofSlab());
				c.set(mid, peak + 2, cz, p.roofBlock);
				c.set(mid, peak + 3, cz, rod());
			} else {
				c.set(mid, peak - 1, cz, p.roofBlock);
				c.set(mid, peak, cz, p.post);
				chimney(fate(1) < 50 ? -1 : 1, Math.max(3, back - 3), top + 3, p.wall);
			}

			hedge(45, leaves(1, 1), leaves(2, 5), Blocks.BLUE_ORCHID.defaultBlockState(), Blocks.CORNFLOWER.defaultBlockState());
		}
	}

	/** Mud between mangrove posts, under a tall hat that leans to one side. */
	static final class Swamp extends HouseArt {
		Swamp(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, Plan plan) {
			super(piece, canvas, palette, plan);
		}

		@Override
		void skin(int x, int y, int z, Direction out) {
			if (y <= 1) {
				c.set(x, y, z, p.rampart);
			} else if (y >= top - 1 || y % STOREY == 0) {
				c.set(x, y, z, p.planks);
			} else {
				c.set(x, y, z, luck(x, y, z) < 12 ? block("muddy_mangrove_roots") : p.wall.at(x, y, z, 0.4));
			}
		}

		@Override
		Height lid(int x0, int z0, int x1, int z1, double eave) {
			double half = half(x0, z0, x1, z1);
			double tip = (x0 + x1) / 2.0 + (fate(1) < 50 ? -0.45 : 0.45) * half;
			double far = (z0 + z1) / 2.0 + (fate(2) < 50 ? -0.2 : 0.3) * half;
			double high = Math.min(12, half * 1.9);
			return (x, z) -> {
				if (x < x0 || z < z0 || x > x1 || z > z1) {
					return Double.NaN;
				}

				double dx = x < tip ? (tip - x) / (tip - x0 + 0.7) : (x - tip) / (x1 + 0.7 - tip);
				double dz = z < far ? (far - z) / (far - z0 + 0.7) : (z - far) / (z1 + 0.7 - far);
				double t = 1 - Math.pow(Math.pow(dx, 4) + Math.pow(dz, 4), 0.25);
				return t < -0.14 ? Double.NaN : eave - 0.5 + high * (0.45 * Math.max(0, t) + 0.55 * t * t);
			};
		}

		@Override
		Cover cover() {
			return tiles(Blocks.MOSS_BLOCK.defaultBlockState(), p.roofBlock, p.stripped);
		}

		@Override
		void window(int x, int y, int z, Direction out) {
			c.set(x, y, z, p.glass);

			if (luck(x, y, z) < 50) {
				c.set(x + stepX(out), y, z + stepZ(out), p.shutter(out));
			}

			c.set(x + stepX(out), y - 1, z + stepZ(out), p.woodStairs(out.getOpposite(), true));
		}

		@Override
		void porch() {
			// Posts of unequal length, boards nailed across.
			c.footing(door - 1, 0, 0, p.plinth);
			c.footing(door + 1, 0, 0, p.plinth);
			c.fill(door - 1, 1, 0, door - 1, 3, 0, p.fence);
			c.fill(door + 1, 1, 0, door + 1, 2, 0, p.fence);
			c.set(door - 1, 3, 0, p.roofStairs(Direction.EAST));
			c.set(door, 3, 0, p.roofSlab());
			c.set(door + 1, 3, 0, p.roofSlab());
			c.set(door - 2, 3, 0, p.fence);
			c.set(door - 2, 2, 0, p.hangingLight());
		}

		@Override
		void ornaments() {
			for (int x = 0; x < width; x++) {
				for (int z = 0; z < depth; z++) {
					if (!within(x, z) && !isPath(x, z) && luck(x, 6, z) < 35) {
						int y = above(x, z) - 2;

						if (y > 2 && y < top + 2 && c.covers(x, z)) {
							c.set(x, y, z, Blocks.HANGING_ROOTS.defaultBlockState());
						}
					}
				}
			}

			// A crooked stovepipe.
			int z = Math.max(3, back - 3);
			int side = fate(1) < 50 ? 1 : -1;
			int x = side < 0 ? 0 : width - 1;
			c.footing(x, 0, z, p.plinth);
			c.fill(x, 1, z, x, top + 2, z, p.wall);
			c.fill(x, top + 2, z - 1, x, top + 5, z - 1, p.wall);
			c.set(x, top + 6, z - 1, Blocks.CAMPFIRE.defaultBlockState());
			hedge(45, Blocks.FERN.defaultBlockState(), Blocks.BROWN_MUSHROOM.defaultBlockState(), Blocks.RED_MUSHROOM.defaultBlockState(), foliage(Blocks.MANGROVE_LEAVES), Blocks.MOSS_CARPET.defaultBlockState());
		}

		@Override
		BlockState soil() {
			return Blocks.MOSS_BLOCK.defaultBlockState();
		}
	}

	/** Bamboo walls on a mossy foot, a wide thatched roof with a painted crest. */
	static final class Tropical extends HouseArt {
		Tropical(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, Plan plan) {
			super(piece, canvas, palette, plan);
		}

		@Override
		void skin(int x, int y, int z, Direction out) {
			if (y <= 1 || grand && y <= 3) {
				c.set(x, y, z, p.rampart);
			} else if (y == top && bay(x, z, out) % 2 == 0) {
				c.set(x, y, z, paint(this));
			} else if (bay(x, z, out) % 3 == 0) {
				c.set(x, y, z, p.stripped);
			} else {
				c.set(x, y, z, p.wall);
			}
		}

		@Override
		Height lid(int x0, int z0, int x1, int z1, double eave) {
			double half = half(x0, z0, x1, z1);
			double high = Math.min(11, half * 1.7);
			Height heap = mound(x0, z0, x1, z1, 0, 1, 5, 1);
			// Hangs low over the walls and shoots up in the middle.
			return (x, z) -> {
				double t = heap.at(x, z);
				return eave - 0.5 + high * (0.35 * t + 0.65 * Math.pow(t, 1.7));
			};
		}

		@Override
		Cover cover() {
			return new Cover(new BlockMix(block("bamboo_mosaic"), block("bamboo_planks")), Palette.block("bamboo_mosaic_stairs"), Palette.block("bamboo_mosaic_slab"));
		}

		@Override
		void window(int x, int y, int z, Direction out) {
			c.set(x, y, z, p.fence);
			c.set(x, y + 1, z, p.fence);
			c.set(x + stepX(out), y - 1, z + stepZ(out), p.woodStairs(out.getOpposite(), true));

			if (luck(x, y, z) < 50) {
				c.set(x + stepX(out), y, z + stepZ(out), foliage(Blocks.JUNGLE_LEAVES));
			}
		}

		@Override
		void porch() {
			for (int side = -1; side <= 1; side += 2) {
				c.footing(door + side, 0, 0, p.plinth);
				c.fill(door + side, 1, 0, door + side, 3, 0, p.fence);
			}

			c.set(door + 2, 1, 0, p.post);
			c.set(door + 2, 2, 0, p.light);
		}

		@Override
		void ornaments() {
			// Poles that carry the eaves.
			for (int x = 0; x < width; x += width - 1) {
				for (int z = 0; z < depth; z += depth - 1) {
					int px = Math.clamp(x, 1, right);

					if (!isPath(px, z)) {
						c.footing(px, 0, z, p.plinth);
						c.fill(px, 1, z, px, above(px, z) - 2, z, p.fence);
					}
				}
			}

			// A comb on the ridge.
			int cz = depth / 2;
			int peak = above(mid, cz);

			c.fill(mid, peak - 2, cz, mid, peak, cz, paint(this));
			c.set(mid - 1, peak, cz, p.woodStairs(Direction.EAST, true));
			c.set(mid + 1, peak, cz, p.woodStairs(Direction.WEST, true));
			c.set(mid, peak + 1, cz, p.post);

			if (grand) {
				c.fill(mid, peak + 2, cz, mid, peak + 3, cz, p.post);
			}

			hedge(50, Blocks.FERN.defaultBlockState(), foliage(Blocks.JUNGLE_LEAVES), Blocks.MELON.defaultBlockState(), foliage(Blocks.JUNGLE_LEAVES), Blocks.SHORT_GRASS.defaultBlockState());
		}
	}

	/** Half house, half hill: trunks at the corners, a round roof of moss, and a tree that grows out of it. */
	static final class Sylvan extends HouseArt {
		private static final BlockState LIVING = Blocks.OAK_WOOD.defaultBlockState();

		Sylvan(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, Plan plan) {
			super(piece, canvas, palette, plan);
		}

		@Override
		int cut() {
			return 1;
		}

		@Override
		void skin(int x, int y, int z, Direction out) {
			int bay = bay(x, z, out);

			if (y <= 1) {
				c.set(x, y, z, p.rampart);
			} else if (bay <= 1 || y % STOREY == 0 && y < top) {
				c.set(x, y, z, LIVING);
			} else if (luck(x, y, z) < 14) {
				c.set(x, y, z, Blocks.MOSS_BLOCK.defaultBlockState());
			} else {
				c.set(x, y, z, p.wall);
			}
		}

		@Override
		Height lid(int x0, int z0, int x1, int z1, double eave) {
			return mound(x0, z0, x1, z1, eave - 0.5, Math.min(9, half(x0, z0, x1, z1) * 1.15 + 1), 2.8, 0.62);
		}

		@Override
		Cover cover() {
			return new Cover(new BlockMix(Blocks.MOSS_BLOCK.defaultBlockState(), p.roofBlock), Palette.block("mossy_cobblestone_stairs"), Palette.block("mossy_cobblestone_slab"));
		}

		@Override
		void roof(int x0, int z0, int x1, int z1, int y) {
			super.roof(x0, z0, x1, z1, y);
			Height lid = lid(x0, z0, x1, z1, y + 0.5);

			// Everything that has settled on it.
			for (int x = x0; x <= x1; x++) {
				for (int z = z0; z <= z1; z++) {
					double here = lid.at(x, z);

					if (!Double.isNaN(here) && luck(x, 12, z) < 85) {
						int roll = luck(x, 13, z);
						c.set(x, (int) Math.floor(here), z, foliage(roll < 15 ? Blocks.FLOWERING_AZALEA_LEAVES : roll < 45 ? Blocks.AZALEA_LEAVES : Blocks.OAK_LEAVES));
					}
				}
			}
		}

		@Override
		void window(int x, int y, int z, Direction out) {
			super.window(x, y, z, out);
			dress(x, y, z, out, false, luck(x, y, z) < 65);
		}

		@Override
		void porch() {
			// Two roots that have grown into an arch.
			for (int side = -1; side <= 1; side += 2) {
				c.footing(door + side, 0, 0, p.plinth);
				c.fill(door + side, 1, 0, door + side, 3, 0, LIVING);
			}

			c.set(door, 3, 0, LIVING);
			c.set(door, 4, 0, leaves(door, 0));
			c.set(door - 1, 4, 0, leaves(door - 1, 1));
			c.set(door + 2, 3, 0, p.fence);
			c.set(door + 2, 2, 0, p.hangingLight());
		}

		@Override
		void ornaments() {
			// Trunks in the hollows of the corners.
			for (int x : new int[] {1, right}) {
				for (int z : new int[] {1, back}) {
					c.footing(x, 0, z, p.plinth);
					c.fill(x, 0, z, x, top, z, LIVING);
				}
			}

			int x = fate(1) < 50 ? 1 : right;
			int high = top + 4 + fate(2) % 3;
			c.fill(x, top, back, x, high, back, LIVING);
			crownOfLeaves(Math.clamp(x, 2, right - 1), high + 1, back - 1, width > 10 ? 4 : 3, 2.6, Blocks.OAK_LEAVES, Blocks.OAK_LEAVES, Blocks.AZALEA_LEAVES);
			hedge(55, Blocks.FERN.defaultBlockState(), leaves(1, 1), Blocks.LILY_OF_THE_VALLEY.defaultBlockState(), Blocks.MOSS_CARPET.defaultBlockState());
		}
	}

	/** Round hut of mud with painted bands, under a straw hat. */
	static final class Tribal extends HouseArt {
		Tribal(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, Plan plan) {
			super(piece, canvas, palette, plan);
		}

		@Override
		int cut() {
			return width > 8 && depth > 8 ? 2 : 1;
		}

		@Override
		void skin(int x, int y, int z, Direction out) {
			if (y == STOREY - 1 || y == top) {
				// Teeth of colour around the whole hut.
				c.set(x, y, z, (x + z & 1) == 0 ? paint(this) : y == top ? p.floorInlay : block("white_terracotta"));
			} else {
				c.set(x, y, z, y <= 1 ? p.plinth : p.wall);
			}
		}

		@Override
		Height lid(int x0, int z0, int x1, int z1, double eave) {
			double high = Math.min(12, half(x0, z0, x1, z1) * 1.7);
			Height heap = mound(x0, z0, x1, z1, 0, 1, 2.6, 1);
			return (x, z) -> {
				double t = heap.at(x, z);
				return eave - 0.5 + high * (0.7 * t + 0.3 * t * t);
			};
		}

		@Override
		Cover cover() {
			return new Cover(new BlockMix(Blocks.HAY_BLOCK.defaultBlockState(), block("bamboo_mosaic")), Palette.block("bamboo_mosaic_stairs"), Palette.block("bamboo_mosaic_slab"));
		}

		@Override
		void window(int x, int y, int z, Direction out) {
			c.set(x, y, z, p.fence);
		}

		@Override
		void porch() {
			BlockState bone = Blocks.BONE_BLOCK.defaultBlockState();

			for (int side = -1; side <= 1; side += 2) {
				c.footing(door + side, 0, 0, p.plinth);
				c.fill(door + side, 1, 0, door + side, 2, 0, grand ? bone : p.stripped);
				c.set(door + side, 3, 0, grand ? bone : p.fence);
			}

			c.set(door, 3, 0, p.stripped.trySetValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.X));
		}

		@Override
		void ornaments() {
			int cz = depth / 2;
			int peak = above(mid, cz);
			c.set(mid, peak - 1, cz, Blocks.HAY_BLOCK.defaultBlockState());
			c.fill(mid, peak, cz, mid, peak + 1, cz, p.fence);
			c.set(mid, peak + 2, cz, grand ? Blocks.BONE_BLOCK.defaultBlockState() : p.light);

			// Stakes that hold the hat down.
			for (int x = 1; x <= right; x += Math.max(1, right - 1)) {
				for (int z = 1; z <= back; z += Math.max(1, back - 1)) {
					c.footing(x, 0, z, p.plinth);
					c.fill(x, 1, z, x, Math.max(1, above2(x, z) - 2), z, p.fence);
				}
			}

			hedge(22, Blocks.DECORATED_POT.defaultBlockState(), Blocks.SHORT_GRASS.defaultBlockState(), Blocks.DEAD_BUSH.defaultBlockState(), foliage(Blocks.ACACIA_LEAVES));
		}

		/** The hat may not reach the corners of the plot. */
		private int above2(int x, int z) {
			double here = lid(0, 0, width - 1, depth - 1, top + 0.5).at(x, z);
			return Double.isNaN(here) ? 3 : (int) Math.ceil(here);
		}
	}

	/** Heavy masonry under a barrel vault of copper, with pipes and smoking flues. */
	static final class Mining extends HouseArt {
		Mining(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, Plan plan) {
			super(piece, canvas, palette, plan);
		}

		private static BlockState grate() {
			return block("waxed_copper_grate");
		}

		@Override
		int cut() {
			return width > 8 && depth > 8 ? 1 : 0;
		}

		@Override
		void skin(int x, int y, int z, Direction out) {
			if (y <= 1) {
				c.set(x, y, z, p.plinth);
			} else if (y % STOREY == 0 && y <= top) {
				c.set(x, y, z, p.roofBlock);
			} else if (bay(x, z, out) % 3 == 0) {
				c.set(x, y, z, block("polished_deepslate"));
			} else {
				c.set(x, y, z, p.wall);
			}
		}

		@Override
		Height lid(int x0, int z0, int x1, int z1, double eave) {
			boolean alongZ = x1 - x0 <= z1 - z0;
			double half = (alongZ ? x1 - x0 : z1 - z0) / 2.0 + 0.6;
			double middle = alongZ ? (x0 + x1) / 2.0 : (z0 + z1) / 2.0;
			double high = Math.min(10, half * 1.2);
			return (x, z) -> {
				if (x < x0 || z < z0 || x > x1 || z > z1) {
					return Double.NaN;
				}

				double far = Math.abs((alongZ ? x : z) - middle) / half;
				return eave + high * Math.pow(Math.max(0, 1 - far * far), 0.55);
			};
		}

		@Override
		Cover cover() {
			return tiles(block("waxed_exposed_cut_copper"), p.roofBlock);
		}

		@Override
		void window(int x, int y, int z, Direction out) {
			super.window(x, y, z, out);
			c.set(x + stepX(out), y - 1, z + stepZ(out), p.stairs(out.getOpposite(), true));
		}

		@Override
		void porch() {
			for (int side = -1; side <= 1; side += 2) {
				c.footing(door + side, 0, 0, p.plinth);
				c.fill(door + side, 1, 0, door + side, 2, 0, p.post);
				c.set(door + side, 3, 0, p.roofStairs(side < 0 ? Direction.EAST : Direction.WEST));
			}

			c.set(door, 3, 0, p.roofBlock);
			c.set(door, 4, 0, p.light);
		}

		@Override
		void ornaments() {
			boolean front = width <= depth;

			if (front) {
				// Round window full of light, like the mouth of a furnace.
				int y = top + 2;

				for (int dx = -1; dx <= 1; dx++) {
					for (int dy = 0; dy <= 2; dy++) {
						if (y + dy < above(mid + dx, 1) - 1 && (dx == 0 || dy == 1)) {
							c.set(mid + dx, y + dy, 1, grate());
							c.set(mid + dx, y + dy, 2, GLOW);
						}
					}
				}
			}

			// Dark edges at both ends of the vault.
			for (int k = 0; k < (front ? depth : width); k += (front ? depth : width) - 1) {
				for (int s = 0; s < (front ? width : depth); s++) {
					int x = front ? s : k;
					int z = front ? k : s;
					c.set(x, above(x, z) - 1, z, block("polished_deepslate"));
				}
			}

			// Flues, two where something is smelted.
			int z = Math.max(3, back - 2);
			int tall = top + (int) half(0, 0, width - 1, depth - 1) + 3;
			chimney(1, z, tall, p.rampart);

			if (trade == Trade.FORGE || grand) {
				chimney(-1, z, tall - 1, p.rampart);
			}

			// A pipe from the flue to the front.
			for (int along = 2; along < z - 1; along++) {
				c.set(width - 1, STOREY, along, block("waxed_cut_copper"));
			}

			c.fill(width - 1, 1, 2, width - 1, STOREY, 2, along(width - 1, 2) ? p.post : AIR);
			hedge(14, block("cobbled_deepslate_slab"), block("raw_copper_block"), block("cobbled_deepslate_slab"));
		}

		private boolean along(int x, int z) {
			c.footing(x, 0, z, p.plinth);
			return true;
		}

		@Override
		BlockState soil() {
			return Blocks.GRAVEL.defaultBlockState();
		}
	}
}
