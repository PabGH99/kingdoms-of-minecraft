package net.kingdomsmod.diplomacy;

import java.util.Locale;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** How two realms get along. */
public final class Relation {
	private static final int NEVER = -1000;

	static final Codec<Relation> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("one").forGetter(relation -> relation.one),
			Codec.INT.fieldOf("other").forGetter(relation -> relation.other),
			Codec.DOUBLE.fieldOf("trust").forGetter(relation -> relation.trust),
			Codec.INT.optionalFieldOf("talked", NEVER).forGetter(relation -> relation.talked),
			Codec.INT.optionalFieldOf("gift", NEVER).forGetter(relation -> relation.gift),
			Codec.INT.optionalFieldOf("wrongs", 0).forGetter(relation -> relation.wrongs)
	).apply(i, Relation::new));

	final int one;
	final int other;
	/** From -100, sworn enemies, to 100. */
	double trust;
	/** Last day one side sent the other an offer. */
	int talked;
	int gift;
	/** Times one has broken its word with the other. Nobody forgets easily. */
	int wrongs;

	Relation(int one, int other) {
		this(one, other, 0, NEVER, NEVER, 0);
	}

	private Relation(int one, int other, double trust, int talked, int gift, int wrongs) {
		this.one = one;
		this.other = other;
		this.trust = trust;
		this.talked = talked;
		this.gift = gift;
		this.wrongs = wrongs;
	}

	void change(double amount) {
		trust = Math.clamp(trust + amount, -100, 100);
	}

	public double trust() {
		return trust;
	}

	public int wrongs() {
		return wrongs;
	}

	/** What people would call it. */
	public enum Mood {
		HOSTILE(-40),
		COLD(-12),
		NEUTRAL(15),
		CORDIAL(45),
		FRIENDLY(101);

		private final double below;

		Mood(double below) {
			this.below = below;
		}

		public static Mood of(double trust) {
			for (Mood mood : values()) {
				if (trust < mood.below) {
					return mood;
				}
			}

			return FRIENDLY;
		}

		public String translationKey() {
			return "relation.kingdoms." + name().toLowerCase(Locale.ROOT);
		}
	}
}
