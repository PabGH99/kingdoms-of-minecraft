package net.kingdomsmod.rule;

/**
 * Category a village is generated with (GDD ch. 3). It never changes on its own and says nothing
 * about political status: a level 0 village may rule a level 4 one.
 *
 * <p>Golem, tower and wall figures come from the design document; soldier counts are provisional.
 */
public enum SettlementLevel {
	STANDARD(0, 0, 0, false, 0, 1),
	ENHANCED(1, 1, 2, false, 4, 2),
	FORTIFIED(2, 4, 2, false, 8, 2),
	WALLED(3, 4, 3, true, 14, 3),
	SUPERPOWER(4, 4, 4, true, 24, 4);

	private final int index;
	private final int towers;
	private final int golems;
	private final boolean walled;
	private final int soldiers;
	private final int royalGuards;

	SettlementLevel(int index, int towers, int golems, boolean walled, int soldiers, int royalGuards) {
		this.index = index;
		this.towers = towers;
		this.golems = golems;
		this.walled = walled;
		this.soldiers = soldiers;
		this.royalGuards = royalGuards;
	}

	public int index() {
		return index;
	}

	public int towers() {
		return towers;
	}

	/** Iron golems the settlement is meant to have; 0 means "whatever vanilla provides". */
	public int golems() {
		return golems;
	}

	public boolean walled() {
		return walled;
	}

	public int soldiers() {
		return soldiers;
	}

	/** How many of the soldiers stand watch in the throne room instead of patrolling. */
	public int throneGuards() {
		return soldiers == 0 ? 0 : royalGuards;
	}

	public String translationKey() {
		return "level.kingdoms." + index;
	}

	public static SettlementLevel byIndex(int index) {
		return values()[Math.clamp(index, 0, values().length - 1)];
	}

	/** Picks a level from relative weights, with {@code roll} in [0, 1). */
	public static SettlementLevel pick(int[] weights, float roll) {
		int total = 0;

		for (int weight : weights) {
			total += Math.max(0, weight);
		}

		if (total <= 0) {
			return STANDARD;
		}

		float target = roll * total;

		for (int i = 0; i < weights.length; i++) {
			target -= Math.max(0, weights[i]);

			if (target < 0) {
				return byIndex(i);
			}
		}

		return byIndex(weights.length - 1);
	}
}
