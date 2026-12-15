package net.kingdomsmod.naming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import net.kingdomsmod.rule.Culture;
import org.junit.jupiter.api.Test;

class NameGeneratorTest {
	@Test
	void neverRepeatsASettlementName() {
		Random random = new Random(7);

		for (Culture culture : Culture.values()) {
			Set<String> taken = new HashSet<>();

			for (int i = 0; i < 600; i++) {
				String name = NameGenerator.settlement(culture, random, taken);
				assertFalse(name.isBlank());
				assertTrue(taken.add(name), name);
			}
		}
	}

	@Test
	void romanNumerals() {
		assertEquals("IV", NameGenerator.roman(4));
		assertEquals("XIX", NameGenerator.roman(19));
	}
}
