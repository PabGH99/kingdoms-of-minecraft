package net.kingdomsmod.work;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import com.google.common.hash.Hashing;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.diplomacy.Road;
import net.kingdomsmod.labour.Trade;
import net.kingdomsmod.land.Control;
import net.kingdomsmod.land.Deposit;
import net.kingdomsmod.land.Land;
import net.kingdomsmod.land.LandBook;
import net.kingdomsmod.land.Outpost;
import net.kingdomsmod.land.Riches;
import net.kingdomsmod.land.Survey;
import net.kingdomsmod.naming.NameGenerator;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Aim;
import net.kingdomsmod.rule.Resource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/** Connects the rules of {@link Land} to the towns of the world: who owns what, what it yields, and the outposts (GDD ch. 16). */
public final class Lands {
	public static final int COINS = 45;
	public static final int WOOD = 50;
	public static final int STONE = 30;
	/** Coins a day for the people who live there. */
	public static final double UPKEEP = 1;
	/** Extra yield of a trade for each deposit of what it makes on the town's own land. */
	private static final double BOOST = 0.1;
	private static final double MOST = 0.3;
	private static final double IDEA = 0.2;
	/** Days a plan lies on the table of a villager king. */
	private static final int STALE = 10;
	/** Distance at which a company can rest at an outpost. */
	private static final double CAMP = 40;
	/** Reserve a villager king keeps when he pays for one. */
	private static final double RESERVE = 25;

	private static int salt;
	private static @Nullable Land land;
	/** What the map says about quarrels, and the map it was read from. */
	private static Map<Long, Integer> contests = Map.of();
	private static @Nullable Land contestedLand;
	private static List<Deposit> finds = List.of();
	/** Riches of every province, for {@link #land}. */
	private static final Map<Integer, List<Deposit>> OWNED = new HashMap<>();
	/** Everything worth having near a town. Neither towns nor deposits ever move. */
	private static final Map<Integer, List<Deposit>> NEAR = new HashMap<>();

	private Lands() {
	}

	public static void open(MinecraftServer server) {
		close();
		// Clients need it to draw the same borders, and the seed of the world is none of their business.
		finds = KingdomsState.get(server).lands().finds();
		salt = Hashing.sha256().hashLong(server.overworld().getSeed()).asInt();
	}

	public static void close() {
		land = null;
		OWNED.clear();
		NEAR.clear();
		finds = List.of();
	}

	// --- looking things up ----------------------------------------------------------------------

	public static int salt() {
		return salt;
	}

	/** The map as it is now. */
	public static Land of(KingdomsState state) {
		List<Land.Holding> now = new ArrayList<>(towns(state));

		for (Outpost post : state.lands().outposts()) {
			Settlement town = state.settlement(post.town);

			if (post.isReady() && town != null) {
				now.add(new Land.Holding(town.id, town.realmId, post.x, post.z, Outpost.REACH));
			}
		}

		if (land == null || !land.holdings().equals(now)) {
			land = new Land(salt, now);
			OWNED.clear();
		}

		return land;
	}

	private static List<Land.Holding> towns(KingdomsState state) {
		return state.settlements().stream().map(town -> new Land.Holding(town.id, town.realmId, town.site.center().getX(), town.site.center().getZ(),
				Land.reach(town.level.index(), town.population, state.realmOf(town).capitalId == town.id))).toList();
	}

	public static Land.@Nullable Claim at(KingdomsState state, double x, double z) {
		return of(state).at(x, z);
	}

	/** Deposits around a town, whoever owns them. */
	public static List<Deposit> around(Settlement town) {
		return NEAR.computeIfAbsent(town.id, id -> {
			List<Deposit> around = new ArrayList<>(Deposit.around(salt, town.site.center().getX(), town.site.center().getZ(), Survey.FROM_HOME, Atlas::terrain));
			finds.stream().filter(find -> find.distanceTo(town.site.center().getX(), town.site.center().getZ()) <= Survey.FROM_HOME).forEach(around::add);
			return around;
		});
	}

	/** Somebody comes upon riches nobody knew of, on the land of a town. */
	static @Nullable Deposit discover(KingdomsState state, Settlement town) {
		ThreadLocalRandom random = ThreadLocalRandom.current();
		BlockPos center = town.site.center();

		for (int i = 0; i < 40; i++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double distance = 110 + random.nextDouble() * 160;
			int x = (int) (center.getX() + Math.cos(angle) * distance);
			int z = (int) (center.getZ() + Math.sin(angle) * distance);
			Land.Claim claim = at(state, x, z);

			if (claim == null || claim.town() != town.id || isSea(x, z) || around(town).stream().anyMatch(other -> other.distanceTo(x, z) < Deposit.REACH * 1.2)) {
				continue;
			}

			Riches[] kinds = {Riches.IRON, Riches.IRON, Riches.QUARRY, Riches.GOLD};
			Deposit deposit = new Deposit(kinds[random.nextInt(kinds.length)], x, z);
			state.lands().finds().add(deposit);
			NEAR.clear();
			OWNED.clear();
			state.setDirty();
			return deposit;
		}

		return null;
	}

	/** Deposits on undisputed land of a town. */
	public static List<Deposit> riches(KingdomsState state, Settlement town) {
		Land now = of(state);
		return OWNED.computeIfAbsent(town.id, id -> around(town).stream().filter(deposit -> {
			Land.Claim claim = now.at(deposit.x(), deposit.z());
			return claim != null && claim.town() == id && !claim.contested();
		}).toList());
	}

	/** What the land adds to the yield of the trades of a town. */
	static Map<String, Double> boost(KingdomsState state, Settlement town, Map<String, Trade> trades) {
		Map<String, Double> boost = new HashMap<>();

		for (Deposit deposit : riches(state, town)) {
			Resource resource = deposit.riches().resource();
			trades.forEach((id, trade) -> {
				if (resource != null && trade.yield(resource) > 0) {
					boost.merge(id, BOOST, (a, b) -> Math.min(MOST, a + b));
				}
			});
		}

		return boost;
	}

	/** How much of its taxes a town really pays. */
	public static double control(KingdomsState state, Settlement town) {
		Realm realm = state.realmOf(town);
		Settlement capital = state.settlement(realm.capitalId);

		if (capital == null || capital == town) {
			return 1;
		}

		Road road = state.diplomacy().road(capital.id, town.id);
		return Control.of(Wars.distance(capital, town), road != null && road.isDone(), town.oldLoyalty, (int) state.lands().outpostsOf(town.id).stream().filter(Outpost::isReady).count());
	}

	/** Squares of land two realms argue about. */
	public static int contested(KingdomsState state, Realm one, Realm other) {
		return contests(state).getOrDefault(pair(one, other), 0);
	}

	static long pair(Realm one, Realm other) {
		return pair(one.id, other.id);
	}

	private static long pair(int one, int other) {
		return (long) Math.min(one, other) << 32 | Math.max(one, other);
	}

	/** How much land any two realms quarrel about. Pairs that do not are left out. */
	static Map<Long, Integer> contests(KingdomsState state) {
		Map<Integer, Land.Tract> tracts = of(state).tracts();

		if (contestedLand != land) {
			Map<Long, Integer> cells = new HashMap<>();

			for (Settlement town : state.settlements()) {
				if (tracts.containsKey(town.id)) {
					tracts.get(town.id).rivals().forEach((rival, count) -> cells.merge(pair(town.realmId, rival), count, Integer::sum));
				}
			}

			contests = cells;
			contestedLand = land;
		}

		return contests;
	}

	/** The town behind the outpost a company is camped at, if it is welcome there. */
	public static @Nullable Settlement campOf(KingdomsState state, Realm realm, Squad squad) {
		for (Outpost post : state.lands().outposts()) {
			Settlement town = state.settlement(post.town);

			if (town != null && post.isReady() && !post.unpaid && post.distanceTo(squad.x, squad.z) < CAMP && !state.isOccupied(town) && Diplomacy.mayEnter(state, realm, town)) {
				return town;
			}
		}

		return null;
	}

	// --- founding -------------------------------------------------------------------------------

	/** What keeps a town from having an outpost at a place. */
	public static Survey.Hurdle hurdle(KingdomsState state, Settlement town, double x, double z) {
		Survey.Hurdle place = place(state, town, x, z);
		Realm realm = state.realmOf(town);

		return place != Survey.Hurdle.NONE ? place : state.lands().outpostsOf(town.id).size() >= Survey.limit(town.level.index()) ? Survey.Hurdle.LIMIT
				: realm.treasury < COINS ? Survey.Hurdle.COINS
				: town.stock.getOrDefault(Resource.WOOD, 0.0) < WOOD || town.stock.getOrDefault(Resource.STONE, 0.0) < STONE ? Survey.Hurdle.MATERIALS : Survey.Hurdle.NONE;
	}

	private static Survey.Hurdle place(KingdomsState state, Settlement town, double x, double z) {
		return Survey.hurdle(of(state), town.id, town.realmId, x, z, state.lands().outposts(), towns(state), Lands::isSea);
	}

	private static boolean isSea(double x, double z) {
		return Atlas.isSea(BlockPos.containing(x, 64, z));
	}

	/** The riches an outpost at a place would work. */
	private static @Nullable Riches richesAt(Settlement town, double x, double z) {
		return around(town).stream().filter(deposit -> deposit.distanceTo(x, z) <= Deposit.REACH).findFirst().map(Deposit::riches).orElse(null);
	}

	/** Sends people out to settle a place. The sovereign has said yes. */
	public static Survey.Hurdle found(MinecraftServer server, KingdomsState state, Settlement town, int x, int z) {
		Survey.Hurdle hurdle = hurdle(state, town, x, z);

		if (hurdle != Survey.Hurdle.NONE) {
			return hurdle;
		}

		Realm realm = state.realmOf(town);
		realm.treasury -= COINS;
		town.stock.merge(Resource.WOOD, (double) -WOOD, Double::sum);
		town.stock.merge(Resource.STONE, (double) -STONE, Double::sum);
		Set<String> taken = new HashSet<>(state.settlementNames());
		state.lands().outposts().forEach(post -> taken.add(post.name));
		Outpost post = state.lands().found(NameGenerator.settlement(town.culture, ThreadLocalRandom.current(), taken), town.id, x, z, richesAt(town, x, z));
		Chronicle.proclaim(server, List.of(realm), "outpost_founded", post.name, town.name, realm.name);
		state.setDirty();
		return hurdle;
	}

	/** Its people go home. What they have built stays where it is. */
	public static void abandon(MinecraftServer server, KingdomsState state, Outpost post) {
		Settlement town = state.settlement(post.town);
		state.lands().abandon(post);
		state.setDirty();

		if (town != null) {
			Chronicle.proclaim(server, List.of(state.realmOf(town)), "outpost_abandoned", post.name, state.realmOf(town).name);
		}
	}

	/** A shortcut for operators. */
	public static int finishAll(MinecraftServer server, KingdomsState state, Settlement town) {
		List<Outpost> open = state.lands().outpostsOf(town.id).stream().filter(post -> !post.isReady()).toList();
		open.forEach(post -> {
			post.build(1000, 0);
			Chronicle.proclaim(server, List.of(state.realmOf(town)), "outpost_built", post.name, state.realmOf(town).name);
		});
		return open.size();
	}

	// --- a day ----------------------------------------------------------------------------------

	public static void passDay(MinecraftServer server, KingdomsState state) {
		LandBook book = state.lands();
		book.passDay();

		for (Outpost post : List.copyOf(book.outposts())) {
			Settlement town = state.settlement(post.town);

			if (town == null) {
				book.abandon(post);
			} else if (!state.isOccupied(town)) {
				// Nothing gets in or out of a town in the hands of the enemy.
				live(server, state, post, town);
			}
		}

		book.plans().removeIf(plan -> state.settlement(plan.town()) == null || place(state, state.settlement(plan.town()), plan.x(), plan.z()) != Survey.Hurdle.NONE);

		for (Settlement town : state.settlements()) {
			Realm realm = state.realmOf(town);

			if (realm.ruler != null && !state.isOccupied(town) && !state.wars().isAtWar(realm.id)) {
				suggest(server, state, realm, town);

				if (realm.hasVillagerRuler()) {
					decide(server, state, realm, town);
				}
			}
		}
	}

	private static void live(MinecraftServer server, KingdomsState state, Outpost post, Settlement town) {
		Realm realm = state.realmOf(town);

		if (!post.isReady()) {
			if (post.build(1, post.distanceTo(town.site.center().getX(), town.site.center().getZ()))) {
				Chronicle.proclaim(server, List.of(realm), "outpost_built", post.name, realm.name);
			}

			return;
		}

		boolean before = post.unpaid;
		post.unpaid = realm.treasury < UPKEEP;

		if (post.unpaid) {
			if (!before) {
				Chronicle.tell(server, realm, Component.translatable("message.kingdoms.outpost.unpaid", post.name));
			}

			return;
		}

		realm.treasury -= UPKEEP;

		if (post.riches != null) {
			Resource resource = post.riches.resource();

			if (resource == null) {
				realm.treasury += post.yield();
			} else {
				double stored = town.stock.getOrDefault(resource, 0.0);
				town.stock.put(resource, Math.max(stored, Math.min(Labour.capacity(town, resource), stored + post.yield())));
			}
		}
	}

	/** Hunters and herdsmen know the country, and say where they would like to settle. */
	private static void suggest(MinecraftServer server, KingdomsState state, Realm realm, Settlement town) {
		LandBook book = state.lands();

		if (ThreadLocalRandom.current().nextDouble() >= IDEA || book.outpostsOf(town.id).size() >= Survey.limit(town.level.index()) || book.plans().stream().anyMatch(plan -> plan.town() == town.id)) {
			return;
		}

		BlockPos center = town.site.center();

		for (Survey.Site site : Survey.sites(of(state), town.id, realm.id, center.getX(), center.getZ(), around(town), book.outposts(), towns(state), Lands::isSea,
				resource -> Math.clamp(1 - town.stock.getOrDefault(resource, 0.0) / Math.max(1, town.workforce.goal(resource, town.population)), 0, 1))) {
			Optional<LandBook.Plan> plan = site.score() < 0.4 ? Optional.empty() : book.propose(town.id, site);

			if (plan.isPresent()) {
				Chronicle.tell(server, realm, Component.translatable("message.kingdoms.outpost.proposal." + site.reason().name().toLowerCase(java.util.Locale.ROOT), town.name, site.x(), site.z(),
						site.riches() == null ? "" : Component.translatable(site.riches().translationKey())));
				return;
			}
		}
	}

	/** A villager king looks at the same plans a player would, when he has the money for them. */
	private static void decide(MinecraftServer server, KingdomsState state, Realm realm, Settlement town) {
		Aim aim = state.lands().affairs(realm.id).aim();

		for (LandBook.Plan plan : state.lands().plans().stream().filter(each -> each.town() == town.id).toList()) {
			boolean greedy = switch (realm.personality) {
				case EXPANSIONIST, AMBITIOUS -> true;
				case MERCANTILE, OPPORTUNIST -> plan.reason() == Survey.Reason.RICHES;
				case MILITARIST, DEFENSIVE -> plan.reason() == Survey.Reason.BORDER;
				case PEACEFUL, ISOLATIONIST -> false;
			};

			if (realm.treasury >= COINS + RESERVE && ThreadLocalRandom.current().nextDouble() < (greedy ? 0.3 : 0.15) * aim.settling()) {
				found(server, state, town, plan.x(), plan.z());
			} else if (plan.age() > STALE) {
				state.lands().refuse(plan);
			}
		}
	}
}
