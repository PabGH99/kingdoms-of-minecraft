package net.kingdomsmod.court;

import java.util.Locale;

import com.mojang.serialization.Codec;

/** Ranks of the nobility, the lowest first (GDD 5.5). */
public enum Title {
	KNIGHT(0, 0.6),
	BARON(25, 1),
	COUNT(45, 1.5),
	DUKE(80, 2.2);

	public static final Codec<Title> CODEC = Codec.STRING.xmap(Title::byId, Title::id);

	private final int cost;
	private final double weight;

	Title(int cost, double weight) {
		this.cost = cost;
		this.weight = weight;
	}

	/** Coins for the ceremony and the land that goes with it. */
	public int cost() {
		return cost;
	}

	/** How many people listen to its holder. */
	public double weight() {
		return weight;
	}

	public boolean isHighest() {
		return this == DUKE;
	}

	public Title next() {
		return isHighest() ? this : values()[ordinal() + 1];
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static Title byId(String id) {
		for (Title title : values()) {
			if (title.id().equals(id)) {
				return title;
			}
		}

		return KNIGHT;
	}

	public String translationKey() {
		return "title.kingdoms." + id();
	}
}
