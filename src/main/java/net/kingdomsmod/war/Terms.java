package net.kingdomsmod.war;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * What a peace is made of.
 *
 * @param winner  realm that gets something out of it, 0 if everything goes back to what it was
 * @param ceded   settlements that change hands
 * @param coins   paid at once as compensation
 * @param tribute coins the loser pays every day from now on
 */
public record Terms(int winner, List<Integer> ceded, double coins, double tribute) {
	public static final Terms WHITE = new Terms(0, List.of(), 0, 0);

	public static final Codec<Terms> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("winner").forGetter(Terms::winner),
			Codec.INT.listOf().optionalFieldOf("ceded", List.of()).forGetter(Terms::ceded),
			Codec.DOUBLE.optionalFieldOf("coins", 0.0).forGetter(Terms::coins),
			Codec.DOUBLE.optionalFieldOf("tribute", 0.0).forGetter(Terms::tribute)
	).apply(i, Terms::new));

	public boolean isWhite() {
		return ceded.isEmpty() && coins <= 0 && tribute <= 0;
	}
}
