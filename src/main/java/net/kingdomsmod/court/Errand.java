package net.kingdomsmod.court;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A spy on his way.
 *
 * @param days until he does what he was sent for
 */
public record Errand(int id, int from, int to, Mission mission, String name, double days) {
	static final Codec<Errand> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(Errand::id),
			Codec.INT.fieldOf("from").forGetter(Errand::from),
			Codec.INT.fieldOf("to").forGetter(Errand::to),
			Mission.CODEC.fieldOf("mission").forGetter(Errand::mission),
			Codec.STRING.fieldOf("name").forGetter(Errand::name),
			Codec.DOUBLE.fieldOf("days").forGetter(Errand::days)
	).apply(i, Errand::new));

	Errand passDay() {
		return new Errand(id, from, to, mission, name, days - 1);
	}

	/** Days to get there and settle in. */
	public static double days(double distance) {
		return 1 + distance / 900;
	}
}
