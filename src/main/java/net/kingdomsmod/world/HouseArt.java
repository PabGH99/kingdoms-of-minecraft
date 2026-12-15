package net.kingdomsmod.world;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;

/**
 * Houses of every kind, from a cottage to the imperial library. This class keeps the rooms: floors, the
 * door, the ladder, the furniture. Walls, roofs and everything outside are up to the peoples in {@link HouseStyles}.
 *
 * <p>The walls stand one block inside the plot; eaves, flower boxes and the like fill the row around them.
 */
abstract class HouseArt extends CastleKit {
	static final int STOREY = 4;
	/** What a roof may rise above the walls, with everything on top of it. */
	static final int ROOF = 16;

	/** What goes on inside, as far as one can tell from the street. */
	enum Trade {
		HOME,
		FORGE,
		STORE,
		LEARN,
		BATH,
		HEAL,
		GUARD;

		/** Judged by the furniture, so that buildings of add-ons get the right look by themselves. */
		static Trade of(List<BlockState> furnishing) {
			if (has(furnishing, "blast_furnace") || has(furnishing, "anvil")) {
				return FORGE;
			} else if (has(furnishing, "target")) {
				return GUARD;
			} else if (has(furnishing, "brewing_stand") && !has(furnishing, "bookshelf", 3)) {
				return HEAL;
			} else if (has(furnishing, "cauldron", 4)) {
				return BATH;
			} else if (has(furnishing, "bookshelf", 3)) {
				return LEARN;
			} else if (has(furnishing, "goods", 3)) {
				return STORE;
			}

			return HOME;
		}

		private static boolean has(List<BlockState> furnishing, String name) {
			return has(furnishing, name, 1);
		}

		private static boolean has(List<BlockState> furnishing, String name, int times) {
			return furnishing.stream().filter(state -> state.typeHolder().unwrapKey().orElseThrow().identifier().getPath().equals(name)).count() >= times;
		}
	}

	/**
	 * @param door     column of the door
	 * @param garden   whether the row around the house belongs to it
	 * @param banners  whether the colours of the realm fly by the door
	 * @param loot     loot table of the chests, or nothing
	 */
	record Plan(int width, int depth, int storeys, int door, boolean garden, boolean banners, Trade trade, List<BlockState> furnishing, String loot) {
	}

	final Plan plan;
	final int right;
	final int back;
	final int storeys;
	/** Height of the ceiling of the topmost room. */
	final int top;
	final int door;
	final Trade trade;
	/** Places where something matters: guildhalls, palaces of learning. */
	final boolean grand;
	private final int saltX;
	private final int saltZ;

	HouseArt(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, Plan plan) {
		super(piece, canvas, palette, new CastleDesign.Frame(plan.width, plan.depth, 8, 1, 1, plan.depth - 2, 4, 0, 0), 0);
		this.plan = plan;
		this.right = plan.width - 2;
		this.back = plan.depth - 2;
		this.storeys = plan.storeys;
		this.top = plan.storeys * STOREY;
		this.door = Math.clamp(plan.door, Math.max(2, 1 + cut()), Math.min(right - 1, right - cut()));
		this.trade = plan.trade;
		this.grand = plan.banners || plan.width * plan.depth > 180;
		this.saltX = piece.getBoundingBox().minX() * 7;
		this.saltZ = piece.getBoundingBox().minZ() * 13;
	}

	static HouseArt of(CastleDesign design, KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, Plan plan) {
		return switch (design) {
			case ROYAL -> new HouseStyles.Royal(piece, canvas, palette, plan);
			case NORDIC -> new HouseStyles.Nordic(piece, canvas, palette, plan);
			case DESERT -> new HouseStyles.Desert(piece, canvas, palette, plan);
			case MARITIME -> new HouseStyles.Maritime(piece, canvas, palette, plan);
			case SWAMP -> new HouseStyles.Swamp(piece, canvas, palette, plan);
			case TROPICAL -> new HouseStyles.Tropical(piece, canvas, palette, plan);
			case SYLVAN -> new HouseStyles.Sylvan(piece, canvas, palette, plan);
			case TRIBAL -> new HouseStyles.Tribal(piece, canvas, palette, plan);
			case MINING -> new HouseStyles.Mining(piece, canvas, palette, plan);
		};
	}

	/** For places without rooms that only need a roof here and there. */
	static HouseArt of(CastleDesign design, KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int width, int depth) {
		return of(design, piece, canvas, palette, new Plan(width, depth, 1, width / 2, true, false, Trade.HOME, List.of(), ""));
	}

	final int luck(int x, int y, int z) {
		return roll(x + saltX, y, z + saltZ);
	}

	/** Luck of the house as a whole. */
	final int fate(int question) {
		return luck(question * 31, question, 5);
	}

	// --- what the peoples decide ----------------------------------------------------------------

	/** How many cells are missing at every corner of the house. */
	int cut() {
		return 0;
	}

	abstract void skin(int x, int y, int z, Direction out);

	BlockState post() {
		return p.pillar(Direction.Axis.Y);
	}

	/** Beams that carry the next floor. */
	BlockState beam(Direction.Axis axis) {
		return p.pillar(axis);
	}

	/** Surface of the roof over a rectangle of ground that includes the eaves. */
	abstract Height lid(int x0, int z0, int x1, int z1, double eave);

	abstract Cover cover();

	/** Roof over any rectangle, eaves included. {@code y} is the height of the topmost row of wall. */
	void roof(int x0, int z0, int x1, int z1, int y) {
		Height lid = lid(x0, z0, x1, z1, y + 0.5);
		drape(x0, z0, x1, z1, lid, cover());
	}

	/** Two or three blocks of glass, and whatever is put around them outside. */
	void window(int x, int y, int z, Direction out) {
		c.fill(x, y, z, x, y + 1, z, p.glass);
	}

	/** In front of the door. */
	abstract void porch();

	/** Everything else: chimneys, balconies, plants. Called last. */
	void ornaments() {
	}

	// --- geometry -------------------------------------------------------------------------------

	static int stepX(Direction out) {
		return out == Direction.EAST ? 1 : out == Direction.WEST ? -1 : 0;
	}

	/** Local north is the high z side. */
	static int stepZ(Direction out) {
		return out == Direction.NORTH ? 1 : out == Direction.SOUTH ? -1 : 0;
	}

	/** Whether a cell belongs to the house, walls included. */
	final boolean within(int x, int z) {
		if (x < 1 || z < 1 || x > right || z > back) {
			return false;
		}

		return Math.min(x - 1, right - x) + Math.min(z - 1, back - z) >= cut();
	}

	final boolean isWall(int x, int z) {
		return within(x, z) && !(within(x + 1, z) && within(x - 1, z) && within(x, z + 1) && within(x, z - 1));
	}

	final boolean isRoom(int x, int z) {
		return within(x, z) && !isWall(x, z);
	}

	private Direction outward(int x, int z) {
		return !within(x, z - 1) ? Direction.SOUTH : !within(x, z + 1) ? Direction.NORTH : !within(x - 1, z) ? Direction.WEST : Direction.EAST;
	}

	/** Distance along a wall from its nearer end. */
	final int bay(int x, int z, Direction out) {
		return out.getAxis() == Direction.Axis.Z ? Math.min(x - 1, right - x) : Math.min(z - 1, back - z);
	}

	/** Whether a cell lies right in front of the door. */
	final boolean isPath(int x, int z) {
		return z <= 0 && Math.abs(x - door) <= 1;
	}

	// --- building -------------------------------------------------------------------------------

	@Override
	final void draw() {
		ground();

		for (int x = 1; x <= right; x++) {
			for (int z = 1; z <= back; z++) {
				if (!within(x, z) || !c.covers(x, z)) {
					continue;
				}

				c.footing(x, -1, z, p.plinth);

				if (!isWall(x, z)) {
					c.set(x, 0, z, p.floor);

					for (int y = 1; y <= top; y++) {
						c.set(x, y, z, y % STOREY == 0 ? p.planks : AIR);
					}

					continue;
				}

				Direction out = outward(x, z);
				boolean corner = bay(x, z, out) == 0 || cut() > 0 && bay(x, z, out) < cut();
				c.set(x, 0, z, p.plinth);

				for (int y = 1; y <= top; y++) {
					if (corner && cut() == 0) {
						c.set(x, y, z, post());
					} else {
						skin(x, y, z, out);
					}
				}
			}
		}

		gables();
		openings();

		for (int storey = 0; storey < storeys; storey++) {
			furnish(storey * STOREY);
			c.set(mid, storey * STOREY + 3, depth / 2, p.hangingLight());
		}

		if (storeys > 1) {
			boolean west = door > mid;
			ladder(west ? 2 : right - 1, 1, (storeys - 1) * STOREY, ladderRow(), west ? Direction.EAST : Direction.WEST);
		}

		roof(0, 0, width - 1, depth - 1, top);
		c.door(door, 1, 1, p.door(), Direction.NORTH, DoorHingeSide.LEFT);
		porch();
		ornaments();
		wares();

		if (plan.banners) {
			c.banner(door - 2, 3, 0, Direction.SOUTH);
			c.banner(door + 2, 3, 0, Direction.SOUTH);
		}

		// Whatever the porch looks like, the way in stays free.
		c.clear(door, 1, 0, door, 2, 0);
	}

	private int ladderRow() {
		return cut() > 1 ? 3 : 2;
	}

	/** Walls that go on up to the roof. */
	final void gables() {
		Height lid = lid(0, 0, width - 1, depth - 1, top + 0.5);

		for (int x = 1; x <= right; x++) {
			for (int z = 1; z <= back; z++) {
				if (isWall(x, z) && c.covers(x, z)) {
					int until = (int) Math.floor(lid.at(x, z)) - 1;

					for (int y = top + 1; y <= until; y++) {
						skin(x, y, z, outward(x, z));
					}
				}
			}
		}
	}

	private void ground() {
		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				boolean outside = !within(x, z);

				if (plan.garden) {
					c.clear(x, 1, z, x, top + ROOF - 1, z);

					if (outside) {
						c.footing(x, -1, z, p.plinth);
						c.set(x, 0, z, z == 0 ? p.road.at(x, 0, z, 0.5) : soil());
					}
				} else {
					// Between the houses of a village the ground is nobody's, but hills in the windows will not do.
					c.clear(x, outside ? STOREY : 1, z, x, top + ROOF - 1, z);

					if (outside) {
						for (int y = 1; y < STOREY; y++) {
							if (BuildingSite.isNatural(c.level.getBlockState(piece.worldPos(x, y, z)))) {
								c.set(x, y, z, AIR);
							}
						}
					}
				}
			}
		}

		c.set(door, 0, 0, p.road);
		c.footing(door, -1, 0, p.plinth);
		c.steps(door, -1, -1, p);
	}

	BlockState soil() {
		return Blocks.GRASS_BLOCK.defaultBlockState();
	}

	/** Whether something can grow or stand on a cell of the outermost row. */
	final boolean isFree(int x, int z) {
		if (within(x, z) || x < 0 || z < 0 || x >= width || z >= depth || isPath(x, z) || !c.covers(x, z)) {
			return false;
		}

		return plan.garden || BuildingSite.isNatural(c.level.getBlockState(piece.worldPos(x, 0, z))) && c.level.getBlockState(piece.worldPos(x, 1, z)).canBeReplaced();
	}

	private void openings() {
		for (int storey = 0; storey < storeys; storey++) {
			int y = storey * STOREY + 2;

			for (int x = 3; x <= right - 2; x++) {
				if (bay(x, 1, Direction.SOUTH) % 3 == 2) {
					if (storey > 0 || Math.abs(x - door) > 1) {
						window(x, y, 1, Direction.SOUTH);
					}

					window(x, y, back, Direction.NORTH);
				}
			}

			for (int z = 3; z <= back - 2; z++) {
				if (bay(1, z, Direction.WEST) % 3 == 2) {
					// A ladder cannot lean on a window.
					boolean ladder = storeys > 1 && z == ladderRow();

					if (!ladder || door <= mid) {
						window(1, y, z, Direction.WEST);
					}

					if (!ladder || door > mid) {
						window(right, y, z, Direction.EAST);
					}
				}
			}
		}
	}

	/** Along the back wall first, then down the sides. */
	private void furnish(int floor) {
		Iterator<BlockState> pieces = plan.furnishing.iterator();
		List<int[]> sides = new ArrayList<>();

		for (int z = back - 4; z > ladderRow(); z -= 2) {
			sides.add(new int[] {2, z});
			sides.add(new int[] {right - 1, z});
		}

		for (int x = 2; x < right && pieces.hasNext(); x++) {
			if (!isRoom(x, back - 1)) {
				continue;
			}

			BlockState piece = pieces.next();

			if (piece.getBlock() instanceof BedBlock) {
				BlockState bed = piece.setValue(BedBlock.FACING, Direction.NORTH);
				c.set(x, floor + 1, back - 2, bed.setValue(BedBlock.PART, BedPart.FOOT));
				c.set(x, floor + 1, back - 1, bed.setValue(BedBlock.PART, BedPart.HEAD));
				// Room to get out of bed, if there is any to spare.
				x += right > 6 ? 1 : 0;
			} else {
				put(piece, x, floor + 1, back - 1, Direction.SOUTH);
			}
		}

		for (int[] spot : sides) {
			if (pieces.hasNext() && isRoom(spot[0], spot[1])) {
				put(pieces.next(), spot[0], floor + 1, spot[1], spot[0] == 2 ? Direction.EAST : Direction.WEST);
			}
		}
	}

	private void put(BlockState state, int x, int y, int z, Direction facing) {
		c.set(x, y, z, facing(state, facing));

		if (state.getBlock() instanceof ChestBlock && !plan.loot.isEmpty() && c.covers(x, z)) {
			BlockPos pos = piece.worldPos(x, y, z);
			RandomizableContainer.setBlockEntityLootTable(c.level, c.level.getRandom(), pos, ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(plan.loot)));
		}
	}

	static BlockState facing(BlockState state, Direction direction) {
		return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.setValue(BlockStateProperties.HORIZONTAL_FACING, direction) : state;
	}

	/** Something in front of the house that tells what it is for. */
	private void wares() {
		for (int x = 1; x <= right; x++) {
			int away = Math.abs(x - door);

			if (away < 3 || !isFree(x, 0)) {
				continue;
			}

			int luck = luck(x, 9, 0);

			switch (trade) {
				case FORGE -> stack(x, luck < 40 ? Blocks.COAL_BLOCK : luck < 70 ? Blocks.ANVIL : null);
				case STORE -> stack(x, luck < 35 ? Blocks.HAY_BLOCK : luck < 60 ? Blocks.DECORATED_POT : luck < 80 ? p.planks.getBlock() : null);
				case GUARD -> stack(x, luck < 50 ? Blocks.TARGET : luck < 80 ? Blocks.HAY_BLOCK : null);
				case HEAL, BATH -> c.set(x, 1, 0, luck < 70 ? leaves(x, 0) : AIR);
				default -> {
					if (luck < 45) {
						c.set(x, 1, 0, leaves(x, 0));
					} else if (luck < 65) {
						c.set(x, 1, 0, p.woodStairs(Direction.NORTH, false));
					}
				}
			}
		}
	}

	private void stack(int x, Block block) {
		if (block != null) {
			c.set(x, 1, 0, block.defaultBlockState());
		}
	}

	// --- shared ornaments -----------------------------------------------------------------------

	/** Chimney outside the wall of one side, smoking above the ridge. */
	final void chimney(int side, int z, int high, BlockMix brick) {
		int x = side < 0 ? 0 : width - 1;

		for (int y = 0; y <= high; y++) {
			// Broad at the hearth, thin above the eaves.
			c.set(x, y, z, brick);

			if (y <= 2 && z > 1 && z < back) {
				c.set(x, y, z - 1, y == 2 ? p.stairs(Direction.NORTH, false) : brick.at(x, y, z - 1));
				c.set(x, y, z + 1, y == 2 ? p.stairs(Direction.SOUTH, false) : brick.at(x, y, z + 1));
			}
		}

		c.footing(x, -1, z, p.plinth);
		c.set(x, high + 1, z, Blocks.CAMPFIRE.defaultBlockState());
	}

	/** Height of the roof over a column, as the first free block. */
	final int above(int x, int z) {
		return (int) Math.ceil(lid(0, 0, width - 1, depth - 1, top + 0.5).at(x, z));
	}

	/** Shutters, a sill and a box of flowers. */
	final void dress(int x, int y, int z, Direction out, boolean shutters, boolean flowers) {
		int ox = x + stepX(out);
		int oz = z + stepZ(out);
		int sideX = out.getAxis() == Direction.Axis.Z ? 1 : 0;
		Direction in = out.getOpposite();

		if (shutters) {
			for (int side = -1; side <= 1; side += 2) {
				c.fill(ox + side * sideX, y, oz + side * (1 - sideX), ox + side * sideX, y + 1, oz + side * (1 - sideX), p.shutter(out));
			}
		}

		c.set(ox, y - 1, oz, p.woodStairs(in, true));

		if (flowers) {
			c.set(ox, y, oz, leaves(x, z));
		}
	}

	/** Bushes along the sides and the back. */
	final void hedge(int share, BlockState... plants) {
		for (int x = 0; x < width; x++) {
			for (int z = 1; z < depth; z++) {
				if (isFree(x, z) && luck(x, 3, z) < share) {
					c.set(x, 0, z, soil());
					c.set(x, 1, z, plants[luck(x, 8, z) % plants.length]);
				}
			}
		}
	}

	/** Posts with a little roof over the door, one block deep. */
	final void awning(BlockState post, int y, BlockState west, BlockState middle, BlockState east) {
		for (int side = -1; side <= 1; side += 2) {
			c.fill(door + side, 1, 0, door + side, y - 1, 0, post);
			c.footing(door + side, 0, 0, p.plinth);
		}

		c.set(door - 1, y, 0, west);
		c.set(door, y, 0, middle);
		c.set(door + 1, y, 0, east);
	}

	// --- roofs ----------------------------------------------------------------------------------

	/** Roof with two slopes that curve outward at the eaves. */
	static Height saddle(int x0, int z0, int x1, int z1, boolean alongZ, double eave, double high) {
		double half = (alongZ ? x1 - x0 : z1 - z0) / 2.0;
		return (x, z) -> {
			if (x < x0 || z < z0 || x > x1 || z > z1) {
				return Double.NaN;
			}

			double t = (alongZ ? Math.min(x - x0, x1 - x) : Math.min(z - z0, z1 - z)) / half;
			return eave + high * (0.6 * t + 0.4 * t * t);
		};
	}

	/** Soft heap over the whole rectangle. Larger {@code square} means blunter corners. */
	static Height mound(int x0, int z0, int x1, int z1, double eave, double high, double square, double swell) {
		double cx = (x0 + x1) / 2.0;
		double cz = (z0 + z1) / 2.0;
		double rx = (x1 - x0) / 2.0 + 0.6;
		double rz = (z1 - z0) / 2.0 + 0.6;
		return (x, z) -> {
			double far = Math.pow(Math.pow(Math.abs(x - cx) / rx, square) + Math.pow(Math.abs(z - cz) / rz, square), 1 / square);
			return far > 1.12 || x < x0 || z < z0 || x > x1 || z > z1 ? Double.NaN : eave + high * Math.pow(Math.max(0, 1 - far), swell);
		};
	}

	/** Half the width of the narrower side. */
	static double half(int x0, int z0, int x1, int z1) {
		return Math.min(x1 - x0, z1 - z0) / 2.0;
	}
}
