package net.kingdomsmod.rule;

/**
 * What unhappy people do before they take up arms (GDD 14.2): they work less, down tools, send the merchants
 * away, desert and leave. That they work less is part of {@link Economy#productivity}.
 */
public final class Discontent {
	/** Output left while people are on strike. */
	public static final double STRIKE = 0.35;
	/** Output left in a town nobody can leave or enter. */
	public static final double SIEGE = 0.4;

	private Discontent() {
	}

	private static double below(double mood, double limit, double chance) {
		return mood >= limit ? 0 : chance * (limit - mood) / limit;
	}

	/** Daily chance of a strike. */
	public static double strike(double mood) {
		return below(mood, 30, 0.6);
	}

	/** Part of their business merchants still do. */
	public static double commerce(double mood) {
		return mood >= 30 ? 1 : mood >= 15 ? 0.5 : 0;
	}

	/** Daily chance that a soldier goes home for good. */
	public static double desertion(double mood) {
		return below(mood, 28, 0.5);
	}

	/** Daily chance that somebody packs and looks for a better place. */
	public static double flight(double mood) {
		return below(mood, 32, 0.6);
	}

	/** Mood lost every day to wars that come one after the other, whoever wins them. A single one is forgiven. */
	public static double weariness(double weariness) {
		return Math.max(0, weariness - 20) * 0.03;
	}

	/** Whether a settlement would side with the neighbours who have risen up. */
	public static boolean joinsRebels(double mood, double oldLoyalty) {
		return mood < 32 || mood < 50 && oldLoyalty > 40;
	}
}
