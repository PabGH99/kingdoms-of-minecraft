package net.kingdomsmod.army;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.rule.Resource;
import org.jspecify.annotations.Nullable;

/**
 * Everybody under arms in one settlement: who they are, what they have learnt, which companies they
 * form and which bands are paid to help (GDD ch. 11). Pure bookkeeping, like the workforce: entities
 * only show what is written here.
 */
public final class Army {
	/** Quota that means "as many as there is room for". */
	public static final int AS_MANY = -1;
	public static final int SQUAD_SIZE = 10;
	/** Fewer than this do not make a company. */
	public static final int SQUAD_LEAST = 2;
	/** Extra companies a general can keep track of. */
	private static final int GENERAL_SQUADS = 2;
	/** Part of a general's character that reaches every company, not only his own. */
	private static final double GENERAL_SHARE = 0.5;

	private static final double DRILL_GAIN = 0.35;
	private static final double PATROL_GAIN = 0.6;
	private static final double FIELD_GAIN = 0.4;

	/**
	 * The town around the army.
	 *
	 * @param places     soldiers it can keep, bands not included
	 * @param stables    horses it can keep
	 * @param training   how good its barracks and training grounds are, 0 without any
	 * @param provisions days of food a company can carry
	 * @param thrift     how much longer the food lasts for people used to the road
	 * @param learning   how much faster everybody gets better, whatever the barracks are like
	 */
	public record Conditions(int level, int places, int stables, double training, double provisions, boolean capital, double thrift, double learning) {
		public Conditions(int level, int places, int stables, double training, double provisions, boolean capital) {
			this(level, places, stables, training, provisions, capital, 0, 0);
		}
	}

	/** What happened during a day. */
	public record Day(List<Soldier> trained, List<Contract> over, List<Contract> broken, List<Squad> starving) {
	}

	public static final Codec<Army> CODEC = RecordCodecBuilder.create(i -> i.group(
			Soldier.CODEC.listOf().optionalFieldOf("soldiers", List.of()).forGetter(army -> List.copyOf(army.soldiers.values())),
			Squad.CODEC.listOf().optionalFieldOf("squads", List.of()).forGetter(army -> army.squads),
			Contract.CODEC.listOf().optionalFieldOf("contracts", List.of()).forGetter(army -> army.contracts),
			Codec.INT.optionalFieldOf("next_id", 1).forGetter(army -> army.nextId),
			Codec.INT.optionalFieldOf("quota", AS_MANY).forGetter(army -> army.quota),
			Codec.INT.optionalFieldOf("general", 0).forGetter(army -> army.general),
			Codec.INT.optionalFieldOf("last_season", Integer.MIN_VALUE).forGetter(army -> army.lastSeason),
			Codec.INT.optionalFieldOf("founders", 0).forGetter(army -> army.founders)
	).apply(i, Army::new));

	private final Map<Integer, Soldier> soldiers = new LinkedHashMap<>();
	private final List<Squad> squads;
	private final List<Contract> contracts;
	private int nextId;
	private int quota;
	private int general;
	/** Season of the last band that was hired. */
	private int lastSeason;
	/** People known to serve who have not been given a name yet. */
	private int founders;

	/** @param founders soldiers the settlement has had since before anybody kept books */
	public Army(int founders) {
		this(List.of(), List.of(), List.of(), 1, AS_MANY, 0, Integer.MIN_VALUE, founders);
	}

	private Army(List<Soldier> soldiers, List<Squad> squads, List<Contract> contracts, int nextId, int quota, int general, int lastSeason, int founders) {
		soldiers.forEach(soldier -> this.soldiers.put(soldier.id, soldier));
		this.squads = new ArrayList<>(squads);
		this.contracts = new ArrayList<>(contracts);
		this.nextId = nextId;
		this.quota = quota;
		this.general = general;
		this.lastSeason = lastSeason;
		this.founders = founders;
	}

	// --- reading --------------------------------------------------------------------------------

	public int size() {
		return soldiers.size() + founders;
	}

	/** The realm's own people, without hired bands. */
	public int regulars() {
		return founders + (int) soldiers.values().stream().filter(soldier -> !soldier.isHired()).count();
	}

	public Collection<Soldier> soldiers() {
		return soldiers.values();
	}

	public @Nullable Soldier soldier(int id) {
		return soldiers.get(id);
	}

	public List<Squad> squads() {
		return squads;
	}

	public @Nullable Squad squad(int id) {
		return squads.stream().filter(squad -> squad.id == id).findFirst().orElse(null);
	}

	public List<Contract> contracts() {
		return contracts;
	}

	public @Nullable Contract contract(int id) {
		return contracts.stream().filter(contract -> contract.id == id).findFirst().orElse(null);
	}

	public List<Soldier> members(Squad squad) {
		return soldiers.values().stream().filter(soldier -> soldier.squad == squad.id).toList();
	}

	public int count(String unit) {
		return (int) soldiers.values().stream().filter(soldier -> soldier.unit.equals(unit)).count();
	}

	/** People of a kind, those learning to become one included. */
	private int countWithCourses(String unit) {
		return (int) soldiers.values().stream().filter(soldier -> (soldier.course == null ? soldier.unit : soldier.course.unit()).equals(unit)).count();
	}

	public int learning(String unit) {
		return (int) soldiers.values().stream().filter(soldier -> soldier.course != null && soldier.course.unit().equals(unit)).count();
	}

	public boolean isHome(Soldier soldier) {
		Squad squad = soldier.squad == 0 ? null : squad(soldier.squad);
		return squad == null || !squad.away;
	}

	/** Those who eat from the warehouse of the settlement. Whoever is out on patrol is back for supper. */
	public int mouths() {
		return founders + (int) soldiers.values().stream().filter(soldier -> soldier.squad == 0 || eatsHome(squad(soldier.squad))).count();
	}

	private static boolean eatsHome(@Nullable Squad squad) {
		return squad == null || !squad.away || squad.order == Squad.Order.PATROL;
	}

	public int horses(Map<String, Unit> units) {
		return (int) soldiers.values().stream().map(soldier -> units.get(soldier.course == null ? soldier.unit : soldier.course.unit())).filter(unit -> unit != null && unit.mounted()).count();
	}

	public int quota() {
		return quota;
	}

	public void setQuota(int quota) {
		this.quota = Math.max(AS_MANY, quota);
	}

	/** Soldiers the settlement is to have. */
	public int wanted(Conditions town) {
		return quota < 0 ? town.places : Math.min(quota, town.places);
	}

	public @Nullable Soldier general() {
		return soldiers.get(general);
	}

	/** Whoever has people to answer for earns more, and stands out. */
	public boolean isCaptain(Soldier soldier) {
		Squad squad = soldier.squad == 0 ? null : squad(soldier.squad);
		return squad != null && squad.captain == soldier.id;
	}

	/** Daily pay of the realm's own people, 1 being that of an ordinary soldier. Bands are paid apart. */
	public double wages(Map<String, Unit> units) {
		return founders + soldiers.values().stream().filter(soldier -> !soldier.isHired())
				.mapToDouble(soldier -> units.containsKey(soldier.unit) ? units.get(soldier.unit).wage() * soldier.experience().pay() * (soldier.id == general ? 2 : isCaptain(soldier) ? 1.5 : 1) : 1).sum();
	}

	/** Coins a day due to all bands. */
	public double bandPay() {
		return contracts.stream().mapToDouble(this::daily).sum();
	}

	public double daily(Contract contract) {
		return contract.pay * soldiers.values().stream().filter(soldier -> soldier.contract == contract.id).count();
	}

	/** Something a commander's character adds, his captain's first and the general's after. */
	public double influence(Soldier soldier, java.util.function.ToDoubleFunction<Temper> trait) {
		Squad squad = soldier.squad == 0 ? null : squad(soldier.squad);
		Soldier captain = squad == null ? null : soldiers.get(squad.captain);
		Soldier leader = general();
		return (captain == null ? 0 : trait.applyAsDouble(captain.temper)) + (leader == null || leader == captain ? 0 : trait.applyAsDouble(leader.temper) * GENERAL_SHARE);
	}

	// --- people ---------------------------------------------------------------------------------

	/** Gives names to the soldiers a settlement starts with, or had before armies were kept track of. */
	public boolean settle(Map<String, Unit> units, int level, int guards, RandomGenerator random, Supplier<String> names) {
		if (founders == 0 || entry(units).isEmpty()) {
			return false;
		}

		String entry = entry(units).get();
		String archer = byRole(units, Role.ARCHER, level).orElse(entry);
		String guard = byRole(units, Role.GUARD, level).orElse(entry);
		String veteran = byRole(units, Role.INFANTRY, level).orElse(entry);
		int total = founders;
		founders = 0;

		for (int i = 0; i < total; i++) {
			String unit = i < guards ? guard : i % 3 == 2 ? archer : level >= 2 && i % 2 == 0 ? veteran : entry;
			add(unit, names.get(), random, random.nextDouble() * (6 + level * 5) + (unit.equals(guard) && !guard.equals(entry) ? 12 : 0));
		}

		return true;
	}

	public static Optional<String> entry(Map<String, Unit> units) {
		return units.entrySet().stream().filter(entry -> entry.getValue().isEntry()).map(Map.Entry::getKey).findFirst();
	}

	private static Optional<String> byRole(Map<String, Unit> units, Role role, int level) {
		return units.entrySet().stream().filter(entry -> !entry.getValue().hired() && !entry.getValue().isEntry() && !entry.getValue().mounted() && entry.getValue().role() == role
				&& entry.getValue().minLevel() <= level).map(Map.Entry::getKey).findFirst();
	}

	private Soldier add(String unit, String name, RandomGenerator random, double points) {
		return add(unit, name, random, points, 0);
	}

	private Soldier add(String unit, String name, RandomGenerator random, double points, int contract) {
		Soldier soldier = new Soldier(nextId++, name, unit, Temper.random(random), points, contract);
		soldiers.put(soldier.id, soldier);
		return soldier;
	}

	public Optional<Soldier> enlist(Map<String, Unit> units, String name, RandomGenerator random) {
		return entry(units).map(unit -> add(unit, name, random, 0));
	}

	/** Sends the least experienced of those without a company home. */
	public Optional<Soldier> discharge() {
		Optional<Soldier> chosen = soldiers.values().stream().filter(soldier -> soldier.squad == 0 && !soldier.isHired()).min(Comparator.comparingDouble(soldier -> soldier.points));
		chosen.ifPresent(soldier -> remove(soldier.id));
		return chosen;
	}

	/** Somebody is gone for good, whatever the reason. Others step up. */
	public void remove(int id) {
		Soldier soldier = soldiers.remove(id);

		if (soldier == null) {
			return;
		}

		if (general == id) {
			general = 0;
		}

		Squad squad = soldier.squad == 0 ? null : squad(soldier.squad);

		if (squad != null) {
			tidy(squad);
		}

		contracts.removeIf(contract -> soldiers.values().stream().noneMatch(each -> each.contract == contract.id));
	}

	private void tidy(Squad squad) {
		List<Soldier> members = members(squad);

		if (members.isEmpty()) {
			squads.remove(squad);
		} else if (members.stream().noneMatch(member -> member.id == squad.captain)) {
			squad.captain = byMerit(members).getFirst().id;

			// A general without a company of his own is nobody's general.
			if (soldiers.get(general) != null && !isCaptain(soldiers.get(general))) {
				general = 0;
			}
		}
	}

	private static List<Soldier> byMerit(List<Soldier> people) {
		return people.stream().sorted(Comparator.comparingDouble((Soldier soldier) -> -soldier.points).thenComparingInt(soldier -> soldier.id)).toList();
	}

	// --- training -------------------------------------------------------------------------------

	public Hurdle hurdle(String id, Map<String, Unit> units, Conditions town, double treasury, Map<Resource, Double> stock) {
		Unit unit = units.get(id);

		if (unit == null || unit.hired() || unit.isEntry() || town.level < unit.minLevel()) {
			return Hurdle.LEVEL;
		}

		if (unit.capital() && !town.capital) {
			return Hurdle.CAPITAL;
		}

		if (town.training + 1e-9 < unit.drill()) {
			return Hurdle.DRILL;
		}

		if (unit.limit() > 0 && countWithCourses(id) >= unit.limit()) {
			return Hurdle.LIMIT;
		}

		if (unit.mounted() && horses(units) >= town.stables) {
			return Hurdle.STABLES;
		}

		if (candidate(unit).isEmpty()) {
			return Hurdle.PEOPLE;
		}

		if (treasury + 1e-6 < unit.coins()) {
			return Hurdle.COINS;
		}

		return unit.kit().entrySet().stream().allMatch(entry -> stock.getOrDefault(entry.getKey(), 0.0) + 1e-6 >= entry.getValue()) ? Hurdle.NONE : Hurdle.MATERIALS;
	}

	/** Those without a company first, then whoever knows most: it is not lost. */
	private Optional<Soldier> candidate(Unit unit) {
		return soldiers.values().stream().filter(soldier -> soldier.course == null && !soldier.isHired() && unit.from().contains(soldier.unit) && isHome(soldier))
				.min(Comparator.<Soldier>comparingInt(soldier -> soldier.squad == 0 ? 0 : 1).thenComparingDouble(soldier -> -soldier.points));
	}

	/** Sends somebody to learn. Goods are taken here; the caller pays {@link Unit#coins}. */
	public Optional<Soldier> train(String id, Map<String, Unit> units, Conditions town, double treasury, Map<Resource, Double> stock) {
		if (hurdle(id, units, town, treasury, stock) != Hurdle.NONE) {
			return Optional.empty();
		}

		Unit unit = units.get(id);
		Soldier soldier = candidate(unit).orElseThrow();
		unit.kit().forEach((resource, amount) -> stock.merge(resource, -amount, Double::sum));
		soldier.course = new Soldier.Course(id, unit.days());
		return Optional.of(soldier);
	}

	/** The kind of soldier a balanced army is most short of, among those that could be trained here. */
	public Optional<String> mostWanted(Map<String, Unit> units, Conditions town) {
		return units.entrySet().stream().filter(entry -> {
			Unit unit = entry.getValue();
			return !unit.hired() && !unit.isEntry() && unit.share() > 0 && unit.minLevel() <= town.level && unit.drill() <= town.training + 1e-9 && (!unit.capital() || town.capital)
					&& (unit.limit() == 0 || countWithCourses(entry.getKey()) < unit.limit()) && (!unit.mounted() || horses(units) < town.stables);
		}).min(Comparator.comparingDouble(entry -> (countWithCourses(entry.getKey()) + 0.5) / entry.getValue().share())).map(Map.Entry::getKey);
	}

	// --- companies ------------------------------------------------------------------------------

	public int squadLimit(int level) {
		return 1 + (level + 1) / 2 + (general == 0 ? 0 : GENERAL_SQUADS);
	}

	/** Companies of the realm's own people. Bands stay together by themselves. */
	public int ownSquads() {
		return (int) squads.stream().filter(squad -> squad.contract == 0).count();
	}

	private List<Soldier> free(Map<String, Unit> units) {
		return byMerit(soldiers.values().stream().filter(soldier -> soldier.squad == 0 && !soldier.isHired()).toList());
	}

	public boolean canForm(int level, Map<String, Unit> units) {
		return ownSquads() < squadLimit(level) && free(units).stream().filter(soldier -> !isGuard(soldier, units)).count() >= SQUAD_LEAST;
	}

	private static boolean isGuard(Soldier soldier, Map<String, Unit> units) {
		Unit unit = units.get(soldier.unit);
		return unit != null && unit.role() == Role.GUARD;
	}

	/** Puts a company together from those who have none: a few of each kind, the best of them in command. */
	public Optional<Squad> form(int level, Map<String, Unit> units, int size) {
		if (!canForm(level, units)) {
			return Optional.empty();
		}

		Squad squad = new Squad(nextId++, 0);
		squads.add(squad);
		List<Soldier> left = new ArrayList<>(free(units).stream().filter(soldier -> !isGuard(soldier, units)).toList());
		Role[] turns = {Role.INFANTRY, Role.INFANTRY, Role.ARCHER, Role.CAVALRY};

		for (int turn = 0; turn < size * turns.length && !left.isEmpty() && members(squad).size() < size; turn++) {
			Role role = turns[turn % turns.length];
			left.stream().filter(soldier -> units.containsKey(soldier.unit) && units.get(soldier.unit).role() == role).findFirst().ifPresent(soldier -> {
				soldier.squad = squad.id;
				left.remove(soldier);
			});
		}

		tidy(squad);
		return Optional.of(squad);
	}

	/** Moves somebody of a kind into a company. Only at home: nobody runs after a marching column. */
	public boolean join(Squad squad, String unit) {
		if (squad.away || squad.contract != 0 || members(squad).size() >= SQUAD_SIZE) {
			return false;
		}

		Optional<Soldier> chosen = byMerit(soldiers.values().stream().filter(soldier -> soldier.squad == 0 && !soldier.isHired() && soldier.unit.equals(unit)).toList()).stream().findFirst();
		chosen.ifPresent(soldier -> {
			soldier.squad = squad.id;
			tidy(squad);
		});
		return chosen.isPresent();
	}

	/** Sends somebody of a kind back to the garrison, the captain last of all. */
	public boolean leave(Squad squad, String unit) {
		if (squad.away || squad.contract != 0) {
			return false;
		}

		Optional<Soldier> chosen = byMerit(members(squad)).reversed().stream().filter(soldier -> soldier.unit.equals(unit)).min(Comparator.comparing(soldier -> soldier.id == squad.captain));
		chosen.ifPresent(soldier -> {
			soldier.squad = 0;
			tidy(squad);
		});
		return chosen.isPresent();
	}

	public boolean disband(Squad squad) {
		if (squad.away || squad.contract != 0) {
			return false;
		}

		members(squad).forEach(soldier -> {
			soldier.squad = 0;

			if (soldier.id == general) {
				general = 0;
			}
		});
		return squads.remove(squad);
	}

	/** Hands the command to the next best, and back to the best after the last. */
	public void changeCaptain(Squad squad) {
		List<Soldier> members = byMerit(members(squad));
		int now = members.stream().map(soldier -> soldier.id).toList().indexOf(squad.captain);

		if (!members.isEmpty()) {
			squad.captain = members.get((now + 1) % members.size()).id;

			if (general != 0 && !isCaptain(soldiers.get(general))) {
				general = 0;
			}
		}
	}

	/** Captains good enough to lead the whole army. */
	private List<Soldier> generals() {
		return byMerit(soldiers.values().stream().filter(soldier -> !soldier.isHired() && isCaptain(soldier) && soldier.points >= Experience.SEASONED.points()).toList());
	}

	public boolean canAppoint() {
		return generals().size() > (general == 0 ? 0 : 1);
	}

	/** Appoints a general, or the next one in line. */
	public Optional<Soldier> appointGeneral() {
		List<Soldier> ready = generals();

		if (ready.isEmpty()) {
			return Optional.empty();
		}

		int now = ready.stream().map(soldier -> soldier.id).toList().indexOf(general);
		general = ready.get((now + 1) % ready.size()).id;
		return Optional.of(ready.get((now + 1) % ready.size()));
	}

	// --- bands ----------------------------------------------------------------------------------

	/** Whether the band on offer is still there. */
	public boolean isOpen(Offer offer) {
		return offer.season() != lastSeason;
	}

	/** One band at a time is plenty for most towns. */
	public int bandLimit(int level) {
		return level >= 3 ? 2 : 1;
	}

	/** Signs a contract. The caller pays {@link Offer#advance}. */
	public Squad hire(Offer offer, RandomGenerator random, Supplier<String> names) {
		Contract contract = new Contract(nextId++, offer);
		contracts.add(contract);
		lastSeason = offer.season();
		Squad squad = new Squad(nextId++, contract.id);
		squads.add(squad);

		for (int i = 0; i < offer.people(); i++) {
			add(offer.unit(), names.get(), random, 12 + random.nextDouble() * 36, contract.id).squad = squad.id;
		}

		tidy(squad);
		return squad;
	}

	public void renew(Contract contract) {
		contract.renew();
	}

	/** Lets a band go. Returns the people who leave, whose bodies are the caller's to deal with. */
	public List<Soldier> dismiss(Contract contract) {
		List<Soldier> people = soldiers.values().stream().filter(soldier -> soldier.contract == contract.id).toList();
		people.forEach(soldier -> remove(soldier.id));
		contracts.remove(contract);
		return people;
	}

	// --- time goes by ---------------------------------------------------------------------------

	/**
	 * Pays the bands, one after the other, with what is left in the treasury.
	 *
	 * @return coins spent
	 */
	public double payBands(double treasury) {
		double spent = 0;

		for (Contract contract : contracts) {
			double due = daily(contract);
			boolean paid = treasury - spent + 1e-6 >= due;
			contract.serve(paid);
			spent += paid ? due : 0;
		}

		return spent;
	}

	/**
	 * A day of drill, patrols and marches.
	 *
	 * @param paid    whether the realm's own people got their wages; nobody drills for nothing
	 * @param resting companies that spend the night where there is food for them
	 */
	public Day passDay(Map<String, Unit> units, Conditions town, boolean paid, java.util.function.Predicate<Squad> resting) {
		List<Soldier> trained = new ArrayList<>();
		List<Squad> starving = new ArrayList<>();

		for (Soldier soldier : soldiers.values()) {
			Squad squad = soldier.squad == 0 ? null : squad(soldier.squad);
			double drill = 1 + town.training + town.learning + influence(soldier, Temper::drill);

			if (soldier.course != null && isHome(soldier)) {
				soldier.course = new Soldier.Course(soldier.course.unit(), soldier.course.daysLeft() - drill);

				if (soldier.course.daysLeft() <= 1e-6) {
					soldier.unit = soldier.course.unit();
					soldier.course = null;
					soldier.points += 3;
					trained.add(soldier);
				}
			}

			if (paid || soldier.isHired()) {
				soldier.points += squad == null || !squad.away ? DRILL_GAIN * drill : (squad.order == Squad.Order.PATROL ? PATROL_GAIN : FIELD_GAIN) * (1 + town.learning);
			}
		}

		for (Squad squad : squads) {
			if (!eatsHome(squad) && !resting.test(squad)) {
				Soldier captain = soldiers.get(squad.captain);
				squad.eat(town.thrift + (captain == null ? 0 : captain.temper.thrift()));

				if (squad.hungry > 0) {
					starving.add(squad);
				}
			}
		}

		List<Contract> broken = contracts.stream().filter(Contract::isBroken).toList();
		List<Contract> over = contracts.stream().filter(contract -> !contract.isBroken() && contract.daysLeft <= 0).toList();
		return new Day(trained, over, broken, starving);
	}

	/** How many inhabitants feel safer thanks to the rounds outside. */
	public double order() {
		return soldiers.values().stream().filter(soldier -> soldier.squad != 0 && squad(soldier.squad) != null && squad(soldier.squad).order == Squad.Order.PATROL).count() * 4;
	}

	/** Blocks a second a company covers; the slowest sets the pace. */
	public double pace(Squad squad, Map<String, Unit> units) {
		List<Soldier> members = members(squad);
		double slowest = members.stream().map(soldier -> units.get(soldier.unit)).filter(unit -> unit != null).mapToDouble(Unit::pace).min().orElse(1);
		return 4.5 * slowest * (1 + (members.isEmpty() ? 0 : influence(members.getFirst(), Temper::pace))) * (squad.isHungry() ? 0.75 : 1);
	}
}
