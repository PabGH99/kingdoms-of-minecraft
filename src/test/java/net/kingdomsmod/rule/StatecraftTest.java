package net.kingdomsmod.rule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

class StatecraftTest {
	private static Statecraft.View calm(Personality personality) {
		return new Statecraft.View(personality, false, 10, 65, 12, 12, 12, 12, 4, 1, 1, 0, false, false);
	}

	@Test
	void characterTipsTheScale() {
		assertEquals(Aim.PROSPER, Statecraft.choose(calm(Personality.PEACEFUL), Aim.PROSPER));
		assertEquals(Aim.COMMERCE, Statecraft.choose(calm(Personality.MERCANTILE), Aim.PROSPER));
		assertEquals(Aim.EXPAND, Statecraft.choose(calm(Personality.EXPANSIONIST), Aim.PROSPER));
		assertEquals(Aim.ARM, Statecraft.choose(calm(Personality.MILITARIST), Aim.DEFEND));
	}

	@Test
	void theSituationComesFirst() {
		for (Personality personality : Personality.values()) {
			Statecraft.View broke = new Statecraft.View(personality, true, 0, 30, 2, 12, 12, 12, 4, 1, 1, 20, false, false);
			assertEquals(Aim.RECOVER, Statecraft.choose(broke, Aim.CONQUER), personality.id());
		}

		Statecraft.View threatened = new Statecraft.View(Personality.MERCANTILE, false, 10, 65, 12, 4, 40, 0, 4, 1, 1, 0, true, true);
		assertTrue(Statecraft.choose(threatened, Aim.COMMERCE) == Aim.DEFEND || Statecraft.choose(threatened, Aim.COMMERCE) == Aim.ARM);
		Statecraft.View strong = new Statecraft.View(Personality.EXPANSIONIST, false, 10, 70, 12, 40, 8, 5, 8, 0, 1, 0, false, false);
		assertEquals(Aim.CONQUER, Statecraft.choose(strong, Aim.PROSPER));
		Statecraft.View gentle = new Statecraft.View(Personality.PEACEFUL, false, 10, 70, 12, 40, 8, 5, 8, 0, 1, 0, false, false);
		assertNotEquals(Aim.CONQUER, Statecraft.choose(gentle, Aim.PROSPER));
	}

	@Test
	void crisesComeAndGo() {
		Affairs affairs = Affairs.NONE;

		for (int i = 0; i < Affairs.CRISIS; i++) {
			assertFalse(affairs.crisis());
			affairs = affairs.afterDay(false);
		}

		assertTrue(affairs.crisis());
		assertFalse(affairs.isCollapsing(20, 20), "not at once");

		for (int i = 0; i < 6; i++) {
			affairs = affairs.afterDay(false);
		}

		assertTrue(affairs.isCollapsing(20, 20));
		assertFalse(affairs.isCollapsing(80, 20), "people stand by a good king");

		for (int i = 0; i < 14; i++) {
			affairs = affairs.afterDay(true);
		}

		assertFalse(affairs.crisis());
	}

	@Test
	void thereMayBeOneGreatPower() {
		Map<Integer, Integer> towns = Map.of(1, 4, 2, 1, 3, 1, 4, 1);
		assertEquals(1, Statecraft.hegemon(Map.of(1, 90.0, 2, 30.0, 3, 25.0, 4, 20.0), towns, 0));
		assertEquals(0, Statecraft.hegemon(Map.of(1, 45.0, 2, 30.0, 3, 25.0, 4, 20.0), towns, 0));
		assertEquals(1, Statecraft.hegemon(Map.of(1, 45.0, 2, 30.0, 3, 25.0, 4, 20.0), towns, 1), "a name fades slowly");
		assertEquals(0, Statecraft.hegemon(Map.of(1, 90.0, 2, 30.0), towns, 0));
	}
}
