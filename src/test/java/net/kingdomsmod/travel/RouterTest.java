package net.kingdomsmod.travel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import net.kingdomsmod.travel.Route.Point;
import net.kingdomsmod.travel.Router.Way;
import org.junit.jupiter.api.Test;

class RouterTest {
	private static final Point WEST = new Point(-1000, 10);
	private static final Point EAST = new Point(1000, 20);

	/** A strait from north to south, open to the south of z = 1500. */
	private static Terrain strait(int x, int z) {
		return Math.abs(x) < 3 && z * Router.CELL < 1500 ? Terrain.SEA : Terrain.LAND;
	}

	@Test
	void walksStraightWhereItCan() {
		Route route = Router.find((x, z) -> Terrain.LAND, WEST, EAST, Way.ROAD).orElseThrow();
		assertEquals(WEST, route.points().getFirst());
		assertEquals(EAST, route.points().getLast());
		assertTrue(route.length() < 2100, "length " + route.length());
	}

	@Test
	void goesAroundTheSea() {
		Route road = Router.find(RouterTest::strait, WEST, EAST, Way.ROAD).orElseThrow();
		assertTrue(road.length() > 3000);

		for (double at = 0; at < road.length(); at += 16) {
			Route.Place place = road.after(at);
			assertTrue(strait(Router.cell(place.x()), Router.cell(place.z())) != Terrain.SEA, "wet feet at " + place);
		}
	}

	@Test
	void givesUpWhereThereIsOnlyWater() {
		assertEquals(Optional.empty(), Router.find((x, z) -> Math.abs(x) < 3 ? Terrain.SEA : Terrain.LAND, WEST, EAST, Way.ROAD));
		// Soldiers find a boat.
		assertTrue(Router.find((x, z) -> Math.abs(x) < 3 ? Terrain.SEA : Terrain.LAND, WEST, EAST, Way.MARCH).isPresent());
	}

	@Test
	void shipsKeepToTheSea() {
		Router.Chart coast = (x, z) -> z > 0 ? Terrain.SEA : Terrain.LAND;
		Route sea = Router.find(coast, WEST, EAST, Way.SAIL).orElseThrow();
		assertTrue(sea.sea());
		assertTrue(sea.points().stream().allMatch(point -> coast.at(Router.cell(point.x()), Router.cell(point.z())) == Terrain.SEA));
		assertEquals(Optional.empty(), Router.find((x, z) -> Terrain.LAND, WEST, EAST, Way.SAIL));
	}

	@Test
	void keepsAwayFromThoseWhoDoNotWantIt() {
		Router.Chart chart = new Router.Chart() {
			@Override
			public Terrain at(int cellX, int cellZ) {
				return Terrain.LAND;
			}

			@Override
			public boolean isUnwelcome(int cellX, int cellZ) {
				return Math.hypot(cellX, cellZ) < 3;
			}
		};
		Route route = Router.find(chart, WEST, EAST, Way.MARCH).orElseThrow();

		for (double at = 0; at < route.length(); at += 16) {
			Route.Place place = route.after(at);
			assertTrue(!chart.isUnwelcome(Router.cell(place.x()), Router.cell(place.z())), "trespassing at " + place);
		}
	}

	@Test
	void findsPlacesAlongTheWay() {
		Route route = new Route(java.util.List.of(new Point(0, 0), new Point(10, 0), new Point(10, 10)), false);
		assertEquals(20, route.length());
		assertEquals(new Route.Place(10, 5, 0, 1), route.after(15));
		assertEquals(new Route.Place(10, 10, 0, 1), route.after(99));
		assertEquals(new Route.Place(10, 5, 0, -1), route.reversed().after(5));
	}
}
