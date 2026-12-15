package net.kingdomsmod.labour;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The ruler's wishes for one trade in one settlement.
 *
 * @param wanted  how many workers he would like, or -1 to leave it to the people
 * @param funding 0 to {@link #MAX_FUNDING}, coins spent every day to help the trade along
 */
public record Orders(Priority priority, int wanted, int funding) {
	public static final int MAX_FUNDING = 2;
	public static final int MAX_WANTED = 99;
	public static final Orders NONE = new Orders(Priority.NORMAL, -1, 0);

	static final Codec<Orders> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.xmap(Priority::byIndex, Priority::ordinal).fieldOf("priority").forGetter(Orders::priority),
			Codec.INT.fieldOf("wanted").forGetter(Orders::wanted),
			Codec.INT.fieldOf("funding").forGetter(Orders::funding)
	).apply(i, Orders::new));

	public Orders {
		wanted = Math.clamp(wanted, -1, MAX_WANTED);
		funding = Math.clamp(funding, 0, MAX_FUNDING);
	}

	double boost() {
		return 1 + funding * 0.15;
	}
}
