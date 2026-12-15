package net.kingdomsmod.world;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.SettlementLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.jspecify.annotations.Nullable;

/**
 * Watchtower. Alone it guards levels 1 and 2; on walled settlements it is a corner of the ramparts,
 * which then leave from its local +z side and from the x side named by {@code side}.
 */
public final class TowerPiece extends KingdomPiece {
	private final int size;
	private final int height;
	/** Height of the rampart walkway, or 0 for a free-standing tower. */
	private final int walkway;
	private final int thickness;
	private final int side;
	/** Null for pieces of worlds made before every people had walls of its own, and for towers that were built by hand. */
	private final @Nullable CastleDesign design;

	public TowerPiece(int minX, int minY, int minZ, Direction orientation, int side, int size, int height, int walkway, int thickness, Culture culture, Heraldry heraldry) {
		this(minX, minY, minZ, orientation, side, size, height, walkway, thickness, culture, heraldry, CastleDesign.of(culture));
	}

	/** The plain tower that fits on a building plot. */
	static TowerPiece onPlot(int minX, int minY, int minZ, Direction orientation, int size, int height, Culture culture, Heraldry heraldry) {
		return new TowerPiece(minX, minY, minZ, orientation, 1, size, height, 0, 0, culture, heraldry, CastleDesign.of(culture));
	}

	private TowerPiece(int minX, int minY, int minZ, Direction orientation, int side, int size, int height, int walkway, int thickness, Culture culture,
			Heraldry heraldry, @Nullable CastleDesign design) {
		super(ModContent.TOWER_PIECE, design == null
				? box(minX, minY, minZ, size, height + size, size, orientation)
				: box(minX - WallArt.OVERHANG, minY, minZ - WallArt.OVERHANG, size + 2 * WallArt.OVERHANG, height + 2 * size + 6, size + 2 * WallArt.OVERHANG, orientation),
				orientation, culture, heraldry);
		this.design = design;
		this.size = size;
		this.height = height;
		this.walkway = walkway;
		this.thickness = thickness;
		this.side = side;
	}

	public TowerPiece(CompoundTag tag) {
		super(ModContent.TOWER_PIECE, tag);
		this.size = tag.getIntOr("size", 7);
		this.height = tag.getIntOr("height", 14);
		this.walkway = tag.getIntOr("walkway", 0);
		this.thickness = tag.getIntOr("thickness", 0);
		this.side = tag.getIntOr("side", 1);
		this.design = CastleDesign.byId(tag.getStringOr("design", ""));
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		super.addAdditionalSaveData(context, tag);
		tag.putInt("size", size);
		tag.putInt("height", height);
		tag.putInt("walkway", walkway);
		tag.putInt("thickness", thickness);
		tag.putInt("side", side);

		if (design != null) {
			tag.putString("design", design.id());
		}
	}

	@Override
	protected int overhang() {
		return design != null ? WallArt.OVERHANG : 0;
	}

	/** Platform at the top, where the archers stand. */
	public BlockPos lookoutPos() {
		return worldPos(size / 2, height + 1, size / 2);
	}

	/** Local x counted from the outer side of the corner. */
	private int fromOuter(int offset) {
		return side > 0 ? offset : size - 1 - offset;
	}

	@Override
	protected void draw(Canvas c, Palette p) {
		if (design != null) {
			WallArt.of(design, this, c, p, size).tower(size, height, walkway, thickness, side);
			return;
		}

		int end = size - 1;

		for (int x = 0; x < size; x++) {
			for (int z = 0; z < size; z++) {
				if (c.covers(x, z)) {
					c.set(x, 0, z, p.plinth);
					c.footing(x, -1, z, p.plinth);
				}
			}
		}

		c.clear(1, 1, 1, end - 1, height + 2, end - 1);
		c.shell(0, 1, 0, end, 2, end, p.plinth);
		c.shell(0, 3, 0, end, height, end, p.rampart);
		BlockState post = p.pillar(Direction.Axis.Y);

		for (int x : new int[] {0, end}) {
			for (int z : new int[] {0, end}) {
				c.fill(x, 1, z, x, height, z, post);
			}
		}

		int mid = size / 2;

		for (int y = 4; y < height - 2; y += 4) {
			if (walkway == 0 || Math.abs(y - walkway - 1) > 2) {
				for (int[] slit : new int[][] {{mid, 0}, {mid, end}, {0, mid}, {end, mid}}) {
					c.set(slit[0], y, slit[1], Blocks.IRON_BARS.defaultBlockState());
					c.set(slit[0], y + 1, slit[1], Blocks.IRON_BARS.defaultBlockState());
				}
			}
		}

		if (walkway > 0) {
			c.fill(1, walkway, 1, end - 1, walkway, end - 1, p.floor);
			// Passages onto the ramparts. Three high, because neighbouring stretches can be a step apart.
			int near = side > 0 ? end : 0;

			for (int offset = 2; offset < thickness; offset++) {
				c.clear(near, walkway + 1, offset, near, walkway + 3, offset);
				c.clear(fromOuter(offset), walkway + 1, end, fromOuter(offset), walkway + 3, end);
			}

			c.set(mid, walkway + 1, mid, p.light);
		}

		c.fill(1, height, 1, end - 1, height, end - 1, p.floor);

		// Ladder on the outer wall, all the way to the lookout.
		int ladderX = fromOuter(1);
		c.fill(ladderX, 1, 1, ladderX, height, 1, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));

		int doorX = fromOuter(size - 2);
		c.door(doorX, 1, end, p.door(), Direction.SOUTH, DoorHingeSide.LEFT);
		c.steps(doorX, size, 1, p);
		c.set(fromOuter(size - 3), 1, 1, p.light);

		lookout(c, p, end);
		c.banner(fromOuter(size - 2), 5, end, Direction.NORTH);
	}

	private void lookout(Canvas c, Palette p, int end) {
		// Projecting cornice, then crenellations.
		for (int i = 0; i <= end; i++) {
			c.set(i, height, 0, p.trim);
			c.set(i, height, end, p.trim);
			c.set(0, height, i, p.trim);
			c.set(end, height, i, p.trim);
			merlon(c, p, i, 0, i);
			merlon(c, p, i, end, i);
			merlon(c, p, 0, i, i);
			merlon(c, p, end, i, i);
		}

		if (p.roof == Palette.Roof.FLAT) {
			// In a corner: the middle belongs to the lookout.
			c.set(1, height + 1, 1, p.light);
			return;
		}

		BlockState post = p.pillar(Direction.Axis.Y);

		for (int x : new int[] {0, end}) {
			for (int z : new int[] {0, end}) {
				c.fill(x, height + 1, z, x, height + 3, z, post);
			}
		}

		for (int s = 0; s <= size / 2; s++) {
			int y = height + 4 + s;
			int low = s;
			int high = end - s;

			if (low == high) {
				c.set(low, y - 1, low, p.roofBlock);
				c.set(low, y, low, p.post);
				continue;
			}

			for (int i = low; i <= high; i++) {
				c.set(i, y, low, p.roofStairs(Direction.NORTH));
				c.set(i, y, high, p.roofStairs(Direction.SOUTH));
			}

			for (int i = low + 1; i < high; i++) {
				c.set(low, y, i, p.roofStairs(Direction.EAST));
				c.set(high, y, i, p.roofStairs(Direction.WEST));
			}
		}

		c.hangingLight(size / 2, height + 2 + size / 2, height + 3, size / 2, p);
	}

	private void merlon(Canvas c, Palette p, int x, int z, int step) {
		c.set(x, height + 1, z, p.rampart);

		if ((step & 1) == 0) {
			c.set(x, height + 2, z, p.slab());
		}
	}

	static int sizeFor(SettlementLevel level) {
		return level == SettlementLevel.SUPERPOWER ? 9 : 7;
	}
}
