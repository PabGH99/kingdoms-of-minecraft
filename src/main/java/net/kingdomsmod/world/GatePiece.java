package net.kingdomsmod.world;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.jspecify.annotations.Nullable;

/**
 * Gatehouse. The box has one free row outside and one inside the wall line for banners and lamps. The
 * portcullis is generated raised; the garrison lowers it at night, and a postern door lets people in.
 */
public final class GatePiece extends KingdomPiece {
	public static final int WIDTH = 13;
	private static final int PASSAGE_MIN = 4;
	private static final int PASSAGE_MAX = 8;

	private final int thickness;
	private final int height;
	/** Null for pieces of worlds made before every people had walls of its own. */
	private final @Nullable CastleDesign design;

	public GatePiece(int minX, int minY, int minZ, Direction inward, int thickness, int height, Culture culture, Heraldry heraldry) {
		super(ModContent.GATE_PIECE, CastleDesign.of(culture) == null
				? box(minX, minY, minZ, WIDTH, height + 8, thickness + 2, inward)
				: box(minX - WallArt.OVERHANG, minY, minZ - WallArt.OVERHANG, WIDTH + 2 * WallArt.OVERHANG, height + 18, thickness + 2 + 2 * WallArt.OVERHANG, inward),
				inward, culture, heraldry);
		this.design = CastleDesign.of(culture);
		this.thickness = thickness;
		this.height = height;
	}

	public GatePiece(CompoundTag tag) {
		super(ModContent.GATE_PIECE, tag);
		this.thickness = tag.getIntOr("thickness", 4);
		this.height = tag.getIntOr("height", 6);
		this.design = CastleDesign.byId(tag.getStringOr("design", ""));
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		super.addAdditionalSaveData(context, tag);
		tag.putInt("thickness", thickness);
		tag.putInt("height", height);

		if (design != null) {
			tag.putString("design", design.id());
		}
	}

	@Override
	protected int overhang() {
		return design != null ? WallArt.OVERHANG : 0;
	}

	private int passageHeight() {
		return height - 1;
	}

	/** Blocks the portcullis fills when it is down. */
	public BoundingBox portcullis() {
		return BoundingBox.fromCorners(worldPos(PASSAGE_MIN, 1, 2), worldPos(PASSAGE_MAX, passageHeight(), 2));
	}

	public BlockPos guardPos(boolean left) {
		return worldPos(left ? PASSAGE_MIN - 1 : PASSAGE_MAX + 1, 1, thickness + 1);
	}

	@Override
	protected void draw(Canvas c, Palette p) {
		if (design != null) {
			WallArt.of(design, this, c, p, WIDTH).gate(thickness, height);
			return;
		}

		int back = thickness;

		for (int x = 0; x < WIDTH; x++) {
			for (int z = 0; z < thickness + 2; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				c.set(x, 0, z, p.road);
				c.footing(x, -1, z, p.plinth);
				c.clear(x, 1, z, x, height + 7, z);

				if (z >= 1 && z <= back) {
					c.fill(x, 1, z, x, 1, z, p.plinth);
					c.fill(x, 2, z, x, height, z, p.rampart);
				}
			}
		}

		// Flanking turrets rise above the walkway but leave it open in the middle.
		for (int x0 : new int[] {0, WIDTH - 4}) {
			int x1 = x0 + 3;
			c.shell(x0, height + 1, 1, x1, height + 4, back, p.rampart);

			for (int z = 2; z < back; z++) {
				c.clear(x0, height + 1, z, x1, height + 3, z);
			}

			for (int x = x0; x <= x1; x++) {
				for (int z = 1; z <= back; z++) {
					boolean edge = x == x0 || x == x1 || z == 1 || z == back;
					c.set(x, height + 5, z, p.trim);

					if (edge && (x + z & 1) == 0) {
						c.set(x, height + 6, z, p.rampart);
					}
				}
			}
		}

		for (int x = 4; x < WIDTH - 4; x++) {
			c.set(x, height, 1, p.trim);
			c.set(x, height + 1, 1, p.rampart);
			c.set(x, height + 1, back, p.post);

			if ((x & 1) == 0) {
				c.set(x, height + 2, 1, p.rampart);
			}
		}

		// Passage with a chamfered arch.
		c.clear(PASSAGE_MIN, 1, 1, PASSAGE_MAX, passageHeight(), back);

		for (int z = 1; z <= back; z++) {
			if (z != 2) {
				c.set(PASSAGE_MIN, passageHeight(), z, p.stairs(Direction.WEST, true));
				c.set(PASSAGE_MAX, passageHeight(), z, p.stairs(Direction.EAST, true));
			}
		}

		c.set((PASSAGE_MIN + PASSAGE_MAX) / 2, passageHeight(), back - 1, p.hangingLight());

		// Postern: a narrow way through for anyone who can open a door.
		c.clear(2, 1, 1, 2, 2, back);
		c.door(2, 1, 2, p.door(), Direction.NORTH, DoorHingeSide.LEFT);

		c.banner(PASSAGE_MIN - 1, height - 1, 0, Direction.SOUTH);
		c.banner(PASSAGE_MAX + 1, height - 1, 0, Direction.SOUTH);
		c.set(PASSAGE_MIN - 1, 1, 0, p.post);
		c.set(PASSAGE_MAX + 1, 1, 0, p.post);
		c.set(PASSAGE_MIN - 1, 2, 0, p.light);
		c.set(PASSAGE_MAX + 1, 2, 0, p.light);
	}
}
