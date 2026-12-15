package net.kingdomsmod.rule;

/** Legitimacy, unrest and deposition (GDD ch. 5.4, 5.6, 14). */
public final class Throne {
	/** How a ruler came to power, which decides how legitimate they look on day one. */
	public enum Claim {
		FOUNDER(75),
		HEIR(70),
		CROWN_GIVEN(60),
		CHOSEN_BY_PEOPLE(55),
		/** Won in a quarrel about who comes next. */
		CLAIMANT(45),
		/** Taken in a coup. */
		USURPED(35),
		CONQUEST(30);

		private final double startingLegitimacy;

		Claim(double startingLegitimacy) {
			this.startingLegitimacy = startingLegitimacy;
		}

		public double startingLegitimacy() {
			return startingLegitimacy;
		}
	}

	public enum Unrest {
		CALM,
		GRUMBLING,
		PROTESTS,
		REVOLT
	}

	/** Lost every day by those who are thought more of than they deserve. */
	private static final double FADING = 0.25;

	private Throne() {
	}

	/** Legitimacy follows time on the throne and how the population is treated, one step a day. */
	public static double legitimacyAfterDay(double legitimacy, double satisfaction) {
		double delta = satisfaction >= 60 ? 1.0 : satisfaction >= 40 ? 0.5 : satisfaction >= 20 ? -0.5 : -1.5;

		if (delta > 0) {
			double most = standing(satisfaction);
			return legitimacy <= most ? Math.min(most, legitimacy + delta) : Math.max(most, legitimacy - FADING);
		}

		return Math.clamp(legitimacy + delta, 0.0, 100.0);
	}

	/** As much as people like that will ever say for a ruler: only those who live well think there could be no other. */
	private static double standing(double satisfaction) {
		return satisfaction >= 60 ? Math.min(100, 90 + satisfaction - 60) : 60 + (satisfaction - 40) * 1.5;
	}

	/** The same under a crown people look up to: it gains more, but mistreating them costs just as much. */
	public static double legitimacyAfterDay(double legitimacy, double satisfaction, double majesty) {
		double after = legitimacyAfterDay(legitimacy, satisfaction);
		return satisfaction >= 40 ? Math.min(100, Math.max(after, Math.min(standing(satisfaction) + 10, after + majesty))) : after;
	}

	/**
	 * Satisfaction and legitimacy are distinct: a hated but rightful ruler faces protests where a
	 * hated usurper faces a revolt.
	 */
	public static Unrest unrest(double satisfaction, double legitimacy) {
		if (satisfaction >= 45) {
			return Unrest.CALM;
		}

		if (satisfaction >= 25) {
			return Unrest.GRUMBLING;
		}

		double breakingPoint = legitimacy >= 70 ? 5 : legitimacy >= 40 ? 10 : 15;
		return satisfaction < breakingPoint ? Unrest.REVOLT : Unrest.PROTESTS;
	}
}
