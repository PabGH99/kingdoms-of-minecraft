package net.kingdomsmod.work;

import java.util.List;

import net.kingdomsmod.labour.Area;
import net.kingdomsmod.labour.Trade;
import net.kingdomsmod.labour.Workforce;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/**
 * Reads what the land around a settlement has to offer from the world's biomes. It asks the biome
 * source, never a chunk, so nothing is generated or loaded however far it looks (GDD 7.2).
 */
final class Countryside implements Workforce.Surveyor {
	/** Radius of "around the settlement", in blocks. */
	private static final int HOME = 112;
	private static final int STEP = 64;
	private static final int NEAREST = 192;
	private static final int FURTHEST = 1280;
	/** Areas closer than this to a known one are the same area. */
	private static final int APART = 224;

	private final ServerLevel level;
	private final BlockPos center;

	Countryside(ServerLevel level, BlockPos center) {
		this.level = level;
		this.center = center;
	}

	private boolean isRich(TagKey<Biome> biomes, int x, int z) {
		BiomeSource source = level.getChunkSource().getGenerator().getBiomeSource();
		Climate.Sampler climate = level.getChunkSource().randomState().sampler();
		Holder<Biome> biome = source.getNoiseBiome(x >> 2, level.getSeaLevel() + 4 >> 2, z >> 2, climate);
		return biome.is(biomes);
	}

	private static TagKey<Biome> tag(Trade.Source source) {
		return TagKey.create(Registries.BIOME, Identifier.parse(source.biomes().replace("#", "")));
	}

	@Override
	public Area home(String trade, Trade.Source source) {
		TagKey<Biome> biomes = tag(source);
		int rich = 0;
		int all = 0;

		for (int dx = -HOME; dx <= HOME; dx += 16) {
			for (int dz = -HOME; dz <= HOME; dz += 16) {
				if (dx * dx + dz * dz <= HOME * HOME) {
					all++;
					rich += isRich(biomes, center.getX() + dx, center.getZ() + dz) ? 1 : 0;
				}
			}
		}

		double full = source.richness() * (source.everywhere() + (1 - source.everywhere()) * rich / all);
		return new Area(trade, center.getX(), center.getZ(), 0, full, full);
	}

	@Override
	public Area far(String trade, Trade.Source source, List<Area> known) {
		TagKey<Biome> biomes = tag(source);

		// Outward in rings: the first hit is the nearest.
		for (int radius = NEAREST; radius <= FURTHEST; radius += STEP) {
			int points = (int) (2 * Math.PI * radius / STEP);

			for (int k = 0; k < points; k++) {
				double angle = 2 * Math.PI * k / points;
				int x = center.getX() + (int) Math.round(Math.cos(angle) * radius);
				int z = center.getZ() + (int) Math.round(Math.sin(angle) * radius);

				if (isRich(biomes, x, z) && known.stream().allMatch(area -> Math.hypot(area.x - x, area.z - z) >= APART)) {
					return new Area(trade, x, z, radius, source.richness(), source.richness());
				}
			}
		}

		return null;
	}
}
