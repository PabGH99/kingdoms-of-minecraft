package net.kingdomsmod.rule;

import java.util.Map;

/** How a villager king decides what his realm needs next (GDD 15.3): the situation first, then his character. */
public final class Statecraft {
	/** Nobody changes his mind for a trifle. */
	private static final double STUBBORN = 7;

	/**
	 * A realm as its king sees it.
	 *
	 * @param reserve   days of expenses there are coins for
	 * @param foodDays  days of food in the stores
	 * @param own       worth of his soldiers
	 * @param threat    worth of the soldiers of the strongest neighbour who is no friend
	 * @param prey      the same for the weakest one, or 0 if there is nobody to attack
	 * @param contested squares of land somebody else claims too
	 * @param sites     good places for an outpost
	 * @param losing    whether he is losing a war
	 */
	public record View(Personality personality, boolean crisis, double reserve, double mood, double foodDays, double own, double threat, double prey, int contested, int sites, int partners,
			double weariness, boolean war, boolean losing) {
	}

	private Statecraft() {
	}

	private static double edge(double a, double b) {
		return Math.clamp(Math.log((a + 2) / (b + 2)) / Math.log(2), -2, 2);
	}

	private static double nature(Personality personality, Aim aim) {
		return switch (personality) {
			case PEACEFUL -> aim == Aim.PROSPER ? 20 : aim == Aim.COMMERCE ? 10 : aim == Aim.CONQUER ? -40 : aim == Aim.ARM ? -15 : 0;
			case EXPANSIONIST -> aim == Aim.EXPAND ? 20 : aim == Aim.CONQUER ? 14 : 0;
			case MERCANTILE -> aim == Aim.COMMERCE ? 22 : aim == Aim.PROSPER ? 8 : aim == Aim.CONQUER ? -25 : 0;
			case MILITARIST -> aim == Aim.ARM ? 18 : aim == Aim.CONQUER ? 16 : aim == Aim.COMMERCE ? -8 : 0;
			case ISOLATIONIST -> aim == Aim.PROSPER ? 12 : aim == Aim.DEFEND ? 10 : aim == Aim.COMMERCE ? -20 : aim == Aim.CONQUER ? -20 : 0;
			case OPPORTUNIST -> aim == Aim.COMMERCE || aim == Aim.EXPAND || aim == Aim.CONQUER ? 7 : 0;
			case AMBITIOUS -> aim == Aim.EXPAND || aim == Aim.CONQUER ? 11 : aim == Aim.ARM ? 6 : 0;
			case DEFENSIVE -> aim == Aim.DEFEND ? 16 : aim == Aim.ARM ? 5 : aim == Aim.CONQUER ? -22 : 0;
		};
	}

	static double score(View view, Aim aim) {
		double fear = view.threat <= 0 ? 0 : Math.max(0, edge(view.threat, view.own));
		return nature(view.personality, aim) + switch (aim) {
			case RECOVER -> (view.crisis ? 100 : 0) + Math.max(0, 42 - view.mood) * 2.5 + Math.max(0, 3 - view.reserve) * 12 + view.weariness * 0.4 - (view.war ? 15 : 0);
			case PROSPER -> 20 + Math.max(0, 6 - view.foodDays) * 4 + (view.mood < 60 ? 8 : 0);
			case COMMERCE -> 14 + Math.min(4, view.partners) * 3 + (view.reserve < 8 ? 6 : 0);
			case EXPAND -> 6 + Math.min(3, view.sites) * 6 + Math.min(12, view.contested * 0.8) + (view.reserve > 8 ? 6 : 0);
			case ARM -> 8 + fear * 12 + (view.war ? 25 : 0);
			case CONQUER -> view.prey <= 0 || view.own < 4 ? -60 : 2 + edge(view.own, view.prey) * 12 + Math.min(8, view.contested * 0.5) - Math.max(0, 50 - view.mood) - view.weariness * 0.6 + (view.war && !view.losing ? 20 : 0);
			case DEFEND -> 4 + fear * 13 + (view.losing ? 50 : 0);
		};
	}

	public static Aim choose(View view, Aim current) {
		Aim best = current;
		double most = score(view, current) + STUBBORN;

		for (Aim aim : Aim.values()) {
			double score = score(view, aim);

			if (score > most) {
				best = aim;
				most = score;
			}
		}

		return best;
	}

	/** What a realm counts for in the world. How big its towns were built does not matter, only what it has made of them. */
	public static double power(double strength, int population, int towns, double treasury, double income) {
		return strength + population * 0.25 + towns * 5 + Math.log1p(Math.max(0, treasury) / 50) * 4 + Math.max(0, income) * 0.3;
	}

	/**
	 * The realm that overshadows all others, or 0 if there is none.
	 *
	 * @param before whoever has been it up to now: a name fades slowly
	 * @param towns  settlements by realm; nobody becomes one with a single town
	 */
	public static int hegemon(Map<Integer, Double> powers, Map<Integer, Integer> towns, int before) {
		if (powers.size() < 3) {
			return 0;
		}

		double all = powers.values().stream().mapToDouble(Double::doubleValue).sum();
		int first = powers.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(0);
		double most = powers.getOrDefault(first, 0.0);
		double second = powers.entrySet().stream().filter(entry -> entry.getKey() != first).mapToDouble(Map.Entry::getValue).max().orElse(0);
		boolean again = first == before;
		return towns.getOrDefault(first, 0) >= (again ? 2 : 3) && most >= second * (again ? 1.3 : 1.7) && most >= all * (again ? 0.25 : 0.32) ? first : 0;
	}
}
