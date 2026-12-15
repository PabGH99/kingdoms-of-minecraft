package net.kingdomsmod.world;

import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.ModContent;
import net.kingdomsmod.block.ThroneBlock;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.SettlementLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jspecify.annotations.Nullable;

/**
 * The royal residence: a hall with the throne at the far end, growing from a manor at level 0 to an
 * imperial fortress at level 4. The entrance is on the local south side (z = 0).
 */
public final class CastlePiece extends KingdomPiece {
	/**
	 * @param inset     gap between the bounding box and the hall walls, taken by eaves and towers
	 * @param tower     side of the corner towers, 0 for none
	 * @param hall      height of the hall walls
	 * @param keepInset how far the upper keep steps back from the hall walls, 0 for no upper keep
	 */
	public record Plan(int width, int depth, int inset, int tower, int hall, int towerHeight, int keepInset, int keepHeight, int treasury) {
		static Plan of(SettlementLevel level) {
			return switch (level) {
				case STANDARD -> new Plan(11, 15, 1, 0, 6, 0, 0, 0, 0);
				case ENHANCED -> new Plan(15, 21, 2, 3, 7, 11, 0, 0, 0);
				case FORTIFIED -> new Plan(19, 27, 2, 5, 8, 14, 0, 0, 5);
				case WALLED -> new Plan(25, 33, 3, 7, 10, 18, 5, 6, 6);
				case SUPERPOWER -> new Plan(33, 43, 4, 9, 12, 25, 6, 8, 7);
			};
		}

		int height() {
			return Math.max(towerHeight + tower + 4, hall + keepHeight + width / 2 + 6);
		}
	}

	private final SettlementLevel level;
	private final Plan plan;
	/** Null for castles of worlds made before the designs: with a new shape their throne would end up in a wall. */
	private final @Nullable CastleDesign design;

	public CastlePiece(int minX, int minY, int minZ, Direction orientation, SettlementLevel level, Culture culture, Heraldry heraldry) {
		super(ModContent.CASTLE_PIECE, footprint(minX, minY, minZ, orientation, level, culture), orientation, culture, heraldry);
		this.level = level;
		this.plan = Plan.of(level);
		this.design = CastleDesign.of(culture);
	}

	public CastlePiece(CompoundTag tag) {
		super(ModContent.CASTLE_PIECE, tag);
		this.level = SettlementLevel.byIndex(tag.getIntOr("level", 0));
		this.plan = Plan.of(level);
		this.design = CastleDesign.byId(tag.getStringOr("design", ""));
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		super.addAdditionalSaveData(context, tag);
		tag.putInt("level", level.index());

		if (design != null) {
			tag.putString("design", design.id());
		}
	}

	public static int width(SettlementLevel level, Culture culture) {
		CastleDesign design = CastleDesign.of(culture);
		return design != null ? design.frame(level).width() : Plan.of(level).width;
	}

	public static int depth(SettlementLevel level, Culture culture) {
		CastleDesign design = CastleDesign.of(culture);
		return design != null ? design.frame(level).depth() : Plan.of(level).depth;
	}

	public static BoundingBox footprint(int minX, int minY, int minZ, Direction orientation, SettlementLevel level, Culture culture) {
		CastleDesign design = CastleDesign.of(culture);
		int height = design != null ? design.frame(level).height() : Plan.of(level).height();
		return box(minX, minY, minZ, width(level, culture), height, depth(level, culture), orientation);
	}

	private BlockPos worldPos(BlockPos local) {
		return worldPos(local.getX(), local.getY(), local.getZ());
	}

	public SettlementLevel level() {
		return level;
	}

	private int centerX() {
		return plan.width / 2;
	}

	/** Local z of the wall the throne stands against. */
	private int throneWall() {
		int back = plan.depth - 1 - plan.inset;
		return plan.treasury > 0 ? back - plan.treasury : back;
	}

	private int daisHeight() {
		return level.index() >= 3 ? 2 : 1;
	}

	public BlockPos thronePos() {
		return design != null ? worldPos(design.frame(level).throne()) : worldPos(centerX(), daisHeight() + 1, throneWall() - 2);
	}

	/** Open floor in front of the throne, where the court gathers. */
	public BlockPos hallPos() {
		return design != null ? worldPos(design.frame(level).hall()) : worldPos(centerX(), 1, throneWall() - 7);
	}

	public BlockPos entrancePos() {
		return design != null ? worldPos(CastleArt.entrance(design.frame(level))) : worldPos(centerX(), 1, -1);
	}

	public Direction throneFacing() {
		return getOrientation().getOpposite();
	}

	/** Moats and their banks. */
	@Override
	protected int depthBelow() {
		return 6;
	}

	@Override
	protected void draw(Canvas c, Palette p) {
		if (design != null) {
			design.artist(this, c, p, level.index()).draw();
			return;
		}

		int x0 = plan.inset;
		int x1 = plan.width - 1 - plan.inset;
		int z0 = plan.inset;
		int z1 = plan.depth - 1 - plan.inset;
		int top = plan.hall;

		site(c, p);
		c.clear(x0 - 1, 1, z0 - 1, x1 + 1, top + 1, z1 + 1);
		floor(c, p, x0, z0, x1, z1);
		c.shell(x0, 1, z0, x1, 1, z1, p.plinth);
		c.shell(x0, 2, z0, x1, top, z1, p.wall);
		facade(c, p, x0, z0, x1, z1, top, true);

		if (plan.keepInset > 0) {
			terrace(c, p, x0, z0, x1, z1, top + 1);
			int k = plan.keepInset;
			int keepTop = top + 1 + plan.keepHeight;
			c.clear(x0 + k, top + 2, z0 + k, x1 - k, keepTop + 1, z1 - k);
			c.shell(x0 + k, top + 2, z0 + k, x1 - k, keepTop, z1 - k, p.wall);
			keepFacade(c, p, x0 + k, z0 + k, x1 - k, z1 - k, top + 2, keepTop);
			roof(c, p, x0 + k, z0 + k, x1 - k, z1 - k, keepTop);
		} else {
			roof(c, p, x0, z0, x1, z1, top);
		}

		if (plan.tower > 0) {
			int far = plan.width - plan.tower;
			int deep = plan.depth - plan.tower;
			tower(c, p, 0, 0, 1, 1);
			tower(c, p, far, 0, -1, 1);
			tower(c, p, 0, deep, 1, -1);
			tower(c, p, far, deep, -1, -1);
		}

		entrance(c, p, z0);
		interior(c, p, x0, z0, x1, z1);
		throne(c, p);

		if (plan.treasury > 0) {
			treasury(c, p, x0, x1, z1);
		}
	}

	/** Levels the ground under the footprint and carries it down to solid terrain. */
	private void site(Canvas c, Palette p) {
		for (int x = 0; x < plan.width; x++) {
			for (int z = 0; z < plan.depth; z++) {
				if (c.covers(x, z)) {
					c.set(x, 0, z, p.road);
					c.footing(x, -1, z, p.plinth);
				}
			}
		}
	}

	private void floor(Canvas c, Palette p, int x0, int z0, int x1, int z1) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				boolean border = x <= x0 + 1 || x >= x1 - 1 || z <= z0 + 1 || z >= z1 - 1;
				boolean inlay = border || level.index() >= 2 && (x - centerX()) % 4 == 0 && (z - z0) % 4 == 0;
				c.set(x, 0, z, inlay ? p.floorInlay : p.floor);
			}
		}
	}

	/** Corner posts, buttresses and windows on the four outer walls. */
	private void facade(Canvas c, Palette p, int x0, int z0, int x1, int z1, int top, boolean buttresses) {
		BlockState post = p.pillar(Direction.Axis.Y);
		int windowTop = Math.min(top - 2, 6);

		for (int z = z0; z <= z1; z++) {
			int bay = (z - z0) % 4;

			if (bay == 0 || z == z1) {
				c.fill(x0, 1, z, x0, top, z, post);
				c.fill(x1, 1, z, x1, top, z, post);

				if (buttresses && z > z0 && z < z1) {
					buttress(c, p, x0 - 1, z, top, Direction.EAST);
					buttress(c, p, x1 + 1, z, top, Direction.WEST);
				}
			} else if (bay == 2 && z < z1 - 1) {
				c.fill(x0, 3, z, x0, windowTop, z, p.glass);
				c.fill(x1, 3, z, x1, windowTop, z, p.glass);
			}
		}

		for (int dx = 0; dx <= centerX() - x0; dx++) {
			boolean corner = dx == centerX() - x0;

			if (corner || dx > 2 && (dx - 3) % 4 == 0) {
				for (int x : new int[] {centerX() - dx, centerX() + dx}) {
					c.fill(x, 1, z0, x, top, z0, post);
					c.fill(x, 1, z1, x, top, z1, post);
				}
			} else if (dx > 4 && (dx - 5) % 4 == 0) {
				for (int x : new int[] {centerX() - dx, centerX() + dx}) {
					c.fill(x, 3, z0, x, windowTop, z0, p.glass);
					c.fill(x, 3, z1, x, windowTop, z1, p.glass);
				}
			}
		}
	}

	/** @param toWall direction from the buttress to the wall it props up */
	private void buttress(Canvas c, Palette p, int x, int z, int top, Direction toWall) {
		c.fill(x, 1, z, x, 1, z, p.plinth);
		c.fill(x, 2, z, x, top - 3, z, p.post);
		c.set(x, top - 2, z, p.stairs(toWall, false));
		c.footing(x, 0, z, p.plinth);
	}

	private void keepFacade(Canvas c, Palette p, int x0, int z0, int x1, int z1, int bottom, int top) {
		BlockState post = p.pillar(Direction.Axis.Y);

		for (int[] corner : new int[][] {{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}}) {
			c.fill(corner[0], bottom, corner[1], corner[0], top, corner[1], post);
		}

		for (int z = z0 + 2; z <= z1 - 2; z += 3) {
			c.fill(x0, bottom + 1, z, x0, bottom + 3, z, p.glass);
			c.fill(x1, bottom + 1, z, x1, bottom + 3, z, p.glass);
		}

		for (int dx = 0; dx <= centerX() - x0 - 2; dx += 3) {
			for (int x : new int[] {centerX() - dx, centerX() + dx}) {
				c.fill(x, bottom + 1, z0, x, bottom + 3, z0, p.glass);
				c.fill(x, bottom + 1, z1, x, bottom + 3, z1, p.glass);
			}
		}

		// A few lights inside so the keep glows at night.
		for (int z = z0 + 3; z <= z1 - 3; z += 5) {
			c.set(centerX(), bottom, z, p.light);
		}

		c.banner(centerX() - 2, top - 1, z0 - 1, Direction.SOUTH);
		c.banner(centerX() + 2, top - 1, z0 - 1, Direction.SOUTH);
	}

	/** Flat roof with a crenellated parapet. */
	private void terrace(Canvas c, Palette p, int x0, int z0, int x1, int z1, int y) {
		c.clear(x0 - 1, y, z0 - 1, x1 + 1, y + 3, z1 + 1);
		c.fill(x0, y, z0, x1, y, z1, p.rampart);

		// Corbels carry the parapet one block past the wall.
		for (int x = x0 - 1; x <= x1 + 1; x++) {
			c.set(x, y, z0 - 1, p.stairs(Direction.NORTH, true));
			c.set(x, y, z1 + 1, p.stairs(Direction.SOUTH, true));
			battlement(c, p, x, y + 1, z0 - 1, x);
			battlement(c, p, x, y + 1, z1 + 1, x);
		}

		for (int z = z0; z <= z1; z++) {
			c.set(x0 - 1, y, z, p.stairs(Direction.EAST, true));
			c.set(x1 + 1, y, z, p.stairs(Direction.WEST, true));
			battlement(c, p, x0 - 1, y + 1, z, z);
			battlement(c, p, x1 + 1, y + 1, z, z);
		}
	}

	private void battlement(Canvas c, Palette p, int x, int y, int z, int step) {
		c.set(x, y, z, p.rampart);

		if ((step & 1) == 0) {
			c.set(x, y + 1, z, p.slab());
		}
	}

	private void roof(Canvas c, Palette p, int x0, int z0, int x1, int z1, int top) {
		switch (p.roof) {
			case GABLE -> gable(c, p, x0, z0, x1, z1, top, 1);
			case STEEP -> gable(c, p, x0, z0, x1, z1, top, x1 - x0 > 14 ? 1 : 2);
			case HIP -> hip(c, p, x0, z0, x1, z1, top);
			case FLAT -> {
				terrace(c, p, x0, z0, x1, z1, top + 1);
				dome(c, p, centerX(), (z0 + z1) / 2, top + 1, Math.min(5, (x1 - x0) / 2 - 1));
			}
		}
	}

	/** Pitched roof with the ridge running from the entrance to the throne. */
	private void gable(Canvas c, Palette p, int x0, int z0, int x1, int z1, int top, int rise) {
		int half = (x1 - x0) / 2 + 1;

		for (int s = 0; s <= half; s++) {
			int west = x0 - 1 + s;
			int east = x1 + 1 - s;
			int y = top + s * rise;

			// Gable ends, recessed under the overhanging roof.
			if (s > 0) {
				for (int x = west; x <= east; x++) {
					for (int dy = 1 - rise; dy <= 0; dy++) {
						c.set(x, y + dy, z0, p.wall);
						c.set(x, y + dy, z1, p.wall);
					}
				}
			}

			for (int z = z0 - 1; z <= z1 + 1; z++) {
				if (west == east) {
					c.set(west, y, z, rise > 1 ? p.roofBlock : p.roofSlab());

					if (rise > 1) {
						c.set(west, y - 1, z, p.roofBlock);
						c.set(west, y + 1, z, p.roofSlab());
					}
				} else {
					c.set(west, y, z, p.roofStairs(Direction.EAST));
					c.set(east, y, z, p.roofStairs(Direction.WEST));

					if (rise > 1 && s > 0) {
						c.set(west, y - 1, z, p.roofBlock);
						c.set(east, y - 1, z, p.roofBlock);
					}
				}
			}
		}

		int peak = top + half * rise;
		int window = top + Math.max(2, (peak - top) / 2 - 1);
		c.fill(centerX(), window, z0, centerX(), window + 1, z0, p.glass);
		c.fill(centerX(), window, z1, centerX(), window + 1, z1, p.glass);

		// Tie beams keep the open roof from looking empty.
		for (int z = z0 + 4; z < z1 - 1; z += 4) {
			c.fill(x0 + 1, top, z, x1 - 1, top, z, p.pillar(Direction.Axis.X));
		}
	}

	/** Four-sided roof that steps up toward the middle. */
	private void hip(Canvas c, Palette p, int x0, int z0, int x1, int z1, int top) {
		int layers = (Math.min(x1 - x0, z1 - z0) + 2) / 2;

		for (int s = 0; s <= layers; s++) {
			hipLayer(c, p, x0 - 1 + s, z0 - 1 + s, x1 + 1 - s, z1 + 1 - s, top + s);
		}

		for (int z = z0 + 4; z < z1 - 1; z += 4) {
			c.fill(x0 + 1, top, z, x1 - 1, top, z, p.pillar(Direction.Axis.X));
		}
	}

	static void hipLayer(Canvas c, Palette p, int x0, int z0, int x1, int z1, int y) {
		if (x0 > x1 || z0 > z1) {
			return;
		}

		if (x0 == x1 || z0 == z1) {
			c.fill(x0, y, z0, x1, y, z1, p.roofSlab());
			return;
		}

		for (int x = x0; x <= x1; x++) {
			c.set(x, y, z0, p.roofStairs(Direction.NORTH));
			c.set(x, y, z1, p.roofStairs(Direction.SOUTH));
		}

		for (int z = z0 + 1; z < z1; z++) {
			c.set(x0, y, z, p.roofStairs(Direction.EAST));
			c.set(x1, y, z, p.roofStairs(Direction.WEST));
		}
	}

	private void dome(Canvas c, Palette p, int cx, int cz, int base, int radius) {
		if (radius < 3) {
			return;
		}

		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				for (int dy = 0; dy <= radius; dy++) {
					double distance = Math.sqrt(dx * dx + dz * dz + dy * dy);

					if (distance <= radius + 0.3) {
						boolean shell = distance > radius - 0.85;
						c.set(cx + dx, base + dy, cz + dz, shell ? p.roofBlock : Blocks.AIR.defaultBlockState());
					}
				}
			}
		}

		c.set(cx, base + radius + 1, cz, p.post);
		c.set(cx, base + radius + 2, cz, p.light);
		c.hangingLight(cx, base + radius - 1, base, cz, p);
	}

	/** @param inX,inZ direction from the tower toward the middle of the castle */
	private void tower(Canvas c, Palette p, int x0, int z0, int inX, int inZ) {
		int size = plan.tower;
		int x1 = x0 + size - 1;
		int z1 = z0 + size - 1;
		int top = plan.towerHeight;

		c.clear(x0, 1, z0, x1, top + 1, z1);
		c.shell(x0, 1, z0, x1, 2, z1, p.plinth);
		c.shell(x0, 3, z0, x1, top, z1, p.wall);
		c.fill(x0, 0, z0, x1, 0, z1, p.floorInlay);

		BlockState post = p.pillar(Direction.Axis.Y);

		for (int[] corner : new int[][] {{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}}) {
			c.fill(corner[0], 1, corner[1], corner[0], top, corner[1], post);
		}

		int midX = x0 + size / 2;
		int midZ = z0 + size / 2;

		for (int y = 4; y < top - 2; y += 5) {
			c.fill(midX, y, z0, midX, y + 1, z0, p.glass);
			c.fill(midX, y, z1, midX, y + 1, z1, p.glass);
			c.fill(x0, y, midZ, x0, y + 1, midZ, p.glass);
			c.fill(x1, y, midZ, x1, y + 1, midZ, p.glass);
		}

		c.fill(x0, top, z0, x1, top, z1, p.trim);

		if (size >= 5) {
			// Ladder to the top, reached from the hall through a low archway.
			int ladderX = midX;
			int ladderZ = inZ > 0 ? z0 + 1 : z1 - 1;
			BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, inZ > 0 ? Direction.NORTH : Direction.SOUTH);
			c.fill(ladderX, 1, inZ > 0 ? z0 : z1, ladderX, top, inZ > 0 ? z0 : z1, p.wall);
			c.fill(ladderX, 1, ladderZ, ladderX, top, ladderZ, ladder);

			int doorX = inX > 0 ? x1 : x0;
			c.clear(doorX, 1, midZ + inZ, doorX, 2, midZ + inZ);
			c.set(midX - inX, 1, midZ, p.light);
		}

		if (p.roof == Palette.Roof.FLAT || size < 5) {
			for (int x = x0; x <= x1; x++) {
				battlement(c, p, x, top + 1, z0, x - x0);
				battlement(c, p, x, top + 1, z1, x - x0);
			}

			for (int z = z0; z <= z1; z++) {
				battlement(c, p, x0, top + 1, z, z - z0);
				battlement(c, p, x1, top + 1, z, z - z0);
			}

			return;
		}

		// Open lookout, then a pointed roof.
		for (int[] corner : new int[][] {{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}}) {
			c.fill(corner[0], top + 1, corner[1], corner[0], top + 2, corner[1], post);
		}

		for (int x = x0 + 1; x < x1; x++) {
			c.set(x, top + 1, z0, p.post);
			c.set(x, top + 1, z1, p.post);
		}

		for (int z = z0 + 1; z < z1; z++) {
			c.set(x0, top + 1, z, p.post);
			c.set(x1, top + 1, z, p.post);
		}

		for (int s = 0; s <= size / 2; s++) {
			hipLayer(c, p, x0 + s, z0 + s, x1 - s, z1 - s, top + 3 + s);
		}

		c.set(midX, top + 3 + size / 2, midZ, p.roofBlock);
		c.set(midX, top + 4 + size / 2, midZ, p.post);
		c.set(midX, top + 5 + size / 2, midZ, Blocks.LIGHTNING_ROD.weathering().unaffected().defaultBlockState());
	}

	private void entrance(Canvas c, Palette p, int z0) {
		int cx = centerX();
		int half = level.index() >= 3 ? 2 : 1;
		int height = level.index() >= 3 ? 5 : 3;

		c.fill(cx - half - 1, 1, z0, cx - half - 1, height + 1, z0, p.trim);
		c.fill(cx + half + 1, 1, z0, cx + half + 1, height + 1, z0, p.trim);
		c.fill(cx - half, height + 1, z0, cx + half, height + 1, z0, p.trim);
		c.clear(cx - half, 1, z0, cx + half, height, z0);
		c.set(cx - half, height, z0, p.stairs(Direction.WEST, true));
		c.set(cx + half, height, z0, p.stairs(Direction.EAST, true));

		if (level.index() < 3) {
			// Two leaves and a fixed panel: the opening is three wide so the door sits in the middle.
			c.fill(cx - 1, 1, z0, cx - 1, 2, z0, p.trim);
			c.fill(cx + 1, 1, z0, cx + 1, 2, z0, p.trim);
			c.door(cx, 1, z0, p.door(), Direction.NORTH, DoorHingeSide.LEFT);
			c.set(cx, 3, z0, p.glass);
		}

		// Approach: cleared ground, lamp posts and the coat of arms on both sides of the door.
		c.clear(cx - half, 1, 0, cx + half, height, z0 - 1);
		c.set(cx - half - 2, 1, z0 - 1, p.post);
		c.set(cx + half + 2, 1, z0 - 1, p.post);
		c.set(cx - half - 2, 2, z0 - 1, p.light);
		c.set(cx + half + 2, 2, z0 - 1, p.light);
		c.banner(cx - half - 2, 5, z0 - 1, Direction.SOUTH);
		c.banner(cx + half + 2, 5, z0 - 1, Direction.SOUTH);
	}

	private void interior(Canvas c, Palette p, int x0, int z0, int x1, int z1) {
		int cx = centerX();
		int wall = throneWall();
		BlockState carpet = Blocks.CARPET.pick(heraldry.field()).defaultBlockState();
		BlockState edge = Blocks.CARPET.pick(heraldry.charge()).defaultBlockState();
		int runner = level.index() >= 2 ? 1 : 0;

		for (int z = z0 + 1; z < wall - 3 - daisHeight(); z++) {
			c.fill(cx - runner, 1, z, cx + runner, 1, z, carpet);

			if (runner > 0) {
				c.set(cx - runner - 1, 1, z, edge);
				c.set(cx + runner + 1, 1, z, edge);
			}
		}

		boolean nave = plan.width >= 19;
		int aisle = level.index() >= 4 ? 7 : level.index() == 3 ? 6 : 5;

		for (int z = z0 + 4; z < wall - 4; z += 4) {
			if (nave) {
				for (int x : new int[] {cx - aisle, cx + aisle}) {
					c.set(x, 1, z, p.trim);
					c.fill(x, 2, z, x, plan.hall, z, p.pillar(Direction.Axis.Y));
				}

				c.hangingLight(cx - aisle + 2, plan.hall, plan.hall - 3, z, p);
				c.hangingLight(cx + aisle - 2, plan.hall, plan.hall - 3, z, p);
			} else {
				c.hangingLight(cx, plan.hall - 1, plan.hall - 2, z, p);
			}
		}

		// Benches along both side walls.
		for (int z = z0 + 3; z < wall - 5; z++) {
			if ((z - z0) % 4 != 0) {
				c.set(x0 + 1, 1, z, p.stairs(Direction.WEST, false));
				c.set(x1 - 1, 1, z, p.stairs(Direction.EAST, false));
			}
		}

		c.set(x0 + 1, 1, z0 + 1, p.light);
		c.set(x1 - 1, 1, z0 + 1, p.light);
	}

	private void throne(Canvas c, Palette p) {
		int cx = centerX();
		int wall = throneWall();
		int dais = daisHeight();
		int half = level.index() >= 3 ? 4 : 2;

		if (plan.treasury > 0) {
			c.fill(plan.inset + 1, 1, wall, plan.width - 2 - plan.inset, plan.hall, wall, p.wall);
		}

		for (int step = 1; step <= dais; step++) {
			int front = wall - 3 - (dais - step);
			c.fill(cx - half, step, front + 1, cx + half, step, wall - 1, p.trim);
			c.fill(cx - half, step, front, cx + half, step, front, p.stairs(Direction.NORTH, false));
		}

		c.clear(cx - half, dais + 1, wall - 3, cx + half, dais + 3, wall - 1);
		BlockState carpet = Blocks.CARPET.pick(heraldry.field()).defaultBlockState();
		c.fill(cx - 1, dais + 1, wall - 3, cx + 1, dais + 1, wall - 1, carpet);
		c.set(cx, dais + 1, wall - 2, ModContent.THRONE.defaultBlockState().setValue(ThroneBlock.FACING, Direction.SOUTH));

		c.set(cx - half, dais + 1, wall - 1, p.post);
		c.set(cx + half, dais + 1, wall - 1, p.post);
		c.set(cx - half, dais + 2, wall - 1, p.light);
		c.set(cx + half, dais + 2, wall - 1, p.light);

		c.banner(cx - 1, dais + 4, wall - 1, Direction.SOUTH);
		c.banner(cx + 1, dais + 4, wall - 1, Direction.SOUTH);

		if (half > 2) {
			c.banner(cx - 3, dais + 5, wall - 1, Direction.SOUTH);
			c.banner(cx + 3, dais + 5, wall - 1, Direction.SOUTH);
		}

		if (plan.treasury == 0) {
			chest(c, cx - half, 1, wall - 3 - dais, Direction.EAST);
		}
	}

	/** Strongroom behind the throne wall, entered through a side door. */
	private void treasury(Canvas c, Palette p, int x0, int x1, int z1) {
		int wall = throneWall();
		int cx = centerX();
		c.fill(x0 + 1, 5, wall + 1, x1 - 1, 5, z1 - 1, p.floor);
		c.door(x1 - 2, 1, wall, p.door(), Direction.NORTH, DoorHingeSide.LEFT);

		chest(c, cx, 1, z1 - 1, Direction.SOUTH);
		chest(c, cx - 2, 1, z1 - 1, Direction.SOUTH);
		BlockState barrel = Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);
		c.set(x0 + 1, 1, z1 - 1, barrel);
		c.set(x0 + 1, 2, z1 - 1, barrel);
		c.set(x0 + 2, 1, z1 - 1, barrel);

		// The hoard grows with the settlement's standing.
		int gold = level.index() - 1;

		for (int i = 0; i < gold; i++) {
			c.set(cx + 2 + i, 1, z1 - 1, Blocks.GOLD_BLOCK.defaultBlockState());
		}

		c.set(x0 + 1, 1, wall + 1, p.light);
		c.set(cx, 4, wall + 2, p.hangingLight());
		c.set(x1 - 1, 1, z1 - 1, p.light);
	}

	private void chest(Canvas c, int x, int y, int z, Direction facing) {
		c.set(x, y, z, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing));
		BlockPos pos = worldPos(x, y, z);

		if (c.covers(x, z)) {
			ResourceKey<LootTable> loot = ResourceKey.create(Registries.LOOT_TABLE, Kingdoms.id("chests/treasury_" + level.index()));
			RandomizableContainer.setBlockEntityLootTable(c.level, c.level.getRandom(), pos, loot);
		}
	}
}
