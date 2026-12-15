package net.kingdomsmod.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.kingdomsmod.build.Blueprint;
import net.kingdomsmod.build.Effects;
import net.kingdomsmod.rule.Aim;
import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.rule.Resource;
import org.junit.jupiter.api.Test;

/** Knowledge, wonders and events, on the very data files the mod ships. */
class ProgressTest {
	private static final Map<String, Technology> TECHNOLOGIES = load("technology", Technology.CODEC.codec());
	private static final Map<String, Event> EVENTS = load("event", Event.CODEC.codec());
	private static final Map<String, Blueprint> BUILDINGS = load("building", Blueprint.CODEC.codec());
	private static final String WRITING = "kingdoms:writing";
	private static final String PHILOSOPHY = "kingdoms:philosophy";

	private static <T> Map<String, T> load(String folder, Codec<T> codec) {
		Map<String, T> result = new TreeMap<>();

		try (Stream<Path> files = Files.list(Path.of("src/main/resources/data/kingdoms/kingdoms/" + folder))) {
			for (Path file : files.toList()) {
				JsonElement json = JsonParser.parseString(Files.readString(file));
				result.put("kingdoms:" + file.getFileName().toString().replace(".json", ""), codec.parse(JsonOps.INSTANCE, json).getOrThrow());
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		return result;
	}

	private static Research study(String... known) {
		Research research = new Research(1);

		for (String id : known) {
			research.learn(TECHNOLOGIES, id);
		}

		return research;
	}

	// --- the data files -------------------------------------------------------------------------

	@Test
	void everythingCanBeLearntInSomeOrder() {
		Set<String> known = new HashSet<>();
		boolean further = true;

		while (further) {
			further = false;

			for (Map.Entry<String, Technology> entry : TECHNOLOGIES.entrySet()) {
				assertTrue(TECHNOLOGIES.keySet().containsAll(entry.getValue().requires()), entry.getKey());
				further |= known.containsAll(entry.getValue().requires()) && known.add(entry.getKey());
			}
		}

		assertEquals(TECHNOLOGIES.keySet(), known);
	}

	@Test
	void buildingsAskForThingsThatCanBeLearnt() {
		assertEquals(6, BUILDINGS.values().stream().filter(Blueprint::wonder).count());

		BUILDINGS.forEach((id, blueprint) -> {
			assertTrue(blueprint.technology().isEmpty() || TECHNOLOGIES.containsKey(blueprint.technology()), id);

			if (blueprint.wonder()) {
				assertFalse(blueprint.technology().isEmpty() && !blueprint.triumph(), id + " is too easy");
				assertTrue(blueprint.stage(1).coins() >= 100, id + " is too cheap");
			}
		});
	}

	@Test
	void eventsAreEasedByThingsThatExist() {
		EVENTS.forEach((id, event) -> event.eased().forEach(each -> assertTrue(TECHNOLOGIES.containsKey(each) || BUILDINGS.containsKey(each), id + ": " + each)));
		assertTrue(EVENTS.values().stream().anyMatch(Event::good));
		assertTrue(EVENTS.values().stream().anyMatch(event -> !event.good()));
	}

	// --- research -------------------------------------------------------------------------------

	@Test
	void studyTakesCoinsOnceAndTimeAfterThat() {
		Research research = study();
		Technology writing = TECHNOLOGIES.get(WRITING);
		assertEquals(Research.Hurdle.COINS, research.hurdle(WRITING, writing, 0));
		assertEquals(-1, research.begin(WRITING, writing, 0));
		assertEquals(writing.coins(), research.begin(WRITING, writing, 1000));
		assertEquals(Research.Hurdle.CURRENT, research.hurdle(WRITING, writing, 1000));
		assertTrue(research.study(writing.cost() / 2, writing.cost()).isEmpty());

		// Something else first; the half read books stay on the desk.
		String other = "kingdoms:crop_rotation";
		assertTrue(research.begin(other, TECHNOLOGIES.get(other), 1000) > 0);
		assertEquals(0, research.begin(WRITING, writing, 0));
		assertEquals(WRITING, research.study(writing.cost() / 2, writing.cost()).orElseThrow());
		assertTrue(research.knows(WRITING));
		assertEquals("", research.current());
		assertTrue(research.study(1000, 1).isEmpty(), "nobody learns what nobody has chosen");
	}

	@Test
	void oneThingLeadsToAnother() {
		Research research = study();
		assertEquals(Research.Hurdle.REQUIRES, research.hurdle(PHILOSOPHY, TECHNOLOGIES.get(PHILOSOPHY), 1000));
		research.learn(TECHNOLOGIES, PHILOSOPHY);
		assertTrue(research.knows(WRITING), "nobody is a philosopher without letters");
		assertEquals(Research.Hurdle.KNOWN, research.hurdle(WRITING, TECHNOLOGIES.get(WRITING), 1000));
	}

	@Test
	void friendsTeachAndBigTownsKnowMore() {
		Technology writing = TECHNOLOGIES.get(WRITING);
		assertTrue(Research.cost(writing, 1) < writing.cost());
		assertEquals(Research.cost(writing, 3), Research.cost(writing, 30), 1e-6, "friends only help so much");
		Research village = study();
		Research city = study();
		village.inherit(TECHNOLOGIES, 0);
		city.inherit(TECHNOLOGIES, 4);
		assertTrue(city.known().size() > village.known().size());
		assertTrue(city.known().size() < TECHNOLOGIES.size(), "something has to be left");
		assertTrue(Research.insight(60, 0.5, 1) > Research.insight(20, 0, 1));
	}

	/** A single town of average size should not need a whole winter for its first step, nor be done in a week with everything. */
	@Test
	void thePaceIsBearable() {
		double daily = Research.insight(30, 0.25, 1);
		double cheapest = TECHNOLOGIES.values().stream().mapToDouble(Technology::cost).min().orElseThrow();
		double all = TECHNOLOGIES.values().stream().mapToDouble(Technology::cost).sum();
		assertTrue(cheapest / daily < 10, "first step: " + cheapest / daily);
		assertTrue(all / daily > 60, "everything: " + all / daily);
	}

	@Test
	void kingsStudyWhatTheyLike() {
		int war = 0;
		int peace = 0;

		for (int i = 0; i < 200; i++) {
			Random random = new Random(i);
			war += TECHNOLOGIES.get(study(WRITING).choose(TECHNOLOGIES, Personality.MILITARIST, Aim.values()[0], 1000, random)).branch() == Branch.WAR ? 1 : 0;
			peace += TECHNOLOGIES.get(study(WRITING).choose(TECHNOLOGIES, Personality.PEACEFUL, Aim.values()[0], 1000, random)).branch() == Branch.WAR ? 1 : 0;
		}

		assertTrue(war > peace, war + " against " + peace);
		assertEquals(null, study().choose(TECHNOLOGIES, Personality.PEACEFUL, Aim.values()[0], 0, new Random(1)), "no coins, no books");
	}

	// --- events ---------------------------------------------------------------------------------

	@Test
	void preparedTownsSufferLess() {
		Event famine = EVENTS.get("kingdoms:famine");
		double bare = famine.severity(id -> false);
		double ready = famine.severity(id -> true);
		assertEquals(1, bare);
		assertTrue(ready < 0.5 && ready >= 0.25);
		assertTrue(famine.chance(2, 40, 60, 5, id -> true) < famine.chance(2, 40, 60, 5, id -> false));
		Effects mild = famine.effects().scaled(ready);
		assertTrue(mild.comfort() > famine.effects().comfort());
	}

	@Test
	void eventsFitTheTown() {
		Event newcomers = EVENTS.get("kingdoms:immigration");
		assertEquals(0, newcomers.chance(2, 40, 20, 5, id -> false), "nobody moves to an unhappy town");
		assertEquals(0, newcomers.chance(2, 40, 80, 0, id -> false), "nor to a full one");
		assertNotEquals(0, newcomers.chance(2, 40, 80, 5, id -> false));
		assertEquals(0, EVENTS.get("kingdoms:epidemic").chance(0, 8, 60, 5, id -> false), "a handful of people has no epidemics");
	}

	@Test
	void helpCostsMoreInLargeTowns() {
		Event.Remedy remedy = EVENTS.get("kingdoms:epidemic").remedy().orElseThrow();
		assertTrue(remedy.at(3).coins() > remedy.at(0).coins());
		assertFalse(remedy.at(0).isAffordable(1000, Map.of()));
		assertTrue(remedy.at(0).isAffordable(1000, Map.of(Resource.FOOD, 1000.0)));
	}

	@Test
	void badTimesNeverStopEverything() {
		Effects all = Effects.NONE;

		for (int i = 0; i < 4; i++) {
			for (Event event : EVENTS.values()) {
				all = all.plus(event.good() ? Effects.NONE : event.effects());
			}
		}

		assertTrue(all.bounded().output().values().stream().allMatch(value -> value > -1));
		assertTrue(all.bounded().trade() > -1 && all.bounded().taxes() > -1 && all.bounded().learning() >= 0);
	}

	// --- the book -------------------------------------------------------------------------------

	@Test
	void theBookKeepsWhatIsGoingOn() {
		ProgressBook book = new ProgressBook();
		Happening famine = book.begin("kingdoms:famine", 7, 2, 1, 0);
		Happening raid = book.begin("kingdoms:raiders", 8, 1, 1, 5);
		book.calm(7, 3);
		book.open(1).learn(TECHNOLOGIES, WRITING);
		book.win(1);
		assertNotEquals(famine.id(), raid.id());

		ProgressBook copy = ProgressBook.CODEC.parse(JsonOps.INSTANCE, ProgressBook.CODEC.encodeStart(JsonOps.INSTANCE, book).getOrThrow()).getOrThrow();
		assertTrue(copy.research(1).knows(WRITING));
		assertEquals(1, copy.victories(1));
		assertEquals(List.of(raid.id()), copy.passDay().stream().map(Happening::id).toList());
		assertEquals(1, copy.in(7).size());
		assertTrue(copy.isCalm(7));
		assertEquals(1, copy.passDay().size());
		copy.passDay();
		assertFalse(copy.isCalm(7));
		assertTrue(copy.happenings().isEmpty());
		copy.forget(1);
		assertEquals(0, copy.victories(1));
	}
}
