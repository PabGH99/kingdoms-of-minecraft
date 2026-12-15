package net.kingdomsmod.court;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * People who meet at night to talk about the crown (GDD 5.6).
 *
 * @param soldiers whether the army is behind it, and not the nobility
 * @param leader   number of the noble, or of the officer
 * @param town     where that officer serves
 * @param progress they strike at 1
 * @param rumoured whether the ruler has heard that something is going on
 * @param exposed  whether he knows who it is
 */
public record Plot(boolean soldiers, int leader, String name, int town, double progress, boolean rumoured, boolean exposed) {
	static final Codec<Plot> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.fieldOf("soldiers").forGetter(Plot::soldiers),
			Codec.INT.fieldOf("leader").forGetter(Plot::leader),
			Codec.STRING.fieldOf("name").forGetter(Plot::name),
			Codec.INT.fieldOf("town").forGetter(Plot::town),
			Codec.DOUBLE.fieldOf("progress").forGetter(Plot::progress),
			Codec.BOOL.fieldOf("rumoured").forGetter(Plot::rumoured),
			Codec.BOOL.fieldOf("exposed").forGetter(Plot::exposed)
	).apply(i, Plot::new));

	public Plot advance(double more) {
		return new Plot(soldiers, leader, name, town, Math.clamp(progress + more, 0, 1), rumoured, exposed);
	}

	public Plot whisper() {
		return new Plot(soldiers, leader, name, town, progress, true, exposed);
	}

	public Plot expose() {
		return new Plot(soldiers, leader, name, town, progress, true, true);
	}
}
