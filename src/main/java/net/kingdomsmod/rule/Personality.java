package net.kingdomsmod.rule;

import java.util.Locale;

/** Strategic temperament of a ruler (GDD ch. 15.2). Biases decisions, never dictates them. */
public enum Personality {
	PEACEFUL(TaxLevel.LOW),
	EXPANSIONIST(TaxLevel.NORMAL),
	MERCANTILE(TaxLevel.LOW),
	MILITARIST(TaxLevel.HIGH),
	ISOLATIONIST(TaxLevel.NORMAL),
	OPPORTUNIST(TaxLevel.NORMAL),
	AMBITIOUS(TaxLevel.HIGH),
	DEFENSIVE(TaxLevel.NORMAL);

	private final String id = name().toLowerCase(Locale.ROOT);
	private final TaxLevel preferredTax;

	Personality(TaxLevel preferredTax) {
		this.preferredTax = preferredTax;
	}

	public String id() {
		return id;
	}

	public TaxLevel preferredTax() {
		return preferredTax;
	}

	public String translationKey() {
		return "personality.kingdoms." + id;
	}

	public static Personality byId(String id) {
		for (Personality personality : values()) {
			if (personality.id.equals(id)) {
				return personality;
			}
		}

		return PEACEFUL;
	}
}
