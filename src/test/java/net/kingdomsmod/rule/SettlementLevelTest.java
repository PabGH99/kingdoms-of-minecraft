package net.kingdomsmod.rule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SettlementLevelTest {
	@Test
	void matchesTheDesignDocument() {
		assertEquals(5, SettlementLevel.values().length);
		assertEquals(1, SettlementLevel.ENHANCED.towers());
		assertEquals(2, SettlementLevel.ENHANCED.golems());
		assertEquals(4, SettlementLevel.FORTIFIED.towers());
		assertEquals(2, SettlementLevel.FORTIFIED.golems());
		assertFalse(SettlementLevel.FORTIFIED.walled());
		assertTrue(SettlementLevel.WALLED.walled());
		assertEquals(4, SettlementLevel.WALLED.towers());
		assertEquals(3, SettlementLevel.WALLED.golems());
		assertTrue(SettlementLevel.SUPERPOWER.walled());
		assertEquals(4, SettlementLevel.SUPERPOWER.golems());
	}

	@Test
	void soldiersGrowWithLevel() {
		for (int i = 1; i < 5; i++) {
			assertTrue(SettlementLevel.byIndex(i).soldiers() > SettlementLevel.byIndex(i - 1).soldiers());
		}
	}

	@Test
	void picksEveryLevelFromWeights() {
		int[] weights = {1, 1, 1, 1, 1};
		assertEquals(SettlementLevel.STANDARD, SettlementLevel.pick(weights, 0.0f));
		assertEquals(SettlementLevel.FORTIFIED, SettlementLevel.pick(weights, 0.5f));
		assertEquals(SettlementLevel.SUPERPOWER, SettlementLevel.pick(weights, 0.999f));
		assertEquals(SettlementLevel.WALLED, SettlementLevel.pick(new int[] {0, 0, 0, 1, 0}, 0.3f));
		assertEquals(SettlementLevel.STANDARD, SettlementLevel.pick(new int[] {0, 0}, 0.3f));
	}
}
