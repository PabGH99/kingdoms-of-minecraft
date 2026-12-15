package net.kingdomsmod.work;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import net.kingdomsmod.land.Ground;
import net.kingdomsmod.realm.KingdomsState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Util;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;

/**
 * Draws the land for maps, sheet by sheet. Asking the biome source takes a while, so it is done on another
 * thread; like world generation it needs nothing but the seed.
 */
public final class Cartographer {
	/** Blocks of a square of ground. */
	public static final int SQUARE = 32;
	/** Squares along the side of a sheet. */
	public static final int SIDE = 64;
	public static final int SHEET = SQUARE * SIDE;
	/** Nobody knows what is further away than this from all known towns. */
	private static final double KNOWN = 1700;
	private static final int LIMIT = 400;

	/** Finished sheets, the one not asked for the longest first. */
	private static final Map<Long, CompletableFuture<byte[]>> SHEETS = new LinkedHashMap<>(64, 0.75F, true);

	private Cartographer() {
	}

	public static void close() {
		SHEETS.clear();
	}

	private static long key(int x, int z) {
		return (long) x << 32 | z & 0xFFFFFFFFL;
	}

	private static CompletableFuture<byte[]> sheet(ServerLevel level, int sheetX, int sheetZ) {
		return SHEETS.computeIfAbsent(key(sheetX, sheetZ), key -> {
			BiomeSource source = level.getChunkSource().getGenerator().getBiomeSource();
			Climate.Sampler sampler = level.getChunkSource().randomState().sampler();
			int height = level.getSeaLevel() + 4 >> 2;
			return CompletableFuture.supplyAsync(() -> {
				byte[] ground = new byte[SIDE * SIDE];

				for (int x = 0; x < SIDE; x++) {
					for (int z = 0; z < SIDE; z++) {
						int blockX = sheetX * SHEET + x * SQUARE + SQUARE / 2;
						int blockZ = sheetZ * SHEET + z * SQUARE + SQUARE / 2;
						ground[x + z * SIDE] = (byte) classify(source.getNoiseBiome(blockX >> 2, height, blockZ >> 2, sampler)).ordinal();
					}
				}

				return ground;
			}, Util.backgroundExecutor());
		});
	}

	private static Ground classify(Holder<Biome> biome) {
		if (biome.is(BiomeTags.IS_OCEAN)) {
			return Ground.SEA;
		} else if (biome.is(BiomeTags.IS_RIVER)) {
			return Ground.RIVER;
		} else if (biome.is(BiomeTags.IS_BEACH)) {
			return Ground.BEACH;
		} else if (biome.is(BiomeTags.IS_MOUNTAIN)) {
			return Ground.MOUNTAIN;
		} else if (biome.is(BiomeTags.IS_BADLANDS)) {
			return Ground.BADLANDS;
		} else if (biome.is(Biomes.DESERT)) {
			return Ground.DESERT;
		} else if (biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP)) {
			return Ground.SWAMP;
		} else if (biome.is(BiomeTags.IS_JUNGLE)) {
			return Ground.JUNGLE;
		} else if (biome.is(BiomeTags.IS_SAVANNA)) {
			return Ground.SAVANNA;
		} else if (biome.is(BiomeTags.IS_TAIGA)) {
			return Ground.TAIGA;
		} else if (biome.value().getBaseTemperature() < 0.15F) {
			return Ground.SNOW;
		}

		return biome.is(BiomeTags.IS_FOREST) ? Ground.FOREST : Ground.PLAINS;
	}

	/** Finds a sheet and hands it over on the server thread, with blanks where nobody has been. */
	public static void ask(ServerPlayer player, int sheetX, int sheetZ, java.util.function.Consumer<byte[]> then) {
		ServerLevel level = player.level().getServer().overworld();
		sheet(level, sheetX, sheetZ).thenAcceptAsync(ground -> then.accept(mask(level, player, sheetX, sheetZ, ground)), level.getServer());

		while (SHEETS.size() > LIMIT) {
			SHEETS.remove(SHEETS.keySet().iterator().next());
		}
	}

	private static byte[] mask(ServerLevel level, ServerPlayer player, int sheetX, int sheetZ, byte[] ground) {
		List<BlockPos> known = new ArrayList<>(KingdomsState.get(level.getServer()).settlements().stream().map(town -> town.site.center()).toList());

		if (player.level() == level) {
			known.add(player.blockPosition());
		}

		double middleX = (sheetX + 0.5) * SHEET;
		double middleZ = (sheetZ + 0.5) * SHEET;
		known.removeIf(place -> Math.hypot(place.getX() - middleX, place.getZ() - middleZ) > KNOWN + SHEET * 0.75);
		byte[] seen = new byte[ground.length];

		for (int x = 0; x < SIDE && !known.isEmpty(); x++) {
			for (int z = 0; z < SIDE; z++) {
				double blockX = sheetX * SHEET + x * SQUARE;
				double blockZ = sheetZ * SHEET + z * SQUARE;
				// The edge of what is known is as ragged as any.
				double edge = KNOWN + Math.sin(blockX / 190) * 70 + Math.cos(blockZ / 150) * 70;

				for (BlockPos place : known) {
					if (Math.hypot(place.getX() - blockX, place.getZ() - blockZ) < edge) {
						seen[x + z * SIDE] = ground[x + z * SIDE];
						break;
					}
				}
			}
		}

		return seen;
	}
}
