package net.kingdomsmod.land;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.rule.Affairs;
import org.jspecify.annotations.Nullable;

/** What has to be remembered about the land: outposts, places people have their eyes on, and what each crown is up to. */
public final class LandBook {
	/** Days before people dare to bring up a place again. */
	private static final int SILENCE = 12;

	/**
	 * A place people would like to settle.
	 *
	 * @param age days since they brought it up
	 */
	public record Plan(int id, int town, int x, int z, Survey.Reason reason, Optional<Riches> riches, int age) {
		static final Codec<Plan> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(Plan::id),
				Codec.INT.fieldOf("town").forGetter(Plan::town),
				Codec.INT.fieldOf("x").forGetter(Plan::x),
				Codec.INT.fieldOf("z").forGetter(Plan::z),
				Codec.STRING.xmap(name -> name.equals("border") ? Survey.Reason.BORDER : Survey.Reason.RICHES, reason -> reason.name().toLowerCase(java.util.Locale.ROOT)).fieldOf("reason").forGetter(Plan::reason),
				Riches.CODEC.optionalFieldOf("riches").forGetter(Plan::riches),
				Codec.INT.optionalFieldOf("age", 0).forGetter(Plan::age)
		).apply(i, Plan::new));
	}

	private record Refusal(int town, int x, int z, int days) {
		static final Codec<Refusal> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("town").forGetter(Refusal::town),
				Codec.INT.fieldOf("x").forGetter(Refusal::x),
				Codec.INT.fieldOf("z").forGetter(Refusal::z),
				Codec.INT.fieldOf("days").forGetter(Refusal::days)
		).apply(i, Refusal::new));
	}

	public static final Codec<LandBook> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("next_id", 1).forGetter(book -> book.nextId),
			Outpost.CODEC.listOf().optionalFieldOf("outposts", List.of()).forGetter(book -> List.copyOf(book.outposts)),
			Plan.CODEC.listOf().optionalFieldOf("plans", List.of()).forGetter(book -> List.copyOf(book.plans)),
			Refusal.CODEC.listOf().optionalFieldOf("refusals", List.of()).forGetter(book -> List.copyOf(book.refusals)),
			Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Affairs.CODEC).optionalFieldOf("affairs", Map.of()).forGetter(book -> Map.copyOf(book.affairs)),
			Codec.INT.optionalFieldOf("hegemon", 0).forGetter(book -> book.hegemon),
			Deposit.CODEC.listOf().optionalFieldOf("finds", List.of()).forGetter(book -> List.copyOf(book.finds))
	).apply(i, LandBook::new));

	private int nextId;
	private final List<Outpost> outposts;
	private final List<Plan> plans;
	private final List<Refusal> refusals;
	private final Map<Integer, Affairs> affairs;
	/** The realm nobody can ignore, or 0. */
	public int hegemon;
	/** Riches nobody knew of when the world began. */
	private final List<Deposit> finds;

	public LandBook() {
		this(1, List.of(), List.of(), List.of(), Map.of(), 0, List.of());
	}

	private LandBook(int nextId, List<Outpost> outposts, List<Plan> plans, List<Refusal> refusals, Map<Integer, Affairs> affairs, int hegemon, List<Deposit> finds) {
		this.nextId = nextId;
		this.outposts = new ArrayList<>(outposts);
		this.plans = new ArrayList<>(plans);
		this.refusals = new ArrayList<>(refusals);
		this.affairs = new TreeMap<>(affairs);
		this.hegemon = hegemon;
		this.finds = new ArrayList<>(finds);
	}

	// --- outposts -------------------------------------------------------------------------------

	public List<Outpost> outposts() {
		return outposts;
	}

	public @Nullable Outpost outpost(int id) {
		return outposts.stream().filter(post -> post.id == id).findFirst().orElse(null);
	}

	public List<Outpost> outpostsOf(int town) {
		return outposts.stream().filter(post -> post.town == town).toList();
	}

	public Outpost found(String name, int town, int x, int z, @Nullable Riches riches) {
		Outpost post = new Outpost(nextId++, name, town, x, z, riches);
		outposts.add(post);
		plans.removeIf(plan -> Math.hypot(plan.x - x, plan.z - z) < Survey.FROM_OUTPOST);
		return post;
	}

	public void abandon(Outpost post) {
		outposts.remove(post);
	}

	/** Deposits that have been discovered since. The others follow from the seed. */
	public List<Deposit> finds() {
		return finds;
	}

	// --- plans ----------------------------------------------------------------------------------

	public List<Plan> plans() {
		return plans;
	}

	public @Nullable Plan plan(int id) {
		return plans.stream().filter(plan -> plan.id == id).findFirst().orElse(null);
	}

	/** People bring up a place, one at a time and not again and again. */
	public Optional<Plan> propose(int town, Survey.Site site) {
		if (plans.stream().anyMatch(plan -> plan.town == town)
				|| refusals.stream().anyMatch(refusal -> refusal.town == town && Math.hypot(refusal.x - site.x(), refusal.z - site.z()) < Survey.FROM_OUTPOST)) {
			return Optional.empty();
		}

		Plan plan = new Plan(nextId++, town, site.x(), site.z(), site.reason(), Optional.ofNullable(site.riches()), 0);
		plans.add(plan);
		return Optional.of(plan);
	}

	public void refuse(Plan plan) {
		if (plans.remove(plan)) {
			refusals.add(new Refusal(plan.town, plan.x, plan.z, SILENCE));
		}
	}

	// --- affairs --------------------------------------------------------------------------------

	public Affairs affairs(int realm) {
		return affairs.getOrDefault(realm, Affairs.NONE);
	}

	public void setAffairs(int realm, Affairs now) {
		affairs.put(realm, now);
	}

	/** A realm is no more. Its towns, and with them its outposts, have gone to somebody else. */
	public void forget(int realm) {
		affairs.remove(realm);
		hegemon = hegemon == realm ? 0 : hegemon;
	}

	public void passDay() {
		plans.replaceAll(plan -> new Plan(plan.id, plan.town, plan.x, plan.z, plan.reason, plan.riches, plan.age + 1));
		refusals.replaceAll(refusal -> new Refusal(refusal.town, refusal.x, refusal.z, refusal.days - 1));
		refusals.removeIf(refusal -> refusal.days <= 0);
	}
}
