package net.kingdomsmod.world;

import java.util.Objects;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** A street lamp or a statue, in the manner of the people who live there. */
public final class OrnamentPiece extends KingdomPiece {
	public enum Kind {
		LAMP(3, 8),
		STATUE(5, 13);

		final int size;
		final int height;

		Kind(int size, int height) {
			this.size = size;
			this.height = height;
		}
	}

	private final Kind kind;
	private final CastleDesign design;

	/**
	 * @param ground block on which it stands, in the middle
	 * @param toward where the road is
	 */
	public OrnamentPiece(Kind kind, BlockPos ground, Direction toward, Culture culture, Heraldry heraldry) {
		super(ModContent.ORNAMENT_PIECE, box(ground.getX() - kind.size / 2, ground.getY(), ground.getZ() - kind.size / 2, kind.size, kind.height, kind.size, turn(kind, toward)), turn(kind, toward), culture, heraldry);
		this.kind = kind;
		this.design = Objects.requireNonNullElse(CastleDesign.of(culture), CastleDesign.ROYAL);
	}

	/** The arm of a lamp reaches over the road; a statue looks at it. */
	private static Direction turn(Kind kind, Direction toward) {
		return kind == Kind.STATUE ? toward.getOpposite() : toward;
	}

	public OrnamentPiece(CompoundTag tag) {
		super(ModContent.ORNAMENT_PIECE, tag);
		this.kind = tag.getStringOr("kind", "").equals("statue") ? Kind.STATUE : Kind.LAMP;
		this.design = Objects.requireNonNullElse(CastleDesign.byId(tag.getStringOr("design", "")), CastleDesign.ROYAL);
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		super.addAdditionalSaveData(context, tag);
		tag.putString("kind", kind == Kind.STATUE ? "statue" : "lamp");
		tag.putString("design", design.id());
	}

	/** Too small to flatten the land for. */
	@Override
	public boolean isCloseToChunk(ChunkPos pos, int distance) {
		return false;
	}

	@Override
	protected void draw(Canvas c, Palette p) {
		TownArt art = TownArt.of(design, this, c, p, kind.size, kind.size);
		int mid = kind.size / 2;

		if (kind == Kind.LAMP) {
			c.footing(mid, -1, mid, p.plinth);
			c.set(mid, 0, mid, p.plinth);
			art.lamp(mid, mid);
			return;
		}

		// The land around is nobody's, so only what grew there goes.
		for (int x = 0; x < kind.size; x++) {
			for (int z = 0; z < kind.size; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				for (int y = 1; y < kind.height; y++) {
					BlockState there = c.level.getBlockState(worldPos(x, y, z));

					if (!there.isAir() && BuildingSite.isNatural(there)) {
						c.set(x, y, z, CastleArt.AIR);
					}
				}

				c.footing(x, -1, z, p.plinth);
				c.set(x, 0, z, CastleArt.inside(x - mid, z - mid, 2) ? p.plinth : p.road);
			}
		}

		art.statue(mid, mid);
	}
}
