package net.kingdomsmod.progress;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * An event that is going on somewhere.
 *
 * @param days     days left
 * @param severity how hard it hits the place, 1 for as hard as it gets
 * @param size     robbers on their way, if it is about them
 */
public record Happening(int id, String event, int town, int days, double severity, int size) {
	static final Codec<Happening> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(Happening::id),
			Codec.STRING.fieldOf("event").forGetter(Happening::event),
			Codec.INT.fieldOf("town").forGetter(Happening::town),
			Codec.INT.fieldOf("days").forGetter(Happening::days),
			Codec.DOUBLE.optionalFieldOf("severity", 1.0).forGetter(Happening::severity),
			Codec.INT.optionalFieldOf("size", 0).forGetter(Happening::size)
	).apply(i, Happening::new));
}
