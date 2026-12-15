package net.kingdomsmod.land;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiPredicate;

import net.kingdomsmod.rule.Resource;

/** Looks for good places for an outpost. Like all ideas of the people it waits for the ruler's yes (GDD 9.1, rule 21). */
public final class Survey {
	/** An outpost is of no use under the walls of a town. */
	public static final double FROM_TOWN = 150;
	/** Nor next to another one. */
	public static final double FROM_OUTPOST = 200;
	/** How far from home people go to live. */
	public static final double FROM_HOME = 1000;

	/** Why they would like one there. */
	public enum Reason {
		RICHES,
		BORDER
	}

	public enum Hurdle {
		NONE,
		/** Under the walls of a town. */
		TOWN,
		OUTPOST,
		FAR,
		SEA,
		/** Undisputed land of somebody else. */
		FOREIGN,
		/** The town has as many as it can look after. */
		LIMIT,
		COINS,
		MATERIALS
	}

	public record Site(int x, int z, Reason reason, @org.jspecify.annotations.Nullable Riches riches, double score) {
	}

	private Survey() {
	}

	/** How many outposts a town can look after. */
	public static int limit(int level) {
		return 1 + (level + 1) / 2;
	}

	/** Whether the place itself is fit for an outpost of a town. */
	public static Hurdle hurdle(Land land, int town, int realm, double x, double z, List<Outpost> outposts, List<Land.Holding> towns, BiPredicate<Double, Double> sea) {
		if (towns.stream().anyMatch(each -> Math.hypot(each.x() - x, each.z() - z) < FROM_TOWN)) {
			return Hurdle.TOWN;
		}

		if (outposts.stream().anyMatch(post -> post.distanceTo(x, z) < FROM_OUTPOST)) {
			return Hurdle.OUTPOST;
		}

		if (towns.stream().noneMatch(each -> each.town() == town && Math.hypot(each.x() - x, each.z() - z) <= FROM_HOME)) {
			return Hurdle.FAR;
		}

		Land.Claim claim = land.at(x, z);

		if (claim != null && claim.realm() != realm && !(claim.contested() && claim.rival() == realm)) {
			return Hurdle.FOREIGN;
		}

		return sea.test(x, z) ? Hurdle.SEA : Hurdle.NONE;
	}

	/** Places worth having around a town, the best first. */
	public static List<Site> sites(Land land, int town, int realm, double homeX, double homeZ, List<Deposit> deposits, List<Outpost> outposts, List<Land.Holding> towns,
			BiPredicate<Double, Double> sea, java.util.function.ToDoubleFunction<Resource> shortage) {
		List<Site> sites = new ArrayList<>();

		for (Deposit deposit : deposits) {
			if (hurdle(land, town, realm, deposit.x(), deposit.z(), outposts, towns, sea) == Hurdle.NONE) {
				Land.Claim claim = land.at(deposit.x(), deposit.z());
				double need = deposit.riches().resource() == null ? 0.8 : shortage.applyAsDouble(deposit.riches().resource());
				// What others want too had better be taken quickly.
				sites.add(new Site(deposit.x(), deposit.z(), Reason.RICHES, deposit.riches(), 0.6 + need * 0.6 + (claim != null && claim.contested() ? 0.3 : 0) - deposit.distanceTo(homeX, homeZ) / 2500));
			}
		}

		for (int i = 0; i < 16; i++) {
			double angle = i * Math.PI / 8;

			for (double far = 240; far <= 800; far += 70) {
				double x = Math.floor(homeX + Math.cos(angle) * far);
				double z = Math.floor(homeZ + Math.sin(angle) * far);
				Land.Claim claim = land.at(x, z);

				if (claim != null && claim.contested() && (claim.realm() == realm || claim.rival() == realm)) {
					if (hurdle(land, town, realm, x, z, outposts, towns, sea) == Hurdle.NONE) {
						sites.add(new Site((int) x, (int) z, Reason.BORDER, null, 0.65 - far / 4000));
					}

					break;
				}
			}
		}

		sites.sort(Comparator.comparingDouble(Site::score).reversed());
		return sites;
	}
}
