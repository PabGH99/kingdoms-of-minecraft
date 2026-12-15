package net.kingdomsmod.travel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Predicate;

import net.kingdomsmod.travel.Route.Point;

/**
 * Looks for the best way between two places on a coarse map of the world, so that nothing has to be
 * generated to find it. Fine detail is left to whoever walks it.
 */
public final class Router {
	/** Side of a square of the map, in blocks. */
	public static final int CELL = 64;
	/** Squares looked at before giving up. */
	private static final int PATIENCE = 9000;
	/** Squares a ship may start from around a town. */
	private static final int SHORE = 3;

	public interface Chart {
		Terrain at(int cellX, int cellZ);

		/** Whether whoever travels had better stay away from here, if he can. */
		default boolean isUnwelcome(int cellX, int cellZ) {
			return false;
		}
	}

	public enum Way {
		/** Wagons and pack animals: never across the sea. */
		ROAD,
		/** Soldiers: they find boats when there is no other way. */
		MARCH,
		SAIL
	}

	private record Node(long cell, double cost, double guess) {
	}

	private Router() {
	}

	private static long key(int x, int z) {
		return (long) x << 32 | z & 0xFFFFFFFFL;
	}

	private static int x(long key) {
		return (int) (key >> 32);
	}

	private static int z(long key) {
		return (int) key;
	}

	public static int cell(double block) {
		return Math.floorDiv((int) Math.floor(block), CELL);
	}

	private static Point middle(long key) {
		return new Point(x(key) * CELL + CELL / 2.0, z(key) * CELL + CELL / 2.0);
	}

	/** @param from the very place to leave from; ships leave from the nearest open water */
	public static Optional<Route> find(Chart chart, Point from, Point to, Way way) {
		long start = key(cell(from.x()), cell(from.z()));
		long goal = key(cell(to.x()), cell(to.z()));

		if (way == Way.SAIL) {
			Optional<Long> first = water(chart, from);
			Optional<Long> last = water(chart, to);

			if (first.isEmpty() || last.isEmpty()) {
				return Optional.empty();
			}

			start = first.get();
			goal = last.get();
		}

		List<Long> cells = search(chart, start, goal, way);

		if (cells.isEmpty()) {
			return Optional.empty();
		}

		List<Point> points = new ArrayList<>(straighten(chart, cells, way).stream().map(Router::middle).toList());

		if (way != Way.SAIL) {
			// The middle of the first and last square may well be behind whoever leaves or arrives.
			points.removeFirst();

			if (!points.isEmpty()) {
				points.removeLast();
			}

			points.addFirst(from);
			points.addLast(to);
		} else if (points.size() == 1) {
			points.add(points.getFirst());
		}

		return Optional.of(new Route(points, way == Way.SAIL));
	}

	/** The nearest square of open sea, if the place is on the coast. */
	private static Optional<Long> water(Chart chart, Point near) {
		int cx = cell(near.x());
		int cz = cell(near.z());
		Long best = null;

		for (int dx = -SHORE; dx <= SHORE; dx++) {
			for (int dz = -SHORE; dz <= SHORE; dz++) {
				long each = key(cx + dx, cz + dz);

				if (chart.at(cx + dx, cz + dz) == Terrain.SEA && (best == null || middle(each).distanceTo(near) < middle(best).distanceTo(near))) {
					best = each;
				}
			}
		}

		return Optional.ofNullable(best);
	}

	private static boolean isOpen(Terrain terrain, Way way) {
		return way == Way.SAIL ? terrain == Terrain.SEA : way == Way.MARCH || terrain != Terrain.SEA;
	}

	private static double effort(Chart chart, long cell, long goal, Way way) {
		double effort = way == Way.SAIL ? 1 : chart.at(x(cell), z(cell)).effort();
		return cell != goal && chart.isUnwelcome(x(cell), z(cell)) ? effort * 4 : effort;
	}

	private static double distance(long a, long b) {
		double dx = Math.abs(x(a) - x(b));
		double dz = Math.abs(z(a) - z(b));
		return Math.max(dx, dz) + (Math.sqrt(2) - 1) * Math.min(dx, dz);
	}

	private static List<Long> search(Chart chart, long start, long goal, Way way) {
		Map<Long, Double> best = new HashMap<>();
		Map<Long, Long> before = new HashMap<>();
		Set<Long> done = new HashSet<>();
		PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(a.guess, b.guess));
		open.add(new Node(start, 0, distance(start, goal)));
		best.put(start, 0.0);

		while (!open.isEmpty() && done.size() < PATIENCE) {
			Node node = open.poll();

			if (!done.add(node.cell)) {
				continue;
			}

			if (node.cell == goal) {
				List<Long> path = new ArrayList<>();

				for (Long at = goal; at != null; at = before.get(at)) {
					path.add(at);
				}

				Collections.reverse(path);
				return path;
			}

			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					long next = key(x(node.cell) + dx, z(node.cell) + dz);

					// A town by the sea may well lie in a square that is mostly water.
					if (next == node.cell || done.contains(next) || next != goal && !isOpen(chart.at(x(next), z(next)), way)) {
						continue;
					}

					double cost = node.cost + (dx != 0 && dz != 0 ? Math.sqrt(2) : 1) * (effort(chart, node.cell, start, way) + effort(chart, next, goal, way)) / 2;

					if (cost < best.getOrDefault(next, Double.MAX_VALUE)) {
						best.put(next, cost);
						before.put(next, node.cell);
						open.add(new Node(next, cost, cost + distance(next, goal)));
					}
				}
			}
		}

		return List.of();
	}

	/** Leaves out the points that a straight line passes by anyway, as long as the country along it is no worse. */
	private static List<Long> straighten(Chart chart, List<Long> cells, Way way) {
		List<Long> kept = new ArrayList<>();
		int at = 0;
		kept.add(cells.getFirst());

		while (at < cells.size() - 1) {
			int next = at + 1;

			for (int far = Math.min(cells.size() - 1, at + 24); far > at + 1; far--) {
				if (isStraight(chart, cells, at, far, way)) {
					next = far;
					break;
				}
			}

			kept.add(cells.get(next));
			at = next;
		}

		return kept;
	}

	private static boolean isStraight(Chart chart, List<Long> cells, int from, int to, Way way) {
		long a = cells.get(from);
		long b = cells.get(to);
		double worst = 0;

		for (int i = from; i <= to; i++) {
			worst = Math.max(worst, effort(chart, cells.get(i), b, way));
		}

		double limit = worst + 1e-9;
		Predicate<Long> fine = cell -> cell == a || cell == b || isOpen(chart.at(x(cell), z(cell)), way) && effort(chart, cell, b, way) <= limit;
		int steps = (int) Math.ceil(distance(a, b) * 8);

		for (int i = 1; i < steps; i++) {
			double part = (double) i / steps;

			if (!fine.test(key((int) Math.round(x(a) + (x(b) - x(a)) * part), (int) Math.round(z(a) + (z(b) - z(a)) * part)))) {
				return false;
			}
		}

		return true;
	}
}
