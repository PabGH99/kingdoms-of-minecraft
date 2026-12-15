package net.kingdomsmod.war;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.kingdomsmod.rule.Personality;

/**
 * How a ruler thinks about war (GDD 13.2 and 15): when to begin one, whether to come to a friend's help and
 * on what terms to stop. His character tips the scale but never decides alone: a peaceful king with a good
 * reason and a strong army marches too, and a warlike one signs when he has had enough.
 */
public final class Warlord {
	/** Below this a ruler does not even think about it. */
	private static final double THRESHOLD = 12;

	/**
	 * Before a war.
	 *
	 * @param own        worth of his own soldiers
	 * @param foe        worth of the soldiers he would have to face, the other's friends included
	 * @param weariness  how tired of war his people are
	 * @param wars       wars he is fighting already
	 * @param mood       satisfaction of his people
	 * @param distracted whether the other is fighting somebody else
	 */
	public record Prospect(Personality personality, double own, double foe, double trust, double distance, Cause cause, double weariness, int wars, double mood, boolean distracted) {
	}

	/**
	 * A friend in need.
	 *
	 * @param union     whether they have promised each other everything
	 * @param attacking whether the friend has started it
	 * @param ours      worth of the soldiers on the friend's side, his own included
	 */
	public record Call(Personality personality, boolean union, boolean attacking, Cause cause, double trust, double ours, double theirs, double distance, double weariness, boolean busy) {
	}

	/**
	 * One of the two realms a war is about, when it comes to ending it.
	 *
	 * @param score     how well it goes for him, -100 to 100
	 * @param lost      part of his soldiers that has fallen, 0 to 1
	 * @param capital   whether his capital is in enemy hands
	 * @param broken    whether he has hardly any army left
	 * @param headless  whether his throne is empty
	 */
	public record Party(Personality personality, double score, double weariness, double lost, int days, boolean capital, boolean broken, boolean headless, double treasury, double income) {
	}

	/**
	 * A town that could change hands.
	 *
	 * @param held whether the other side is in it already
	 * @param last whether nothing would be left of the realm without it
	 * @param goal whether it is what the war is about
	 */
	public record Claim(int settlement, int level, boolean held, boolean last, boolean goal) {
	}

	private Warlord() {
	}

	/** Twice as strong counts as 1, half as strong as -1. */
	static double edge(double own, double other) {
		return Math.clamp(Math.log((own + 1) / (other + 1)) / Math.log(2), -3, 3);
	}

	/** How badly he wants it. Nothing happens below 0. */
	public static double appetite(Prospect view) {
		double nature = switch (view.personality) {
			case EXPANSIONIST -> 12;
			case MILITARIST -> 10;
			case AMBITIOUS -> 4;
			case OPPORTUNIST -> view.distracted ? 10 : -6;
			case DEFENSIVE, ISOLATIONIST -> -24;
			case MERCANTILE -> -28;
			case PEACEFUL -> -40;
		};
		double score = nature + 22 * edge(view.own, view.foe) + 32 * view.cause.right() - view.trust * 0.4 - Math.min(40, view.distance / 120) - view.weariness * 0.6 - view.wars * 40
				- Math.max(0, 45 - view.mood);
		// Nobody attacks a fortress with three men.
		return view.own < 3 ? -100 : score - THRESHOLD;
	}

	/** Daily chance that he really does it. */
	public static double chance(double appetite) {
		return appetite <= 0 ? 0 : Math.min(0.2, 0.02 + appetite * 0.0022);
	}

	/** Whether he comes when he is called. From 0 up, he does. */
	public static double loyalty(Call call) {
		double nature = switch (call.personality) {
			case MILITARIST -> 12;
			case DEFENSIVE -> 8;
			case AMBITIOUS -> 4;
			case EXPANSIONIST -> 2;
			case MERCANTILE -> -5;
			case OPPORTUNIST, PEACEFUL -> -10;
			case ISOLATIONIST -> -16;
		};
		return (call.union ? 45 : 22) + nature + call.trust * 0.4 + 10 * edge(call.ours, call.theirs) - Math.min(30, call.distance / 200) - call.weariness * 0.4 - (call.busy ? 30 : 0)
				- (call.attacking ? 10 + 25 * (1 - call.cause.right()) : 0);
	}

	// --- peace ----------------------------------------------------------------------------------

	/** How much it hurts to give a town away. One that is lost already hurts less. */
	public static double price(Claim claim) {
		return (18 + 7 * claim.level + (claim.last ? 25 : 0)) * (claim.held ? 0.6 : 1) * (claim.goal ? 0.85 : 1);
	}

	/** The same for money paid at once by somebody with so much in his treasury, and so much coming in every day. */
	public static double priceOfCoins(double coins, double treasury, double income) {
		return coins <= 0 ? 0 : 45 * coins / (coins * 0.4 + 30 + Math.max(0, treasury) * 0.4 + Math.max(0, income) * 6);
	}

	public static double priceOfTribute(double tribute, double income) {
		return tribute <= 0 ? 0 : 12 + 70 * tribute / (4 + Math.max(0, income));
	}

	/** How much somebody would give to see the end of it. Negative if he would rather go on. */
	public static double pressure(Party party) {
		double nature = switch (party.personality) {
			case PEACEFUL -> 12;
			case MERCANTILE -> 8;
			case ISOLATIONIST, OPPORTUNIST -> 4;
			case DEFENSIVE -> 0;
			case AMBITIOUS -> -3;
			case EXPANSIONIST -> -6;
			case MILITARIST -> -10;
		};
		return nature - party.score + party.weariness * 0.25 + party.lost * 20 + Math.min(20, party.days) * 0.8 + (party.capital ? 40 : 0) + (party.broken ? 20 : 0) + (party.headless ? 15 : 0);
	}

	/** Whether he signs a peace that costs him this much; what he gets out of it counts as negative. */
	public static boolean signs(Party party, double price) {
		return pressure(party) >= price;
	}

	/** Whether somebody who is winning has what he came for, or has had enough of it. */
	public static boolean isReady(Party winner, Party loser) {
		return loser.capital || winner.days >= 2 && (loser.broken || winner.score >= 55 || winner.days > 18 || winner.weariness > 55 || pressure(winner) > 12);
	}

	/** Wants land more than money. */
	private static boolean isGreedy(Personality personality) {
		return personality == Personality.EXPANSIONIST || personality == Personality.MILITARIST || personality == Personality.AMBITIOUS || personality == Personality.OPPORTUNIST;
	}

	/**
	 * What a winner asks for: as much as the loser can just about bear.
	 *
	 * @param winner number of his realm
	 * @param claims every town of the loser
	 */
	public static Terms demands(int winner, Party mine, Party loser, List<Claim> claims) {
		double budget = pressure(loser);
		List<Integer> ceded = new ArrayList<>();
		List<Claim> wishes = claims.stream().filter(claim -> claim.goal || claim.held && isGreedy(mine.personality))
				.sorted(Comparator.<Claim>comparingInt(claim -> claim.goal ? 0 : 1).thenComparingInt(claim -> claim.last ? 1 : 0).thenComparingDouble(Warlord::price)).toList();

		for (Claim claim : wishes) {
			// The last town is only the last one if all the others go first.
			Claim real = new Claim(claim.settlement, claim.level, claim.held, ceded.size() == claims.size() - 1, claim.goal);

			if (price(real) <= budget) {
				budget -= price(real);
				ceded.add(claim.settlement);
			}
		}

		if (ceded.size() == claims.size()) {
			return new Terms(winner, List.copyOf(ceded), 0, 0);
		}

		double coins = 0;

		for (double sum = 10; sum <= Math.min(300, loser.treasury * 0.6); sum += 10) {
			if (priceOfCoins(sum, loser.treasury, loser.income) <= budget) {
				coins = sum;
			}
		}

		budget -= priceOfCoins(coins, loser.treasury, loser.income);
		double tribute = Math.max(0.5, Math.round(loser.income * 0.2 * 2) / 2.0);

		if (!ceded.isEmpty() || priceOfTribute(tribute, loser.income) > budget) {
			tribute = 0;
		}

		return ceded.isEmpty() && coins == 0 && tribute == 0 ? Terms.WHITE : new Terms(winner, List.copyOf(ceded), coins, tribute);
	}
}
