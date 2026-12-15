package net.kingdomsmod.land;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.travel.Router;
import net.kingdomsmod.travel.Terrain;

/**
 * A place with riches. Where they are follows from the seed alone, so nothing has to be saved and places
 * nobody has ever been to have theirs too.
 */
public record Deposit(Riches riches, int x, int z) {
	public static final Codec<Deposit> CODEC = RecordCodecBuilder.create(i -> i.group(
			Riches.CODEC.fieldOf("riches").forGetter(Deposit::riches),
			Codec.INT.fieldOf("x").forGetter(Deposit::x),
			Codec.INT.fieldOf("z").forGetter(Deposit::z)
	).apply(i, Deposit::new));

	/** The world is divided into squares of this size, with one deposit each at most. */
	static final int REGION = 768;
	private static final double CHANCE = 0.62;
	/** Distance at which somebody works a deposit. */
	public static final double REACH = 96;

	public double distanceTo(double px, double pz) {
		return Math.hypot(px - x, pz - z);
	}

	private static long mix(long value) {
		long mixed = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L;
		mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
		return mixed ^ mixed >>> 31;
	}

	static Optional<Deposit> in(long seed, int regionX, int regionZ, Router.Chart chart) {
		long roll = mix(seed ^ mix(regionX * 0x9E3779B97F4A7C15L + regionZ * 0xC2B2AE3D27D4EB4FL + 77));

		if ((roll & 1023) / 1024.0 >= CHANCE) {
			return Optional.empty();
		}

		int room = REGION - 128;
		int x = regionX * REGION + 64 + (int) ((roll >>> 10 & 0xFFFF) * room >> 16);
		int z = regionZ * REGION + 64 + (int) ((roll >>> 26 & 0xFFFF) * room >> 16);
		Terrain terrain = chart.at(Router.cell(x), Router.cell(z));

		if (terrain == Terrain.SEA) {
			return Optional.empty();
		}

		int kind = (int) (roll >>> 42 & 0xFF) * 100 >> 8;
		// Mountains have ore, plains have fields.
		Riches riches = terrain == Terrain.ROUGH ? kind < 35 ? Riches.IRON : kind < 65 ? Riches.QUARRY : kind < 85 ? Riches.GOLD : Riches.TIMBER
				: kind < 32 ? Riches.FERTILE : kind < 58 ? Riches.TIMBER : kind < 76 ? Riches.QUARRY : kind < 93 ? Riches.IRON : Riches.GOLD;
		return Optional.of(new Deposit(riches, x, z));
	}

	/** Every deposit within a square around a place. */
	public static List<Deposit> around(long seed, double x, double z, double reach, Router.Chart chart) {
		List<Deposit> found = new ArrayList<>();

		for (int rx = region(x - reach); rx <= region(x + reach); rx++) {
			for (int rz = region(z - reach); rz <= region(z + reach); rz++) {
				in(seed, rx, rz, chart).filter(deposit -> Math.abs(deposit.x - x) <= reach && Math.abs(deposit.z - z) <= reach).ifPresent(found::add);
			}
		}

		return found;
	}

	private static int region(double block) {
		return Math.floorDiv((int) Math.floor(block), REGION);
	}
}
