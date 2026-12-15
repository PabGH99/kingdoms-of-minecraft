package net.kingdomsmod.army;

import java.util.Locale;
import java.util.random.RandomGenerator;

import com.mojang.serialization.Codec;

/** The character of a commander, and what it does for the people he leads (GDD ch. 11). */
public enum Temper {
	/** Hits hard and gives chase. */
	BOLD(0.15, 0, 0, 0, 0, 6),
	/** Nobody under him falls for nothing. */
	STEADY(0, 0.18, 0, 0, 0, -3),
	/** His people drill until dark. */
	STERN(0, 0, 0.6, 0, 0, 0),
	/** Always arrives first. */
	SWIFT(0, 0, 0, 0.12, 0, 2),
	/** Makes the rations last. */
	CARING(0, 0.05, 0, 0, 0.5, 0);

	public static final Codec<Temper> CODEC = Codec.STRING.xmap(Temper::byId, Temper::id);

	private final double damage;
	private final double health;
	private final double drill;
	private final double pace;
	private final double thrift;
	private final int reach;

	Temper(double damage, double health, double drill, double pace, double thrift, int reach) {
		this.damage = damage;
		this.health = health;
		this.drill = drill;
		this.pace = pace;
		this.thrift = thrift;
		this.reach = reach;
	}

	public double damage() {
		return damage;
	}

	public double health() {
		return health;
	}

	public double drill() {
		return drill;
	}

	public double pace() {
		return pace;
	}

	/** How much longer provisions last, 0.5 for half as long again. */
	public double thrift() {
		return thrift;
	}

	/** Blocks his people go further, or less far, after an enemy. */
	public int reach() {
		return reach;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String translationKey() {
		return "temper.kingdoms." + id();
	}

	public static Temper byId(String id) {
		for (Temper temper : values()) {
			if (temper.id().equals(id)) {
				return temper;
			}
		}

		return STEADY;
	}

	static Temper random(RandomGenerator random) {
		return values()[random.nextInt(values().length)];
	}
}
