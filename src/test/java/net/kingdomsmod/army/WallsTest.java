package net.kingdomsmod.army;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class WallsTest {
	private static final Walls TOWN = new Walls(-60, -50, 60, 50, List.of(new Walls.Gate(10, 44, 0, 1), new Walls.Gate(-54, -8, -1, 0)));

	/** Walks from one point to another and checks that the walls are only ever crossed at a gate. */
	private static void walk(double x, double z, double goalX, double goalZ) {
		for (int i = 0; i < 2000; i++) {
			if (Math.hypot(goalX - x, goalZ - z) < 0.01) {
				return;
			}

			Walls.Point next = TOWN.next(x, z, goalX, goalZ);
			double distance = Math.hypot(next.x() - x, next.z() - z);
			double step = Math.min(2.25, distance + 1e-9);
			boolean before = TOWN.contains(x, z);

			if (distance > 1e-9) {
				x += (next.x() - x) / distance * step;
				z += (next.z() - z) / distance * step;
			}

			if (TOWN.contains(x, z) != before) {
				double px = x;
				double pz = z;
				assertTrue(TOWN.gates().stream().anyMatch(gate -> gate.aside(px, pz) < 2 && Math.abs(gate.depth(px, pz)) < 3), "through the wall at " + x + " " + z);
			}
		}

		throw new AssertionError("never got to " + goalX + " " + goalZ + ", stuck at " + x + " " + z);
	}

	@Test
	void companiesUseTheGates() {
		walk(0, 0, 80, 70);
		walk(0, 0, -80, 0);
		walk(90, 10, 5, -20);
		walk(-100, -70, 0, 0);
		walk(10, 60, 10, 20);
		walk(-40, -8, -80, -8);
		walk(0, -90, 0, 90);
		walk(90, 0, -90, 5);
		walk(10, 60, -40, -70);
		// Standing guard right in the gateway.
		walk(0, 0, 10, 45);
		walk(10, 70, 10, 43);
	}

	@Test
	void roundsStayOutsideAndGoAround() {
		for (int leg = 0; leg < Walls.LEGS; leg++) {
			Walls.Point from = TOWN.round(leg);
			Walls.Point to = TOWN.round(leg + 1);

			for (double t = 0; t <= 1; t += 0.05) {
				assertFalse(TOWN.contains(from.x() + (to.x() - from.x()) * t, from.z() + (to.z() - from.z()) * t), "leg " + leg);
			}
		}

		assertEquals(Walls.LEGS, java.util.stream.IntStream.range(0, Walls.LEGS).mapToObj(TOWN::round).distinct().count());
	}

	@Test
	void openTownsHaveNoDetours() {
		Walls open = new Walls(-30, -30, 30, 30, List.of());
		assertEquals(new Walls.Point(90, 3), open.next(0, 0, 90, 3));
	}
}
