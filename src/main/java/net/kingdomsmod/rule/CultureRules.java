package net.kingdomsmod.rule;

/** What happens to the culture of a conquered settlement (GDD ch. 4.2). */
public final class CultureRules {
	public enum Outcome {
		/** The new ruler picks the culture freely. */
		RULER_CHOOSES,
		/** The settlement keeps the culture it already has. */
		KEEP_ORIGINAL,
		/** The settlement takes the culture of the conquering realm. */
		ADOPT_CONQUEROR
	}

	private CultureRules() {
	}

	/**
	 * @param level            category of the conquered settlement
	 * @param conquerorHasRealm whether the conqueror already governed at least one settlement
	 */
	public static Outcome onConquest(SettlementLevel level, boolean conquerorHasRealm) {
		if (conquerorHasRealm) {
			return Outcome.ADOPT_CONQUEROR;
		}

		return level.index() <= 1 ? Outcome.RULER_CHOOSES : Outcome.KEEP_ORIGINAL;
	}
}
