package net.kingdomsmod.rule;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Examples A to D of GDD chapter 23. */
class CultureRulesTest {
	@Test
	void exampleA_firstConquestOfLevelZeroLetsThePlayerChoose() {
		assertEquals(CultureRules.Outcome.RULER_CHOOSES, CultureRules.onConquest(SettlementLevel.STANDARD, false));
		assertEquals(CultureRules.Outcome.RULER_CHOOSES, CultureRules.onConquest(SettlementLevel.ENHANCED, false));
	}

	@Test
	void exampleB_firstConquestOfAStrongVillageKeepsItsCulture() {
		assertEquals(CultureRules.Outcome.KEEP_ORIGINAL, CultureRules.onConquest(SettlementLevel.FORTIFIED, false));
		assertEquals(CultureRules.Outcome.KEEP_ORIGINAL, CultureRules.onConquest(SettlementLevel.WALLED, false));
		assertEquals(CultureRules.Outcome.KEEP_ORIGINAL, CultureRules.onConquest(SettlementLevel.SUPERPOWER, false));
	}

	@Test
	void examplesCAndD_anExistingRealmAlwaysImposesItsCulture() {
		for (SettlementLevel level : SettlementLevel.values()) {
			assertEquals(CultureRules.Outcome.ADOPT_CONQUEROR, CultureRules.onConquest(level, true));
		}
	}
}
