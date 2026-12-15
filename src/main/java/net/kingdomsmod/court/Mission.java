package net.kingdomsmod.court;

import java.util.Locale;

import com.mojang.serialization.Codec;

/** What a spy may be sent to do (GDD ch. 18). */
public enum Mission {
	/** Counts soldiers and coins, and listens at doors. */
	WATCH(15, 0.85, 4),
	/** Comes home with a purse. */
	STEAL(20, 0.5, 14),
	/** Sets fire to a warehouse. */
	BURN(25, 0.45, 18),
	/** Finds a noble with a grudge and a price. */
	BRIBE(35, 0.5, 16),
	/** Opens a cell. */
	FREE(30, 0.5, 12);

	public static final Codec<Mission> CODEC = Codec.STRING.xmap(Mission::byId, Mission::id);

	private final int cost;
	private final double chance;
	private final double offence;

	Mission(int cost, double chance, double offence) {
		this.cost = cost;
		this.chance = chance;
		this.offence = offence;
	}

	public int cost() {
		return cost;
	}

	/** How often it works where nobody keeps watch. */
	public double chance() {
		return chance;
	}

	/** Trust lost if the spy is caught and talks. */
	public double offence() {
		return offence;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static Mission byId(String id) {
		for (Mission mission : values()) {
			if (mission.id().equals(id)) {
				return mission;
			}
		}

		return WATCH;
	}

	public String translationKey() {
		return "mission.kingdoms." + id();
	}
}
