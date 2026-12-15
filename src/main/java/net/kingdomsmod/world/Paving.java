package net.kingdomsmod.world;

import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** What people walk on, and what lights their way. */
public final class Paving {
	private Paving() {
	}

	/**
	 * One block of a straight road.
	 *
	 * @param side 0 in the middle, 1 at the edges
	 * @param along any number that grows by one with every step down the road
	 * @return nothing where the ground shows through
	 */
	static @Nullable BlockState road(@Nullable CastleDesign design, Palette p, int side, int along, BlockPos pos) {
		int roll = CastleArt.roll(pos.getX(), 11, pos.getZ());
		BlockState common = p.road.at(pos.getX(), pos.getY(), pos.getZ());
		boolean edge = side != 0;

		if (design == null) {
			return edge && roll < 25 ? null : common;
		}

		return switch (design) {
			case ROYAL -> edge ? roll < 28 ? null : common : Math.floorMod(along, 5) == 0 ? p.trim : common;
			// Logs across the mud.
			case NORDIC -> Math.floorMod(along, 3) == 0 ? edge && roll < 20 ? null : p.planks : edge && roll < 35 ? null : common;
			case DESERT -> edge ? roll < 22 ? null : common : Math.floorMod(along, 2) == 0 ? p.floorInlay : b("smooth_sandstone");
			case MARITIME -> edge ? Math.floorMod(along, 5) == 0 ? p.trim : roll < 15 ? null : b("prismarine_bricks") : common;
			// Boards, some of which have sunk.
			case SWAMP -> roll < (edge ? 32 : 10) ? null : Math.floorMod(along, 4) == 0 ? p.stripped : p.planks;
			// Stepping stones with grass in between.
			case TROPICAL -> Math.floorMod(along, 3) == 2 && roll < 70 || edge && roll < 40 ? null : common;
			case SYLVAN -> edge ? roll < 45 ? null : Blocks.MOSS_BLOCK.defaultBlockState() : common;
			case TRIBAL -> edge && roll < 42 ? null : !edge && Math.floorMod(along, 7) == 0 ? b("orange_terracotta") : common;
			case MINING -> edge ? roll < 15 ? null : common : Math.floorMod(along, 4) == 0 ? b("waxed_cut_copper") : b("polished_deepslate");
		};
	}

	private static BlockState b(String name) {
		return Palette.block(name).defaultBlockState();
	}

	/** A trodden street that has been paved in places: {@code share} of a hundred blocks. Nothing if this one has not. */
	static @Nullable BlockState street(Palette p, int share, BlockPos pos) {
		// Whole patches get paved, not single blocks.
		int patch = CastleArt.roll(Math.floorDiv(pos.getX(), 3), 5, Math.floorDiv(pos.getZ(), 3));
		int roll = CastleArt.roll(pos.getX(), 3, pos.getZ());
		return patch * 0.7 + roll * 0.3 < share ? p.road.at(pos.getX(), pos.getY(), pos.getZ()) : null;
	}

	/** The last part of a road across the country looks like the streets it leads to. */
	public static @Nullable BlockState country(Culture culture, int share, BlockPos pos) {
		return street(Palette.of(culture), share, pos);
	}

	/** Puts up a lamp beside a road across the country, if there is room. */
	public static boolean lamp(ServerLevel level, BlockPos ground, Direction toward, Culture culture, Heraldry heraldry) {
		for (BlockPos pos : BlockPos.betweenClosed(ground.offset(-1, 1, -1), ground.offset(1, 6, 1))) {
			if (!level.getBlockState(pos).canBeReplaced() || !level.getFluidState(pos).isEmpty()) {
				return false;
			}
		}

		new OrnamentPiece(OrnamentPiece.Kind.LAMP, ground, toward, culture, heraldry).raise(level);
		return true;
	}
}
