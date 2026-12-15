package net.kingdomsmod.court;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import com.mojang.serialization.JsonOps;
import net.kingdomsmod.court.Intrigue.Climate;
import net.kingdomsmod.rule.Personality;
import org.junit.jupiter.api.Test;

class CourtTest {
	private static final Climate GOOD = new Climate(70, 0, 0, 65, false, null, 0);
	private static final Climate BAD = new Climate(25, 2, 3, 25, false, false, 1);

	private static Noble noble(int id, Title title, double loyalty) {
		return new Noble(id, "N" + id, "Casa", Personality.PEACEFUL, 1, title, loyalty);
	}

	@Test
	void theNamedHeirComesFirstAndChildrenWait() {
		Court court = new Court(Faith.SUN);
		court.family().add(new Kin(1, "Uno", "Casa", Personality.PEACEFUL, 20, Kin.Tie.CHILD));
		court.family().add(new Kin(2, "Due", "Casa", Personality.MILITARIST, 15, Kin.Tie.CHILD));
		court.family().add(new Kin(3, "Tre", "Casa", Personality.MILITARIST, 2, Kin.Tie.CHILD));
		assertEquals(1, Succession.heir(court, id -> false).orElseThrow().id(), "the eldest by custom");
		court.name(2);
		assertEquals(2, Succession.heir(court, id -> false).orElseThrow().id());
		court.name(3);
		assertEquals(1, Succession.heir(court, id -> false).orElseThrow().id(), "a child cannot rule yet");
		assertEquals(2, Succession.heir(court, id -> id == 1).orElseThrow().id(), "whoever is in a cell cannot rule");
		court.ascend(1);
		assertTrue(Succession.heir(court, id -> false).isEmpty(), "brothers are not heirs by custom");
		assertEquals(0, court.heir());
	}

	@Test
	void aCrisisMayLeaveARival() {
		Court court = new Court(Faith.SUN);
		court.nobles().add(noble(1, Title.DUKE, 80));
		court.nobles().add(noble(2, Title.DUKE, 75));
		court.nobles().add(noble(3, Title.KNIGHT, 10));
		List<Succession.Claimant> claimants = Succession.claimants(court, id -> false);
		Succession.Outcome close = Succession.decide(claimants, new double[] {0.5, 0.5, 0.5}).orElseThrow();
		assertEquals(1, close.winner().id());
		assertEquals(2, close.rival().orElseThrow().id());
		court.dismiss(court.noble(2));
		assertTrue(Succession.decide(Succession.claimants(court, id -> false), new double[] {0.5, 0.5}).orElseThrow().rival().isEmpty());
		assertTrue(Succession.decide(List.of(), new double[0]).isEmpty());
	}

	@Test
	void goodRulersHaveLoyalNobles() {
		double happy = Intrigue.target(Title.BARON, Personality.PEACEFUL, GOOD);
		double angry = Intrigue.target(Title.BARON, Personality.PEACEFUL, BAD);
		assertTrue(happy > 55, "loyalty " + happy);
		assertTrue(angry < Intrigue.DISLOYAL, "loyalty " + angry);
		Climate related = new Climate(25, 2, 3, 25, true, false, 1);
		assertTrue(Intrigue.target(Title.BARON, Personality.PEACEFUL, related) > angry + 15, "family counts");
		assertTrue(Intrigue.target(Title.DUKE, Personality.AMBITIOUS, GOOD) > Intrigue.target(Title.KNIGHT, Personality.AMBITIOUS, GOOD) + 10, "so do titles");
	}

	@Test
	void presentsWearOff() {
		Noble noble = noble(1, Title.BARON, 30);
		double first = noble.gift(20);
		double second = noble.gift(20);
		assertTrue(first > 8 && second < first / 2, first + " then " + second);
		noble.promote();
		assertEquals(Title.COUNT, noble.title());
	}

	@Test
	void plotsNeedEnoughPeople() {
		List<Noble> calm = List.of(noble(1, Title.DUKE, 70), noble(2, Title.KNIGHT, 10));
		assertNull(Intrigue.ringleader(calm), "one knight is not a conspiracy");
		List<Noble> angry = List.of(noble(1, Title.DUKE, 20), noble(2, Title.KNIGHT, 70));
		assertEquals(1, Intrigue.ringleader(angry).id);
		double days = 1 / Intrigue.pace(1, 0);
		assertTrue(days >= 6, "a ruler should have time to notice: " + days);
		assertTrue(Intrigue.pace(1, 3) < Intrigue.pace(1, 0));
		assertTrue(Intrigue.exposure(0.5, 3) > Intrigue.exposure(0.5, 0));
		assertTrue(Intrigue.coup(0.9, 20, 20, false) > 0.6);
		assertTrue(Intrigue.coup(0.4, 90, 90, true) < 0.15);
	}

	@Test
	void theArmyStandsByAFairCrown() {
		assertFalse(Intrigue.mutinous(Intrigue.fidelity(60, 60, false), 200));
		assertTrue(Intrigue.mutinous(Intrigue.fidelity(20, 15, true), 60));
	}

	@Test
	void watchfulCrownsAreHardToSpyOn() {
		for (Mission mission : Mission.values()) {
			assertTrue(Intrigue.success(mission, 3, 20) < Intrigue.success(mission, 0, 0));
		}

		assertTrue(Intrigue.caught(3) > Intrigue.caught(0));
	}

	@Test
	void friendsGiveTheirDaughtersAndEnemiesDoNot() {
		assertTrue(Intrigue.consent(40, 55, 1, true, true, false, 0, Personality.PEACEFUL) > 0);
		assertTrue(Intrigue.consent(-40, 50, 1, true, true, false, 5, Personality.PEACEFUL) < 0);
		assertTrue(Intrigue.consent(5, 50, 1, true, false, false, 6, Personality.MERCANTILE) > Intrigue.consent(5, 50, 1, true, false, false, 0, Personality.MERCANTILE));
	}

	@Test
	void marriagesOutliveFallenHouses() {
		CourtBook book = new CourtBook();
		book.wed(1, Match.RULER, "Re", 2, 8, "Figlia", 0);
		book.wed(3, 9, "Figlio", 1, 12, "Cugina", 0);
		book.scatter(2);
		assertEquals("Figlia", book.match(1, Match.RULER).partner(1, Match.RULER), "a wife does not leave because her father has lost his throne");
		assertFalse(book.areRelated(1, 2));
		book.scatter(1);
		assertNull(book.match(1, Match.RULER), "a fallen ruler takes his marriage with him");
		assertEquals("Cugina", book.match(3, 9).partner(3, 9));
		assertFalse(book.areRelated(1, 3));
	}

	@Test
	void theBookRemembers() {
		CourtBook book = new CourtBook();
		book.open(1, new Court(Faith.SUN));
		book.open(2, new Court(Faith.TIDE));
		Court court = book.court(1);
		court.family().add(new Kin(book.takeId(), "Uno", "Casa", Personality.PEACEFUL, Kin.ADULT - 1, Kin.Tie.CHILD));
		int kin = court.family().getFirst().id;
		court.nobles().add(noble(book.takeId(), Title.BARON, 50));
		court.plot = new Plot(false, 7, "Tizio", 1, 0.5, true, false);
		court.setWatch(9);
		assertEquals(Court.MOST_WATCH, court.watch());
		Suit suit = book.court(1, kin, 2, Match.RULER, 10, 5);
		assertNotNull(book.suit(suit.id()));
		book.wed(1, kin, "Uno", 2, Match.RULER, "Altro", 3);
		assertTrue(book.suits().isEmpty(), "whoever is married does not answer proposals");
		assertTrue(book.areRelated(2, 1));
		assertEquals("Uno", book.match(2, Match.RULER).partner(2, Match.RULER));
		book.believe(5, Faith.MOON);
		assertFalse(book.preach(5, Faith.SUN, 0.6));
		book.send(1, 2, Mission.WATCH, "Ombra", 0);
		book.capture(Captive.Kind.CAPTAIN, "Capo", 2, 1, 0);
		book.learn(1, 2);
		int[] grown = {0};
		assertEquals(1, book.passDay((realm, noble) -> 80.0, (realm, child) -> grown[0]++).size(), "next door takes a day");
		assertEquals(1, grown[0]);
		CourtBook copy = CourtBook.CODEC.parse(JsonOps.INSTANCE, CourtBook.CODEC.encodeStart(JsonOps.INSTANCE, book).getOrThrow()).getOrThrow();
		assertEquals(CourtBook.CODEC.encodeStart(JsonOps.INSTANCE, book).getOrThrow(), CourtBook.CODEC.encodeStart(JsonOps.INSTANCE, copy).getOrThrow());
		assertTrue(copy.preach(5, Faith.SUN, 0.5));
		assertEquals(Faith.SUN, copy.faith(5));
		assertTrue(copy.knows(1, 2));
		assertEquals(1, copy.cells(1).size());
		copy.ascend(1, kin);
		assertNotNull(copy.match(1, Match.RULER), "the new ruler is still married");
		copy.forget(2);
		assertTrue(copy.matches().isEmpty() && copy.captives().isEmpty() && copy.court(2) == null);
	}
}
