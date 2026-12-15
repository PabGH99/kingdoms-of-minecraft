package net.kingdomsmod.court;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jspecify.annotations.Nullable;

/** Families, marriages, spies and prisoners of the whole world. */
public final class CourtBook {
	/** Days a spy's report is worth something. */
	private static final int NEWS = 10;

	/** What one realm has learnt about another. */
	private record News(int realm, int about, int days) {
		static final Codec<News> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("realm").forGetter(News::realm),
				Codec.INT.fieldOf("about").forGetter(News::about),
				Codec.INT.fieldOf("days").forGetter(News::days)
		).apply(i, News::new));
	}

	private static <T> Codec<Map<Integer, T>> byNumber(Codec<T> codec) {
		return Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), codec);
	}

	public static final Codec<CourtBook> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("next_id", 1).forGetter(book -> book.nextId),
			byNumber(Court.CODEC).optionalFieldOf("courts", Map.of()).forGetter(book -> Map.copyOf(book.courts)),
			byNumber(Faith.CODEC).optionalFieldOf("faiths", Map.of()).forGetter(book -> Map.copyOf(book.faiths)),
			byNumber(Codec.DOUBLE).optionalFieldOf("conversions", Map.of()).forGetter(book -> Map.copyOf(book.conversions)),
			Match.CODEC.listOf().optionalFieldOf("matches", List.of()).forGetter(book -> List.copyOf(book.matches)),
			Suit.CODEC.listOf().optionalFieldOf("suits", List.of()).forGetter(book -> List.copyOf(book.suits)),
			Errand.CODEC.listOf().optionalFieldOf("errands", List.of()).forGetter(book -> List.copyOf(book.errands)),
			Captive.CODEC.listOf().optionalFieldOf("captives", List.of()).forGetter(book -> List.copyOf(book.captives)),
			News.CODEC.listOf().optionalFieldOf("news", List.of()).forGetter(book -> List.copyOf(book.news))
	).apply(i, CourtBook::new));

	private int nextId;
	private final Map<Integer, Court> courts;
	private final Map<Integer, Faith> faiths;
	private final Map<Integer, Double> conversions;
	private final List<Match> matches;
	private final List<Suit> suits;
	private final List<Errand> errands;
	private final List<Captive> captives;
	private final List<News> news;

	public CourtBook() {
		this(1, Map.of(), Map.of(), Map.of(), List.of(), List.of(), List.of(), List.of(), List.of());
	}

	private CourtBook(int nextId, Map<Integer, Court> courts, Map<Integer, Faith> faiths, Map<Integer, Double> conversions, List<Match> matches, List<Suit> suits, List<Errand> errands, List<Captive> captives,
			List<News> news) {
		this.nextId = nextId;
		this.courts = new TreeMap<>(courts);
		this.faiths = new TreeMap<>(faiths);
		this.conversions = new TreeMap<>(conversions);
		this.matches = new ArrayList<>(matches);
		this.suits = new ArrayList<>(suits);
		this.errands = new ArrayList<>(errands);
		this.captives = new ArrayList<>(captives);
		this.news = new ArrayList<>(news);
	}

	public int takeId() {
		return nextId++;
	}

	public @Nullable Court court(int realm) {
		return courts.get(realm);
	}

	public void open(int realm, Court court) {
		courts.put(realm, court);
	}

	// --- faith ----------------------------------------------------------------------------------

	public @Nullable Faith faith(int town) {
		return faiths.get(town);
	}

	public void believe(int town, Faith faith) {
		faiths.put(town, faith);
		conversions.remove(town);
	}

	/** From 0 to 1, how far a town is from praying like its ruler. */
	public double conversion(int town) {
		return conversions.getOrDefault(town, 0.0);
	}

	/** Preachers at work. @return whether the town has come over today */
	public boolean preach(int town, Faith faith, double amount) {
		if (faiths.get(town) == faith) {
			conversions.remove(town);
			return false;
		}

		double now = conversions.merge(town, amount, Double::sum);

		if (now >= 1) {
			believe(town, faith);
			return true;
		}

		return false;
	}

	// --- weddings -------------------------------------------------------------------------------

	public List<Match> matches() {
		return matches;
	}

	public @Nullable Match match(int realm, int kin) {
		return matches.stream().filter(match -> match.has(realm, kin)).findFirst().orElse(null);
	}

	/** Whether a noble has married into the ruling house. */
	public boolean isRelated(int realm, int noble) {
		return matches.stream().anyMatch(match -> !match.isForeign() && match.realm() == realm && match.otherKin() == noble);
	}

	public boolean areRelated(int a, int b) {
		return matches.stream().anyMatch(match -> match.binds(a, b));
	}

	public Match wed(int realm, int kin, String name, int otherRealm, int otherKin, String otherName, int day) {
		Match match = new Match(takeId(), realm, kin, name, otherRealm, otherKin, otherName, day);
		matches.add(match);
		suits.removeIf(suit -> match.has(suit.from(), suit.kin()) || match.has(suit.to(), suit.otherKin()));
		return match;
	}

	/** Death parts them. */
	public void part(int realm, int kin) {
		matches.removeIf(match -> match.has(realm, kin));
		suits.removeIf(suit -> suit.from() == realm && suit.kin() == kin || suit.to() == realm && suit.otherKin() == kin);
	}

	public void partNoble(int realm, int noble) {
		matches.removeIf(match -> !match.isForeign() && match.realm() == realm && match.otherKin() == noble);
	}

	/** Somebody of the house has become the ruler, and brings husband or wife along. */
	public void ascend(int realm, int kin) {
		part(realm, Match.RULER);
		matches.replaceAll(match -> match.renumber(realm, kin, Match.RULER));
		suits.removeIf(suit -> suit.from() == realm && suit.kin() == kin || suit.to() == realm && suit.otherKin() == kin);
	}

	/** Another house: whatever the old one had promised is void. Those who have married abroad stay where they are, but no longer speak for anybody. */
	public void scatter(int realm) {
		Court court = courts.get(realm);
		part(realm, Match.RULER);
		matches.removeIf(match -> !match.isForeign() && match.realm() == realm);
		matches.replaceAll(match -> match.without(realm));
		suits.removeIf(suit -> suit.from() == realm || suit.to() == realm);

		if (court != null) {
			court.scatter();
		}
	}

	public List<Suit> suits() {
		return suits;
	}

	public @Nullable Suit suit(int id) {
		return suits.stream().filter(suit -> suit.id() == id).findFirst().orElse(null);
	}

	public Suit court(int from, int kin, int to, int otherKin, double dowry, int days) {
		suits.removeIf(suit -> suit.from() == from && suit.to() == to && suit.kin() == kin);
		Suit suit = new Suit(takeId(), from, kin, to, otherKin, dowry, days);
		suits.add(suit);
		return suit;
	}

	// --- spies ----------------------------------------------------------------------------------

	public List<Errand> errands() {
		return errands;
	}

	public Errand send(int from, int to, Mission mission, String name, double distance) {
		Errand errand = new Errand(takeId(), from, to, mission, name, Errand.days(distance));
		errands.add(errand);
		return errand;
	}

	public void learn(int realm, int about) {
		news.removeIf(each -> each.realm == realm && each.about == about);
		news.add(new News(realm, about, NEWS));
	}

	public boolean knows(int realm, int about) {
		return news.stream().anyMatch(each -> each.realm == realm && each.about == about);
	}

	// --- prisoners ------------------------------------------------------------------------------

	public List<Captive> captives() {
		return captives;
	}

	public @Nullable Captive captive(int id) {
		return captives.stream().filter(captive -> captive.id() == id).findFirst().orElse(null);
	}

	/** Those a realm holds. */
	public List<Captive> cells(int holder) {
		return captives.stream().filter(captive -> captive.holder() == holder).toList();
	}

	public Captive capture(Captive.Kind kind, String name, int from, int holder, int person) {
		Captive captive = new Captive(takeId(), kind, name, from, holder, person, 0, 0);
		captives.add(captive);
		return captive;
	}

	public void release(Captive captive) {
		captives.removeIf(each -> each.id() == captive.id());
	}

	public void ask(Captive captive, double coins) {
		captives.replaceAll(each -> each.id() == captive.id() ? each.ask(coins) : each);
	}

	public boolean isCaptive(Captive.Kind kind, int from, int person) {
		return captives.stream().anyMatch(captive -> captive.kind() == kind && captive.from() == from && captive.person() == person);
	}

	// --- time -----------------------------------------------------------------------------------

	/**
	 * @param target   where the loyalty of a noble is heading
	 * @param grown    told about every child that has grown up
	 * @return spies who have got where they were sent
	 */
	public List<Errand> passDay(BiFunction<Integer, Noble, Double> target, java.util.function.BiConsumer<Integer, Kin> grown) {
		courts.forEach((realm, court) -> court.passDay(noble -> target.apply(realm, noble)).forEach(kin -> grown.accept(realm, kin)));
		suits.replaceAll(Suit::passDay);
		suits.removeIf(suit -> suit.days() <= 0);
		captives.replaceAll(Captive::passDay);
		news.replaceAll(each -> new News(each.realm, each.about, each.days - 1));
		news.removeIf(each -> each.days <= 0);
		errands.replaceAll(Errand::passDay);
		List<Errand> due = errands.stream().filter(errand -> errand.days() <= 0).toList();
		errands.removeAll(due);
		return due;
	}

	/** A realm is no more. Its prisoners walk free, and nobody asks for its own any longer. */
	public void forget(int realm) {
		scatter(realm);
		courts.remove(realm);
		errands.removeIf(errand -> errand.from() == realm || errand.to() == realm);
		captives.removeIf(captive -> captive.holder() == realm || captive.from() == realm);
		news.removeIf(each -> each.realm == realm || each.about == realm);
	}
}
