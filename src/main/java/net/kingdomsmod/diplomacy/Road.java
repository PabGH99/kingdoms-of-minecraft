package net.kingdomsmod.diplomacy;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.kingdomsmod.travel.Route;

/** A road somebody has paid for between two settlements. It counts as it is built, and shows where players go and look. */
public final class Road {
	/** Blocks of road laid in a day. */
	public static final double PACE = 400;
	/** Price of a hundred blocks. */
	private static final double COINS = 3;
	private static final double STONE = 8;
	/** How much faster caravans and companies go on a road. */
	public static final double SPEED = 1.35;

	static final Codec<Road> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(road -> road.id),
			Codec.INT.fieldOf("from").forGetter(road -> road.from),
			Codec.INT.fieldOf("to").forGetter(road -> road.to),
			Route.CODEC.fieldOf("route").forGetter(road -> road.route),
			Codec.DOUBLE.optionalFieldOf("built", 0.0).forGetter(road -> road.built),
			Codec.LONG.listOf().optionalFieldOf("laid", List.of()).forGetter(road -> List.copyOf(road.laid))
	).apply(i, Road::new));

	public final int id;
	public final int from;
	public final int to;
	public final Route route;
	double built;
	/** Chunks where its blocks are already in the world. */
	public final Set<Long> laid;

	private Road(int id, int from, int to, Route route, double built, List<Long> laid) {
		this.id = id;
		this.from = from;
		this.to = to;
		this.route = route;
		this.built = built;
		this.laid = new HashSet<>(laid);
	}

	Road(int id, int from, int to, Route route) {
		this(id, from, to, route, 0, List.of());
	}

	public static double coins(Route route) {
		return Math.ceil(route.length() / 100 * COINS);
	}

	public static double stone(Route route) {
		return Math.ceil(route.length() / 100 * STONE);
	}

	public boolean joins(int one, int other) {
		return from == one && to == other || from == other && to == one;
	}

	public double built() {
		return built;
	}

	public boolean isDone() {
		return built >= route.length();
	}
}
