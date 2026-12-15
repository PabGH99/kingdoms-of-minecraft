package net.kingdomsmod.world;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.build.Plot;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.work.BuildingType.Look;
import net.kingdomsmod.work.BuildingType.Shape;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import org.jspecify.annotations.Nullable;

/**
 * Anything the inhabitants build by order of their ruler, at any level. The front is the local south
 * (z = 0). Houses are drawn by {@link HouseArt}; the plain hall here is for peoples without a design of their own.
 */
public final class BuildingPiece extends KingdomPiece {
	private static final int STOREY = 4;
	private static final int TOWER_SIZE = 7;

	private final Look look;
	private final int level;

	private BuildingPiece(Plot plot, Look look, int level, Culture culture, Heraldry heraldry) {
		super(ModContent.BUILDING_PIECE, box(plot.x(), plot.y(), plot.z(), width(look), height(look, level), depth(look), Direction.from2DDataValue(plot.facing())),
				Direction.from2DDataValue(plot.facing()), culture, heraldry);
		this.look = look;
		this.level = level;
	}

	/** Pieces of this kind are never part of world generation, so nothing but the box is ever read back. */
	public BuildingPiece(CompoundTag tag) {
		super(ModContent.BUILDING_PIECE, tag);
		this.look = new Look(Shape.HALL, 9, 9, 1, false, List.of());
		this.level = 1;
	}

	public static KingdomPiece of(Plot plot, Look look, int level, Culture culture, Heraldry heraldry) {
		if (look.shape() == Shape.TOWER) {
			// A tower has its door at the back.
			Direction orientation = Direction.from2DDataValue(plot.facing()).getOpposite();
			return TowerPiece.onPlot(plot.x(), plot.y(), plot.z(), orientation, TOWER_SIZE, 8 + level * 4, culture, heraldry);
		}

		if (WonderPiece.isFor(look.shape())) {
			return new WonderPiece(plot, look, culture, heraldry);
		}

		return new BuildingPiece(plot, look, level, culture, heraldry);
	}

	public static int width(Look look) {
		return look.shape() == Shape.TOWER ? TOWER_SIZE : look.width();
	}

	public static int depth(Look look) {
		return look.shape() == Shape.TOWER ? TOWER_SIZE : look.depth();
	}

	private static int height(Look look, int level) {
		return switch (look.shape()) {
			case HALL -> (look.storeys() + level - 1) * STOREY + Math.max(HouseArt.ROOF, look.depth() / 2 + 3);
			case OUTPOST -> 18;
			case HARBOUR -> isGrand(look) ? 26 : 13;
			default -> 14;
		};
	}

	/** A harbour with a lighthouse. */
	private static boolean isGrand(Look look) {
		return look.shape() == Shape.HARBOUR && look.banners() && look.width() >= 19;
	}

	@Override
	protected void draw(Canvas c, Palette p) {
		switch (look.shape()) {
			case FARM -> farm(c, p);
			case MARKET -> market(c, p);
			case MINE -> mine(c, p);
			case STABLES -> stables(c, p);
			case YARD -> yard(c, p);
			case HARBOUR -> harbour(c, p);
			case OUTPOST -> outpost(c, p);
			default -> hall(c, p);
		}
	}

	private void ground(Canvas c, Palette p, BlockMix surface) {
		for (int x = 0; x < look.width(); x++) {
			for (int z = 0; z < look.depth(); z++) {
				c.set(x, 0, z, surface);
				c.footing(x, -1, z, p.plinth);
			}
		}

		c.clear(0, 1, 0, look.width() - 1, height(look, level) - 1, look.depth() - 1);
		c.steps(look.width() / 2, -1, -1, p);
	}

	// --- halls ----------------------------------------------------------------------------------

	private @Nullable CastleDesign design() {
		return CastleDesign.of(culture);
	}

	/** Roof in the manner of the people, eaves included. {@code y} is the height of the beams it lies on. */
	private void roof(Canvas c, Palette p, int x0, int z0, int x1, int z1, int y) {
		CastleDesign design = design();

		if (design == null) {
			c.fill(x0, y, z0, x1, y, z1, p.roofBlock);
			c.fill(x0 + 1, y + 1, z0 + 1, x1 - 1, y + 1, z1 - 1, p.roofSlab());
		} else {
			HouseArt.of(design, this, c, p, look.width(), look.depth()).roof(x0, z0, x1, z1, y);
		}
	}

	/** Beams between two posts, with braces in the corners. */
	private static void frame(Canvas c, Palette p, int x0, int x1, int z, int y) {
		c.fill(x0, y, z, x1, y, z, p.pillar(Direction.Axis.X));
		c.set(x0 + 1, y - 1, z, p.woodStairs(Direction.WEST, true));
		c.set(x1 - 1, y - 1, z, p.woodStairs(Direction.EAST, true));
	}

	/** Earth that people walk on every day: never the same twice. */
	private static BlockMix beaten() {
		return new BlockMix(Blocks.COARSE_DIRT.defaultBlockState(), Blocks.DIRT_PATH.defaultBlockState(), Blocks.PACKED_MUD.defaultBlockState(), Blocks.ROOTED_DIRT.defaultBlockState());
	}

	private void hall(Canvas c, Palette p) {
		CastleDesign design = design();

		if (design != null) {
			HouseArt.Trade trade = HouseArt.Trade.of(look.furnishing());
			HouseArt.of(design, this, c, p, new HouseArt.Plan(look.width(), look.depth(), look.storeys() + level - 1, look.width() / 2, true, look.banners(), trade, look.furnishing(), "")).draw();
			return;
		}

		int right = look.width() - 2;
		int back = look.depth() - 2;
		int storeys = look.storeys() + level - 1;
		int top = storeys * STOREY;
		int door = look.width() / 2;
		ground(c, p, p.road);
		c.fill(1, 0, 1, right, 0, back, p.floor);
		c.shell(1, 1, 1, right, top, back, p.wall);
		c.shell(1, 1, 1, right, 1, back, p.plinth);
		BlockState post = p.pillar(Direction.Axis.Y);

		for (int x : new int[] {1, right}) {
			for (int z : new int[] {1, back}) {
				c.fill(x, 1, z, x, top, z, post);
			}
		}

		for (int storey = 0; storey < storeys; storey++) {
			int floor = storey * STOREY;

			for (int x = 3; x <= right - 2; x += 2) {
				if (storey > 0 || Math.abs(x - door) > 1) {
					c.set(x, floor + 2, 1, p.glass);
				}

				c.set(x, floor + 3, back, p.glass);
			}

			for (int z = 3; z <= back - 2; z += 2) {
				c.set(1, floor + 2, z, p.glass);
				c.set(right, floor + 2, z, p.glass);
			}

			if (storey > 0) {
				c.fill(2, floor, 2, right - 1, floor, back - 1, p.floor);
				c.shell(1, floor, 1, right, floor, back, new BlockMix(p.trim));
			}

			furnish(c, floor, right, back);
			c.set(door, floor + 3, look.depth() / 2, p.hangingLight());
		}

		if (storeys > 1) {
			c.fill(right - 1, 1, 2, right - 1, (storeys - 1) * STOREY, 2, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
		}

		if (p.roof == Palette.Roof.FLAT) {
			flatRoof(c, p, right, back, top);
		} else {
			gableRoof(c, p, right, top);
		}

		// Something for the lamp of the top floor to hang from.
		c.fill(2, top, look.depth() / 2, right - 1, top, look.depth() / 2, p.pillar(Direction.Axis.X));
		c.door(door, 1, 1, p.door(), Direction.NORTH, DoorHingeSide.LEFT);

		if (look.banners()) {
			c.banner(door - 2, 3, 0, Direction.SOUTH);
			c.banner(door + 2, 3, 0, Direction.SOUTH);
		}
	}

	private void gableRoof(Canvas c, Palette p, int right, int top) {
		int ridge = look.depth() / 2;

		for (int s = 0; s <= ridge; s++) {
			for (int x = 0; x < look.width(); x++) {
				if (s == ridge) {
					c.set(x, top + s, ridge, p.roofSlab());
				} else {
					c.set(x, top + s, s, p.roofStairs(Direction.NORTH));
					c.set(x, top + s, look.depth() - 1 - s, p.roofStairs(Direction.SOUTH));
				}
			}

			for (int z = s + 1; s > 0 && z < look.depth() - 1 - s; z++) {
				c.set(1, top + s, z, p.wall);
				c.set(right, top + s, z, p.wall);
			}
		}
	}

	private void flatRoof(Canvas c, Palette p, int right, int back, int top) {
		c.fill(2, top, 2, right - 1, top, back - 1, p.roofBlock);

		for (int x = 1; x <= right; x++) {
			for (int z = 1; z <= back; z++) {
				if (x == 1 || x == right || z == 1 || z == back) {
					c.set(x, top + 1, z, p.trim);

					if ((x + z & 1) == 0) {
						c.set(x, top + 2, z, p.slab());
					}
				}
			}
		}
	}

	/** Along the back wall first, then down the sides. */
	private void furnish(Canvas c, int floor, int right, int back) {
		Iterator<BlockState> pieces = look.furnishing().iterator();
		List<int[]> sides = new ArrayList<>();

		for (int z = back - 4; z >= 3; z -= 2) {
			sides.add(new int[] {2, z});
			sides.add(new int[] {right - 1, z});
		}

		for (int x = 2; x < right && pieces.hasNext(); x++) {
			BlockState piece = pieces.next();

			if (piece.getBlock() instanceof BedBlock) {
				BlockState bed = piece.setValue(BedBlock.FACING, Direction.NORTH);
				c.set(x, floor + 1, back - 2, bed.setValue(BedBlock.PART, BedPart.FOOT));
				c.set(x, floor + 1, back - 1, bed.setValue(BedBlock.PART, BedPart.HEAD));
				x++;
			} else {
				c.set(x, floor + 1, back - 1, facing(piece, Direction.SOUTH));
			}
		}

		for (int[] spot : sides) {
			if (pieces.hasNext()) {
				c.set(spot[0], floor + 1, spot[1], facing(pieces.next(), spot[0] == 2 ? Direction.EAST : Direction.WEST));
			}
		}
	}

	private static BlockState facing(BlockState state, Direction direction) {
		return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.setValue(BlockStateProperties.HORIZONTAL_FACING, direction) : state;
	}

	// --- open places ----------------------------------------------------------------------------

	private void farm(Canvas c, Palette p) {
		int right = look.width() - 1;
		int back = look.depth() - 1;
		int path = look.width() / 2;
		ground(c, p, p.road);
		BlockState soil = Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, FarmlandBlock.MAX_MOISTURE);
		Block[] crops = {Blocks.WHEAT, level > 1 ? Blocks.CARROTS : Blocks.WHEAT, Blocks.WHEAT, level > 1 ? Blocks.POTATOES : Blocks.WHEAT};

		for (int x = 1; x < right; x++) {
			for (int z = 1; z < back; z++) {
				if (x == path) {
					continue;
				}

				// A ditch down the middle of either field.
				if (x == path / 2 || x == right - path / 2) {
					c.set(x, 0, z, Blocks.WATER.defaultBlockState());
					c.set(x, -1, z, p.plinth);
				} else {
					CropBlock crop = (CropBlock) crops[x * 4 / look.width()];
					c.set(x, 0, z, soil);
					c.set(x, 1, z, crop.getStateForAge((x * 3 + z * 5) % (crop.getMaxAge() + 1)));
				}
			}
		}

		for (int x = 0; x <= right; x++) {
			for (int z = 0; z <= back; z++) {
				if ((x == 0 || x == right || z == 0 || z == back) && !(x == path && z == 0)) {
					c.set(x, 0, z, p.plinth);
					c.set(x, 1, z, p.fence);
				}
			}
		}

		for (int x : new int[] {0, right}) {
			for (int z : new int[] {0, back}) {
				c.set(x, 2, z, p.light);
			}
		}

		c.set(path, 1, back - 1, Blocks.COMPOSTER.defaultBlockState());

		// Beds of flowers and bushes along the fence, so that it does not look like a chessboard.
		for (int x = 1; x < right; x++) {
			if (Math.abs(x - path) > 1 && CastleArt.roll(x, level, 7) < 40) {
				c.set(x, 0, 1, Blocks.GRASS_BLOCK.defaultBlockState());
				c.set(x, 1, 1, x % 3 == 0 ? Blocks.SUNFLOWER.defaultBlockState() : x % 3 == 1 ? Blocks.POPPY.defaultBlockState() : Blocks.FERN.defaultBlockState());

				if (x % 3 == 0) {
					c.set(x, 2, 1, Blocks.SUNFLOWER.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
				}
			}
		}

		// Scarecrow with a hat.
		int field = path / 2 + 1;
		c.set(field, 1, 3, p.fence);
		c.set(field, 2, 3, Blocks.HAY_BLOCK.defaultBlockState());
		c.set(field - 1, 2, 3, p.fence);
		c.set(field + 1, 2, 3, p.fence);
		c.set(field, 3, 3, facing(Blocks.CARVED_PUMPKIN.defaultBlockState(), Direction.SOUTH));

		if (level > 1) {
			// A lean-to for tools and hay.
			for (int x : new int[] {path - 2, path + 2}) {
				c.fill(x, 1, back - 3, x, 3, back - 3, p.fence);
				c.fill(x, 1, back - 1, x, 3, back - 1, p.fence);
			}

			c.fill(path - 2, 0, back - 3, path + 2, 0, back - 1, p.road);
			c.clear(path - 1, 1, back - 3, path + 1, 3, back - 2);
			c.set(path - 1, 1, back - 1, Blocks.HAY_BLOCK.defaultBlockState());
			c.set(path - 1, 2, back - 1, Blocks.HAY_BLOCK.defaultBlockState());
			c.set(path + 1, 1, back - 1, Blocks.HAY_BLOCK.defaultBlockState());
			roof(c, p, path - 3, back - 4, path + 3, back, 4);
		}
	}

	private void market(Canvas c, Palette p) {
		ground(c, p, p.road);
		TownArt.of(Objects.requireNonNullElse(design(), CastleDesign.ROYAL), this, c, p, look.width(), look.depth()).market(level);
	}

	private void mine(Canvas c, Palette p) {
		int right = look.width() - 1;
		int back = look.depth() - 1;
		int mid = look.width() / 2;
		ground(c, p, new BlockMix(Blocks.GRAVEL.defaultBlockState(), Blocks.COARSE_DIRT.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState()));
		BlockState post = p.pillar(Direction.Axis.Y);

		// The shaft itself is left to the imagination, under a grating.
		for (int x : new int[] {mid - 2, mid + 2}) {
			for (int z : new int[] {back - 5, back - 1}) {
				c.fill(x, 1, z, x, 5, z, post);
			}
		}

		for (int z : new int[] {back - 5, back - 1}) {
			frame(c, p, mid - 2, mid + 2, z, 6);
		}

		for (int z = back - 5; z <= back - 1; z += 4) {
			// Slanting props on both sides.
			for (int side = -1; side <= 1; side += 2) {
				c.fill(mid + side * 3, 1, z, mid + side * 3, 3, z, p.stripped);
				c.set(mid + side * 4, 1, z, p.stripped);
			}
		}

		roof(c, p, mid - 3, back - 6, mid + 3, back, 7);

		c.fill(mid, 6, back - 4, mid, 6, back - 2, p.pillar(Direction.Axis.Z));
		c.hangingLight(mid, 5, 3, back - 3, p);
		c.set(mid, 0, back - 3, Blocks.IRON_BARS.defaultBlockState());

		for (int z = 0; z < back - 3; z++) {
			c.set(mid, 1, z, Blocks.RAIL.defaultBlockState());
		}

		heap(c, 0, back - 3, Blocks.STONE);
		heap(c, right - 1, back - 3, level > 1 ? Blocks.IRON_ORE : Blocks.STONE);

		if (level > 1) {
			heap(c, 0, 2, Blocks.COAL_ORE);
			c.set(right, 1, 2, facing(Blocks.BLAST_FURNACE.defaultBlockState(), Direction.WEST));
		}
	}

	/** Rows of a harbour that stand on land. */
	static final int QUAY = 6;

	private void harbour(Canvas c, Palette p) {
		int right = look.width() - 1;
		int back = look.depth() - 1;
		int mid = look.width() / 2;
		BlockState pile = p.pillar(Direction.Axis.Y);
		c.clear(0, 1, 0, right, height(look, level) - 1, back);

		for (int x = 0; x <= right; x++) {
			for (int z = 0; z <= QUAY; z++) {
				c.set(x, 0, z, p.road);
				c.footing(x, -1, z, p.plinth);
			}
		}

		for (int z = QUAY + 1; z <= back; z++) {
			c.fill(mid - 1, 0, z, mid + 1, 0, z, p.floor);

			if ((z - QUAY) % 4 == 0 || z == back) {
				for (int x : new int[] {mid - 1, mid + 1}) {
					c.footing(x, -1, z, new BlockMix(pile));
					c.set(x, 1, z, p.fence);
				}

				c.set(z / 4 % 2 == 0 ? mid - 1 : mid + 1, 2, z, p.light);
			}
		}

		// The harbour master's shed, and goods waiting for the next ship.
		for (int x : new int[] {0, 3}) {
			for (int z : new int[] {2, 5}) {
				c.fill(x, 1, z, x, 2, z, pile);
			}
		}

		c.fill(0, 1, 3, 0, 2, 4, p.wall);
		roof(c, p, 0, 1, 4, 6, 3);
		c.set(1, 1, 4, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
		c.set(1, 1, 3, facing(Blocks.CARTOGRAPHY_TABLE.defaultBlockState(), Direction.EAST));
		c.hangingLight(2, 2, 2, 4, p);
		heapOfGoods(c, right - 1, QUAY - 2);

		// A crane, with its arm over the water.
		c.fill(right, 1, QUAY, right, 4, QUAY, pile);
		c.fill(right, 5, QUAY - 1, right, 5, Math.min(back, QUAY + 3), p.pillar(Direction.Axis.Z));
		c.fill(right, 3, QUAY + 3, right, 4, QUAY + 3, Blocks.IRON_CHAIN.defaultBlockState());

		if (isGrand(look)) {
			lighthouse(c, p, right - 6, 1);
		}

		if (level > 1 || isGrand(look)) {
			// A second landing on the other side, along the quay.
			for (int z = QUAY + 1; z <= back - 3; z++) {
				c.fill(0, 0, z, 1, 0, z, p.floor);

				if ((z - QUAY) % 4 == 0 || z == back - 3) {
					c.footing(0, -1, z, new BlockMix(pile));
					c.set(0, 1, z, p.fence);
				}
			}

			heapOfGoods(c, right - 1, 1);
		}

		c.banner(mid - 2, 2, 0, Direction.SOUTH);
		c.steps(mid, -1, -1, p);
	}

	private void lighthouse(Canvas c, Palette p, int x, int z) {
		int top = 15;
		c.shell(x, 1, z, x + 4, top, z + 4, p.rampart);
		c.shell(x, 1, z, x + 4, 1, z + 4, p.plinth);
		c.shell(x, top - 5, z, x + 4, top - 5, z + 4, new BlockMix(p.trim));
		c.fill(x, top, z, x + 4, top, z + 4, p.floor);
		c.fill(x + 3, 1, z + 3, x + 3, top, z + 3, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
		c.door(x + 2, 1, z, p.door(), Direction.NORTH, DoorHingeSide.LEFT);

		for (int y = 5; y < top - 1; y += 4) {
			c.set(x + 2, y, z, p.glass);
			c.set(x, y, z + 2, p.glass);
			c.set(x + 4, y, z + 2, p.glass);
		}

		for (int dx = 0; dx <= 4; dx++) {
			for (int dz = 0; dz <= 4; dz++) {
				boolean corner = (dx == 0 || dx == 4) && (dz == 0 || dz == 4);

				if (dx == 0 || dx == 4 || dz == 0 || dz == 4) {
					c.fill(x + dx, top + 1, z + dz, x + dx, corner ? top + 3 : top + 1, z + dz, p.fence);
				}
			}
		}

		c.fill(x + 2, top + 1, z + 1, x + 2, top + 2, z + 1, Blocks.SEA_LANTERN.defaultBlockState());
		c.fill(x + 1, top + 1, z + 2, x + 2, top + 2, z + 2, Blocks.SEA_LANTERN.defaultBlockState());
		roof(c, p, x - 1, z - 1, x + 5, z + 5, top + 4);
	}

	/** Out in the country: trunks in a ring, a platform to look out from, a tent and a fire. */
	private void outpost(Canvas c, Palette p) {
		int right = look.width() - 1;
		int back = look.depth() - 1;
		int mid = look.width() / 2;
		BlockState trunk = p.pillar(Direction.Axis.Y);
		ground(c, p, new BlockMix(Blocks.COARSE_DIRT.defaultBlockState()));

		for (int x = 0; x <= right; x++) {
			for (int z = 0; z <= back; z++) {
				if ((x == 0 || x == right || z == 0 || z == back) && !(z == 0 && Math.abs(x - mid) <= 1)) {
					// No two trunks are equally long.
					c.fill(x, 1, z, x, (x * 7 + z * 5) % 3 == 0 ? 4 : 3, z, trunk);
				}
			}
		}

		for (int x : new int[] {mid - 2, mid + 2}) {
			c.fill(x, 1, 0, x, 5, 0, trunk);
			c.banner(x, 4, -1, Direction.SOUTH);
		}

		c.fill(mid - 2, 5, 0, mid + 2, 5, 0, p.pillar(Direction.Axis.X));

		// The platform, in the corner at the back.
		for (int x : new int[] {right - 5, right - 1}) {
			for (int z : new int[] {back - 5, back - 1}) {
				c.fill(x, 1, z, x, 9, z, trunk);
			}
		}

		c.fill(right - 5, 6, back - 5, right - 1, 6, back - 1, p.floor);

		for (int i = 0; i <= 4; i++) {
			for (int[] at : new int[][] {{right - 5 + i, back - 5}, {right - 5 + i, back - 1}, {right - 5, back - 5 + i}, {right - 1, back - 5 + i}}) {
				if (i > 0 && i < 4) {
					c.set(at[0], 7, at[1], p.fence);
				}
			}
		}

		roof(c, p, right - 6, back - 6, right, back, 10);
		c.fill(right - 2, 1, back - 1, right - 2, 6, back - 1, trunk);
		c.fill(right - 2, 1, back - 2, right - 2, 6, back - 2, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
		c.set(right - 3, 9, back - 3, p.hangingLight());

		// A tent.
		for (int z = back - 5; z <= back - 2; z++) {
			c.set(1, 1, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
			c.set(2, 2, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
			c.set(3, 3, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
			c.set(4, 2, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
			c.set(5, 1, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
		}

		c.set(3, 1, back - 2, Blocks.HAY_BLOCK.defaultBlockState());
		c.set(3, 1, back - 3, Blocks.HAY_BLOCK.defaultBlockState());
		c.set(mid - 2, 1, 4, Blocks.CAMPFIRE.defaultBlockState());
		c.set(mid - 4, 1, 4, Blocks.SPRUCE_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
		heapOfGoods(c, right - 3, 2);
	}

	private static void heapOfGoods(Canvas c, int x, int z) {
		BlockState barrel = Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP);
		c.set(x, 1, z, barrel);
		c.set(x + 1, 1, z, Blocks.HAY_BLOCK.defaultBlockState());
		c.set(x, 1, z + 1, Blocks.SPRUCE_PLANKS.defaultBlockState());
		c.set(x, 2, z, barrel);
	}

	/** A row of stalls along the back, open toward a fenced paddock. */
	private void stables(Canvas c, Palette p) {
		int right = look.width() - 1;
		int back = look.depth() - 1;
		int mid = look.width() / 2;
		int front = back - 5;
		BlockState post = p.pillar(Direction.Axis.Y);
		ground(c, p, p.road);
		c.fill(1, 0, 1, right - 1, 0, back - 1, beaten());
		c.fill(1, 1, back - 1, right - 1, 3, back - 1, p.wall);
		c.fill(1, 1, front + 1, 1, 3, back - 1, p.wall);
		c.fill(right - 1, 1, front + 1, right - 1, 3, back - 1, p.wall);

		for (int x = 1; x < right; x += 3) {
			c.fill(x, 1, front, x, 3, front, post);

			if (x > 1 && x < right - 1) {
				c.fill(x, 1, front + 1, x, 1, back - 2, p.fence);
			}
		}

		c.fill(right - 1, 1, front, right - 1, 3, front, post);

		for (int x = 2, stall = 0; x < right - 2; x += 3, stall++) {
			c.set(x, 1, back - 2, Blocks.HAY_BLOCK.defaultBlockState());
			c.set(x + 1, 1, back - 2, stall % 2 == 0 ? Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON, 3) : Blocks.COMPOSTER.defaultBlockState());

			if (stall % 2 == 0) {
				c.set(x, 3, front + 2, p.hangingLight());
			}
		}

		if (design() != null) {
			c.fill(1, 4, front, right - 1, 4, front, p.pillar(Direction.Axis.X));
			c.fill(1, 4, back - 1, right - 1, 4, back - 1, p.wall);
			c.fill(1, 4, front + 1, 1, 4, back - 1, p.wall);
			c.fill(right - 1, 4, front + 1, right - 1, 4, back - 1, p.wall);
			c.fill(2, 4, front + 1, right - 2, 4, back - 2, p.planks);

			for (int x = 1; x + 3 < right; x += 3) {
				c.set(x + 1, 3, front, p.woodStairs(Direction.WEST, true));
				c.set(x + 2, 3, front, p.woodStairs(Direction.EAST, true));
			}

			roof(c, p, 0, front - 1, right, back, 4);
		} else if (p.roof == Palette.Roof.FLAT) {
			c.fill(0, 4, front - 1, right, 4, back, p.roofBlock);
		} else {
			c.fill(1, 4, front, right - 1, 4, back - 1, p.roofBlock);

			for (int x = 0; x <= right; x++) {
				for (int s = 0; s < 3; s++) {
					c.set(x, 4 + s, front - 1 + s, p.roofStairs(Direction.NORTH));
					c.set(x, 4 + s, back - s, p.roofStairs(Direction.SOUTH));
				}

				c.set(x, 6, front + 2, p.roofBlock);
			}

			for (int x : new int[] {1, right - 1}) {
				c.fill(x, 5, front + 1, x, 5, back - 2, p.wall);
			}
		}

		// The paddock, with a way in at the front.
		for (int z = 0; z < front; z++) {
			c.set(0, 1, z, p.fence);
			c.set(right, 1, z, p.fence);
		}

		for (int x = 0; x <= right; x++) {
			if (Math.abs(x - mid) > 1) {
				c.set(x, 1, 0, p.fence);
			}
		}

		c.set(0, 1, front, p.fence);
		c.set(right, 1, front, p.fence);
		c.set(mid - 2, 2, 0, p.light);
		c.set(mid + 2, 2, 0, p.light);

		if (level > 1) {
			c.fill(1, 1, 1, 2, 1, 2, Blocks.HAY_BLOCK.defaultBlockState());
			c.set(1, 2, 1, Blocks.HAY_BLOCK.defaultBlockState());
			c.set(right - 1, 1, 1, facing(Blocks.ANVIL.defaultBlockState(), Direction.WEST));
			c.set(right - 1, 1, 2, Blocks.SMITHING_TABLE.defaultBlockState());
		}
	}

	/** Beaten earth, straw dummies on one side and targets for archers at the far end. */
	private void yard(Canvas c, Palette p) {
		int right = look.width() - 1;
		int back = look.depth() - 1;
		int mid = look.width() / 2;
		ground(c, p, p.plinth);
		c.fill(1, 0, 1, right - 1, 0, back - 1, beaten());

		for (int x = 0; x <= right; x++) {
			for (int z = 0; z <= back; z++) {
				if ((x == 0 || x == right || z == 0 || z == back) && !(z == 0 && Math.abs(x - mid) < 2)) {
					c.set(x, 1, z, p.fence);
				}
			}
		}

		// Gateposts in the colours of the realm.
		for (int side : new int[] {-2, 2}) {
			c.fill(mid + side, 1, 0, mid + side, 3, 0, p.pillar(Direction.Axis.Y));
			c.set(mid + side, 4, 0, Blocks.WOOL.pick(side < 0 ? heraldry.field() : heraldry.charge()).defaultBlockState());
			c.set(mid + side, 5, 0, p.light);
		}

		// The sergeant stays dry.
		for (int x : new int[] {1, 5}) {
			for (int z : new int[] {back - 4, back - 1}) {
				c.fill(x, 1, z, x, 3, z, p.fence);
			}
		}

		c.set(3, 1, back - 1, facing(Blocks.CHEST.defaultBlockState(), Direction.SOUTH));
		c.set(2, 1, back - 1, p.woodStairs(Direction.NORTH, false));
		roof(c, p, 0, back - 5, 6, back, 4);

		for (int x = Math.max(mid + 1, 7); x < right; x += 2) {
			c.set(x, 1, back - 1, Blocks.HAY_BLOCK.defaultBlockState());
			c.set(x, 2, back - 1, Blocks.TARGET.defaultBlockState());
		}

		for (int z = 3; z < back - 5; z += level > 1 ? 2 : 4) {
			dummy(c, p, 2, z);

			if (level > 1) {
				dummy(c, p, 5, z);
			}
		}

		if (level > 1) {
			c.set(right - 1, 1, 2, facing(Blocks.GRINDSTONE.defaultBlockState(), Direction.WEST));
			c.set(right - 1, 1, 4, Blocks.SMITHING_TABLE.defaultBlockState());
			c.set(right - 1, 1, 5, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
		}
	}

	private void dummy(Canvas c, Palette p, int x, int z) {
		c.set(x, 1, z, p.fence);
		c.set(x, 2, z, Blocks.HAY_BLOCK.defaultBlockState());
		c.set(x, 3, z, facing(Blocks.CARVED_PUMPKIN.defaultBlockState(), Direction.EAST));
	}

	private void heap(Canvas c, int x, int z, Block rock) {
		c.fill(x, 1, z, x + 1, 1, z + 2, rock.defaultBlockState());
		c.fill(x, 2, z + 1, x + 1, 2, z + 2, rock.defaultBlockState());
	}
}
