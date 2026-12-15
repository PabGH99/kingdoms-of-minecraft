package net.kingdomsmod.world;

import java.util.Locale;

import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.SettlementLevel;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * The shapes a castle can have. A culture names one in its file; each comes in five sizes.
 *
 * <p>The numbers below say where the throne stands. Worlds remember the design of their castles but not
 * the numbers, so a size that has been released must never change.
 */
enum CastleDesign {
	/** Round towers, moat and gatehouse; a turreted manor when small. */
	ROYAL(
			new Frame(13, 18, 30, 2, 4, 15, 6, 0, 1),
			new Frame(21, 27, 40, 5, 6, 23, 7, 0, 1),
			new Frame(31, 43, 56, 8, 14, 37, 8, 5, 1),
			new Frame(41, 59, 68, 12, 24, 49, 11, 5, 2),
			new Frame(47, 66, 78, 13, 26, 56, 11, 6, 2)) {
		@Override
		CastleArt artist(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int level) {
			return new RoyalCastle(piece, canvas, palette, frame(level), level);
		}
	},
	/** Mead hall with stacked roofs behind a palisade with timber watchtowers. */
	NORDIC(
			new Frame(13, 19, 24, 2, 3, 16, 5, 0, 1),
			new Frame(21, 27, 28, 6, 5, 23, 6, 0, 1),
			new Frame(31, 43, 34, 7, 13, 37, 5, 5, 1),
			new Frame(39, 53, 46, 10, 18, 46, 5, 5, 2),
			new Frame(47, 61, 58, 12, 21, 54, 6, 6, 2)) {
		@Override
		CastleArt artist(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int level) {
			return new NordicCastle(piece, canvas, palette, frame(level), level);
		}
	},
	/** Domed palace with minarets around a garden court with pools. */
	DESERT(
			new Frame(13, 17, 22, 1, 2, 14, 6, 0, 1),
			new Frame(21, 25, 32, 3, 4, 21, 7, 0, 1),
			new Frame(31, 43, 38, 5, 16, 38, 9, 5, 1),
			new Frame(41, 55, 50, 8, 22, 49, 11, 5, 2),
			new Frame(49, 64, 62, 11, 27, 57, 12, 6, 2)) {
		@Override
		CastleArt artist(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int level) {
			return new DesertPalace(piece, canvas, palette, frame(level), level);
		}
	},
	/** White halls around a harbour basin, with a lighthouse. */
	MARITIME(
			new Frame(13, 18, 26, 2, 4, 15, 6, 0, 1),
			new Frame(21, 27, 30, 4, 7, 23, 7, 0, 1),
			new Frame(31, 43, 38, 7, 16, 38, 8, 5, 1),
			new Frame(41, 57, 48, 10, 25, 51, 10, 5, 2),
			new Frame(47, 64, 56, 11, 28, 57, 11, 6, 2)) {
		@Override
		CastleArt artist(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int level) {
			return new MaritimeCastle(piece, canvas, palette, frame(level), level);
		}
	},
	/** Crooked house on stilts over dark water. */
	SWAMP(
			new Frame(13, 18, 26, 2, 4, 15, 6, 0, 1),
			new Frame(21, 27, 38, 5, 6, 23, 7, 0, 1),
			new Frame(31, 43, 46, 8, 14, 37, 8, 5, 1),
			new Frame(41, 57, 54, 11, 21, 49, 9, 5, 2),
			new Frame(47, 64, 58, 13, 24, 55, 9, 6, 2)) {
		@Override
		CastleArt artist(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int level) {
			return new SwampKeep(piece, canvas, palette, frame(level), level);
		}
	},
	/** Stepped pyramid with the hall inside it. */
	TROPICAL(
			new Frame(13, 18, 28, 2, 4, 15, 6, 0, 1),
			new Frame(21, 28, 32, 5, 6, 23, 7, 0, 1),
			new Frame(33, 45, 38, 9, 14, 38, 8, 5, 1),
			new Frame(43, 62, 46, 12, 22, 50, 10, 5, 2),
			new Frame(49, 66, 52, 13, 25, 55, 11, 6, 2)) {
		@Override
		CastleArt artist(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int level) {
			return new JungleTemple(piece, canvas, palette, frame(level), level);
		}
	},
	/** Hall among the roots of a giant tree. */
	SYLVAN(
			new Frame(13, 18, 30, 2, 4, 15, 6, 0, 1),
			new Frame(21, 27, 38, 5, 6, 23, 7, 0, 1),
			new Frame(31, 43, 46, 8, 14, 37, 8, 5, 1),
			new Frame(41, 57, 56, 12, 22, 49, 9, 5, 2),
			new Frame(47, 64, 66, 13, 25, 56, 10, 6, 2)) {
		@Override
		CastleArt artist(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int level) {
			return new SylvanHall(piece, canvas, palette, frame(level), level);
		}
	},
	/** Great straw roof inside walls of mud. */
	TRIBAL(
			new Frame(13, 18, 22, 2, 4, 15, 5, 0, 1),
			new Frame(21, 27, 28, 5, 6, 22, 6, 0, 1),
			new Frame(31, 43, 34, 8, 15, 36, 7, 5, 1),
			new Frame(41, 57, 40, 11, 22, 49, 8, 5, 2),
			new Frame(47, 64, 44, 12, 26, 55, 9, 6, 2)) {
		@Override
		CastleArt artist(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int level) {
			return new TribalSeat(piece, canvas, palette, frame(level), level);
		}
	},
	/** Dark fortress with chimneys and a winding tower. */
	MINING(
			new Frame(13, 18, 26, 2, 4, 15, 6, 0, 1),
			new Frame(21, 27, 32, 5, 6, 23, 7, 0, 1),
			new Frame(31, 43, 40, 8, 14, 37, 8, 5, 1),
			new Frame(41, 57, 50, 11, 22, 49, 10, 5, 2),
			new Frame(47, 64, 58, 12, 25, 56, 11, 6, 2)) {
		@Override
		CastleArt artist(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int level) {
			return new MiningHold(piece, canvas, palette, frame(level), level);
		}
	};

	/**
	 * Measures of one size. The entrance is in the middle of the south side, z = 0.
	 *
	 * @param west     x of the western wall of the throne hall; the eastern one mirrors it
	 * @param south    z of its front wall
	 * @param north    z of its back wall
	 * @param eaves    height of its walls
	 * @param treasury depth of the strongroom behind the throne, 0 for none
	 * @param dais     steps up to the throne
	 */
	record Frame(int width, int depth, int height, int west, int south, int north, int eaves, int treasury, int dais) {
		int mid() {
			return width / 2;
		}

		int throneWall() {
			return north - treasury;
		}

		BlockPos throne() {
			return new BlockPos(mid(), dais + 1, throneWall() - 2);
		}

		/** Open floor in front of the throne, where the court gathers. */
		BlockPos hall() {
			return new BlockPos(mid(), 1, throneWall() - 7);
		}
	}

	private final Frame[] frames;

	CastleDesign(Frame... frames) {
		this.frames = frames;
	}

	Frame frame(int level) {
		return frames[level];
	}

	Frame frame(SettlementLevel level) {
		return frames[level.index()];
	}

	abstract CastleArt artist(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int level);

	String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	static @Nullable CastleDesign byId(String id) {
		return id.isEmpty() ? null : valueOf(id.toUpperCase(Locale.ROOT));
	}

	/** What a culture builds today, or null for the plain castle every culture had at first. */
	static @Nullable CastleDesign of(Culture culture) {
		return byId(culture.type().castle());
	}
}
