package net.kingdomsmod.net;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.diplomacy.Road;
import net.kingdomsmod.diplomacy.Shipment;
import net.kingdomsmod.diplomacy.Treaty;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.land.Deposit;
import net.kingdomsmod.land.Land;
import net.kingdomsmod.land.LandBook;
import net.kingdomsmod.land.Outpost;
import net.kingdomsmod.land.Survey;
import net.kingdomsmod.realm.Colonies;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Posts;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.travel.Route;
import net.kingdomsmod.work.Commerce;
import net.kingdomsmod.work.Lands;
import net.kingdomsmod.work.Statesman;
import net.kingdomsmod.work.Wars;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerPlayer;

/**
 * Everything on the map of the realms but the ground itself.
 *
 * @param salt bends the borders the same way as on the server
 * @param own  realm of the player, or 0
 * @param word answer to his last order
 */
public record MapView(int salt, int own, List<RealmView> realms, List<TownView> towns, List<PostView> posts, List<PlanView> plans, List<Deposit> deposits, List<RoadView> roads,
		List<Mover> movers, Optional<Component> word) {
	/** How a realm stands to the one of the player. The order is sent to clients. */
	public enum Bond {
		OWN,
		STRANGER,
		ENEMY,
		ALLY,
		PROTECTED,
		TRIBUTE,
		PARTNER,
		TRUCE;

		public String translationKey() {
			return "gui.kingdoms.map.bond." + name().toLowerCase(java.util.Locale.ROOT);
		}

		static Bond of(KingdomsState state, Realm own, Realm other) {
			if (own == null || own == other) {
				return own == null ? STRANGER : OWN;
			}

			if (Wars.areAtWar(state, own, other)) {
				return ENEMY;
			}

			Treaty[] treaties = {Treaty.ALLIANCE, Treaty.PROTECTION, Treaty.TRIBUTE, Treaty.TRADE, Treaty.NON_AGGRESSION};
			Bond[] bonds = {ALLY, PROTECTED, TRIBUTE, PARTNER, TRUCE};

			for (int i = 0; i < treaties.length; i++) {
				if (state.diplomacy().has(own.id, other.id, treaties[i])) {
					return bonds[i];
				}
			}

			return STRANGER;
		}
	}

	private static final Codec<Bond> BOND = Codec.INT.xmap(id -> Bond.values()[Math.floorMod(id, Bond.values().length)], Bond::ordinal);

	/** @param rank place among all realms by power, 1 for the first */
	public record RealmView(int id, String name, Heraldry heraldry, int color, String ruler, boolean playerRuled, String personality, String aim, Bond bond, int population, int soldiers, int rank, boolean hegemon,
			boolean crisis) {
		static final Codec<RealmView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(RealmView::id),
				Codec.STRING.fieldOf("name").forGetter(RealmView::name),
				Heraldry.CODEC.fieldOf("heraldry").forGetter(RealmView::heraldry),
				Codec.INT.fieldOf("color").forGetter(RealmView::color),
				Codec.STRING.fieldOf("ruler").forGetter(RealmView::ruler),
				Codec.BOOL.fieldOf("player_ruled").forGetter(RealmView::playerRuled),
				Codec.STRING.fieldOf("personality").forGetter(RealmView::personality),
				Codec.STRING.fieldOf("aim").forGetter(RealmView::aim),
				BOND.fieldOf("bond").forGetter(RealmView::bond),
				Codec.INT.fieldOf("population").forGetter(RealmView::population),
				Codec.INT.fieldOf("soldiers").forGetter(RealmView::soldiers),
				Codec.INT.fieldOf("rank").forGetter(RealmView::rank),
				Codec.BOOL.fieldOf("hegemon").forGetter(RealmView::hegemon),
				Codec.BOOL.fieldOf("crisis").forGetter(RealmView::crisis)
		).apply(i, RealmView::new));
	}

	/** @param control how much of its taxes it pays, or -1 for those who need not know */
	public record TownView(int id, String name, int x, int z, int level, String culture, int realm, int holder, boolean capital, int population, double reach, double control, double mood, int land, int contested) {
		static final Codec<TownView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(TownView::id),
				Codec.STRING.fieldOf("name").forGetter(TownView::name),
				Codec.INT.fieldOf("x").forGetter(TownView::x),
				Codec.INT.fieldOf("z").forGetter(TownView::z),
				Codec.INT.fieldOf("level").forGetter(TownView::level),
				Codec.STRING.fieldOf("culture").forGetter(TownView::culture),
				Codec.INT.fieldOf("realm").forGetter(TownView::realm),
				Codec.INT.fieldOf("holder").forGetter(TownView::holder),
				Codec.BOOL.fieldOf("capital").forGetter(TownView::capital),
				Codec.INT.fieldOf("population").forGetter(TownView::population),
				Codec.DOUBLE.fieldOf("reach").forGetter(TownView::reach),
				Codec.DOUBLE.fieldOf("control").forGetter(TownView::control),
				Codec.DOUBLE.fieldOf("mood").forGetter(TownView::mood),
				Codec.INT.fieldOf("land").forGetter(TownView::land),
				Codec.INT.fieldOf("contested").forGetter(TownView::contested)
		).apply(i, TownView::new));
	}

	/**
	 * @param riches   what it works, or nothing
	 * @param settling what keeps it from becoming a village, a place in {@link Colonies.Hurdle}
	 */
	public record PostView(int id, String name, int town, int x, int z, String riches, double progress, boolean unpaid, int settling) {
		static final Codec<PostView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(PostView::id),
				Codec.STRING.fieldOf("name").forGetter(PostView::name),
				Codec.INT.fieldOf("town").forGetter(PostView::town),
				Codec.INT.fieldOf("x").forGetter(PostView::x),
				Codec.INT.fieldOf("z").forGetter(PostView::z),
				Codec.STRING.fieldOf("riches").forGetter(PostView::riches),
				Codec.DOUBLE.fieldOf("progress").forGetter(PostView::progress),
				Codec.BOOL.fieldOf("unpaid").forGetter(PostView::unpaid),
				Codec.INT.fieldOf("settling").forGetter(PostView::settling)
		).apply(i, PostView::new));
	}

	/** A place the player's people would like to settle. */
	public record PlanView(int id, int town, int x, int z, boolean border, String riches) {
		static final Codec<PlanView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(PlanView::id),
				Codec.INT.fieldOf("town").forGetter(PlanView::town),
				Codec.INT.fieldOf("x").forGetter(PlanView::x),
				Codec.INT.fieldOf("z").forGetter(PlanView::z),
				Codec.BOOL.fieldOf("border").forGetter(PlanView::border),
				Codec.STRING.fieldOf("riches").forGetter(PlanView::riches)
		).apply(i, PlanView::new));
	}

	/** @param points x and z in turn */
	public record RoadView(List<Integer> points, boolean done) {
		static final Codec<RoadView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.listOf().fieldOf("points").forGetter(RoadView::points),
				Codec.BOOL.fieldOf("done").forGetter(RoadView::done)
		).apply(i, RoadView::new));
	}

	/**
	 * Somebody on his way.
	 *
	 * @param kind  0 for a company of the player, 1 for an enemy that has been seen, 2 for a caravan, 3 for a ship
	 * @param home  town he comes from
	 * @param id    number of the company in that town
	 * @param count people, or goods
	 */
	public record Mover(int kind, int home, int id, int x, int z, int goalX, int goalZ, int count, String order) {
		public static final int COMPANY = 0;
		public static final int ENEMY = 1;
		public static final int CARAVAN = 2;
		public static final int SHIP = 3;

		static final Codec<Mover> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("kind").forGetter(Mover::kind),
				Codec.INT.fieldOf("home").forGetter(Mover::home),
				Codec.INT.fieldOf("id").forGetter(Mover::id),
				Codec.INT.fieldOf("x").forGetter(Mover::x),
				Codec.INT.fieldOf("z").forGetter(Mover::z),
				Codec.INT.fieldOf("goal_x").forGetter(Mover::goalX),
				Codec.INT.fieldOf("goal_z").forGetter(Mover::goalZ),
				Codec.INT.fieldOf("count").forGetter(Mover::count),
				Codec.STRING.fieldOf("order").forGetter(Mover::order)
		).apply(i, Mover::new));
	}

	private static final Codec<Deposit> DEPOSIT = RecordCodecBuilder.create(i -> i.group(
			net.kingdomsmod.land.Riches.CODEC.fieldOf("riches").forGetter(Deposit::riches),
			Codec.INT.fieldOf("x").forGetter(Deposit::x),
			Codec.INT.fieldOf("z").forGetter(Deposit::z)
	).apply(i, Deposit::new));

	public static final Codec<MapView> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("salt").forGetter(MapView::salt),
			Codec.INT.fieldOf("own").forGetter(MapView::own),
			RealmView.CODEC.listOf().fieldOf("realms").forGetter(MapView::realms),
			TownView.CODEC.listOf().fieldOf("towns").forGetter(MapView::towns),
			PostView.CODEC.listOf().fieldOf("posts").forGetter(MapView::posts),
			PlanView.CODEC.listOf().fieldOf("plans").forGetter(MapView::plans),
			DEPOSIT.listOf().fieldOf("deposits").forGetter(MapView::deposits),
			RoadView.CODEC.listOf().fieldOf("roads").forGetter(MapView::roads),
			Mover.CODEC.listOf().fieldOf("movers").forGetter(MapView::movers),
			ComponentSerialization.CODEC.optionalFieldOf("word").forGetter(MapView::word)
	).apply(i, MapView::new));

	/** The same land as on the server, so that nobody has to send it. */
	public Land land() {
		List<Land.Holding> holdings = new ArrayList<>(towns.stream().map(town -> new Land.Holding(town.id, town.realm, town.x, town.z, town.reach)).toList());

		for (PostView post : posts) {
			if (post.progress >= 1) {
				towns.stream().filter(town -> town.id == post.town).findFirst().ifPresent(town -> holdings.add(new Land.Holding(town.id, town.realm, post.x, post.z, Outpost.REACH)));
			}
		}

		return new Land(salt, holdings);
	}

	static MapView of(ServerPlayer player, Optional<Component> word) {
		KingdomsState state = KingdomsState.get(player.level().getServer());
		Realm own = state.realmRuledBy(player.getUUID());
		Land land = Lands.of(state);
		List<Realm> byPower = new ArrayList<>(state.realms());
		byPower.sort(java.util.Comparator.comparingDouble(realm -> -Statesman.power(state, realm)));
		List<RealmView> realms = new ArrayList<>();

		for (Realm realm : byPower) {
			List<Settlement> towns = state.settlementsOf(realm);
			realms.add(new RealmView(realm.id, realm.name, realm.heraldry, realm.color(), realm.ruler == null ? "" : realm.ruler.fullName(), realm.ruler != null && realm.ruler.isPlayer(), realm.personality.id(),
					realm.hasVillagerRuler() ? Statesman.aim(state, realm).id() : "", Bond.of(state, own, realm), towns.stream().mapToInt(town -> town.population).sum(),
					towns.stream().mapToInt(Settlement::soldiers).sum(), realms.size() + 1, state.lands().hegemon == realm.id, state.lands().affairs(realm.id).crisis()));
		}

		List<TownView> towns = new ArrayList<>();
		Set<Deposit> deposits = new HashSet<>();

		for (Settlement town : state.settlements()) {
			Realm realm = state.realmOf(town);
			boolean mine = realm == own;
			Land.Tract tract = land.tract(town.id);
			towns.add(new TownView(town.id, town.name, town.site.center().getX(), town.site.center().getZ(), town.level.index(), town.culture.id(), realm.id, state.holder(town).id, realm.capitalId == town.id,
					town.population, Land.reach(town.level.index(), town.population, realm.capitalId == town.id), mine ? Lands.control(state, town) : -1, mine ? town.satisfaction : -1, tract.cells(),
					tract.contested()));
			deposits.addAll(Lands.around(town));
		}

		List<PostView> posts = state.lands().outposts().stream().map(post -> new PostView(post.id, post.name, post.town, post.x, post.z, post.riches == null ? "" : post.riches.id(), post.progress(), post.unpaid, Colonies.hurdle(state, post).ordinal())).toList();
		List<PlanView> plans = state.lands().plans().stream().filter(plan -> own != null && state.settlement(plan.town()) != null && state.settlement(plan.town()).realmId == own.id).map(MapView::plan).toList();
		List<RoadView> roads = state.diplomacy().roads().stream().map(MapView::road).toList();
		return new MapView(Lands.salt(), own == null ? 0 : own.id, realms, towns, posts, plans, List.copyOf(deposits), roads, own == null ? List.of() : movers(state, own), word);
	}

	private static PlanView plan(LandBook.Plan plan) {
		return new PlanView(plan.id(), plan.town(), plan.x(), plan.z(), plan.reason() == Survey.Reason.BORDER, plan.riches().map(net.kingdomsmod.land.Riches::id).orElse(""));
	}

	private static RoadView road(Road road) {
		List<Integer> points = new ArrayList<>();

		for (Route.Point point : road.route.points()) {
			points.add((int) point.x());
			points.add((int) point.z());
		}

		return new RoadView(points, road.isDone());
	}

	private static List<Mover> movers(KingdomsState state, Realm own) {
		List<Mover> movers = new ArrayList<>();
		Set<Squad> spotted = Posts.spotted(state, own);

		for (Settlement home : state.settlements()) {
			for (Squad squad : home.army.squads()) {
				int people = home.army.members(squad).size();

				if (people == 0) {
					continue;
				}

				if (home.realmId == own.id) {
					int x = squad.isAway() ? (int) squad.x : home.site.center().getX();
					int z = squad.isAway() ? (int) squad.z : home.site.center().getZ();
					boolean going = squad.order() == Squad.Order.MARCH || squad.order() == Squad.Order.HOLD;
					movers.add(new Mover(Mover.COMPANY, home.id, squad.id, x, z, going ? (int) squad.goalX() : x, going ? (int) squad.goalZ() : z, people, squad.order().id()));
				} else if (squad.isAway() && Wars.areAtWar(state, own, state.realmOf(home)) && (spotted.contains(squad) || isInSight(state, own, squad))) {
					movers.add(new Mover(Mover.ENEMY, home.id, squad.id, (int) squad.x, (int) squad.z, (int) squad.x, (int) squad.z, people, ""));
				}
			}
		}

		for (Shipment shipment : state.diplomacy().shipments()) {
			Settlement home = state.settlement(shipment.home);

			if (home != null && home.realmId == own.id) {
				Route.Place place = shipment.place();
				movers.add(new Mover(shipment.route.sea() ? Mover.SHIP : Mover.CARAVAN, home.id, shipment.id, (int) place.x(), (int) place.z(), (int) place.x(), (int) place.z(),
						(int) shipment.cargo.values().stream().mapToDouble(Double::doubleValue).sum(), Commerce.load(shipment).getString()));
			}
		}

		return movers;
	}

	/** Enemies near a town are hard to miss. */
	private static boolean isInSight(KingdomsState state, Realm own, Squad squad) {
		return state.settlementsOf(own).stream().anyMatch(town -> squad.distanceTo(town.site.center().getX(), town.site.center().getZ()) < 320);
	}
}
