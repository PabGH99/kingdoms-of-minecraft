package net.kingdomsmod.labour;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** A place where a trade finds its goods, and how much is left there. Distance 0 means around the settlement. */
public final class Area {
	static final Codec<Area> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("trade").forGetter(area -> area.trade),
			Codec.INT.fieldOf("x").forGetter(area -> area.x),
			Codec.INT.fieldOf("z").forGetter(area -> area.z),
			Codec.INT.fieldOf("distance").forGetter(area -> area.distance),
			Codec.DOUBLE.fieldOf("full").forGetter(area -> area.full),
			Codec.DOUBLE.fieldOf("left").forGetter(area -> area.left)
	).apply(i, Area::new));

	public final String trade;
	public final int x;
	public final int z;
	public final int distance;
	public final double full;
	double left;

	public Area(String trade, int x, int z, int distance, double full, double left) {
		this.trade = trade;
		this.x = x;
		this.z = z;
		this.distance = distance;
		this.full = full;
		this.left = left;
	}

	public double left() {
		return left;
	}

	public boolean isHome() {
		return distance == 0;
	}

	void grow(double fraction) {
		left = Math.min(full, left + full * fraction);
	}
}
