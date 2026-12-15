package net.kingdomsmod.army;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** The outline of a town on the map, and how a company gets in and out of it: through a gate, like everybody else. */
public record Walls(double minX, double minZ, double maxX, double maxZ, List<Gate> gates) {
	/** Half the width of the way through a gate. */
	private static final double LANE = 1.5;
	/** How far before and behind a gate a company walks straight, so that the last ones get through too. */
	private static final double RUN = 9;
	/** Distance between the walls and the rounds. */
	private static final double ROUNDS = 12;
	/** Stops on a round: corners and sides in turn. */
	public static final int LEGS = 8;

	public record Point(double x, double z) {
	}

	/** A gate and the direction that leads out of the town, along one of the axes. */
	public record Gate(double x, double z, int outX, int outZ) {
		/** How far out of the gate a point is, negative on the town's side. */
		double depth(double px, double pz) {
			return (px - x) * outX + (pz - z) * outZ;
		}

		double aside(double px, double pz) {
			return Math.abs((px - x) * outZ) + Math.abs((pz - z) * outX);
		}

		public Point along(double depth) {
			return new Point(x + outX * depth, z + outZ * depth);
		}

		boolean isInLane(double px, double pz) {
			return aside(px, pz) <= LANE && Math.abs(depth(px, pz)) < RUN - 0.1;
		}
	}

	public boolean contains(double x, double z) {
		return x > minX && x < maxX && z > minZ && z < maxZ && gates.stream().allMatch(gate -> gate.depth(x, z) < 0);
	}

	/** The gate somebody outside comes to first, if there is one. */
	public Optional<Gate> nearest(double x, double z) {
		return gates.stream().min(Comparator.comparingDouble(gate -> Math.hypot(gate.x - x, gate.z - z) + (gate.depth(x, z) < 0 ? 60 : 0)));
	}

	/** Where to walk next on the way from one point to another. */
	public Point next(double x, double z, double goalX, double goalZ) {
		Point goal = new Point(goalX, goalZ);

		if (gates.isEmpty()) {
			return goal;
		}

		boolean leaving = !contains(goalX, goalZ);

		for (Gate gate : gates) {
			if (gate.isInLane(x, z) && !gate.isInLane(goalX, goalZ)) {
				return gate.along(leaving ? RUN : -RUN);
			}
		}

		if (contains(x, z) == !leaving) {
			return leaving ? around(x, z, goal) : goal;
		}

		Gate best = gates.getFirst();

		for (Gate gate : gates) {
			if (detour(gate, x, z, goal) < detour(best, x, z, goal)) {
				best = gate;
			}
		}

		// First in front of the gate, then straight through.
		if (best.aside(x, z) <= LANE && best.depth(x, z) > 0 != leaving) {
			return best.along(leaving ? RUN : -RUN);
		}

		return leaving ? best.along(-RUN) : around(x, z, best.along(RUN));
	}

	/** Somebody outside who wants to get to the other side of the town goes from corner to corner. */
	private Point around(double x, double z, Point goal) {
		if (isClear(x, z, goal.x, goal.z)) {
			return goal;
		}

		Point best = goal;
		double shortest = Double.MAX_VALUE;

		for (int leg = 0; leg < LEGS; leg++) {
			Point stop = round(leg);
			double way = Math.hypot(stop.x - x, stop.z - z);

			if (way > 0.01 && isCorner(stop) && isClear(x, z, stop.x, stop.z)) {
				double length = way + length(stop, goal, 2);

				if (length < shortest) {
					best = stop;
					shortest = length;
				}
			}
		}

		return best;
	}

	/** Length of the way around from one point outside to another, passing at most so many corners. */
	private double length(Point from, Point goal, int corners) {
		if (isClear(from.x, from.z, goal.x, goal.z)) {
			return Math.hypot(goal.x - from.x, goal.z - from.z);
		}

		double shortest = 1e9;

		for (int leg = 0; leg < LEGS && corners > 0; leg++) {
			Point stop = round(leg);

			if (!stop.equals(from) && isCorner(stop) && isClear(from.x, from.z, stop.x, stop.z)) {
				shortest = Math.min(shortest, Math.hypot(stop.x - from.x, stop.z - from.z) + length(stop, goal, corners - 1));
			}
		}

		return shortest;
	}

	private boolean isCorner(Point stop) {
		return (stop.x < minX || stop.x > maxX) && (stop.z < minZ || stop.z > maxZ);
	}

	/** Whether a straight line stays outside the walls. */
	private boolean isClear(double x, double z, double goalX, double goalZ) {
		double from = 0;
		double to = 1;
		double[][] bounds = {{x, goalX - x, left(), right()}, {z, goalZ - z, top(), bottom()}};

		for (double[] axis : bounds) {
			if (Math.abs(axis[1]) < 1e-9) {
				if (axis[0] <= axis[2] || axis[0] >= axis[3]) {
					return true;
				}
			} else {
				double a = (axis[2] - axis[0]) / axis[1];
				double b = (axis[3] - axis[0]) / axis[1];
				from = Math.max(from, Math.min(a, b));
				to = Math.min(to, Math.max(a, b));
			}
		}

		return from >= to;
	}

	// The walls themselves: as far as the gates where there is one, or else as far as the town goes.

	private double left() {
		return gates.stream().filter(gate -> gate.outX < 0).mapToDouble(Gate::x).max().orElse(minX);
	}

	private double right() {
		return gates.stream().filter(gate -> gate.outX > 0).mapToDouble(Gate::x).min().orElse(maxX);
	}

	private double top() {
		return gates.stream().filter(gate -> gate.outZ < 0).mapToDouble(Gate::z).max().orElse(minZ);
	}

	private double bottom() {
		return gates.stream().filter(gate -> gate.outZ > 0).mapToDouble(Gate::z).min().orElse(maxZ);
	}

	private static double detour(Gate gate, double x, double z, Point goal) {
		return Math.hypot(gate.x - x, gate.z - z) + Math.hypot(gate.x - goal.x, gate.z - goal.z);
	}

	/** A stop on the rounds outside. */
	public Point round(int leg) {
		int step = Math.floorMod(leg, LEGS);
		int[] side = {1, 1, 0, -1, -1, -1, 0, 1};
		return new Point((minX + maxX) / 2 + side[step] * ((maxX - minX) / 2 + ROUNDS), (minZ + maxZ) / 2 + side[(step + 6) % LEGS] * ((maxZ - minZ) / 2 + ROUNDS));
	}
}
