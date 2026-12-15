package net.kingdomsmod.war;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** A settlement in the hands of the enemy. It belongs to its realm until a peace says otherwise. */
public record Occupation(int settlement, int holder, int war, int since) {
	static final Codec<Occupation> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("settlement").forGetter(Occupation::settlement),
			Codec.INT.fieldOf("holder").forGetter(Occupation::holder),
			Codec.INT.fieldOf("war").forGetter(Occupation::war),
			Codec.INT.fieldOf("since").forGetter(Occupation::since)
	).apply(i, Occupation::new));
}
