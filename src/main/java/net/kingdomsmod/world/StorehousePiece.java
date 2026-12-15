package net.kingdomsmod.world;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.realm.Storehouse;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Resource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** An open barn with a bay for every kind of goods. The open side is the local south (z = 0). */
public final class StorehousePiece extends KingdomPiece {
	static final int WIDTH = 13;
	static final int DEPTH = 9;
	private static final int HEIGHT = 17;
	private static final int TOP = 4;

	public StorehousePiece(int minX, int minY, int minZ, Direction orientation, Culture culture, Heraldry heraldry) {
		super(ModContent.STOREHOUSE_PIECE, box(minX, minY, minZ, WIDTH, HEIGHT, DEPTH, orientation), orientation, culture, heraldry);
	}

	public StorehousePiece(CompoundTag tag) {
		super(ModContent.STOREHOUSE_PIECE, tag);
	}

	public Storehouse storehouse() {
		Map<Resource, List<BlockPos>> slots = new EnumMap<>(Resource.class);
		slots.put(Resource.FOOD, bay(5, 7, 5, 6, 2));
		slots.put(Resource.WOOD, bay(2, 3, 5, 6, 3));
		slots.put(Resource.STONE, bay(9, 10, 5, 6, 3));
		slots.put(Resource.IRON, bay(9, 10, 2, 3, 3));
		slots.put(Resource.TOOLS, bay(2, 3, 2, 3, 3));
		return new Storehouse(worldPos(6, 1, 3), slots);
	}

	/** Positions of a pile, filled from the back and from the bottom. */
	private List<BlockPos> bay(int x0, int x1, int z0, int z1, int height) {
		List<BlockPos> slots = new ArrayList<>();

		for (int y = 1; y <= height; y++) {
			for (int z = z1; z >= z0; z--) {
				for (int x = x0; x <= x1; x++) {
					slots.add(worldPos(x, y, z));
				}
			}
		}

		return slots;
	}

	@Override
	protected void draw(Canvas c, Palette p) {
		for (int x = 0; x < WIDTH; x++) {
			for (int z = 0; z < DEPTH; z++) {
				boolean inside = x >= 1 && x <= 11 && z >= 1 && z <= 7;

				if (inside) {
					c.set(x, 0, z, p.floor);
				} else {
					c.set(x, 0, z, p.road);
				}

				c.footing(x, -1, z, p.plinth);
			}
		}

		c.clear(0, 1, 0, WIDTH - 1, HEIGHT - 1, DEPTH - 1);
		c.steps(WIDTH / 2, -1, -1, p);
		BlockState post = p.pillar(Direction.Axis.Y);

		// Back, sides and the two short stretches of wall beside the opening.
		c.fill(1, 1, 7, 11, TOP, 7, p.wall);
		c.fill(1, 1, 1, 1, TOP, 7, p.wall);
		c.fill(11, 1, 1, 11, TOP, 7, p.wall);
		c.fill(1, 1, 1, 4, TOP, 1, p.wall);
		c.fill(8, 1, 1, 11, TOP, 1, p.wall);
		c.fill(1, 1, 1, 4, 1, 1, p.plinth);
		c.fill(8, 1, 1, 11, 1, 1, p.plinth);
		c.fill(1, 1, 7, 11, 1, 7, p.plinth);

		for (int x : new int[] {1, 4, 8, 11}) {
			c.fill(x, 1, 1, x, TOP, 1, post);
			c.fill(x, 1, 7, x, TOP, 7, post);
		}

		c.fill(5, TOP, 1, 7, TOP, 1, p.pillar(Direction.Axis.X));

		for (int x : new int[] {1, 11}) {
			c.set(x, 3, 4, p.glass);
		}

		CastleDesign design = CastleDesign.of(culture);

		if (design != null) {
			// Everything people carry in and out should be seen from the street.
			HouseArt art = HouseArt.of(design, this, c, p, WIDTH, DEPTH);
			c.fill(2, TOP, 2, 10, TOP, 6, p.planks);
			art.gables();
			art.roof(0, 0, WIDTH - 1, DEPTH - 1, TOP);

			for (int x : new int[] {0, 12}) {
				c.set(x, 1, 2, Blocks.HAY_BLOCK.defaultBlockState());
				c.set(x, 1, 5, p.planks);
				c.set(x, 2, 5, Blocks.DECORATED_POT.defaultBlockState());
			}

			c.set(5, 3, 1, p.woodStairs(Direction.WEST, true));
			c.set(7, 3, 1, p.woodStairs(Direction.EAST, true));
		}

		// Roof with the ridge along the front.
		for (int s = 0; s <= 4 && design == null; s++) {
			int y = TOP + s;

			for (int x = 0; x < WIDTH; x++) {
				if (s == 4) {
					c.set(x, y, 4, p.roofSlab());
				} else {
					c.set(x, y, s, p.roofStairs(Direction.NORTH));
					c.set(x, y, 8 - s, p.roofStairs(Direction.SOUTH));
				}
			}

			if (s > 0 && s < 4) {
				for (int z = s + 1; z <= 7 - s; z++) {
					c.set(1, y, z, p.wall);
					c.set(11, y, z, p.wall);
				}
			}
		}

		c.fill(2, TOP, 4, 10, TOP, 4, p.pillar(Direction.Axis.X));
		c.set(4, TOP - 1, 4, p.hangingLight());
		c.set(8, TOP - 1, 4, p.hangingLight());
		c.banner(3, 3, 0, Direction.SOUTH);
		c.banner(9, 3, 0, Direction.SOUTH);
		c.set(6, 1, 3, ModContent.WAREHOUSE.defaultBlockState());
	}
}
