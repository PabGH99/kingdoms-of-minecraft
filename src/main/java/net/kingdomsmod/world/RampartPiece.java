package net.kingdomsmod.world;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.jspecify.annotations.Nullable;

/** A short stretch of city wall. Local z = 0 is the outer face; each stretch sits at its own height. */
public final class RampartPiece extends KingdomPiece {
	private final int length;
	private final int thickness;
	private final int height;
	/** Height difference to the stretch before and after this one. */
	private final int stepBefore;
	private final int stepAfter;
	/** Null for pieces of worlds made before every people had walls of its own. */
	private final @Nullable CastleDesign design;

	public RampartPiece(int minX, int minY, int minZ, Direction inward, int length, int thickness, int height, int stepBefore, int stepAfter,
			Culture culture, Heraldry heraldry) {
		super(ModContent.RAMPART_PIECE, CastleDesign.of(culture) == null
				? box(minX, minY, minZ, length, height + 4, thickness, inward)
				: box(minX - WallArt.OVERHANG, minY, minZ - WallArt.OVERHANG, length + 2 * WallArt.OVERHANG, height + 9,
						thickness + 2 * WallArt.OVERHANG, inward),
				inward, culture, heraldry);
		this.design = CastleDesign.of(culture);
		this.length = length;
		this.thickness = thickness;
		this.height = height;
		this.stepBefore = stepBefore;
		this.stepAfter = stepAfter;
	}

	public RampartPiece(CompoundTag tag) {
		super(ModContent.RAMPART_PIECE, tag);
		this.length = tag.getIntOr("length", 8);
		this.thickness = tag.getIntOr("thickness", 4);
		this.height = tag.getIntOr("height", 6);
		this.stepBefore = tag.getIntOr("before", 0);
		this.stepAfter = tag.getIntOr("after", 0);
		this.design = CastleDesign.byId(tag.getStringOr("design", ""));
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		super.addAdditionalSaveData(context, tag);
		tag.putInt("length", length);
		tag.putInt("thickness", thickness);
		tag.putInt("height", height);
		tag.putInt("before", stepBefore);
		tag.putInt("after", stepAfter);

		if (design != null) {
			tag.putString("design", design.id());
		}
	}

	@Override
	protected int overhang() {
		return design != null ? WallArt.OVERHANG : 0;
	}

	@Override
	protected void draw(Canvas c, Palette p) {
		if (design != null) {
			WallArt.of(design, this, c, p, length).rampart(length, thickness, height, stepBefore, stepAfter);
			return;
		}

		int inner = thickness - 1;

		for (int x = 0; x < length; x++) {
			boolean pier = x % 4 == 0;

			for (int z = 0; z < thickness; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				boolean face = z == 0 || z == inner;
				c.footing(x, -1, z, p.plinth);
				c.fill(x, 0, z, x, 1, z, p.plinth);
				c.fill(x, 2, z, x, height, z, face && pier ? p.plinth : p.rampart);
				c.clear(x, height + 1, z, x, height + 3, z);
			}

			c.set(x, height, 0, p.trim);
			c.set(x, height + 1, 0, p.rampart);

			if ((x & 1) == 0) {
				c.set(x, height + 2, 0, p.rampart);
			}

			c.set(x, height + 1, inner, p.post);
		}

		if (length > 4) {
			c.set(length / 2, height + 2, inner, p.light);
		}

		for (int z = 1; z < inner; z++) {
			if (stepBefore > 0) {
				c.set(0, height + 1, z, p.stairs(Direction.WEST, false));
			}

			if (stepAfter > 0) {
				c.set(length - 1, height + 1, z, p.stairs(Direction.EAST, false));
			}
		}
	}
}
