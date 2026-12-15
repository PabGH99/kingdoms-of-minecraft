package net.kingdomsmod.court;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A proposal of marriage waiting for an answer.
 *
 * @param dowry coins the suitor's crown pays to the other at the wedding
 * @param days  until nobody waits any longer
 */
public record Suit(int id, int from, int kin, int to, int otherKin, double dowry, int days) {
	static final Codec<Suit> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(Suit::id),
			Codec.INT.fieldOf("from").forGetter(Suit::from),
			Codec.INT.fieldOf("kin").forGetter(Suit::kin),
			Codec.INT.fieldOf("to").forGetter(Suit::to),
			Codec.INT.fieldOf("other_kin").forGetter(Suit::otherKin),
			Codec.DOUBLE.fieldOf("dowry").forGetter(Suit::dowry),
			Codec.INT.fieldOf("days").forGetter(Suit::days)
	).apply(i, Suit::new));

	Suit passDay() {
		return new Suit(id, from, kin, to, otherKin, dowry, days - 1);
	}
}
