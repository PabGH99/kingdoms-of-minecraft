package net.kingdomsmod.labour;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.rule.Resource;
import org.jspecify.annotations.Nullable;

/**
 * The working people of one settlement: who does what, how well, under which orders, and where. Pure
 * bookkeeping, the same for a town full of players and for one nobody has seen in months (GDD ch. 6, 7).
 */
public final class Workforce {
	private static final int PARTY_SIZE = 5;
	/** Blocks an expedition covers in a day. */
	private static final double PACE = 800;
	/** Days spent at the destination, and how much better the pickings are there. */
	private static final int FIELD_DAYS = 2;
	private static final double FAR_BOUNTY = 2;
	/** Units one person can carry home. */
	private static final double BURDEN = 40;
	/** Days in a trade before somebody may be asked to change again. */
	private static final int SETTLED = 4;
	private static final double CROWDED = 0.3;

	/** What the world around a settlement has to offer. Asked rarely: only when somebody needs to know. */
	public interface Surveyor {
		Area home(String trade, Trade.Source source);

		/** The nearest rich area not known yet, or null if there is none within reach. */
		@Nullable Area far(String trade, Trade.Source source, List<Area> known);
	}

	/**
	 * Circumstances of the day.
	 *
	 * @param eaters  mouths to feed, soldiers included
	 * @param mood    productivity of the people, 1 for ordinary
	 * @param leaning talent of the culture for a kind of goods
	 * @param support what buildings and building sites add to all this
	 */
	public record Conditions(int level, int people, int eaters, Map<Resource, Double> stock, ToDoubleFunction<Resource> capacity, double mood,
			Function<Resource, Double> leaning, Function<Resource, Double> price, Support support) {
		double has(Resource resource) {
			return stock.getOrDefault(resource, 0.0);
		}
	}

	/** Result of a day: what the workshops did, what came home from afar and what it costs the crown. */
	public record Outcome(Production.Day work, double wages, double funding, List<Party> returned, List<Party> departed) {
	}

	public static final Codec<Workforce> CODEC = RecordCodecBuilder.create(i -> i.group(
			Worker.CODEC.listOf().fieldOf("workers").forGetter(force -> force.workers),
			Codec.unboundedMap(Codec.STRING, Orders.CODEC).fieldOf("orders").forGetter(force -> force.orders),
			Codec.unboundedMap(Resource.CODEC, Codec.INT).fieldOf("goals").forGetter(force -> force.goals),
			Area.CODEC.listOf().fieldOf("areas").forGetter(force -> force.areas),
			Party.CODEC.listOf().fieldOf("parties").forGetter(force -> force.parties),
			Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("yesterday", Map.of()).forGetter(force -> force.yesterday),
			Codec.INT.fieldOf("next_id").forGetter(force -> force.nextId),
			Codec.INT.optionalFieldOf("moves", 0).forGetter(force -> force.moves)
	).apply(i, Workforce::new));

	private final List<Worker> workers;
	private final Map<String, Orders> orders;
	private final Map<Resource, Integer> goals;
	private final List<Area> areas;
	private final List<Party> parties;
	/** Units each trade brought in yesterday, for the ruler's books. */
	private final Map<String, Double> yesterday;
	private int nextId;
	/** People the ruler can still reassign on the spot today. */
	private int moves;
	/** Trades for which no rich area was found; not saved, so a restart looks again. */
	private final Set<String> barren = new HashSet<>();

	public Workforce() {
		this(List.of(), Map.of(), Map.of(), List.of(), List.of(), Map.of(), 1, 0);
	}

	private Workforce(List<Worker> workers, Map<String, Orders> orders, Map<Resource, Integer> goals, List<Area> areas, List<Party> parties,
			Map<String, Double> yesterday, int nextId, int moves) {
		this.workers = new ArrayList<>(workers);
		this.orders = new HashMap<>(orders);
		this.goals = new EnumMap<>(Resource.class);
		this.goals.putAll(goals);
		this.areas = new ArrayList<>(areas);
		this.parties = new ArrayList<>(parties);
		this.yesterday = new HashMap<>(yesterday);
		this.nextId = nextId;
		this.moves = moves;
	}

	// --- reading --------------------------------------------------------------------------------

	public List<Worker> workers() {
		return workers;
	}

	/** How many people may still change trade today on the orders of the ruler. */
	public int moves() {
		return moves;
	}

	public List<Party> parties() {
		return parties;
	}

	public @Nullable Worker worker(int id) {
		for (Worker worker : workers) {
			if (worker.id == id) {
				return worker;
			}
		}

		return null;
	}

	public @Nullable Worker withBody(UUID body) {
		for (Worker worker : workers) {
			if (body.equals(worker.body)) {
				return worker;
			}
		}

		return null;
	}

	public Orders orders(String trade) {
		return orders.getOrDefault(trade, Orders.NONE);
	}

	public int count(String trade) {
		return (int) workers.stream().filter(worker -> worker.trade.equals(trade)).count();
	}

	public List<Worker> atHome(String trade) {
		return workers.stream().filter(worker -> worker.trade.equals(trade) && !worker.isAway()).toList();
	}

	public double yesterday(String trade) {
		return yesterday.getOrDefault(trade, 0.0);
	}

	public @Nullable Area home(String trade) {
		return areas.stream().filter(area -> area.isHome() && area.trade.equals(trade)).findFirst().orElse(null);
	}

	/** Amount of a resource the settlement tries to keep, set by the ruler or sensible on its own. */
	public int goal(Resource resource, int people) {
		return goals.getOrDefault(resource, (int) Math.round(people * switch (resource) {
			case FOOD -> 10;
			case WOOD -> 4;
			case STONE -> 5;
			case IRON -> 1.5;
			case TOOLS -> 0.8;
		}));
	}

	public boolean hasOwnGoal(Resource resource) {
		return goals.containsKey(resource);
	}

	/** What the warehouse should hold today: the usual stock and whatever the building sites are waiting for. */
	private double goal(Resource resource, Conditions today) {
		return goal(resource, today.people) + today.support.needs().getOrDefault(resource, 0.0);
	}

	private Map<Resource, Double> goals(Conditions today) {
		Map<Resource, Double> result = new EnumMap<>(Resource.class);

		for (Resource resource : Resource.values()) {
			result.put(resource, goal(resource, today));
		}

		return result;
	}

	/** How many people a trade can employ usefully at home. */
	public int places(String id, Trade trade, Conditions today) {
		int extra = today.support.places().getOrDefault(id, 0);

		if (trade.source().isEmpty()) {
			return trade.places() + trade.placesPerLevel() * today.level + extra;
		}

		Area area = home(id);

		if (area == null || trade.totalYield() <= 0) {
			return 0;
		}

		// Nobody empties a forest in a day: what is left dictates how many can work it.
		double sustainable = area.left * 0.1 + area.full * trade.source().get().regrowth() * (1 + today.support.renewal());
		int places = (int) Math.round(Math.min(area.left / 2, sustainable) / trade.totalYield());
		return Math.min(places + extra, (int) (area.left / 2 / trade.totalYield()));
	}

	// --- orders ---------------------------------------------------------------------------------

	public void order(String trade, Orders wish) {
		if (wish.equals(Orders.NONE)) {
			orders.remove(trade);
		} else {
			orders.put(trade, wish);
		}
	}

	/** A negative amount gives the decision back to the people. */
	public void setGoal(Resource resource, int amount) {
		if (amount < 0) {
			goals.remove(resource);
		} else {
			goals.put(resource, amount);
		}
	}

	// --- people ---------------------------------------------------------------------------------

	/** First census of a settlement: people with years of work behind them already. */
	public void found(int size, Map<String, Trade> trades, Conditions today, Surveyor surveyor, Supplier<String> names, RandomGenerator random) {
		survey(trades, surveyor);
		enlist(size, names);
		reassign(trades, today, size, true, null);

		for (Worker worker : workers) {
			double practice = Math.pow(random.nextDouble(), 2) * 45;
			worker.tenure = SETTLED + random.nextInt(10);
			learn(worker, trades, practice, random);
		}

		moves = allowance();
	}

	private void enlist(int size, Supplier<String> names) {
		while (workers.size() < size) {
			workers.add(new Worker(nextId++, names.get()));
		}

		while (workers.size() > size) {
			Worker least = workers.stream().filter(worker -> !worker.isAway()).min(Comparator.comparingDouble(worker -> worker.skill(worker.trade).practice())).orElse(null);

			if (least == null) {
				return;
			}

			workers.remove(least);
		}
	}

	/** Somebody has died. The party he was in, if any, goes on without him. */
	public void bury(Worker worker) {
		workers.remove(worker);
	}

	private void learn(Worker worker, Map<String, Trade> trades, double days, RandomGenerator random) {
		Trade trade = trades.get(worker.trade);

		if (trade == null) {
			return;
		}

		Worker.Skill known = worker.skill(worker.trade);
		double practice = known.practice() + days;
		String specialty = known.specialty();

		if (specialty.isEmpty() && !trade.specialties().isEmpty() && Grade.of(practice).compareTo(Grade.SKILLED) >= 0) {
			specialty = trade.specialties().get(random.nextInt(trade.specialties().size())).id();
		}

		worker.skills.put(worker.trade, new Worker.Skill(practice, specialty));
	}

	private int allowance() {
		return Math.max(4, workers.size() / 2);
	}

	// --- staffing -------------------------------------------------------------------------------

	/** How many people each trade should have today. */
	public Map<String, Integer> targets(Map<String, Trade> trades, Conditions today) {
		double daysOfFood = today.has(Resource.FOOD) / Math.max(1, today.eaters);
		boolean famine = daysOfFood < 1.5;
		double caution = famine ? 1.35 : daysOfFood < 4 ? 1.3 : daysOfFood < 10 ? 1.1 : daysOfFood < 20 ? 0.95 : 0.7;
		List<Staffing.Post> posts = new ArrayList<>();

		trades.forEach((id, trade) -> {
			Orders wish = orders(id);
			int places = places(id, trade, today);
			double food = trade.yield(Resource.FOOD) * today.mood * today.leaning.apply(Resource.FOOD) * wish.boost() * (1 + today.support.output().getOrDefault(id, 0.0));
			// A trade without work nearby can still live off expeditions.
			int room = trade.source().isPresent() && !trade.feeds() && !barren.contains(id) ? Math.max(places, 2) : places;
			// The sites the ruler has authorised need builders, unless he has his own idea of how many.
			int jobs = Math.min(today.support.jobs().getOrDefault(id, 0), Math.max(1, workers.size() / 3));
			int wanted = wish.wanted() < 0 && jobs > 0 ? jobs : wish.wanted();
			double pull = today.support.pull().getOrDefault(id, 1.0);
			posts.add(new Staffing.Post(id, trade.share() * wish.priority().weight() * need(trade, today) * pull, wanted, wish.priority(), room, food));
		});

		return Staffing.targets(posts, workers.size(), today.eaters * caution, famine);
	}

	private double need(Trade trade, Conditions today) {
		double need = trade.produces().keySet().stream().filter(resource -> resource != Resource.FOOD).mapToDouble(resource -> need(resource, today)).max().orElse(1);

		for (Resource ingredient : trade.consumes().keySet()) {
			if (today.has(ingredient) < 2) {
				need *= 0.2;
			}
		}

		if (trade.coins() > 0) {
			boolean surplus = false;

			for (Resource resource : Resource.values()) {
				surplus |= today.has(resource) > goal(resource, today) * 1.2;
			}

			need *= surplus ? 1 : 0.3;
		}

		return need;
	}

	/** In steps, so that small changes in the warehouse do not send people from one trade to another. */
	private double need(Resource resource, Conditions today) {
		double ratio = today.has(resource) / Math.max(1, goal(resource, today));
		return today.has(resource) >= today.capacity.applyAsDouble(resource) * 0.98 ? 0.05 : ratio < 0.25 ? 2.2 : ratio < 0.6 ? 1.5 : ratio < 1 ? 1.1 : ratio < 1.6 ? 0.7 : 0.3;
	}

	/**
	 * Moves up to {@code budget} people toward the targets; those without a trade always find one.
	 *
	 * @param only trade to settle, leaving the others alone as far as possible, or null for all of them
	 */
	private int reassign(Map<String, Trade> trades, Conditions today, int budget, boolean urgent, @Nullable String only) {
		Map<String, Integer> targets = targets(trades, today);
		Map<String, Integer> gap = new HashMap<>();
		targets.forEach((trade, target) -> gap.put(trade, target - count(trade)));
		int moved = 0;

		while (true) {
			int wish = only == null ? 0 : gap.getOrDefault(only, 0);

			if (only != null && wish == 0) {
				return moved;
			}

			String to = gap.entrySet().stream().filter(entry -> entry.getValue() > 0 && (wish <= 0 || entry.getKey().equals(only)))
					.max(Comparator.<Map.Entry<String, Integer>>comparingDouble(entry -> entry.getValue() * orders(entry.getKey()).priority().weight()).thenComparing(Map.Entry::getKey))
					.map(Map.Entry::getKey).orElse(null);

			if (to == null) {
				return moved;
			}

			int allowed = budget - moved;
			Worker mover = workers.stream().filter(worker -> !worker.isAway() && (wish >= 0 || worker.trade.equals(only)))
					.filter(worker -> !trades.containsKey(worker.trade) || allowed > 0 && gap.getOrDefault(worker.trade, 0) < 0 && (urgent || worker.tenure >= SETTLED))
					.max(Comparator.comparingDouble(worker -> (trades.containsKey(worker.trade) ? 0 : 1000) + worker.skill(to).practice() - worker.skill(worker.trade).practice()))
					.orElse(null);

			if (mover == null) {
				return moved;
			}

			if (trades.containsKey(mover.trade)) {
				gap.merge(mover.trade, 1, Integer::sum);
				moved++;
			}

			mover.trade = to;
			mover.tenure = 0;
			gap.merge(to, -1, Integer::sum);
		}
	}

	/** Carries out fresh orders about a trade at once, as far as a day allows. */
	public void obey(String trade, Map<String, Trade> trades, Conditions today) {
		moves -= reassign(trades, today, moves, true, trade);
	}

	/** What each builder can do in a day, in days of an ordinary one. */
	public List<Double> builders(Map<String, Trade> trades, double mood) {
		return workers.stream().filter(worker -> !worker.isAway() && trades.containsKey(worker.trade) && trades.get(worker.trade).building() > 0)
				.map(worker -> ability(worker, trades.get(worker.trade)) * trades.get(worker.trade).building() * mood).toList();
	}

	// --- land -----------------------------------------------------------------------------------

	private void survey(Map<String, Trade> trades, Surveyor surveyor) {
		trades.forEach((id, trade) -> {
			if (trade.source().isPresent() && home(id) == null) {
				areas.add(surveyor.home(id, trade.source().get()));
			}
		});
	}

	// --- expeditions ----------------------------------------------------------------------------

	private double ability(Worker worker, Trade trade) {
		return worker.grade().output() * trade.specialty(worker.specialty()).map(Trade.Specialty::output).orElse(1.0) * orders(worker.trade).boost();
	}

	/** Sends people of a trade to the best area they know of, or finds them a new one. */
	public Optional<Party> send(String id, Trade trade, List<Worker> members, Conditions today, Surveyor surveyor) {
		if (trade.source().isEmpty() || members.isEmpty() || trade.totalYield() <= 0) {
			return Optional.empty();
		}

		double hoped = members.stream().mapToDouble(worker -> ability(worker, trade)).sum() * trade.totalYield() * FIELD_DAYS;
		Area area = areas.stream().filter(each -> !each.isHome() && each.trade.equals(id) && each.left >= hoped).min(Comparator.comparingInt(each -> each.distance)).orElse(null);

		if (area == null && !barren.contains(id)) {
			area = surveyor.far(id, trade.source().get(), areas.stream().filter(each -> each.trade.equals(id)).toList());

			if (area != null) {
				areas.add(area);
			}
		}

		if (area == null) {
			barren.add(id);
			return Optional.empty();
		}

		Map<Resource, Double> load = new EnumMap<>(Resource.class);
		double units = 0;

		for (Map.Entry<Resource, Double> good : trade.produces().entrySet()) {
			double amount = members.stream().mapToDouble(worker -> ability(worker, trade)).sum() * good.getValue() * today.mood * FIELD_DAYS * FAR_BOUNTY;
			load.put(good.getKey(), amount);
			units += amount;
		}

		double scale = Math.min(1, Math.min(area.left, members.size() * BURDEN) / Math.max(1, units));
		load.replaceAll((resource, amount) -> amount * scale);
		area.left = Math.max(0, area.left - units * scale);

		double travel = members.stream().mapToDouble(worker -> trade.specialty(worker.specialty()).map(Trade.Specialty::travel).orElse(1.0)).average().orElse(1);
		int days = Math.max(2, FIELD_DAYS - 1 + (int) Math.ceil(2 * area.distance * travel / PACE));
		Party party = new Party(nextId++, id, area.x, area.z, members.stream().map(worker -> worker.id).toList(), days, days, load);
		members.forEach(worker -> worker.party = party.id);
		parties.add(party);
		return Optional.of(party);
	}

	/** People an expedition ordered by the ruler would take along. */
	public List<Worker> candidates(String trade) {
		return atHome(trade).stream().sorted(Comparator.comparingDouble((Worker worker) -> worker.skill(trade).practice()).reversed()).limit(PARTY_SIZE - 1).toList();
	}

	private List<Party> welcomeBack() {
		List<Party> returned = new ArrayList<>();

		for (Party party : List.copyOf(parties)) {
			if (--party.daysLeft <= 0) {
				parties.remove(party);
				returned.add(party);
				party.members.stream().map(this::worker).filter(java.util.Objects::nonNull).forEach(worker -> worker.party = 0);
			}
		}

		return returned;
	}

	private List<Party> sendSpareHands(Map<String, Trade> trades, Conditions today, Surveyor surveyor) {
		List<Party> departed = new ArrayList<>();

		trades.forEach((id, trade) -> {
			if (trade.source().isEmpty()) {
				return;
			}

			int places = places(id, trade, today);
			List<Worker> home = atHome(id);
			int spare = home.size() - places;

			if (spare >= 2 || spare == 1 && places == 0) {
				send(id, trade, home.subList(home.size() - Math.min(spare, PARTY_SIZE), home.size()), today, surveyor).ifPresent(departed::add);
			}
		});

		return departed;
	}

	// --- a day ----------------------------------------------------------------------------------

	public Outcome passDay(int size, Map<String, Trade> trades, Conditions today, Surveyor surveyor, Supplier<String> names, RandomGenerator random) {
		// A trade may vanish with the data pack that defined it.
		workers.stream().filter(worker -> !trades.containsKey(worker.trade)).forEach(worker -> worker.trade = Worker.IDLE);
		survey(trades, surveyor);
		List<Party> returned = welcomeBack();
		enlist(size, names);
		boolean famine = today.has(Resource.FOOD) / Math.max(1, today.eaters) < 1.5;
		reassign(trades, today, famine ? Math.max(2, workers.size() / 3) : Math.max(1, workers.size() / 8), famine, null);
		List<Party> departed = sendSpareHands(trades, today, surveyor);

		List<Production.Crew> crews = new ArrayList<>();
		double wages = 0;
		double funding = 0;
		double shape = today.has(Resource.TOOLS) >= workers.size() * 0.03 ? 1 : 0.85;

		for (Map.Entry<String, Trade> entry : trades.entrySet()) {
			String id = entry.getKey();
			Trade trade = entry.getValue();
			List<Worker> home = atHome(id);
			int places = places(id, trade, today);
			double better = 1 + today.support.output().getOrDefault(id, 0.0);
			double power = 0;
			double appetite = 0;

			for (int k = 0; k < home.size(); k++) {
				Worker worker = home.get(k);
				double able = worker.grade().output() * orders(id).boost() * shape * (k < places ? 1 : CROWDED);
				Optional<Trade.Specialty> specialty = trade.specialty(worker.specialty());
				power += able * better * specialty.map(Trade.Specialty::output).orElse(1.0);
				appetite += able * specialty.map(Trade.Specialty::consumption).orElse(1.0);
			}

			Area area = home(id);
			crews.add(new Production.Crew(id, trade, power, appetite, trade.source().isPresent() ? area == null ? 0 : area.left * 0.5 : Double.POSITIVE_INFINITY));

			for (Worker worker : workers) {
				if (worker.trade.equals(id)) {
					wages += trade.wage() * worker.grade().pay();
					funding += orders(id).funding() * 0.15;
				}
			}
		}

		Map<Resource, Double> keep = new EnumMap<>(Resource.class);
		goals.forEach((resource, amount) -> keep.put(resource, (double) amount));
		today.support.needs().forEach((resource, amount) -> keep.merge(resource, amount, Double::sum));
		Production.Day work = Production.day(crews, today.stock, keep, goals(today), today.capacity, today.mood, today.leaning::apply, workers.size() * 0.03,
				today.price::apply);
		yesterday.clear();
		yesterday.putAll(work.taken());

		for (Party party : returned) {
			party.load.forEach((resource, amount) -> work.produced().merge(resource, amount, Double::sum));
		}

		for (Area area : areas) {
			if (area.isHome()) {
				area.left = Math.max(0, area.left - work.taken().getOrDefault(area.trade, 0.0));
			}

			Trade trade = trades.get(area.trade);

			if (trade != null && trade.source().isPresent()) {
				area.grow(trade.source().get().regrowth() * (1 + today.support.renewal()));
			}
		}

		for (Worker worker : workers) {
			worker.tenure++;
			learn(worker, trades, (worker.isAway() ? 1.5 : work.busy().getOrDefault(worker.trade, 0.0) > 0.1 ? 1 : 0.25) * (1 + today.support.learning()), random);
		}

		moves = allowance();
		return new Outcome(work, wages, funding, returned, departed);
	}
}
