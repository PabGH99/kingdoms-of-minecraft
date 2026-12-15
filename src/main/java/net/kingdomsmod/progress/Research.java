package net.kingdomsmod.progress;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.rule.Aim;
import net.kingdomsmod.rule.Personality;
import org.jspecify.annotations.Nullable;

/** What the people of a realm know, and what its scholars are working on. */
public final class Research {
	/** Knowledge one person comes by in a day, and what a library's worth of learning adds to it. */
	private static final double PER_PERSON = 0.14;
	private static final double PER_LEARNING = 6;
	/** Off the cost for every friend who knows it already, and the most friends can do. */
	private static final double FRIEND = 0.15;
	private static final double FRIENDS = 0.45;

	public enum Hurdle {
		NONE,
		KNOWN,
		/** Something else has to be learnt first. */
		REQUIRES,
		COINS,
		CURRENT;

		public String translationKey() {
			return "gui.kingdoms.progress.hurdle." + name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	static final Codec<Research> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("realm").forGetter(research -> research.realm),
			Codec.STRING.listOf().optionalFieldOf("known", List.of()).forGetter(research -> List.copyOf(research.known)),
			Codec.STRING.optionalFieldOf("current", "").forGetter(research -> research.current),
			Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("begun", Map.of()).forGetter(research -> Map.copyOf(research.begun))
	).apply(i, Research::new));

	public final int realm;
	private final Set<String> known;
	/** Empty when the scholars have nothing to do. */
	private String current;
	/** Knowledge gathered for everything that has been paid for and is not finished. */
	private final Map<String, Double> begun;

	Research(int realm) {
		this(realm, List.of(), "", Map.of());
	}

	private Research(int realm, List<String> known, String current, Map<String, Double> begun) {
		this.realm = realm;
		this.known = new LinkedHashSet<>(known);
		this.current = current;
		this.begun = new HashMap<>(begun);
	}

	// --- reading --------------------------------------------------------------------------------

	public Set<String> known() {
		return known;
	}

	/** Nothing to know counts as known. */
	public boolean knows(String technology) {
		return technology.isEmpty() || known.contains(technology);
	}

	public String current() {
		return current;
	}

	public boolean isBegun(String technology) {
		return begun.containsKey(technology);
	}

	public double progress(String technology) {
		return begun.getOrDefault(technology, 0.0);
	}

	/** Knowledge a town adds in a day. @param zeal how well its people work, 1 for as usual */
	public static double insight(int population, double learning, double zeal) {
		return (population * PER_PERSON + learning * PER_LEARNING) * zeal;
	}

	/** What something costs those who can ask friends about it. */
	public static double cost(Technology technology, int friends) {
		return technology.cost() * (1 - Math.min(FRIENDS, friends * FRIEND));
	}

	public Hurdle hurdle(String id, Technology technology, double treasury) {
		return known.contains(id) ? Hurdle.KNOWN
				: !known.containsAll(technology.requires()) ? Hurdle.REQUIRES
				: id.equals(current) ? Hurdle.CURRENT
				: !isBegun(id) && treasury + 1e-6 < technology.coins() ? Hurdle.COINS : Hurdle.NONE;
	}

	// --- changing -------------------------------------------------------------------------------

	/** Everything people in towns of this size have always known, with whatever it takes. */
	public void inherit(Map<String, Technology> catalogue, int level) {
		catalogue.forEach((id, technology) -> {
			if (technology.common() <= level) {
				learn(catalogue, id);
			}
		});
	}

	/** Learns something out of the blue, with all that goes before it. */
	public void learn(Map<String, Technology> catalogue, String id) {
		Technology technology = catalogue.get(id);

		if (technology != null && known.add(id)) {
			begun.remove(id);
			current = current.equals(id) ? "" : current;
			technology.requires().forEach(each -> learn(catalogue, each));
		}
	}

	/**
	 * Sets the scholars to work on something the ruler has chosen. What they leave half done is not lost.
	 *
	 * @return coins to take from the treasury, or -1 if it cannot be done
	 */
	public double begin(String id, Technology technology, double treasury) {
		if (hurdle(id, technology, treasury) != Hurdle.NONE) {
			return -1;
		}

		double price = isBegun(id) ? 0 : technology.coins();
		begun.putIfAbsent(id, 0.0);
		current = id;
		return price;
	}

	/**
	 * A day of study.
	 *
	 * @param cost what the current subject costs this realm, see {@link #cost}
	 * @return what has been understood, if anything
	 */
	public Optional<String> study(double insight, double cost) {
		if (current.isEmpty()) {
			return Optional.empty();
		}

		if (begun.merge(current, insight, Double::sum) + 1e-6 < cost) {
			return Optional.empty();
		}

		String done = current;
		known.add(done);
		begun.remove(done);
		current = "";
		return Optional.of(done);
	}

	/** Drops whatever is no longer in any data pack from the desk of the scholars. */
	void tidy(Map<String, Technology> catalogue) {
		begun.keySet().retainAll(catalogue.keySet());
		current = catalogue.containsKey(current) ? current : "";
	}

	/** What a villager king would have them look into: cheap things first, and what he has a liking for. */
	public @Nullable String choose(Map<String, Technology> catalogue, Personality personality, Aim aim, double treasury, java.util.random.RandomGenerator random) {
		record Wish(String id, double worth) {
		}

		List<Wish> wishes = new ArrayList<>();
		catalogue.forEach((id, technology) -> {
			if (hurdle(id, technology, treasury) == Hurdle.NONE) {
				wishes.add(new Wish(id, technology.branch().appeal(personality, aim) * (0.7 + random.nextDouble() * 0.6) / Math.sqrt(Math.max(1, technology.cost() - progress(id)))));
			}
		});
		return wishes.stream().max(Comparator.comparingDouble(Wish::worth)).map(Wish::id).orElse(null);
	}
}
