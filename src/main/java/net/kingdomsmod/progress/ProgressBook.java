package net.kingdomsmod.progress;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jspecify.annotations.Nullable;

/** What realms know and what is going on in their towns. */
public final class ProgressBook {
	private static final Codec<Integer> KEY = Codec.STRING.xmap(Integer::valueOf, String::valueOf);

	public static final Codec<ProgressBook> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("next_id", 1).forGetter(book -> book.nextId),
			Research.CODEC.listOf().optionalFieldOf("research", List.of()).forGetter(book -> List.copyOf(book.research.values())),
			Happening.CODEC.listOf().optionalFieldOf("happenings", List.of()).forGetter(book -> List.copyOf(book.happenings)),
			Codec.unboundedMap(KEY, Codec.INT).optionalFieldOf("calm", Map.of()).forGetter(book -> Map.copyOf(book.calm)),
			Codec.unboundedMap(KEY, Codec.INT).optionalFieldOf("victories", Map.of()).forGetter(book -> Map.copyOf(book.victories))
	).apply(i, ProgressBook::new));

	private int nextId;
	private final Map<Integer, Research> research = new TreeMap<>();
	private final List<Happening> happenings;
	/** Days before anything else may happen in a town. */
	private final Map<Integer, Integer> calm;
	/** Wars every realm has won. */
	private final Map<Integer, Integer> victories;

	public ProgressBook() {
		this(1, List.of(), List.of(), Map.of(), Map.of());
	}

	private ProgressBook(int nextId, List<Research> research, List<Happening> happenings, Map<Integer, Integer> calm, Map<Integer, Integer> victories) {
		this.nextId = nextId;
		research.forEach(each -> this.research.put(each.realm, each));
		this.happenings = new ArrayList<>(happenings);
		this.calm = new TreeMap<>(calm);
		this.victories = new TreeMap<>(victories);
	}

	/** Null for a realm nobody has asked about yet. */
	public @Nullable Research research(int realm) {
		return research.get(realm);
	}

	/** Opens the book of a realm. */
	public Research open(int realm) {
		return research.computeIfAbsent(realm, Research::new);
	}

	public void tidy(Map<String, Technology> catalogue, java.util.Set<String> events) {
		research.values().forEach(each -> each.tidy(catalogue));
		happenings.removeIf(happening -> !events.contains(happening.event()));
	}

	public List<Happening> happenings() {
		return happenings;
	}

	public List<Happening> in(int town) {
		return happenings.stream().filter(happening -> happening.town() == town).toList();
	}

	public @Nullable Happening happening(int id) {
		return happenings.stream().filter(happening -> happening.id() == id).findFirst().orElse(null);
	}

	public boolean isCalm(int town) {
		return calm.containsKey(town);
	}

	public void calm(int town, int days) {
		calm.merge(town, days, Math::max);
	}

	public Happening begin(String event, int town, int days, double severity, int size) {
		Happening happening = new Happening(nextId++, event, town, days, severity, size);
		happenings.add(happening);
		return happening;
	}

	public void end(Happening happening) {
		happenings.removeIf(each -> each.id() == happening.id());
	}

	public int victories(int realm) {
		return victories.getOrDefault(realm, 0);
	}

	public void win(int realm) {
		victories.merge(realm, 1, Integer::sum);
	}

	/** @return what is over */
	public List<Happening> passDay() {
		calm.replaceAll((town, days) -> days - 1);
		calm.values().removeIf(days -> days <= 0);
		happenings.replaceAll(each -> new Happening(each.id(), each.event(), each.town(), each.days() - 1, each.severity(), each.size()));
		List<Happening> over = happenings.stream().filter(each -> each.days() <= 0).toList();
		happenings.removeAll(over);
		return over;
	}

	/** A realm is no more. What happens in its towns goes on. */
	public void forget(int realm) {
		research.remove(realm);
		victories.remove(realm);
	}
}
