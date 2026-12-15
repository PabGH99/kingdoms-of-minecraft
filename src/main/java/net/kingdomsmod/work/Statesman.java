package net.kingdomsmod.work;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.kingdomsmod.army.Army;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.diplomacy.Ledger;
import net.kingdomsmod.diplomacy.Treaty;
import net.kingdomsmod.labour.Orders;
import net.kingdomsmod.labour.Priority;
import net.kingdomsmod.labour.Trade;
import net.kingdomsmod.land.LandBook;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.DayReport;
import net.kingdomsmod.realm.Government;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Affairs;
import net.kingdomsmod.rule.Aim;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.Specialization;
import net.kingdomsmod.rule.Statecraft;
import net.minecraft.server.MinecraftServer;

/**
 * The life of realms as wholes (GDD 15.1 and 15.3): what each villager king is working on, who runs out of
 * money, who falls apart and who becomes too big for the others.
 */
public final class Statesman {
	/** Days a king sticks to his plans. */
	private static final int TERM = 3;
	/** Trust a realm nobody can ignore loses with its neighbours. */
	private static final double AWE = 12;

	private Statesman() {
	}

	public static Aim aim(KingdomsState state, Realm realm) {
		return state.lands().affairs(realm.id).aim();
	}

	// --- a day ----------------------------------------------------------------------------------

	public static void passDay(MinecraftServer server, KingdomsState state) {
		for (Realm realm : List.copyOf(state.realms())) {
			if (state.realm(realm.id) == null || state.settlementsOf(realm).isEmpty()) {
				continue;
			}

			review(server, state, realm);

			if (realm.hasVillagerRuler() && state.realm(realm.id) != null) {
				steer(server, state, realm);
			}
		}

		rank(server, state);
	}

	private static double mood(List<Settlement> towns) {
		return towns.stream().mapToDouble(town -> town.satisfaction).average().orElse(50);
	}

	/** Whether the crown has paid everybody yesterday. */
	private static boolean hasPaid(List<Settlement> towns) {
		return towns.stream().map(town -> town.lastReport).allMatch(report -> report == null || report.wagesPaid() >= report.wagesDue() - 0.01);
	}

	/** Money troubles pile up, and a realm that cannot hold together does not. */
	private static void review(MinecraftServer server, KingdomsState state, Realm realm) {
		LandBook book = state.lands();
		List<Settlement> towns = state.settlementsOf(realm);
		Affairs before = book.affairs(realm.id);
		Affairs now = before.afterDay(hasPaid(towns));
		book.setAffairs(realm.id, now);

		if (now.crisis() != before.crisis()) {
			Chronicle.report(server, realm, now.crisis() ? "crisis" : "crisis_over", realm.name);
		}

		if (towns.size() < 3 || realm.ruler == null || !now.isCollapsing(realm.legitimacy, mood(towns))) {
			return;
		}

		Settlement weakest = towns.stream().filter(town -> town.id != realm.capitalId && !state.isOccupied(town) && town.satisfaction < 50).min(Comparator.comparingDouble(town -> Lands.control(state, town))).orElse(null);

		if (weakest != null) {
			Chronicle.proclaim(server, List.of(realm), "collapse", realm.name);
			// One blow at a time: whoever is left gets another chance.
			book.setAffairs(realm.id, new Affairs(now.aim(), now.since(), 4, true));
			Government.revolt(server, state, realm, weakest);
		}
	}

	// --- villager kings -------------------------------------------------------------------------

	private static Statecraft.View view(KingdomsState state, Realm me) {
		Ledger ledger = state.diplomacy();
		List<Settlement> towns = state.settlementsOf(me);
		Affairs affairs = state.lands().affairs(me.id);
		double expenses = towns.stream().map(town -> town.lastReport).filter(java.util.Objects::nonNull).mapToDouble((DayReport report) -> report.wagesDue() + report.upkeep()).sum();
		double eaten = towns.stream().mapToDouble(town -> (town.population + town.army.mouths()) * KingdomsConfig.get().economy.foodPerPerson).sum();
		double food = towns.stream().mapToDouble(town -> town.stock.getOrDefault(Resource.FOOD, 0.0)).sum();
		double threat = 0;
		double prey = 0;
		int contested = 0;

		for (Realm other : Diplomacy.neighbours(state, me)) {
			if (Diplomacy.distance(state, me, other) > Wars.REACH) {
				break;
			}

			contested += Lands.contested(state, me, other);

			if (ledger.has(me.id, other.id, Treaty.ALLIANCE) || ledger.has(me.id, other.id, Treaty.PROTECTION)) {
				continue;
			}

			double strength = Wars.strength(state, other);

			if (ledger.trust(me.id, other.id) < 35) {
				threat = Math.max(threat, strength);
			}

			prey = prey == 0 ? strength + 0.1 : Math.min(prey, strength + 0.1);
		}

		boolean losing = state.wars().of(me.id).stream().anyMatch(war -> war.score(me.id) < -20);
		int sites = (int) state.lands().plans().stream().filter(plan -> towns.stream().anyMatch(town -> town.id == plan.town())).count();
		return new Statecraft.View(me.personality, affairs.crisis(), me.treasury / Math.max(1, expenses), mood(towns), food / Math.max(1, eaten), Wars.strength(state, me), threat, prey, contested, sites,
				ledger.partners(me.id, Treaty.TRADE).size(), state.wars().weariness(me.id), state.wars().isAtWar(me.id), losing);
	}

	private static void steer(MinecraftServer server, KingdomsState state, Realm me) {
		Affairs affairs = state.lands().affairs(me.id);

		if (state.lastDay() - affairs.since() >= TERM || affairs.crisis()) {
			affairs = affairs.towards(Statecraft.choose(view(state, me), affairs.aim()), state.lastDay());
			state.lands().setAffairs(me.id, affairs);
		}

		for (Settlement town : state.settlementsOf(me)) {
			if (!state.isOccupied(town)) {
				// In hard times he lets a few of his soldiers go.
				int places = net.kingdomsmod.realm.Simulation.garrison(town);
				town.army.setQuota(affairs.aim().garrison() >= 1 ? Army.AS_MANY : (int) Math.ceil(places * affairs.aim().garrison()));
				organise(server, town, affairs.aim());
			}
		}
	}

	/** What the crown would like more of. */
	private static Set<Resource> wishes(Aim aim) {
		return switch (aim) {
			case ARM, CONQUER, DEFEND -> EnumSet.of(Resource.IRON, Resource.TOOLS);
			case PROSPER -> EnumSet.of(Resource.FOOD, Resource.WOOD);
			case EXPAND -> EnumSet.of(Resource.WOOD, Resource.STONE);
			case RECOVER -> EnumSet.of(Resource.FOOD);
			case COMMERCE -> EnumSet.noneOf(Resource.class);
		};
	}

	/** He tells people what matters now, and listens to what they ask for (GDD 6.3). */
	private static void organise(MinecraftServer server, Settlement town, Aim aim) {
		Labour.Request request = Labour.request(server, town).orElse(null);

		if (request != null && request.kind() == Labour.Request.Kind.EXPEDITION) {
			Labour.sendExpedition(server, town, request.trade());
		}

		for (Map.Entry<String, Trade> entry : Labour.trades(server).entrySet()) {
			Trade trade = entry.getValue();

			if (trade.share() <= 0) {
				continue;
			}

			boolean dear = wishes(aim).stream().anyMatch(resource -> trade.yield(resource) > 0) || aim == Aim.COMMERCE && trade.suits().contains(Specialization.COMMERCIAL);
			boolean asked = request != null && request.kind() == Labour.Request.Kind.MORE_HANDS && request.trade().equals(entry.getKey());
			Orders now = town.workforce.orders(entry.getKey());
			// What people have asked for stays on the list until the king changes his mind about everything.
			Priority priority = dear || asked ? Priority.HIGH : Priority.NORMAL;

			if (now.priority() != priority) {
				Labour.order(server, town, entry.getKey(), new Orders(priority, now.wanted(), now.funding()));
			}
		}
	}

	// --- great powers ---------------------------------------------------------------------------

	public static double power(KingdomsState state, Realm realm) {
		List<Settlement> towns = state.settlementsOf(realm);
		return Statecraft.power(Wars.strength(state, realm), towns.stream().mapToInt(town -> town.population).sum(), towns.size(), realm.treasury, Wars.income(state, realm));
	}

	private static void rank(MinecraftServer server, KingdomsState state) {
		Map<Integer, Double> powers = new HashMap<>();
		Map<Integer, Integer> towns = new HashMap<>();
		state.realms().forEach(realm -> {
			powers.put(realm.id, power(state, realm));
			towns.put(realm.id, state.settlementsOf(realm).size());
		});
		LandBook book = state.lands();
		int first = Statecraft.hegemon(powers, towns, book.hegemon);

		if (first != book.hegemon) {
			Realm old = state.realm(book.hegemon);
			Realm next = state.realm(first);
			book.hegemon = first;

			if (next != null) {
				Chronicle.proclaim(server, "hegemon", next.name);
			} else if (old != null) {
				Chronicle.proclaim(server, "hegemon_over", old.name);
			}
		}
	}

	/** What the map does to the feelings between two realms: quarrels about land, and fear of the mighty. */
	static double friction(KingdomsState state, Realm one, Realm other, int contested) {
		int hegemon = state.lands().hegemon;
		return -Math.min(10, contested * 0.5) - (one.id == hegemon || other.id == hegemon ? AWE : 0);
	}
}
