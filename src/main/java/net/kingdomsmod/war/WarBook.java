package net.kingdomsmod.war;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jspecify.annotations.Nullable;

/**
 * Every war there is, what has been taken in them and how tired of it people are (GDD ch. 13). Like the
 * ledger of treaties it knows realms and settlements only by number.
 */
public final class WarBook {
	/** Days after a peace in which neither may attack the other. */
	public static final int TRUCE = 12;

	private record Truce(int one, int other, int until) {
		static final Codec<Truce> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("one").forGetter(Truce::one),
				Codec.INT.fieldOf("other").forGetter(Truce::other),
				Codec.INT.fieldOf("until").forGetter(Truce::until)
		).apply(i, Truce::new));

		boolean isBetween(int a, int b) {
			return one == a && other == b || one == b && other == a;
		}
	}

	public static final Codec<WarBook> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("next_id", 1).forGetter(book -> book.nextId),
			War.CODEC.listOf().optionalFieldOf("wars", List.of()).forGetter(book -> List.copyOf(book.wars)),
			Occupation.CODEC.listOf().optionalFieldOf("occupations", List.of()).forGetter(book -> List.copyOf(book.occupations.values())),
			Siege.CODEC.listOf().optionalFieldOf("sieges", List.of()).forGetter(book -> List.copyOf(book.sieges.values())),
			Grievance.CODEC.listOf().optionalFieldOf("grievances", List.of()).forGetter(book -> List.copyOf(book.grievances)),
			Truce.CODEC.listOf().optionalFieldOf("truces", List.of()).forGetter(book -> List.copyOf(book.truces)),
			Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Codec.DOUBLE).optionalFieldOf("weariness", Map.of()).forGetter(book -> Map.copyOf(book.weariness))
	).apply(i, WarBook::new));

	private int nextId;
	private final List<War> wars;
	private final Map<Integer, Occupation> occupations = new TreeMap<>();
	private final Map<Integer, Siege> sieges = new TreeMap<>();
	private final List<Grievance> grievances;
	private final List<Truce> truces;
	private final Map<Integer, Double> weariness;

	public WarBook() {
		this(1, List.of(), List.of(), List.of(), List.of(), List.of(), Map.of());
	}

	private WarBook(int nextId, List<War> wars, List<Occupation> occupations, List<Siege> sieges, List<Grievance> grievances, List<Truce> truces, Map<Integer, Double> weariness) {
		this.nextId = nextId;
		this.wars = new ArrayList<>(wars);
		occupations.forEach(occupation -> this.occupations.put(occupation.settlement(), occupation));
		sieges.forEach(siege -> this.sieges.put(siege.settlement, siege));
		this.grievances = new ArrayList<>(grievances);
		this.truces = new ArrayList<>(truces);
		this.weariness = new TreeMap<>(weariness);
	}

	// --- who fights whom ------------------------------------------------------------------------

	public List<War> wars() {
		return wars;
	}

	public @Nullable War war(int id) {
		return wars.stream().filter(war -> war.id == id).findFirst().orElse(null);
	}

	/** The war in which two realms are on opposite sides; the one that is about them, if there are several. */
	public @Nullable War between(int a, int b) {
		War found = null;

		for (War war : wars) {
			if (war.opposes(a, b) && (found == null || war.isPrincipal(a) && war.isPrincipal(b))) {
				found = war;
			}
		}

		return found;
	}

	public boolean areAtWar(int a, int b) {
		return a != b && wars.stream().anyMatch(war -> war.opposes(a, b));
	}

	/** Whether two realms fight side by side. Whoever is also their enemy elsewhere is an enemy first. */
	public boolean areComrades(int a, int b) {
		return a != b && wars.stream().anyMatch(war -> war.unites(a, b)) && !areAtWar(a, b);
	}

	public List<War> of(int realm) {
		return wars.stream().filter(war -> war.side(realm) != 0).toList();
	}

	public boolean isAtWar(int realm) {
		return wars.stream().anyMatch(war -> war.side(realm) != 0);
	}

	public Set<Integer> enemies(int realm) {
		Set<Integer> enemies = new HashSet<>();
		of(realm).forEach(war -> enemies.addAll(war.people(-war.side(realm))));
		return enemies;
	}

	// --- beginning and end ----------------------------------------------------------------------

	/**
	 * Why a realm could attack another, best reason first. Reasons that depend on the map are for the caller to add.
	 */
	public List<Cause> causes(int realm, int other, int day) {
		return grievances.stream().filter(each -> each.victim() == realm && each.culprit() == other && each.until() >= day).map(Grievance::cause).distinct()
				.sorted((a, b) -> Double.compare(b.right(), a.right())).toList();
	}

	public void resent(int victim, int culprit, Cause cause, int until) {
		if (victim != culprit) {
			grievances.removeIf(each -> each.victim() == victim && each.culprit() == culprit && each.cause() == cause);
			grievances.add(new Grievance(victim, culprit, cause, until));
		}
	}

	/** Last day of the truce between two realms, or a day long gone. */
	public int truce(int a, int b) {
		return truces.stream().filter(truce -> truce.isBetween(a, b)).mapToInt(Truce::until).max().orElse(Integer.MIN_VALUE);
	}

	public boolean hasTruce(int a, int b, int day) {
		return truce(a, b) >= day;
	}

	public boolean mayDeclare(int a, int b, int day) {
		return a != b && !areAtWar(a, b) && !areComrades(a, b) && !hasTruce(a, b, day);
	}

	/**
	 * Opens a war. It is how often they come, not how they end, that makes people tired of them.
	 *
	 * @param firstPower soldiers the one who declares it has, to tell heavy losses from light ones
	 */
	public War declare(Cause cause, int first, int second, int goal, int day, double firstPower, double secondPower) {
		War war = new War(nextId++, cause, first, second, goal, day, firstPower, secondPower);
		wars.add(war);
		grievances.removeIf(each -> each.victim() == first && each.culprit() == second);
		tire(first, 14 - 6 * cause.right());
		tire(second, 4);
		return war;
	}

	public void join(War war, int realm, int side) {
		war.join(realm, side);
		tire(realm, 5);
	}

	/** A war is over. What was occupied goes back to its owner, unless the peace has already given it away. */
	public void end(War war, int day) {
		wars.remove(war);
		occupations.values().removeIf(occupation -> occupation.war() == war.id);

		for (int one : war.people(1)) {
			for (int other : war.people(-1)) {
				truces.removeIf(truce -> truce.isBetween(one, other));
				truces.add(new Truce(one, other, day + TRUCE));
			}
		}
	}

	// --- towns ----------------------------------------------------------------------------------

	public Iterable<Occupation> occupations() {
		return List.copyOf(occupations.values());
	}

	public @Nullable Occupation occupation(int settlement) {
		return occupations.get(settlement);
	}

	public void occupy(int settlement, int holder, War war, int day) {
		occupations.put(settlement, new Occupation(settlement, holder, war.id, day));
		sieges.remove(settlement);
	}

	/** The settlement is nobody's prey any more. */
	public void release(int settlement) {
		occupations.remove(settlement);
		sieges.remove(settlement);
	}

	public @Nullable Siege siege(int settlement) {
		return sieges.get(settlement);
	}

	public Siege besiege(int settlement) {
		return sieges.computeIfAbsent(settlement, Siege::new);
	}

	// --- moods ----------------------------------------------------------------------------------

	/** How sick of war people are, 0 to 100. */
	public double weariness(int realm) {
		return weariness.getOrDefault(realm, 0.0);
	}

	/** Another war weighs more on those who have not got over the last one. */
	public void tire(int realm, double amount) {
		weariness.put(realm, Math.clamp(weariness(realm) + amount * (1 + weariness(realm) / 40), 0, 100));
	}

	/** @param threatened whether somebody is still at a settlement's gates, so that nothing can be repaired */
	public void passDay(int day, java.util.function.IntPredicate threatened) {
		grievances.removeIf(each -> each.until() < day);
		truces.removeIf(truce -> truce.until() < day);
		sieges.values().removeIf(siege -> !threatened.test(siege.settlement) && siege.mend());
		wars.forEach(War::passDay);
		weariness.replaceAll((realm, value) -> Math.clamp(value + (isAtWar(realm) ? 0.5 : -0.8), 0, 100));
		weariness.values().removeIf(value -> value <= 0);
	}

	/** Makes everything that waits for a day a day closer, for when time is skipped without touching the calendar. */
	public void hurry() {
		grievances.replaceAll(each -> new Grievance(each.victim(), each.culprit(), each.cause(), each.until() - 1));
		truces.replaceAll(truce -> new Truce(truce.one, truce.other, truce.until - 1));
		wars.forEach(war -> {
			war.started--;

			if (war.proposal != null) {
				war.proposal = new War.Proposal(war.proposal.by(), war.proposal.terms(), war.proposal.expires() - 1);
			}
		});
	}

	/**
	 * A realm is no more. The wars that were about it are over, with nobody left to make peace with.
	 *
	 * @return those wars
	 */
	public List<War> forget(int realm) {
		List<War> over = wars.stream().filter(war -> war.isPrincipal(realm)).toList();
		over.forEach(war -> {
			wars.remove(war);
			occupations.values().removeIf(occupation -> occupation.war() == war.id);
		});
		wars.forEach(war -> war.leave(realm));
		occupations.values().removeIf(occupation -> occupation.holder() == realm);
		grievances.removeIf(each -> each.victim() == realm || each.culprit() == realm);
		truces.removeIf(truce -> truce.one == realm || truce.other == realm);
		weariness.remove(realm);
		return over;
	}
}
