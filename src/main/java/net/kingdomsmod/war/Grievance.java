package net.kingdomsmod.war;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Something a realm can go to war for.
 *
 * @param until last day anybody still cares
 */
public record Grievance(int victim, int culprit, Cause cause, int until) {
	static final Codec<Grievance> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("victim").forGetter(Grievance::victim),
			Codec.INT.fieldOf("culprit").forGetter(Grievance::culprit),
			Cause.CODEC.fieldOf("cause").forGetter(Grievance::cause),
			Codec.INT.fieldOf("until").forGetter(Grievance::until)
	).apply(i, Grievance::new));
}
