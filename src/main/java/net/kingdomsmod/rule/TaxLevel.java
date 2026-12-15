package net.kingdomsmod.rule;

import java.util.Locale;

/** Tax pressure the ruler puts on the population. The coin and mood values live in the config. */
public enum TaxLevel {
	NONE,
	LOW,
	NORMAL,
	HIGH,
	CRUSHING;

	private final String id = name().toLowerCase(Locale.ROOT);

	public String id() {
		return id;
	}

	public String translationKey() {
		return "tax.kingdoms." + id;
	}

	public static TaxLevel byId(String id) {
		for (TaxLevel level : values()) {
			if (level.id.equals(id)) {
				return level;
			}
		}

		return NORMAL;
	}

	public static TaxLevel byOrdinal(int ordinal) {
		return values()[Math.clamp(ordinal, 0, values().length - 1)];
	}
}
