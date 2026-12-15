package net.kingdomsmod.war;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** The state of a town's defences while somebody is trying to get in, and until they have been repaired. */
public final class Siege {
	/** What a gate without any fortress behind it can take. */
	public static final double GATE = 100;
	/** Damage one person does in a second. */
	private static final double BLOW = 0.16;
	private static final double REPAIR = 35;
	/** Seconds the square has to be held before a town gives up. */
	public static final double HOLD = 20;
	/** How much stronger than the defenders the masters of a square are at first, and once they have sat there for long. */
	private static final double MASTERY = 2;
	private static final double LEAST_MASTERY = 1.1;
	private static final double PATIENCE = 120;

	static final Codec<Siege> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("settlement").forGetter(siege -> siege.settlement),
			Codec.DOUBLE.optionalFieldOf("gate", GATE).forGetter(siege -> siege.gate),
			Codec.DOUBLE.optionalFieldOf("held", 0.0).forGetter(siege -> siege.held),
			Codec.DOUBLE.optionalFieldOf("pressed", 0.0).forGetter(siege -> siege.pressed)
	).apply(i, Siege::new));

	public final int settlement;
	private double gate;
	private double held;
	private double pressed;

	Siege(int settlement) {
		this(settlement, GATE, 0, 0);
	}

	private Siege(int settlement, double gate, double held, double pressed) {
		this.settlement = settlement;
		this.gate = gate;
		this.held = held;
		this.pressed = pressed;
	}

	/** From {@link #GATE} down to 0. */
	public double gate() {
		return gate;
	}

	public double held() {
		return held;
	}

	public boolean isBreached() {
		return gate <= 0;
	}

	/**
	 * People with axes at the gate.
	 *
	 * @param strength how much better than usual the place is fortified, 0.5 for half as strong again
	 * @return whether it gives way now
	 */
	public boolean batter(int people, double seconds, double strength) {
		boolean stood = gate > 0;
		gate = Math.max(0, gate - people * BLOW * seconds / (1 + strength));
		return stood && gate <= 0;
	}

	/**
	 * Counts how long the attackers have been masters of the square. Defenders who hide and never come to drive them
	 * out matter less and less, so that no siege lasts for ever.
	 *
	 * @param attack  strength of the enemies in the square
	 * @param defence strength of those who stand up to them
	 * @return whether the town falls
	 */
	public boolean hold(double attack, double defence, double seconds) {
		boolean masters = attack > 0 && attack >= defence * (MASTERY - (MASTERY - LEAST_MASTERY) * Math.min(1, pressed / PATIENCE));
		pressed = attack > 0 ? pressed + seconds : Math.max(0, pressed - seconds);
		held = masters ? held + seconds : Math.max(0, held - seconds);
		return held >= HOLD;
	}

	/** A day without enemies at the door. Returns whether there is nothing left to mend. */
	boolean mend() {
		gate = Math.min(GATE, gate + REPAIR);
		held = 0;
		pressed = 0;
		return gate >= GATE;
	}
}
