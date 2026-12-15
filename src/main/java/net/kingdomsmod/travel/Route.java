package net.kingdomsmod.travel;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The way from one place to another, as a line through a few points.
 *
 * @param sea whether it is sailed instead of walked
 */
public record Route(List<Point> points, boolean sea) {
	public record Point(double x, double z) {
		static final Codec<Point> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.DOUBLE.fieldOf("x").forGetter(Point::x),
				Codec.DOUBLE.fieldOf("z").forGetter(Point::z)
		).apply(i, Point::new));

		public double distanceTo(Point other) {
			return Math.hypot(x - other.x, z - other.z);
		}
	}

	/**
	 * Somewhere along the way.
	 *
	 * @param dx direction of travel, one block long, together with {@code dz}
	 */
	public record Place(double x, double z, double dx, double dz) {
	}

	public static final Codec<Route> CODEC = RecordCodecBuilder.create(i -> i.group(
			Point.CODEC.listOf().fieldOf("points").forGetter(Route::points),
			Codec.BOOL.optionalFieldOf("sea", false).forGetter(Route::sea)
	).apply(i, Route::new));

	public Route {
		points = List.copyOf(points);
	}

	public double length() {
		double length = 0;

		for (int i = 1; i < points.size(); i++) {
			length += points.get(i).distanceTo(points.get(i - 1));
		}

		return length;
	}

	/** Where somebody is after a given distance, no further than the end. */
	public Place after(double distance) {
		double left = Math.max(0, distance);
		Place last = new Place(points.getFirst().x, points.getFirst().z, 0, 1);

		for (int i = 1; i < points.size(); i++) {
			Point from = points.get(i - 1);
			Point to = points.get(i);
			double leg = from.distanceTo(to);

			if (leg < 1e-6) {
				continue;
			}

			double dx = (to.x - from.x) / leg;
			double dz = (to.z - from.z) / leg;

			if (left <= leg) {
				return new Place(from.x + dx * left, from.z + dz * left, dx, dz);
			}

			left -= leg;
			last = new Place(to.x, to.z, dx, dz);
		}

		return last;
	}

	public Route reversed() {
		return new Route(points.reversed(), sea);
	}
}
