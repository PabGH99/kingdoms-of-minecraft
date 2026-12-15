package net.kingdomsmod.war;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.kingdomsmod.rule.Discontent;
import net.kingdomsmod.rule.Personality;
import org.junit.jupiter.api.Test;

class WarlordTest {
	private static double appetite(Personality personality, double own, double foe, double trust, Cause cause, double weariness) {
		return Warlord.appetite(new Warlord.Prospect(personality, own, foe, trust, 800, cause, weariness, 0, 60, false));
	}

	private static Warlord.Party party(Personality personality, double score, boolean capital) {
		return new Warlord.Party(personality, score, 10, 0.2, 5, capital, false, false, 100, 8);
	}

	@Test
	void characterTipsTheScaleButDoesNotDecide() {
		assertTrue(appetite(Personality.MILITARIST, 12, 10, -30, Cause.BORDER, 0) > 0);
		assertTrue(appetite(Personality.PEACEFUL, 12, 10, -30, Cause.BORDER, 0) < 0);
		// A peaceful king with every reason and the army to go with it.
		assertTrue(appetite(Personality.PEACEFUL, 30, 10, -60, Cause.REGICIDE, 0) > 0);
		// A warlike one who has friends next door, or people who have had enough.
		assertTrue(appetite(Personality.MILITARIST, 12, 10, 60, Cause.BORDER, 0) < 0);
		assertTrue(appetite(Personality.MILITARIST, 12, 10, -30, Cause.BORDER, 60) < 0);
		assertTrue(appetite(Personality.EXPANSIONIST, 5, 30, -30, Cause.AMBITION, 0) < 0);
	}

	@Test
	void friendsComeUnlessItIsMadness() {
		assertTrue(Warlord.loyalty(new Warlord.Call(Personality.DEFENSIVE, false, false, Cause.BORDER, 50, 20, 15, 900, 0, false)) > 0);
		assertTrue(Warlord.loyalty(new Warlord.Call(Personality.PEACEFUL, true, false, Cause.BORDER, 60, 10, 20, 900, 0, false)) > 0);
		assertTrue(Warlord.loyalty(new Warlord.Call(Personality.ISOLATIONIST, false, true, Cause.AMBITION, 20, 10, 20, 2500, 20, false)) < 0);
	}

	@Test
	void nobodyGivesAwayWhatHeHasNotLost() {
		Warlord.Party even = party(Personality.DEFENSIVE, 0, false);
		double town = Warlord.price(new Warlord.Claim(1, 2, false, false, false));
		assertFalse(Warlord.signs(even, town));
		assertTrue(Warlord.signs(even, 0));
		assertTrue(Warlord.signs(party(Personality.DEFENSIVE, -50, false), town));
		// The winner does not stop for nothing.
		assertFalse(Warlord.signs(party(Personality.MILITARIST, 60, false), 0));
		// Even the only town a realm has, once the enemy sits in it.
		assertTrue(Warlord.signs(party(Personality.MILITARIST, -70, true), Warlord.price(new Warlord.Claim(1, 4, true, true, false))));
	}

	@Test
	void demandsFitTheVictory() {
		List<Warlord.Claim> claims = List.of(new Warlord.Claim(1, 4, false, false, false), new Warlord.Claim(2, 1, true, false, false));
		Terms greedy = Warlord.demands(9, party(Personality.EXPANSIONIST, 45, false), party(Personality.DEFENSIVE, -45, false), claims);
		assertEquals(List.of(2), greedy.ceded());
		Terms merchant = Warlord.demands(9, party(Personality.MERCANTILE, 45, false), party(Personality.DEFENSIVE, -45, false), claims);
		assertTrue(merchant.ceded().isEmpty() && merchant.coins() > 0);
		assertTrue(Warlord.demands(9, party(Personality.MERCANTILE, -10, false), party(Personality.MILITARIST, 10, false), claims).isWhite());
		Terms everything = Warlord.demands(9, party(Personality.MILITARIST, 80, false), party(Personality.DEFENSIVE, -80, true), List.of(new Warlord.Claim(1, 3, true, true, false)));
		assertEquals(new Terms(9, List.of(1), 0, 0), everything);
	}

	@Test
	void numbersWinBattles() {
		Random random = new Random(4);
		int won = 0;

		for (int i = 0; i < 100; i++) {
			List<Battle.Fighter> many = fighters(12);
			List<Battle.Fighter> few = fighters(8);
			int rounds = 0;

			while (!many.isEmpty() && !few.isEmpty()) {
				List<Battle.Fighter> dead = Battle.fallen(few, many, 5, 0, false, random);
				many.removeAll(Battle.fallen(many, few, 5, 0, false, random));
				few.removeAll(dead);
				rounds++;
			}

			won += few.isEmpty() ? 1 : 0;
			assertTrue(rounds > 5 && rounds < 120, rounds + " rounds");
		}

		assertTrue(won > 85, won + " of 100");
		assertTrue(Battle.fallen(fighters(10), fighters(10), 60, 0, true, random).isEmpty(), "swords do not reach over a wall");
		assertTrue(Battle.isRouted(3, 10, 3, 8));
		assertFalse(Battle.isRouted(3, 10, 3, 2));
	}

	private static List<Battle.Fighter> fighters(int count) {
		List<Battle.Fighter> people = new ArrayList<>();

		for (int i = 0; i < count; i++) {
			people.add(new Battle.Fighter(i, 24, 4, false));
		}

		return people;
	}

	@Test
	void oneWarIsForgivenManyAreNot() {
		assertEquals(0, Discontent.weariness(14));
		assertTrue(Discontent.weariness(70) > 1);
		assertEquals(0, Discontent.strike(50));
		assertTrue(Discontent.strike(5) > Discontent.strike(25));
		assertTrue(Discontent.joinsRebels(45, 60) && !Discontent.joinsRebels(45, 0));
	}
}
