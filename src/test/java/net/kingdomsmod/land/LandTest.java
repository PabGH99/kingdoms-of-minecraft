package net.kingdomsmod.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.JsonOps;
import net.kingdomsmod.rule.Affairs;
import net.kingdomsmod.rule.Aim;
import net.kingdomsmod.travel.Terrain;
import org.junit.jupiter.api.Test;

class LandTest {
	private static final Land.Holding WEST = new Land.Holding(1, 10, 0, 0, 400);
	private static final Land.Holding EAST = new Land.Holding(2, 20, 600, 0, 400);

	@Test
	void landBelongsToWhoeverIsNearer() {
		Land land = new Land(5, List.of(WEST, EAST));
		assertEquals(10, land.at(20, 10).realm());
		assertEquals(20, land.at(580, 10).realm());
		assertFalse(land.at(20, 10).contested());
		assertNull(land.at(0, 2000), "no man's land");
	}

	@Test
	void theMiddleIsContested() {
		Land land = new Land(5, List.of(WEST, EAST));
		long contested = 0;

		for (int z = -100; z <= 100; z += 10) {
			Land.Claim claim = land.at(300, z);
			assertNotNull(claim);
			contested += claim.contested() ? 1 : 0;
		}

		assertTrue(contested > 5, "contested " + contested);
		assertTrue(land.tract(1).rivals().getOrDefault(20, 0) + land.tract(2).rivals().getOrDefault(10, 0) > 0);
		// Two towns of the same realm have nothing to argue about.
		Land one = new Land(5, List.of(WEST, new Land.Holding(2, 10, 600, 0, 400)));
		assertEquals(0, one.tract(1).contested() + one.tract(2).contested());
	}

	@Test
	void conquestMovesTheBorder() {
		Land before = new Land(5, List.of(WEST, EAST));
		Land after = new Land(5, List.of(WEST, new Land.Holding(2, 10, 600, 0, 400)));
		assertEquals(20, before.at(600, 100).realm());
		assertEquals(10, after.at(600, 100).realm());
		assertEquals(2, after.at(600, 100).town(), "still its own province");
		Land outpost = new Land(5, List.of(WEST, EAST, new Land.Holding(1, 10, 0, 500, 210)));
		assertTrue(outpost.tract(1).cells() > before.tract(1).cells());
	}

	@Test
	void depositsFollowFromTheSeed() {
		List<Deposit> found = Deposit.around(42, 0, 0, 6000, (x, z) -> Terrain.LAND);
		assertEquals(found, Deposit.around(42, 0, 0, 6000, (x, z) -> Terrain.LAND));
		assertTrue(found.size() > 100 && found.size() < 220, "found " + found.size());
		assertEquals(5, found.stream().map(Deposit::riches).distinct().count());
		assertTrue(Deposit.around(42, 0, 0, 3000, (x, z) -> Terrain.SEA).isEmpty());
	}

	@Test
	void farAndUnwillingProvincesObeyLess() {
		assertEquals(1, Control.of(200, false, 0, 0));
		assertTrue(Control.of(2500, true, 0, 0) > Control.of(2500, false, 0, 0));
		assertTrue(Control.of(200, false, 80, 0) < 0.8);
		assertTrue(Control.of(200, false, 80, 2) > Control.of(200, false, 80, 0));
		assertTrue(Control.of(1e6, false, 100, 0) >= 0.4);
	}

	@Test
	void placesForOutposts() {
		Land land = new Land(5, List.of(WEST, EAST));
		List<Land.Holding> towns = List.of(WEST, EAST);
		List<Outpost> outposts = new ArrayList<>();
		assertEquals(Survey.Hurdle.TOWN, Survey.hurdle(land, 1, 10, 50, 50, outposts, towns, (x, z) -> false));
		assertEquals(Survey.Hurdle.FOREIGN, Survey.hurdle(land, 1, 10, 780, 20, outposts, towns, (x, z) -> false));
		assertEquals(Survey.Hurdle.FAR, Survey.hurdle(land, 1, 10, -2000, 0, outposts, towns, (x, z) -> false));
		assertEquals(Survey.Hurdle.SEA, Survey.hurdle(land, 1, 10, -200, 0, outposts, towns, (x, z) -> true));
		List<Survey.Site> sites = Survey.sites(land, 1, 10, 0, 0, List.of(new Deposit(Riches.IRON, -250, 40)), outposts, towns, (x, z) -> false, resource -> 1);
		assertEquals(Riches.IRON, sites.getFirst().riches());
		assertTrue(sites.stream().anyMatch(site -> site.reason() == Survey.Reason.BORDER));
		outposts.add(new Outpost(1, "", 1, -250, 40, Riches.IRON));
		assertEquals(Survey.Hurdle.OUTPOST, Survey.hurdle(land, 1, 10, -300, 0, outposts, towns, (x, z) -> false));
	}

	@Test
	void outpostsAreBuiltAndLost() {
		LandBook book = new LandBook();
		Survey.Site site = new Survey.Site(-250, 40, Survey.Reason.RICHES, Riches.GOLD, 1);
		LandBook.Plan plan = book.propose(1, site).orElseThrow();
		assertTrue(book.propose(1, site).isEmpty(), "one at a time");
		book.refuse(plan);
		assertTrue(book.propose(1, site).isEmpty(), "no means no");

		for (int i = 0; i < 12; i++) {
			book.passDay();
		}

		assertTrue(book.propose(1, site).isPresent());
		Outpost post = book.found("Rocca", 1, -250, 40, Riches.GOLD);
		assertTrue(book.plans().isEmpty());
		assertEquals(0, post.yield());
		assertFalse(post.build(1, 500));
		assertTrue(post.build(2, 500));
		assertEquals(Riches.GOLD.yield(), post.yield());
		assertFalse(post.hold(true, 5, 10));
		assertTrue(post.hold(true, 5, 10));
		int home = post.town;
		post.fall(2, 7);
		assertFalse(post.settle(6, true), "another war does not matter");
		assertTrue(post.settle(7, true), "a white peace gives it back");
		assertEquals(home, post.town);
		post.fall(2, 8);
		assertFalse(post.settle(8, false), "the winner keeps it");
		assertFalse(post.hold(true, 5, 10));
		assertEquals(1, book.outpostsOf(2).size());
		book.setAffairs(10, Affairs.NONE.towards(Aim.ARM, 3));
		book.hegemon = 10;
		LandBook copy = LandBook.CODEC.parse(JsonOps.INSTANCE, LandBook.CODEC.encodeStart(JsonOps.INSTANCE, book).getOrThrow()).getOrThrow();
		assertEquals("Rocca", copy.outposts().getFirst().name);
		assertTrue(copy.outposts().getFirst().isReady());
		assertEquals(Aim.ARM, copy.affairs(10).aim());
		assertEquals(10, copy.hegemon);
		copy.forget(10);
		assertEquals(0, copy.hegemon);
	}
}
