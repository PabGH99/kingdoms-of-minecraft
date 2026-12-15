package net.kingdomsmod.court;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.kingdomsmod.rule.Personality;

/** What people at court make of their ruler, and what comes of it. Nothing here is down to chance without a reason that can be told. */
public final class Intrigue {
	/** Below this a noble listens to whoever wants somebody else on the throne. */
	public static final double DISLOYAL = 32;
	/** Part of the influence at court that has to be against the ruler before anybody dares. */
	private static final double BOLD = 0.4;

	/** What moves a noble, for better or worse. */
	public enum Motive {
		RIGHT,
		TITLE,
		TAXES,
		WARS,
		PEOPLE,
		MARRIAGE,
		FAITH,
		PRISONERS;

		public String translationKey() {
			return "motive.kingdoms." + name().toLowerCase(Locale.ROOT);
		}
	}

	public record Reason(Motive motive, double weight) {
	}

	/**
	 * How things stand in a realm, seen from the benches of the nobility.
	 *
	 * @param taxes     steps above or below the normal level
	 * @param weariness of war, as in {@link net.kingdomsmod.war.WarBook}
	 * @param mood      satisfaction of the people of the noble's town
	 * @param kinship   whether his house has married into the ruler's
	 * @param faith     whether his town prays like the ruler; null if the crown lets everybody believe what they like
	 * @param traitors  nobles held in the ruler's own cells
	 */
	public record Climate(double legitimacy, int taxes, double weariness, double mood, boolean kinship, Boolean faith, int traitors) {
	}

	private Intrigue() {
	}

	/** Everything that counts for a noble, so that a ruler can be told why he is loved or hated. */
	public static List<Reason> reasons(Title title, Personality nature, Climate climate) {
		List<Reason> reasons = new ArrayList<>();
		reasons.add(new Reason(Motive.RIGHT, (climate.legitimacy - 50) * 0.35));
		reasons.add(new Reason(Motive.TITLE, title.ordinal() * 5 - (nature == Personality.AMBITIOUS ? 10 : 3)));
		reasons.add(new Reason(Motive.TAXES, climate.taxes * (nature == Personality.MERCANTILE ? -9 : -6)));
		reasons.add(new Reason(Motive.WARS, Math.min(4, climate.weariness) * (nature == Personality.MILITARIST || nature == Personality.EXPANSIONIST ? 1.5 : -4)));
		reasons.add(new Reason(Motive.PEOPLE, (climate.mood - 50) * 0.2));

		if (climate.kinship) {
			reasons.add(new Reason(Motive.MARRIAGE, 22));
		}

		if (climate.faith != null) {
			reasons.add(new Reason(Motive.FAITH, climate.faith ? 4 : -9));
		}

		if (climate.traitors > 0) {
			reasons.add(new Reason(Motive.PRISONERS, -5 * Math.min(3, climate.traitors)));
		}

		return reasons;
	}

	/** Where his loyalty is heading if nothing changes. */
	public static double target(Title title, Personality nature, Climate climate) {
		return Math.clamp(55 + reasons(title, nature, climate).stream().mapToDouble(Reason::weight).sum(), 0, 100);
	}

	/** Influence of those who would rather have another ruler, as a part of all there is. */
	public static double opposition(List<Noble> nobles) {
		double all = nobles.stream().mapToDouble(noble -> noble.title().weight()).sum();
		return all <= 0 ? 0 : nobles.stream().filter(noble -> noble.loyalty() < DISLOYAL).mapToDouble(noble -> noble.title().weight()).sum() / all;
	}

	/** The one the others would follow, or null if they keep their hands still. */
	public static Noble ringleader(List<Noble> nobles) {
		return opposition(nobles) < BOLD ? null : nobles.stream().filter(noble -> noble.loyalty() < DISLOYAL).max(Comparator.comparingDouble(noble -> noble.title().weight() * (110 - noble.loyalty()))).orElse(null);
	}

	/**
	 * How far soldiers would go for their ruler, from 0 to 100.
	 *
	 * @param unpaid days without wages lately
	 */
	public static double fidelity(double mood, double legitimacy, boolean unpaid) {
		return Math.clamp(20 + legitimacy * 0.45 + mood * 0.4 - (unpaid ? 30 : 0), 0, 100);
	}

	/** Whether an officer with so much experience thinks of taking over. */
	public static boolean mutinous(double fidelity, double experience) {
		return fidelity < 22 + Math.min(14, experience / 12);
	}

	/** A day's progress of a plot: faster the more are in it, slower under a watchful crown. */
	public static double pace(double opposition, int watch) {
		return Math.max(0.03, (0.07 + opposition * 0.09) / (1 + watch * 0.35));
	}

	/** Chance in a day to hear that something is going on. A careless crown hears of it too, but late. */
	public static double rumour(double progress, int watch) {
		return Math.clamp(progress * 0.35 + watch * 0.12, 0, 0.9);
	}

	/** Chance in a day to learn who it is. */
	public static double exposure(double progress, int watch) {
		return Math.clamp(progress * 0.1 + watch * 0.1, 0, 0.6);
	}

	/** How likely a coup is to work. @param against part of the influence, or of the soldiers, on the side of the plotters */
	public static double coup(double against, double fidelity, double legitimacy, boolean known) {
		return Math.clamp(0.25 + against * 0.6 - fidelity * 0.004 - legitimacy * 0.002 - (known ? 0.2 : 0), 0.05, 0.9);
	}

	// --- spies ----------------------------------------------------------------------------------

	/** Chance that a spy does what he was sent for. @param watch how well the other crown guards itself, @param soldiers at home in its capital */
	public static double success(Mission mission, int watch, int soldiers) {
		return Math.clamp(mission.chance() - watch * 0.13 - Math.min(0.15, soldiers * 0.006), 0.05, 0.95);
	}

	/** Chance that he is caught if it goes wrong. */
	public static double caught(int watch) {
		return Math.clamp(0.4 + watch * 0.15, 0, 0.95);
	}

	// --- weddings -------------------------------------------------------------------------------

	/**
	 * What a crown thinks of a match; it says yes from 0 on.
	 *
	 * @param power   strength of the suitor's realm compared with its own, 1 for equals
	 * @param heir    whether the suitor offers his heir or himself
	 * @param crown   whether he asks for their heir, who would have to share
	 * @param worth   what the dowry is worth to them, as in days of income
	 */
	public static double consent(double trust, double reputation, double power, boolean sameFaith, boolean heir, boolean crown, double worth, Personality nature) {
		double taste = switch (nature) {
			case PEACEFUL -> 8;
			case OPPORTUNIST, MERCANTILE -> 4;
			case ISOLATIONIST -> -14;
			case EXPANSIONIST, AMBITIOUS, DEFENSIVE -> 2;
			case MILITARIST -> -4;
		};
		return trust * 0.7 + (reputation - 50) * 0.3 + Math.clamp(Math.log(Math.max(0.1, power)) * 12, -18, 18) + (sameFaith ? 5 : -5) + (heir ? 8 : 0) - (crown ? 8 : 0) + Math.min(18, worth * 2.5) + taste - 10;
	}
}
