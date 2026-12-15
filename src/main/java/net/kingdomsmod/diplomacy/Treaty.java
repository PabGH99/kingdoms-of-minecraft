package net.kingdomsmod.diplomacy;

import java.util.Locale;

import com.mojang.serialization.Codec;

/** Kinds of agreement between two realms (GDD 12.1), from the least binding to the most. */
public enum Treaty {
	/** No duties on each other's caravans, and better business for the merchants of both. */
	TRADE(12, 0, 8),
	/** Neither threatens the other. */
	NON_AGGRESSION(8, -15, 12),
	/** Companies and caravans of one may cross the land of the other, and rest in its towns. */
	ACCESS(6, 15, 6),
	/** The second pays the first to be left alone. */
	TRIBUTE(-12, 0, 6),
	/** The first answers for the safety of the second, who pays for it. */
	PROTECTION(10, 0, 14),
	/** Together in war; the land of each is open to the soldiers of the other. */
	ALLIANCE(25, 35, 22),
	/** Everything above, and help in need. */
	UNION(35, 60, 30);

	public static final Codec<Treaty> CODEC = Codec.STRING.xmap(Treaty::byId, Treaty::id);

	private final double standing;
	private final double bar;
	private final double shame;

	Treaty(double standing, double bar, double shame) {
		this.standing = standing;
		this.bar = bar;
		this.shame = shame;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static Treaty byId(String id) {
		for (Treaty treaty : values()) {
			if (treaty.id().equals(id)) {
				return treaty;
			}
		}

		return NON_AGGRESSION;
	}

	public String translationKey() {
		return "treaty.kingdoms." + id();
	}

	/** Trust that grows, or wanes, between two realms as long as it lasts. */
	public double standing() {
		return standing;
	}

	/** Trust an ordinary ruler wants to see before he signs. */
	public double bar() {
		return bar;
	}

	/** Reputation lost by whoever breaks it without notice. */
	public double shame() {
		return shame;
	}

	/** Whether the two sides do not have the same duties: the second pays the first. */
	public boolean isPaid() {
		return this == TRIBUTE || this == PROTECTION;
	}

	public boolean isAlliance() {
		return this == ALLIANCE || this == UNION;
	}

	/** Whether whoever has signed this has no use for the other one. */
	public boolean covers(Treaty other) {
		return other == this || switch (this) {
			case UNION -> other == TRADE || other == NON_AGGRESSION || other == ACCESS || other == ALLIANCE;
			case ALLIANCE -> other == NON_AGGRESSION || other == ACCESS;
			case PROTECTION -> other == NON_AGGRESSION;
			default -> false;
		};
	}

	/** Whether the two cannot be in force at the same time between the same realms. */
	public boolean excludes(Treaty other) {
		return clashes(this, other) || clashes(other, this);
	}

	private static boolean clashes(Treaty one, Treaty other) {
		return one == TRIBUTE && (other == NON_AGGRESSION || other == PROTECTION || other.isAlliance()) || one == PROTECTION && other.isAlliance();
	}
}
