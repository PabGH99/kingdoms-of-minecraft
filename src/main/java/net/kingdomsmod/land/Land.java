package net.kingdomsmod.land;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import net.kingdomsmod.travel.Router;
import org.jspecify.annotations.Nullable;

/**
 * Who the land belongs to (GDD ch. 16). Every town, and every outpost, has some say over the country
 * around it, less and less with distance; a place belongs to whoever has the most say there. Nothing is
 * drawn by hand, so borders move by themselves when towns grow, fall or change hands.
 *
 * <p>A province is the land that answers to one town.
 */
public final class Land {
	/** Where the second realm has nearly as much say as the first, the land is contested. */
	private static final double CONTEST = 0.13;
	/** Right outside a town nobody argues about whose land it is. */
	private static final double HEART = 130;
	private static final int BUCKET = 512;
	/** Size of the bends in a border, and how far they stick out. */
	private static final int BENDS = 150;
	private static final double SWAY = 0.2;

	/**
	 * A place people rule from.
	 *
	 * @param town  the town the land answers to, for an outpost the one it belongs to
	 * @param reach how far anybody listens
	 */
	public record Holding(int town, int realm, double x, double z, double reach) {
	}

	/**
	 * @param rival the other realm with a say here, or 0
	 * @param hold  how firmly the land is held, 0 at the far edge
	 */
	public record Claim(int town, int realm, int rival, boolean contested, double hold) {
	}

	/**
	 * A province in numbers.
	 *
	 * @param cells  squares of {@link Router#CELL} blocks
	 * @param rivals how many of those another realm argues about, by realm
	 */
	public record Tract(int cells, Map<Integer, Integer> rivals) {
		public static final Tract NONE = new Tract(0, Map.of());

		public int contested() {
			return rivals.values().stream().mapToInt(Integer::intValue).sum();
		}
	}

	private final long seed;
	private final List<Holding> holdings;
	private final Map<Long, List<Holding>> buckets = new HashMap<>();
	private @Nullable Map<Integer, Tract> tracts;

	public Land(long seed, List<Holding> holdings) {
		this.seed = seed;
		this.holdings = List.copyOf(holdings);

		for (Holding holding : holdings) {
			double wide = holding.reach * (1 + SWAY);

			for (int x = bucket(holding.x - wide); x <= bucket(holding.x + wide); x++) {
				for (int z = bucket(holding.z - wide); z <= bucket(holding.z + wide); z++) {
					buckets.computeIfAbsent(key(x, z), id -> new ArrayList<>()).add(holding);
				}
			}
		}
	}

	private static int bucket(double block) {
		return Math.floorDiv((int) Math.floor(block), BUCKET);
	}

	private static long key(int x, int z) {
		return (long) x << 32 | z & 0xFFFFFFFFL;
	}

	/** How far people listen to a town. Its walls matter less than who lives there. */
	public static double reach(int level, int population, boolean capital) {
		return 200 + level * 55 + Math.min(250, population * 2.2) + (capital ? 50 : 0);
	}

	public List<Holding> holdings() {
		return holdings;
	}

	/** @return who owns a place, or null for no man's land */
	public @Nullable Claim at(double x, double z) {
		Holding first = null;
		double most = 0;
		int rival = 0;
		double second = 0;

		for (Holding holding : buckets.getOrDefault(key(bucket(x), bucket(z)), List.of())) {
			double say = say(holding, x, z);

			if (say <= 0) {
				continue;
			}

			if (first == null || say > most) {
				if (first != null && first.realm != holding.realm) {
					rival = first.realm;
					second = most;
				}

				first = holding;
				most = say;
			} else if (holding.realm != first.realm && say > second) {
				rival = holding.realm;
				second = say;
			}
		}

		return first == null ? null : new Claim(first.town, first.realm, rival, rival != 0 && most - second < CONTEST, most);
	}

	private double say(Holding holding, double x, double z) {
		double distance = Math.hypot(x - holding.x, z - holding.z);

		if (distance >= holding.reach * (1 + SWAY)) {
			return 0;
		}

		// Straight borders are for people with rulers; here they follow the hills.
		double part = distance / holding.reach;
		return 1 - part + (noise(seed + holding.town * 31L, x / BENDS, z / BENDS) - 0.5) * 2 * SWAY * Math.min(1, part) + (distance < HEART ? 1 : 0);
	}

	private static double hash(long seed, int x, int z) {
		long value = seed * 0x9E3779B97F4A7C15L + x * 0xC2B2AE3D27D4EB4FL + z * 0x165667B19E3779F9L;
		value = (value ^ value >>> 29) * 0xBF58476D1CE4E5B9L;
		value ^= value >>> 32;
		return (value & 0xFFFFF) / (double) 0x100000;
	}

	private static double noise(long seed, double x, double z) {
		int x0 = (int) Math.floor(x);
		int z0 = (int) Math.floor(z);
		double fx = x - x0;
		double fz = z - z0;
		fx = fx * fx * (3 - 2 * fx);
		fz = fz * fz * (3 - 2 * fz);
		double north = hash(seed, x0, z0) * (1 - fx) + hash(seed, x0 + 1, z0) * fx;
		double south = hash(seed, x0, z0 + 1) * (1 - fx) + hash(seed, x0 + 1, z0 + 1) * fx;
		return north * (1 - fz) + south * fz;
	}

	/** The provinces, by town. Worked out once and remembered. */
	public Map<Integer, Tract> tracts() {
		if (tracts == null) {
			Map<Integer, Integer> cells = new HashMap<>();
			Map<Integer, Map<Integer, Integer>> rivals = new HashMap<>();
			Set<Long> seen = new HashSet<>();

			for (Holding holding : holdings) {
				double wide = holding.reach * (1 + SWAY);

				for (int x = Router.cell(holding.x - wide); x <= Router.cell(holding.x + wide); x++) {
					for (int z = Router.cell(holding.z - wide); z <= Router.cell(holding.z + wide); z++) {
						Claim claim = seen.add(key(x, z)) ? at((x + 0.5) * Router.CELL, (z + 0.5) * Router.CELL) : null;

						if (claim != null) {
							cells.merge(claim.town, 1, Integer::sum);

							if (claim.contested) {
								rivals.computeIfAbsent(claim.town, id -> new TreeMap<>()).merge(claim.rival, 1, Integer::sum);
							}
						}
					}
				}
			}

			Map<Integer, Tract> found = new HashMap<>();
			cells.forEach((town, count) -> found.put(town, new Tract(count, Map.copyOf(rivals.getOrDefault(town, Map.of())))));
			tracts = found;
		}

		return tracts;
	}

	public Tract tract(int town) {
		return tracts().getOrDefault(town, Tract.NONE);
	}
}
