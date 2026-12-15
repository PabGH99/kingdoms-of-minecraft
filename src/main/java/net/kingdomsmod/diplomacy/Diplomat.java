package net.kingdomsmod.diplomacy;

import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Personality;

/**
 * How a ruler judges a treaty (GDD 15.3): what it is worth to him, whether he trusts the other side, what
 * people say of it, and his character, which tips the scale but never decides alone.
 */
public final class Diplomat {
	/** Scores a little below zero are worth a counter-offer. */
	private static final double HAGGLING = -22;

	/**
	 * A realm as others see it.
	 *
	 * @param strength   worth of its soldiers
	 * @param friends    worth of the soldiers who would stand by it
	 * @param income     coins a day, before wages
	 * @param reputation what its word is worth
	 * @param outcast    whether nobody wants to deal with it
	 */
	public record Side(Personality personality, Culture culture, double strength, double friends, double treasury, double income, double reputation, boolean outcast) {
		double power() {
			return strength + friends * 0.5 + 1;
		}
	}

	/**
	 * What is between two realms.
	 *
	 * @param distance blocks between the capitals
	 * @param ties     friends they have in common
	 */
	public record Bond(double trust, double distance, int ties) {
	}

	public enum Answer {
		YES,
		/** Yes, but not like this. */
		HAGGLE,
		NO
	}

	private Diplomat() {
	}

	private static double taste(Personality personality, Treaty treaty) {
		return switch (personality) {
			case PEACEFUL -> treaty == Treaty.NON_AGGRESSION ? 18 : treaty == Treaty.TRADE || treaty == Treaty.PROTECTION ? 10 : treaty == Treaty.TRIBUTE ? 12 : 5;
			case EXPANSIONIST -> treaty == Treaty.NON_AGGRESSION ? -12 : treaty == Treaty.ACCESS ? 8 : treaty.isAlliance() ? 3 : 0;
			case MERCANTILE -> treaty == Treaty.TRADE ? 22 : treaty == Treaty.UNION || treaty == Treaty.ACCESS ? 10 : treaty == Treaty.NON_AGGRESSION ? 6 : 0;
			case MILITARIST -> treaty == Treaty.ALLIANCE ? 14 : treaty == Treaty.TRADE ? -4 : treaty == Treaty.NON_AGGRESSION ? -10 : treaty == Treaty.TRIBUTE ? -18 : 0;
			case ISOLATIONIST -> treaty == Treaty.NON_AGGRESSION ? 6 : treaty == Treaty.TRIBUTE ? -5 : -22;
			case OPPORTUNIST -> treaty == Treaty.TRADE ? 8 : treaty.isAlliance() ? 4 : 2;
			case AMBITIOUS -> treaty == Treaty.UNION ? -8 : treaty.isAlliance() ? 8 : treaty.isPaid() ? -10 : 0;
			case DEFENSIVE -> treaty == Treaty.NON_AGGRESSION || treaty == Treaty.PROTECTION || treaty == Treaty.ALLIANCE ? 12 : treaty == Treaty.ACCESS ? -8 : 0;
		};
	}

	/** Twice as strong counts as 1, half as strong as -1. */
	private static double edge(Side me, Side other) {
		return Math.clamp(Math.log(other.power() / me.power()) / Math.log(2), -3, 3);
	}

	/** How much coins please, or hurt, somebody used to so much a day. */
	private static double worth(double coins, Side side) {
		return coins * 40 / (25 + Math.max(0, side.income) * 4);
	}

	/**
	 * How glad a ruler would be to sign. From 0 up, he does.
	 *
	 * @param asFirst whether he would be the side that gets paid, in treaties with unequal duties
	 * @param gift    coins he would get for his signature, negative if he has to pay
	 */
	public static double weigh(Treaty treaty, boolean asFirst, double fee, double gift, Side me, Side other, Bond bond) {
		double edge = edge(me, other);
		double far = Math.min(20, bond.distance / 300);
		double price = Math.min(80, worth(fee * 14, me));
		double score = (other.reputation - Ledger.START) * 0.4 - (other.outcast ? 18 : 0) + taste(me.personality, treaty) + Math.clamp(worth(gift, me), -40, 25);

		// Trust has little to do with a tribute: fear decides, and pride.
		if (treaty != Treaty.TRIBUTE) {
			score += bond.trust - treaty.bar();
		}

		return score + switch (treaty) {
			case TRADE -> 12 - far;
			case NON_AGGRESSION -> 8 * edge;
			case ACCESS -> -4 * edge;
			case ALLIANCE -> 8 * edge + 8 * Math.min(3, bond.ties) - far;
			case UNION -> 5 * edge + 8 * Math.min(3, bond.ties) - far;
			case PROTECTION -> asFirst ? Math.min(45, price) - 18 * Math.max(0, edge + 0.5) - 20 : 20 * Math.min(1.5, edge) - (edge < 0.4 ? 35 : 8) - price - far;
			case TRIBUTE -> asFirst ? 60 - bond.trust : 26 * edge - 26 - bond.trust * 0.4 - price - far;
		};
	}

	public static Answer answer(double score) {
		return score >= 0 ? Answer.YES : score >= HAGGLING ? Answer.HAGGLE : Answer.NO;
	}

	/** The daily payment at which he would sign, if there is one not too far from what was asked or offered. */
	public static double bargain(Treaty treaty, boolean asFirst, double fee, Side me, Side other, Bond bond) {
		for (int step = 1; step <= 12; step++) {
			double wish = Math.round(fee * (asFirst ? 1 + step * 0.25 : 1 - step * 0.08) * 2) / 2.0;

			if (wish > 0 && wish != fee && weigh(treaty, asFirst, wish, 0, me, other, bond) >= 0) {
				return wish;
			}
		}

		return 0;
	}

	/** Coins he wants to see before he signs, 0 if no sum would do. */
	public static double price(Treaty treaty, Side me, Side other, Bond bond) {
		for (int coins = 5; coins <= 100; coins += 5) {
			if (weigh(treaty, true, 0, coins, me, other, bond) >= 0) {
				return coins;
			}
		}

		return 0;
	}

	/** What is usually paid every day, for the one or the other. */
	public static double fee(Treaty treaty, Side payer) {
		return treaty.isPaid() ? Math.max(0.5, Math.round(payer.income * (treaty == Treaty.TRIBUTE ? 0.15 : 0.12) * 2) / 2.0) : 0;
	}

	/** How two realms would get along without any history. */
	public static double affinity(Side a, Side b, double distance) {
		double near = Math.clamp(1 - distance / 4000, 0, 1);
		return temper(a.personality) + temper(b.personality) + (a.culture == b.culture ? 8 : 0) + (a.personality == b.personality ? 4 : 0)
				- near * (rivalry(a.personality) + rivalry(b.personality));
	}

	private static double temper(Personality personality) {
		return switch (personality) {
			case PEACEFUL -> 8;
			case MERCANTILE -> 6;
			case DEFENSIVE -> 2;
			case OPPORTUNIST -> 0;
			case AMBITIOUS, MILITARIST -> -4;
			case ISOLATIONIST, EXPANSIONIST -> -6;
		};
	}

	/** How badly he wants what belongs to his neighbours. */
	private static double rivalry(Personality personality) {
		return switch (personality) {
			case EXPANSIONIST -> 14;
			case AMBITIOUS -> 10;
			case MILITARIST -> 7;
			case OPPORTUNIST -> 5;
			default -> 0;
		};
	}

	/** Daily chance that a ruler breaks his word for his own good, given what he would gain. */
	public static double temptation(Personality personality, Treaty treaty, double trust, double gain, double reputation) {
		double faithless = switch (personality) {
			case OPPORTUNIST -> 1;
			case AMBITIOUS -> 0.6;
			case EXPANSIONIST -> 0.45;
			case MILITARIST -> 0.25;
			case ISOLATIONIST -> 0.1;
			default -> 0;
		};
		// Somebody with a name to lose thinks twice; somebody who has lost it already does not.
		double shame = treaty.shame() * (0.6 + reputation / 100);
		return Math.clamp(faithless * (gain + 18 - trust * 0.5 - shame) / 400, 0, 0.06);
	}

	/**
	 * Daily chance that he goes to the others with something.
	 *
	 * @param pacts treaties he has already: the more there are, the less is left to wish for
	 */
	public static double initiative(Personality personality, int pacts) {
		return 0.6 / (1 + 0.3 * pacts) * switch (personality) {
			case MERCANTILE, AMBITIOUS -> 0.45;
			case PEACEFUL, OPPORTUNIST, EXPANSIONIST -> 0.35;
			case DEFENSIVE, MILITARIST -> 0.3;
			case ISOLATIONIST -> 0.12;
		};
	}

	/** Whether he is the kind who threatens those who cannot defend themselves. */
	public static boolean isBully(Personality personality) {
		return rivalry(personality) > 0;
	}
}
