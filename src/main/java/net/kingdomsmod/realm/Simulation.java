package net.kingdomsmod.realm;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import net.kingdomsmod.api.KingdomsEvents;
import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.build.Effects;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.labour.Production;
import net.kingdomsmod.labour.Workforce;
import net.kingdomsmod.rule.Aim;
import net.kingdomsmod.rule.Discontent;
import net.kingdomsmod.rule.Economy;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.TaxLevel;
import net.kingdomsmod.rule.Throne;
import net.kingdomsmod.rule.Trait;
import net.kingdomsmod.work.Campaign;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.Courts;
import net.kingdomsmod.work.Diplomacy;
import net.kingdomsmod.work.Events;
import net.kingdomsmod.work.Goods;
import net.kingdomsmod.work.Labour;
import net.kingdomsmod.work.Lands;
import net.kingdomsmod.work.Military;
import net.kingdomsmod.work.Scholars;
import net.kingdomsmod.work.Statesman;
import net.kingdomsmod.work.Wars;
import net.kingdomsmod.work.Wonders;
import net.kingdomsmod.work.Profession;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

/**
 * Lets a day pass in every known realm, loaded or not. Works on numbers alone, so a hundred distant
 * settlements cost no more than a few microseconds once a day (GDD ch. 21).
 */
public final class Simulation {
	/** After a huge time skip only this many days are lived through. */
	private static final int MAX_CATCH_UP = 7;
	private static final int MIN_POPULATION = 6;
	private static final double RECRUIT_COINS = 4;
	private static final double RECRUIT_IRON = 4;
	private static final double RECRUIT_TOOLS = 1;
	/** Mood lost every day to foreign soldiers in the streets. */
	private static final double OCCUPATION = 1.5;
	/** How far people go to start anew. */
	private static final double EXILE = 3000;

	private Simulation() {
	}

	public static void tick(MinecraftServer server) {
		KingdomsState state = KingdomsState.get(server);
		int today = (int) (server.overworld().getOverworldClockTime() / KingdomsConfig.get().ticksPerDay);
		int last = state.lastDay();

		// First run, or the clock was turned back by a command: start counting from here.
		if (last < 0 || today < last) {
			state.setLastDay(today);
			return;
		}

		for (int day = Math.max(last + 1, today - MAX_CATCH_UP + 1); day <= today; day++) {
			state.setLastDay(day);
			passDay(server, state);
		}
	}

	/** Skips ahead without touching the sky, for trying things out. */
	public static void passExtraDay(MinecraftServer server, KingdomsState state) {
		// Reigns and vacancies are measured from past days, so moving those back is the same as moving on.
		state.realms().forEach(realm -> {
			if (realm.interregnumSince != Realm.NO_INTERREGNUM) {
				realm.interregnumSince--;
			}
		});
		state.diplomacy().hurry();
		state.wars().hurry();
		Caravans.skip(server, state);
		passDay(server, state);
	}

	private static void passDay(MinecraftServer server, KingdomsState state) {
		for (Realm realm : List.copyOf(state.realms())) {
			passDay(server, state, realm);
		}

		Lands.passDay(server, state);
		Diplomacy.passDay(server, state);
		Wars.passDay(server, state);
		Statesman.passDay(server, state);
		Courts.passDay(server, state);
		Events.passDay(server, state);
		Scholars.passDay(server, state);
		Wonders.passDay(server, state);
		Colonies.passDay(server, state);
		Scholars.refresh(state);
		state.setDirty();
		KingdomsEvents.DAY_PASSED.invoker().onDayPassed(server, state.lastDay());
	}

	private static void passDay(MinecraftServer server, KingdomsState state, Realm realm) {
		KingdomsConfig config = KingdomsConfig.get();
		List<Settlement> settlements = state.settlementsOf(realm);

		if (settlements.isEmpty()) {
			state.removeRealm(realm);
			return;
		}

		if (realm.ruler == null && state.lastDay() - realm.interregnumSince >= config.interregnumDays) {
			Government.crownSuccessor(server, state, realm);
		} else if (realm.hasVillagerRuler()) {
			if (ThreadLocalRandom.current().nextDouble() < config.naturalDeathChance) {
				Government.naturalDeath(server, state, realm);
			}

			realm.tax = chooseTax(realm, settlements, state.lands().affairs(realm.id).aim());
		}

		double mood = 0;

		for (Settlement settlement : settlements) {
			live(server, realm, settlement, config.economy);
			mood += settlement.satisfaction;
		}

		if (realm.ruler != null) {
			realm.legitimacy = Throne.legitimacyAfterDay(realm.legitimacy, mood / settlements.size(), Trait.of(realm.culture).majesty());
		}

		for (Settlement settlement : settlements) {
			// A realm whose capital has just risen up has no ruler left to rebel against.
			if (realm.ruler != null && !state.isOccupied(settlement)) {
				judge(server, state, realm, settlement, config.daysOfAngerBeforeRevolt);
			}
		}
	}

	private static void live(MinecraftServer server, Realm realm, Settlement settlement, Economy.Tuning tuning) {
		KingdomsState state = KingdomsState.get(server);
		ThreadLocalRandom random = ThreadLocalRandom.current();
		boolean occupied = state.isOccupied(settlement);
		// Whoever is the master of the town takes its taxes, and leaves the wages of its soldiers to their own king.
		Realm master = state.holder(settlement);
		Military.ensure(settlement);
		Workforce.Outcome labour = Labour.passDay(server, settlement);
		boolean besieged = Campaign.isThreatened(settlement.id);
		boolean strike = !besieged && !occupied && random.nextDouble() < Discontent.strike(settlement.satisfaction);
		Production.Day work = labour.work().slowed(besieged ? Discontent.SIEGE : strike ? Discontent.STRIKE : 1, besieged ? 0 : Discontent.commerce(settlement.satisfaction));
		Map<Resource, Double> before = settlement.stock;
		Effects effects = Construction.effects(settlement);
		double upkeep = settlement.works.upkeep(Construction.catalogue());
		// A province that does not obey does not pay either.
		double levy = (1 + effects.taxes()) * Lands.control(state, settlement) - 1;
		Economy.Result result = Economy.day(new Economy.Input(settlement.population, settlement.army.mouths(), occupied ? 0 : settlement.army.wages(Military.units(settlement)), settlement.satisfaction, master.tax, master.treasury, before,
				work.guarded(settlement.army.order() + Diplomacy.shelter(state, realm)), labour.wages(), labour.funding(), resource -> Labour.capacity(settlement, resource), effects.comfort(), levy, upkeep,
				(1 + effects.trade() + Trait.of(settlement.culture).trade()) * Diplomacy.commerce(state, realm), Trait.of(realm.culture).patience()), tuning);
		settlement.stock = result.stock();
		settlement.satisfaction = result.satisfaction();
		master.treasury = result.treasury();

		if (occupied) {
			realm.treasury = Math.max(0, realm.treasury - settlement.army.wages(Military.units(settlement)));
			settlement.satisfaction = Math.max(0, settlement.satisfaction - OCCUPATION);
		}

		double bands = settlement.army.payBands(realm.treasury);
		realm.treasury -= bands;
		double spent = occupied ? 0 : Construction.passDay(server, realm, settlement, result.upkeepPaid() >= upkeep);
		settlement.lastReport = DayReport.of(result, bands, spent, before);
		labour.departed().forEach(party -> Chronicle.tell(server, realm, Component.translatable("message.kingdoms.expedition.departed", Profession.plural(party.trade), settlement.name, party.x, party.z, party.days)));
		labour.returned().forEach(party -> Chronicle.tell(server, realm, Component.translatable("message.kingdoms.expedition.returned", Profession.plural(party.trade), settlement.name, Goods.list(party.load))));

		if (settlement.oldLoyalty > 0) {
			// Longing for the old realm weighs on the mood and fades over about a month.
			settlement.satisfaction = Math.max(0, settlement.satisfaction - settlement.oldLoyalty * 0.02);
			settlement.oldLoyalty = Math.max(0, settlement.oldLoyalty - 2.5);
		}

		settlement.satisfaction = Math.max(0, settlement.satisfaction - Discontent.weariness(state.wars().weariness(realm.id)));

		if (strike) {
			Chronicle.tell(server, realm, Component.translatable("message.kingdoms.strike", settlement.name));
		}

		leave(server, state, realm, settlement);
		double chance = random.nextDouble();
		double foodPerHead = settlement.stock.get(Resource.FOOD) / settlement.population;

		if (result.hungry() && settlement.satisfaction < 30 && settlement.population > MIN_POPULATION) {
			settlement.population--;
		} else if (settlement.satisfaction >= 55 && foodPerHead > 4 && settlement.population < capacity(settlement) && chance < 0.25 + effects.growth() + Trait.of(settlement.culture).growth()) {
			settlement.population++;
		}

		if (!occupied && settlement.army.regulars() < settlement.army.wanted(Military.conditions(realm, settlement)) && !result.unpaid() && realm.treasury >= RECRUIT_COINS && equipRecruit(settlement)) {
			realm.treasury -= RECRUIT_COINS;
			Military.enlist(settlement);
		}

		Military.passDay(server, realm, settlement, !result.unpaid());
	}

	/** Where life is bad soldiers go home for good, and families look for a better place. */
	private static void leave(MinecraftServer server, KingdomsState state, Realm realm, Settlement settlement) {
		ThreadLocalRandom random = ThreadLocalRandom.current();

		if (random.nextDouble() < Discontent.desertion(settlement.satisfaction)) {
			settlement.army.soldiers().stream().filter(soldier -> settlement.army.isHome(soldier) && !soldier.isHired()).min(Comparator.comparingDouble(Soldier::points)).ifPresent(soldier -> {
				settlement.army.remove(soldier.id);
				Chronicle.tell(server, realm, Component.translatable("message.kingdoms.desertion", soldier.name, settlement.name));
			});
		}

		if (settlement.population > MIN_POPULATION && random.nextDouble() < Discontent.flight(settlement.satisfaction)) {
			settlement.population--;
			Settlement refuge = state.settlements().stream().filter(other -> other.satisfaction >= 55 && other.population < capacity(other) && other.site.center().closerThan(settlement.site.center(), EXILE))
					.max(Comparator.comparingDouble(other -> other.satisfaction)).orElse(null);

			if (refuge == null) {
				Chronicle.tell(server, realm, Component.translatable("message.kingdoms.flight", settlement.name));
			} else {
				refuge.population++;
				Chronicle.tell(server, realm, Component.translatable("message.kingdoms.flight.to", settlement.name, refuge.name));
			}
		}
	}

	/** The smiths arm new soldiers; where there are none, raw iron has to do. */
	private static boolean equipRecruit(Settlement settlement) {
		Resource kit = settlement.stock.get(Resource.TOOLS) >= RECRUIT_TOOLS ? Resource.TOOLS : Resource.IRON;
		double cost = kit == Resource.TOOLS ? RECRUIT_TOOLS : RECRUIT_IRON;

		if (settlement.stock.get(kit) < cost) {
			return false;
		}

		settlement.stock.merge(kit, -cost, Double::sum);
		return true;
	}

	/** Soldiers the settlement can keep under arms. */
	public static int garrison(Settlement settlement) {
		return settlement.level.soldiers() + Construction.effects(settlement).garrison();
	}

	/** People there are homes for: those the village came with, some of them empty, and whatever has been built since. */
	public static int capacity(Settlement settlement) {
		return 18 + settlement.level.index() * 12 + Construction.effects(settlement).housing();
	}

	private static void judge(MinecraftServer server, KingdomsState state, Realm realm, Settlement settlement, int patience) {
		switch (Throne.unrest(settlement.satisfaction, realm.legitimacy)) {
			case REVOLT -> {
				settlement.angryDays++;

				if (settlement.angryDays >= patience) {
					Government.revolt(server, state, realm, settlement);
				} else {
					Chronicle.report(server, realm, "revolt_looming", settlement.name);
				}
			}
			case PROTESTS -> {
				if (settlement.angryDays == 0) {
					settlement.angryDays = 1;
					Chronicle.report(server, realm, "protests", settlement.name);
				}
			}
			default -> settlement.angryDays = 0;
		}
	}

	/** A villager ruler leans toward his temperament but reads the room. */
	private static TaxLevel chooseTax(Realm realm, List<Settlement> settlements, Aim aim) {
		double mood = settlements.stream().mapToDouble(settlement -> settlement.satisfaction).average().orElse(50);
		int wages = settlements.stream().mapToInt(Settlement::soldiers).sum();
		int wanted = realm.personality.preferredTax().ordinal();

		if (mood < 35) {
			wanted = Math.min(wanted, TaxLevel.LOW.ordinal());
		} else if (mood < 50) {
			wanted = Math.min(wanted, TaxLevel.NORMAL.ordinal());
		} else if (realm.treasury < wages * 2) {
			wanted = Math.max(wanted, TaxLevel.NORMAL.ordinal());
		}

		// Great plans cost money, and people who are content put up with it for a while.
		if (mood >= 58) {
			wanted = Math.min(wanted + aim.levy(), TaxLevel.values().length - 2);
		}

		int current = realm.tax.ordinal();
		return TaxLevel.values()[current + Integer.signum(wanted - current)];
	}
}
