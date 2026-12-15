package net.kingdomsmod.labour;

import java.util.Locale;

/** How much a ruler cares about a trade (GDD 6.1). */
public enum Priority {
	VERY_LOW(0.3),
	NORMAL(1),
	HIGH(2.2),
	URGENT(5);

	private final double weight;

	Priority(double weight) {
		this.weight = weight;
	}

	public double weight() {
		return weight;
	}

	public String translationKey() {
		return "priority.kingdoms." + name().toLowerCase(Locale.ROOT);
	}

	public static Priority byIndex(int index) {
		return values()[Math.clamp(index, 0, values().length - 1)];
	}
}
