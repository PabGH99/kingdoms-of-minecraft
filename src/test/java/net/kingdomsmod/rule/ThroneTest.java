package net.kingdomsmod.rule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ThroneTest {
	@Test
	void conquestIsTheWeakestClaim() {
		for (Throne.Claim claim : Throne.Claim.values()) {
			assertTrue(claim.startingLegitimacy() >= Throne.Claim.CONQUEST.startingLegitimacy());
		}
	}

	@Test
	void aRightfulRulerOutlastsAUsurperAtTheSameMood() {
		assertEquals(Throne.Unrest.REVOLT, Throne.unrest(12, 20));
		assertEquals(Throne.Unrest.PROTESTS, Throne.unrest(12, 90));
		assertEquals(Throne.Unrest.REVOLT, Throne.unrest(2, 90));
	}

	@Test
	void contentPeopleAreCalmWhateverTheClaim() {
		assertEquals(Throne.Unrest.CALM, Throne.unrest(60, 0));
	}

	@Test
	void legitimacyStaysInRange() {
		double legitimacy = 99.5;

		for (int i = 0; i < 10; i++) {
			legitimacy = Throne.legitimacyAfterDay(legitimacy, 100);
		}

		assertEquals(100, legitimacy);
	}

	@Test
	void onlyHappyPeopleGiveEverything() {
		double lukewarm = 50;
		double happy = 50;
		double spoilt = 100;

		for (int i = 0; i < 200; i++) {
			lukewarm = Throne.legitimacyAfterDay(lukewarm, 50, 0);
			happy = Throne.legitimacyAfterDay(happy, 80, 0);
			spoilt = Throne.legitimacyAfterDay(spoilt, 50, 0);
		}

		assertEquals(100, happy);
		assertEquals(75, lukewarm);
		assertEquals(lukewarm, spoilt);
	}
}
