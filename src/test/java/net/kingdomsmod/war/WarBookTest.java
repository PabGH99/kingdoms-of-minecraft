package net.kingdomsmod.war;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

class WarBookTest {
	private final WarBook book = new WarBook();

	@Test
	void alliesShareEnemies() {
		War war = book.declare(Cause.BORDER, 1, 2, 0, 5, 10, 10);
		book.join(war, 3, -1);
		book.join(war, 4, 1);
		assertTrue(book.areAtWar(1, 3) && book.areAtWar(4, 2) && book.areComrades(2, 3) && book.areComrades(1, 4));
		assertFalse(book.areAtWar(1, 4) || book.areComrades(1, 2) || book.isAtWar(5));
		assertEquals(1, war.opponent(3));
		book.join(war, 3, 1);
		assertEquals(-1, war.side(3), "nobody changes sides by joining twice");
	}

	@Test
	void truceFollowsPeaceForEverybody() {
		War war = book.declare(Cause.AMBITION, 1, 2, 0, 5, 10, 10);
		book.join(war, 3, -1);
		book.occupy(7, 1, war, 6);
		book.end(war, 10);
		assertNull(book.occupation(7));
		assertFalse(book.mayDeclare(1, 2, 12) || book.mayDeclare(3, 1, 10 + WarBook.TRUCE));
		assertTrue(book.mayDeclare(3, 1, 11 + WarBook.TRUCE) && book.mayDeclare(2, 3, 12));
	}

	@Test
	void frequencyTiresMoreThanLength() {
		book.declare(Cause.BORDER, 1, 2, 0, 0, 10, 10);

		for (int day = 0; day < 20; day++) {
			book.passDay(day, id -> false);
		}

		double one = book.weariness(1);
		WarBook other = new WarBook();

		for (int i = 0; i < 4; i++) {
			other.end(other.declare(Cause.BORDER, 1, 2 + i, 0, i, 10, 10), i);
		}

		assertTrue(other.weariness(1) > one * 1.5, other.weariness(1) + " against " + one);
		double before = other.weariness(1);

		for (int day = 0; day < 20; day++) {
			other.passDay(day, id -> false);
		}

		assertTrue(other.weariness(1) < before - 10);
	}

	@Test
	void deadRealmsTakeTheirWarsWithThem() {
		War war = book.declare(Cause.BORDER, 1, 2, 0, 0, 10, 10);
		War another = book.declare(Cause.BORDER, 3, 4, 0, 0, 10, 10);
		book.join(another, 2, 1);
		book.occupy(9, 2, another, 1);
		assertEquals(List.of(war), book.forget(2));
		assertEquals(List.of(another), book.wars());
		assertEquals(0, another.side(2));
		assertNull(book.occupation(9));
	}

	@Test
	void lossesAndVictoriesMoveTheScore() {
		War war = book.declare(Cause.BORDER, 1, 2, 0, 0, 10, 10);
		war.bury(-1, 5);
		assertTrue(war.score(1) > 20 && war.score(2) < -20);
		assertEquals(5, war.lost(-1));
		war.turn(-1, 300);
		assertEquals(-100, war.score(1));
	}

	@Test
	void gatesGiveWayAndAreMended() {
		Siege siege = book.besiege(4);
		int seconds = 0;

		while (!siege.batter(8, 1, 0)) {
			seconds++;
		}

		assertTrue(siege.isBreached() && seconds > 50 && seconds < 120, "a company needs a minute or two, not " + seconds);
		assertFalse(siege.hold(10, 4, Siege.HOLD - 1));
		assertTrue(siege.hold(10, 4, 2));
		book.passDay(1, id -> true);
		assertTrue(siege.isBreached());

		for (int day = 2; day < 6; day++) {
			book.passDay(day, id -> false);
		}

		assertNull(book.siege(4));
	}

	@Test
	void everythingIsSaved() {
		War war = book.declare(Cause.RECONQUEST, 1, 2, 8, 3, 12, 9);
		book.join(war, 3, 1);
		war.called().add(6);
		war.bury(1, 2);
		war.proposal = new War.Proposal(2, new Terms(2, List.of(8), 30, 1.5), 9);
		book.occupy(8, 3, war, 4);
		book.besiege(5).batter(4, 5, 0.5);
		book.resent(2, 1, Cause.BROKEN_WORD, 40);
		book.end(book.declare(Cause.AMBITION, 2, 7, 0, 3, 1, 1), 4);
		JsonElement json = WarBook.CODEC.encodeStart(JsonOps.INSTANCE, book).getOrThrow();
		WarBook copy = WarBook.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
		assertEquals(json, WarBook.CODEC.encodeStart(JsonOps.INSTANCE, copy).getOrThrow());
		assertNotNull(copy.between(3, 2));
		assertEquals(List.of(Cause.BROKEN_WORD), copy.causes(2, 1, 40));
		assertTrue(copy.causes(2, 1, 41).isEmpty() && copy.hasTruce(7, 2, 5));
	}

	@Test
	void noSiegeLastsForEver() {
		Siege siege = new WarBook().besiege(4);
		int seconds = 0;

		while (!siege.hold(18, 12, 1)) {
			assertTrue(++seconds < 200, "defenders who never come out lose the town in the end");
		}

		assertTrue(seconds > Siege.HOLD * 2, "but not at once");
		Siege hopeless = new WarBook().besiege(5);

		for (int i = 0; i < 500; i++) {
			assertFalse(hopeless.hold(10, 12, 1), "the weaker side never wins by waiting");
		}
	}
}
