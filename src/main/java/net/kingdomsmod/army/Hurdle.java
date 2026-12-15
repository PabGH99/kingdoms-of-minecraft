package net.kingdomsmod.army;

import java.util.Locale;

/** Why an order to the army cannot be carried out right now. */
public enum Hurdle {
	NONE,
	/** The settlement is too small a place for it. */
	LEVEL,
	/** Only the capital keeps such troops. */
	CAPITAL,
	/** A better barracks or training ground is needed first. */
	DRILL,
	STABLES,
	LIMIT,
	/** Nobody is free to be trained. */
	PEOPLE,
	COINS,
	MATERIALS,
	/** Nobody in the realm knows how. */
	TECHNOLOGY;

	public String translationKey() {
		return "gui.kingdoms.army.hurdle." + name().toLowerCase(Locale.ROOT);
	}
}
