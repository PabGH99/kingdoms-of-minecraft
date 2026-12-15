package net.kingdomsmod.rule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.kingdomsmod.army.Role;
import net.kingdomsmod.army.Unit;
import org.junit.jupiter.api.Test;

class TraitTest {
	private static Unit unit(Role role, boolean hired) {
		return new Unit(role, hired, role == Role.CAVALRY, 20, 4, 1.6, 1, List.of(), 20, Map.of(Resource.IRON, 10.0), 4, 1, false, 0, 1, 0);
	}

	@Test
	void everyCultureHasItsOwn() {
		Set<Trait> seen = new HashSet<>();

		for (Culture culture : Culture.values()) {
			assertNotEquals(Trait.NONE, Trait.of(culture), culture.id());
			assertTrue(seen.add(Trait.of(culture)), culture.id());
		}
	}

	@Test
	void northernersHoldTheLine() {
		Unit own = unit(Role.INFANTRY, false).with(Trait.of(Culture.NORDIC));
		assertEquals(23, own.health(), 1e-9);
		assertEquals(4.6, own.damage(), 1e-9);
		assertEquals(unit(Role.ARCHER, false), unit(Role.ARCHER, false).with(Trait.of(Culture.NORDIC)));
		// Mercenaries are the same everywhere.
		assertEquals(unit(Role.INFANTRY, true), unit(Role.INFANTRY, true).with(Trait.of(Culture.NORDIC)));
	}

	@Test
	void tribesRideCheaply() {
		Unit own = unit(Role.CAVALRY, false).with(Trait.of(Culture.TRIBAL));
		assertEquals(12, own.coins());
		assertEquals(6, own.kit().get(Resource.IRON));
		assertTrue(own.pace() > 1.6 && own.days() < 4);
	}

	@Test
	void peopleBelieveInAKing() {
		double plain = Throne.legitimacyAfterDay(50, 70, 0);
		assertTrue(Throne.legitimacyAfterDay(50, 70, Trait.of(Culture.ROYAL).majesty()) > plain);
		// Not in one who starves them.
		assertEquals(Throne.legitimacyAfterDay(50, 20), Throne.legitimacyAfterDay(50, 20, Trait.of(Culture.ROYAL).majesty()));
	}
}
