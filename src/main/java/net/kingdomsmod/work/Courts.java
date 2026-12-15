package net.kingdomsmod.work;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.court.Captive;
import net.kingdomsmod.court.Court;
import net.kingdomsmod.court.CourtBook;
import net.kingdomsmod.court.Errand;
import net.kingdomsmod.court.Faith;
import net.kingdomsmod.court.Intrigue;
import net.kingdomsmod.court.Kin;
import net.kingdomsmod.court.Match;
import net.kingdomsmod.court.Noble;
import net.kingdomsmod.court.Plot;
import net.kingdomsmod.court.Succession;
import net.kingdomsmod.court.Title;
import net.kingdomsmod.naming.NameGenerator;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.Government;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.rule.TaxLevel;
import net.kingdomsmod.war.Cause;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/** The life at court: families, nobles, what they believe in and what they are plotting (GDD 5.3, 5.5, 5.6 and ch. 18). */
public final class Courts {
	private static final int CHILDREN = 3;
	private static final int FAMILY = 7;
	/** Loyalty of nobles whose town has just been conquered. */
	private static final double CONQUERED = 25;
	private static final double LIBERATED = 75;
	/** Days relatives abroad remember that a throne should have been theirs. */
	private static final int CLAIM = 40;
	/** How far a town comes over to the faith of its ruler in a day, where he pays preachers and where he does not. */
	private static final double PREACHING = 0.05;
	private static final double EXAMPLE = 0.004;
	private static final double INTOLERANCE = 0.5;
	/** Legitimacy lost by a ruler who turns away from the faith of his capital. */
	private static final double HERESY = 8;

	/** An officer people would follow. @param share part of all soldiers of the realm that are with him */
	record Officer(Soldier soldier, Settlement town, double share) {
	}

	private Courts() {
	}

	private static ThreadLocalRandom random() {
		return ThreadLocalRandom.current();
	}

	private static Personality someNature() {
		return Personality.values()[random().nextInt(Personality.values().length)];
	}

	/** A name nobody at court has yet, if there is one. */
	private static String someName(Realm realm, Court court, Culture culture) {
		String name = NameGenerator.person(culture, random());

		for (int i = 0; i < 12 && isTaken(realm, court, name); i++) {
			name = NameGenerator.person(culture, random());
		}

		return name;
	}

	private static boolean isTaken(Realm realm, Court court, String name) {
		return realm.ruler != null && realm.ruler.name().equals(name) || court.family().stream().anyMatch(kin -> kin.name.equals(name)) || court.nobles().stream().anyMatch(noble -> noble.name.equals(name));
	}

	// --- who is there ---------------------------------------------------------------------------

	/** The court of a realm, made up the first time anybody asks. */
	public static Court of(KingdomsState state, Realm realm) {
		Court court = state.court().court(realm.id);

		if (court == null) {
			court = new Court(faithOfCapital(state, realm));
			state.court().open(realm.id, court);
			found(state, realm, court);
			state.setDirty();
		}

		return court;
	}

	private static void found(KingdomsState state, Realm realm, Court court) {
		if (realm.ruler != null && realm.ruler.isPlayer()) {
			// His own house begins with him.
			realm.dynasty = realm.ruler.name();
		} else {
			raiseFamily(state, realm, court);
		}

		court.tolerant = !(realm.hasVillagerRuler() && random().nextDouble() < 0.25);

		for (Settlement town : state.settlementsOf(realm)) {
			int seats = town.id == realm.capitalId ? 2 : 1;

			for (long i = court.nobles().stream().filter(noble -> noble.town == town.id).count(); i < seats; i++) {
				ennoble(state, realm, court, town);
			}
		}
	}

	private static void raiseFamily(KingdomsState state, Realm realm, Court court) {
		for (int i = random().nextInt(1, 4); i > 0; i--) {
			Kin.Tie tie = i == 1 || random().nextBoolean() ? Kin.Tie.CHILD : Kin.Tie.RELATIVE;
			court.family().add(new Kin(state.court().takeId(), someName(realm, court, realm.culture), realm.dynasty, someNature(), random().nextInt(2, 40), tie));
		}
	}

	private static Noble ennoble(KingdomsState state, Realm realm, Court court, Settlement town) {
		Title title = random().nextDouble() < 0.5 ? Title.KNIGHT : random().nextDouble() < 0.75 ? Title.BARON : Title.COUNT;
		Noble noble = new Noble(state.court().takeId(), someName(realm, court, town.culture), NameGenerator.dynasty(town.culture, random()), someNature(), town.id, title, 50);
		noble.sway(Intrigue.target(title, noble.nature, climate(state, realm, court, noble)) - 50);
		court.nobles().add(noble);
		return noble;
	}

	/** Whether somebody sits in a cell, wherever that is. */
	public static boolean isAbsent(KingdomsState state, int person) {
		return state.court().captives().stream().anyMatch(captive -> captive.person() == person && captive.kind() != Captive.Kind.CAPTAIN && captive.kind() != Captive.Kind.SPY);
	}

	/** Nobles who can say something. */
	public static List<Noble> seated(KingdomsState state, Court court) {
		return court.nobles().stream().filter(noble -> !isAbsent(state, noble.id)).toList();
	}

	public static Optional<Succession.Claimant> heir(KingdomsState state, Realm realm) {
		return Succession.heir(of(state, realm), person -> isAbsent(state, person));
	}

	/** Name of somebody of a realm, {@link Match#RULER} included. */
	public static String name(KingdomsState state, Realm realm, int person) {
		if (person == Match.RULER) {
			return realm.ruler == null ? "?" : realm.ruler.fullName();
		}

		Court court = of(state, realm);
		Kin kin = court.kin(person);
		Noble noble = court.noble(person);
		return kin != null ? kin.fullName() : noble != null ? noble.fullName() : "?";
	}

	// --- faith ----------------------------------------------------------------------------------

	public static Faith faith(KingdomsState state, Settlement town) {
		Faith faith = state.court().faith(town.id);

		if (faith == null) {
			// Always the same for the same place, whoever comes by first.
			faith = Faith.of(town.originalCulture, new java.util.Random(town.startChunk * 31 + 7).nextDouble());
			state.court().believe(town.id, faith);
			state.setDirty();
		}

		return faith;
	}

	private static Faith faithOfCapital(KingdomsState state, Realm realm) {
		Settlement capital = state.settlement(realm.capitalId);
		return capital == null ? Faith.SUN : faith(state, capital);
	}

	/** The ruler turns to another faith. */
	public static void convert(MinecraftServer server, KingdomsState state, Realm realm, Faith faith) {
		Court court = of(state, realm);

		if (court.faith != faith) {
			court.faith = faith;

			if (faithOfCapital(state, realm) != faith) {
				realm.legitimacy = Math.max(0, realm.legitimacy - HERESY);
			}

			Chronicle.proclaim(server, List.of(realm), "conversion", realm.ruler == null ? realm.name : realm.ruler.fullName(), "@" + faith.translationKey());
			state.setDirty();
		}
	}

	private static void pray(MinecraftServer server, KingdomsState state, Realm realm, Court court) {
		boolean united = true;

		for (Settlement town : state.settlementsOf(realm)) {
			if (faith(state, town) == court.faith) {
				continue;
			}

			united = false;
			boolean preachers = !court.tolerant && !state.isOccupied(town) && realm.treasury >= 1;

			if (preachers) {
				realm.treasury -= 1;
				town.satisfaction = Math.max(0, town.satisfaction - INTOLERANCE);
			}

			if (state.court().preach(town.id, court.faith, preachers ? PREACHING : EXAMPLE)) {
				Chronicle.report(server, realm, "town_converted", town.name, "@" + court.faith.translationKey());
			}
		}

		if (united && !court.tolerant && realm.ruler != null) {
			realm.legitimacy = Math.min(100, realm.legitimacy + 0.3);
		}
	}

	/** What families and faiths do to the feelings between two realms. */
	static double friction(KingdomsState state, Realm one, Realm other) {
		Court first = of(state, one);
		Court second = of(state, other);
		return (state.court().areRelated(one.id, other.id) ? 14 : 0) + (first.faith == second.faith ? 4 : first.tolerant && second.tolerant ? -2 : -8);
	}

	// --- loyalty --------------------------------------------------------------------------------

	private static Intrigue.Climate climate(KingdomsState state, Realm realm, Court court, Noble noble) {
		Settlement town = state.settlement(noble.town);
		int traitors = (int) state.court().cells(realm.id).stream().filter(captive -> captive.kind() == Captive.Kind.TRAITOR).count();
		return new Intrigue.Climate(realm.legitimacy, realm.tax.ordinal() - TaxLevel.NORMAL.ordinal(), state.wars().weariness(realm.id), town == null ? 50 : town.satisfaction,
				state.court().isRelated(realm.id, noble.id), court.tolerant || town == null ? null : faith(state, town) == court.faith, traitors);
	}

	public static List<Intrigue.Reason> reasons(KingdomsState state, Realm realm, Noble noble) {
		return Intrigue.reasons(noble.title(), noble.nature, climate(state, realm, of(state, realm), noble));
	}

	private static double target(KingdomsState state, int realmId, Noble noble) {
		Realm realm = state.realm(realmId);
		Court court = state.court().court(realmId);
		return realm == null || court == null ? noble.loyalty() : Intrigue.target(noble.title(), noble.nature, climate(state, realm, court, noble));
	}

	/** How far the soldiers of a town would go for their ruler. */
	public static double fidelity(Realm realm, Settlement town) {
		return Intrigue.fidelity(town.satisfaction, realm.legitimacy, town.lastReport != null && town.lastReport.wagesPaid() + 0.01 < town.lastReport.wagesDue());
	}

	private static double fidelity(KingdomsState state, Realm realm) {
		Settlement capital = state.settlement(realm.capitalId);
		return capital == null ? 50 : fidelity(realm, capital);
	}

	private static @Nullable Officer mutineer(KingdomsState state, Realm realm) {
		List<Settlement> towns = state.settlementsOf(realm);
		double all = Math.max(1, towns.stream().mapToInt(town -> town.army.regulars()).sum());
		Officer best = null;

		for (Settlement town : towns) {
			Soldier leader = town.army.general() != null ? town.army.general()
					: town.army.soldiers().stream().filter(soldier -> !soldier.isHired() && town.army.isCaptain(soldier)).max(Comparator.comparingDouble(Soldier::points)).orElse(null);

			// A handful of guards does not take a palace.
			if (leader != null && town.army.regulars() >= 4 && Intrigue.mutinous(fidelity(realm, town), leader.points())) {
				Officer officer = new Officer(leader, town, town.army.regulars() / all);
				best = best == null || officer.share > best.share ? officer : best;
			}
		}

		return best;
	}

	// --- plots ----------------------------------------------------------------------------------

	private static void intrigue(MinecraftServer server, KingdomsState state, Realm realm, Court court) {
		if (realm.ruler == null) {
			court.plot = null;
			return;
		}

		List<Noble> nobles = seated(state, court);

		if (court.plot == null) {
			if (!KingdomsConfig.get().coups) {
				return;
			}

			Noble leader = Intrigue.ringleader(nobles);
			Officer officer = mutineer(state, realm);

			if (leader != null && random().nextDouble() < 0.25) {
				court.plot = new Plot(false, leader.id, leader.fullName(), leader.town, 0, false, false);
			} else if (officer != null && random().nextDouble() < 0.2) {
				court.plot = new Plot(true, officer.soldier.id, officer.soldier.name, officer.town.id, 0, false, false);
			}

			return;
		}

		if (!isWilling(state, realm, court, court.plot)) {
			if (court.plot.rumoured()) {
				Chronicle.tell(server, realm, Component.translatable("message.kingdoms.plot.over"));
			}

			court.plot = null;
			return;
		}

		Plot plot = court.plot.advance(Intrigue.pace(against(state, realm, court, court.plot), court.watch()));

		if (!plot.exposed() && random().nextDouble() < Intrigue.exposure(plot.progress(), court.watch())) {
			plot = plot.expose();
			Chronicle.tell(server, realm, Component.translatable(plot.soldiers() ? "message.kingdoms.plot.exposed.army" : "message.kingdoms.plot.exposed", plot.name()).withStyle(net.minecraft.ChatFormatting.RED));
		} else if (!plot.rumoured() && random().nextDouble() < Intrigue.rumour(plot.progress(), court.watch())) {
			plot = plot.whisper();
			Chronicle.tell(server, realm, Component.translatable(plot.soldiers() ? "message.kingdoms.plot.rumour.army" : "message.kingdoms.plot.rumour").withStyle(net.minecraft.ChatFormatting.RED));
		}

		court.plot = plot;

		if (plot.progress() >= 1) {
			strike(server, state, realm, court, random().nextDouble());
		}
	}

	private static @Nullable Soldier officer(KingdomsState state, Realm realm, Plot plot) {
		Settlement town = state.settlement(plot.town());
		return town == null || town.realmId != realm.id ? null : town.army.soldier(plot.leader());
	}

	/** Plotters give up once things get better, or their leader is gone. */
	private static boolean isWilling(KingdomsState state, Realm realm, Court court, Plot plot) {
		if (plot.soldiers()) {
			return officer(state, realm, plot) != null && fidelity(realm, state.settlement(plot.town())) < 48;
		}

		Noble leader = court.noble(plot.leader());
		return leader != null && !isAbsent(state, leader.id) && leader.loyalty() < Intrigue.DISLOYAL + 10;
	}

	/** Part of the court, or of the army, on the side of the plotters. */
	private static double against(KingdomsState state, Realm realm, Court court, Plot plot) {
		if (!plot.soldiers()) {
			return Intrigue.opposition(seated(state, court));
		}

		Settlement town = state.settlement(plot.town());
		double all = Math.max(1, state.settlementsOf(realm).stream().mapToInt(each -> each.army.regulars()).sum());
		return town == null ? 0 : town.army.regulars() / all;
	}

	/** Tonight is the night. @param roll from 0 to 1, the lower the better for the plotters */
	public static boolean strike(MinecraftServer server, KingdomsState state, Realm realm, Court court, double roll) {
		Plot plot = court.plot;
		court.plot = null;

		if (plot == null || realm.ruler == null) {
			return false;
		}

		Noble noble = plot.soldiers() ? null : court.noble(plot.leader());
		Soldier officer = plot.soldiers() ? officer(state, realm, plot) : null;

		if (noble == null && officer == null) {
			return false;
		}

		boolean won = roll < Intrigue.coup(against(state, realm, court, plot), fidelity(state, realm), realm.legitimacy, plot.exposed());

		if (won) {
			if (noble != null) {
				Government.usurp(server, state, realm, noble.name, noble.house, noble.nature, false);
				court.dismiss(noble);
			} else {
				state.settlement(plot.town()).army.remove(officer.id);
				Government.usurp(server, state, realm, officer.name, NameGenerator.dynasty(realm.culture, random()), random().nextBoolean() ? Personality.MILITARIST : Personality.AMBITIOUS, true);
			}
		} else {
			arrest(state, realm, plot);
			realm.legitimacy = Math.min(100, realm.legitimacy + 5);
			Chronicle.proclaim(server, List.of(realm), plot.soldiers() ? "coup_army_failed" : "coup_failed", plot.name(), realm.ruler.fullName(), realm.name);
		}

		state.setDirty();
		return won;
	}

	private static void arrest(KingdomsState state, Realm realm, Plot plot) {
		if (plot.soldiers()) {
			Soldier officer = officer(state, realm, plot);

			if (officer != null) {
				state.settlement(plot.town()).army.remove(officer.id);
			}
		}

		state.court().capture(Captive.Kind.TRAITOR, plot.name(), realm.id, realm.id, plot.soldiers() ? 0 : plot.leader());
	}

	/** Puts the head of an unmasked plot behind bars. @return whether there was one */
	public static boolean arrestPlotter(MinecraftServer server, KingdomsState state, Realm realm) {
		Court court = of(state, realm);

		if (court.plot == null || !court.plot.exposed()) {
			return false;
		}

		arrest(state, realm, court.plot);
		Chronicle.report(server, realm, "plotter_arrested", court.plot.name(), realm.name);
		court.plot = null;
		state.setDirty();
		return true;
	}

	/** Puts a noble behind bars. Without proof the others take it badly. */
	public static void arrest(MinecraftServer server, KingdomsState state, Realm realm, Noble noble) {
		Court court = of(state, realm);

		if (court.plot != null && !court.plot.soldiers() && court.plot.leader() == noble.id) {
			if (court.plot.exposed()) {
				arrestPlotter(server, state, realm);
				return;
			}

			// The ruler had a feeling, and was right.
			court.plot = null;
			Chronicle.tell(server, realm, Component.translatable("message.kingdoms.plot.guessed", noble.fullName()));
		} else {
			seated(state, court).stream().filter(other -> other != noble).forEach(other -> other.sway(-10));
			realm.legitimacy = Math.max(0, realm.legitimacy - 4);
		}

		state.court().capture(Captive.Kind.TRAITOR, noble.fullName(), realm.id, realm.id, noble.id);
		Chronicle.report(server, realm, "noble_arrested", noble.fullName(), realm.name);
		state.setDirty();
	}

	// --- favours --------------------------------------------------------------------------------

	public static boolean gift(KingdomsState state, Realm realm, Noble noble, double coins) {
		if (coins <= 0 || realm.treasury < coins) {
			return false;
		}

		realm.treasury -= coins;
		noble.gift(coins);
		state.setDirty();
		return true;
	}

	public static boolean promote(MinecraftServer server, KingdomsState state, Realm realm, Noble noble) {
		int cost = noble.title().next().cost();

		if (noble.title().isHighest() || realm.treasury < cost) {
			return false;
		}

		realm.treasury -= cost;
		noble.promote();
		// Others wonder why it was not them.
		seated(state, of(state, realm)).stream().filter(other -> other != noble && other.title().ordinal() < noble.title().ordinal()).forEach(other -> other.sway(-3));
		Chronicle.report(server, realm, "noble_promoted", noble.fullName(), "@" + noble.title().translationKey(), realm.name);
		state.setDirty();
		return true;
	}

	/** Names an heir, or takes it back if he already was. */
	public static void nameHeir(MinecraftServer server, KingdomsState state, Realm realm, int person) {
		Court court = of(state, realm);
		Noble noble = court.noble(person);

		if (court.heir() == person) {
			court.name(0);
		} else {
			court.name(person);

			if (noble != null) {
				noble.sway(15);
			}

			if (court.heir() != 0) {
				Chronicle.report(server, realm, "heir_named", name(state, realm, person), realm.name);
			}
		}

		state.setDirty();
	}

	// --- thrones --------------------------------------------------------------------------------

	/** The heir takes over: everything else at court stays as it is. @return the new house, if it is another one */
	public static void succeed(KingdomsState state, Realm realm, Succession.Claimant heir) {
		Court court = of(state, realm);

		if (heir.kin()) {
			state.court().ascend(realm.id, heir.id());
		} else {
			state.court().part(realm.id, Match.RULER);
			state.court().partNoble(realm.id, heir.id());
		}

		court.ascend(heir.id());
	}

	/** Somebody from outside sits on the throne now: the old family leaves and the nobles wait and see. */
	public static void newHouse(KingdomsState state, Realm realm, double shock) {
		Court court = of(state, realm);
		state.court().scatter(realm.id);
		court.plot = null;
		court.nobles().forEach(noble -> noble.sway(-shock));

		if (realm.ruler != null && realm.ruler.isPlayer()) {
			realm.dynasty = realm.ruler.name();
		} else if (realm.ruler != null) {
			raiseFamily(state, realm, court);
		}
	}

	/** A marriage across the border ends with somebody's death or fall, and the other side should hear of it. */
	public static void mourn(MinecraftServer server, KingdomsState state, Realm realm, int person) {
		for (Match match : state.court().matches()) {
			Realm other = !match.isForeign() || !match.has(realm.id, person) ? null : state.realm(match.realm() == realm.id ? match.otherRealm() : match.realm());

			if (other != null) {
				boolean first = match.realm() == realm.id;
				Chronicle.tell(server, other, Component.translatable("message.kingdoms.wedding.over", first ? match.otherName() : match.name(), first ? match.name() : match.otherName(), realm.name));
			}
		}
	}

	/** A ruler has died and nobody knows who comes next. Relatives abroad hear of it too. */
	public static void crisis(MinecraftServer server, KingdomsState state, Realm realm) {
		Chronicle.proclaim(server, List.of(realm), "succession_crisis", realm.name);

		for (Match match : List.copyOf(state.court().matches())) {
			Realm other = !match.isForeign() ? null : match.realm() == realm.id ? state.realm(match.otherRealm()) : match.otherRealm() == realm.id ? state.realm(match.realm()) : null;

			if (other != null) {
				state.wars().resent(other.id, realm.id, Cause.INHERITANCE, state.lastDay() + CLAIM);
				Chronicle.report(server, other, "inheritance", other.name, realm.name);
			}
		}
	}

	public static Optional<Succession.Outcome> decide(KingdomsState state, Realm realm) {
		List<Succession.Claimant> claimants = Succession.claimants(of(state, realm), person -> isAbsent(state, person));
		return Succession.decide(claimants, random().doubles(claimants.size()).toArray());
	}

	/** A town has changed hands, and the nobles who have their seat there with it. */
	public static void follow(KingdomsState state, Realm former, Realm now, Settlement town) {
		CourtBook book = state.court();
		Court old = former == null ? null : book.court(former.id);
		List<Noble> moving = old == null ? List.of() : old.nobles().stream().filter(noble -> noble.town == town.id).toList();
		Court court = book.court(now.id);

		for (Noble noble : moving) {
			old.dismiss(noble);
			book.partNoble(former.id, noble.id);
			// Whoever had him in a cell lets him go, or keeps a man who matters to somebody else now.
			book.captives().stream().filter(captive -> captive.person() == noble.id).toList().forEach(book::release);
		}

		if (court == null) {
			court = new Court(faith(state, town));
			book.open(now.id, court);
			adopt(court, moving, LIBERATED);
			found(state, now, court);
		} else {
			adopt(court, moving, CONQUERED);
		}
	}

	private static void adopt(Court court, List<Noble> nobles, double loyalty) {
		for (Noble noble : nobles) {
			noble.sway(loyalty - noble.loyalty());
			court.nobles().add(noble);
		}
	}

	/** Somebody of the court has been killed in front of everybody. */
	public static void killed(MinecraftServer server, KingdomsState state, Realm realm, int person, @Nullable Realm killer, String killerName) {
		Court court = of(state, realm);
		Kin kin = court.kin(person);
		Noble noble = court.noble(person);

		if (kin == null && noble == null) {
			return;
		}

		String name = name(state, realm, person);
		mourn(server, state, realm, person);
		remove(state, realm, person);
		Chronicle.proclaim(server, List.of(realm), killerName.isEmpty() ? "courtier_died" : "courtier_killed", name, realm.name, killerName);

		if (killer == realm) {
			seated(state, court).forEach(other -> other.sway(-14));
			realm.legitimacy = Math.max(0, realm.legitimacy - 6);
		} else if (killer != null) {
			Diplomacy.offend(state, killer, realm, kin == null ? 18 : 30, kin == null ? 4 : 7);

			if (kin != null && !Wars.areAtWar(state, killer, realm)) {
				state.wars().resent(realm.id, killer.id, Cause.REGICIDE, state.lastDay() + CLAIM);
			}
		}

		state.setDirty();
	}

	/** Death takes somebody out of the books. */
	static void remove(KingdomsState state, Realm realm, int person) {
		Court court = of(state, realm);
		Kin kin = court.kin(person);
		Noble noble = court.noble(person);

		if (kin != null) {
			state.court().part(realm.id, person);
			court.lose(kin);
		}

		if (noble != null) {
			state.court().partNoble(realm.id, person);
			court.dismiss(noble);
		}
	}

	// --- a day ----------------------------------------------------------------------------------

	public static void passDay(MinecraftServer server, KingdomsState state) {
		CourtBook book = state.court();
		state.realms().forEach(realm -> of(state, realm));
		List<Errand> due = book.passDay((realm, noble) -> target(state, realm, noble), (realm, kin) -> {
			Realm home = state.realm(realm);

			if (home != null) {
				Chronicle.tell(server, home, Component.translatable("message.kingdoms.court.grown", kin.fullName()));
			}
		});

		for (Realm realm : List.copyOf(state.realms())) {
			if (state.realm(realm.id) == null || state.settlementsOf(realm).isEmpty()) {
				continue;
			}

			Court court = of(state, realm);
			guard(server, realm, court);
			grow(server, state, realm, court);
			pray(server, state, realm, court);

			if (realm.hasVillagerRuler()) {
				manage(server, state, realm, court);
			}

			intrigue(server, state, realm, court);
		}

		Weddings.passDay(server, state);
		Prisons.passDay(server, state);
		due.forEach(errand -> Spies.arrive(server, state, errand));
		Spies.passDay(server, state);
	}

	/** People who keep their ears open want to be paid. */
	private static void guard(MinecraftServer server, Realm realm, Court court) {
		double price = Court.price(court.watch());

		if (realm.treasury >= price) {
			realm.treasury -= price;
		} else {
			court.setWatch(court.watch() - 1);
			Chronicle.tell(server, realm, Component.translatable("message.kingdoms.court.watch_unpaid"));
		}
	}

	/** Children are born, distant relatives lose touch, and empty seats are filled. */
	private static void grow(MinecraftServer server, KingdomsState state, Realm realm, Court court) {
		long children = court.family().stream().filter(kin -> kin.tie() == Kin.Tie.CHILD).count();
		boolean married = state.court().match(realm.id, Match.RULER) != null;
		double chance = married ? 0.1 : realm.hasVillagerRuler() ? 0.03 : 0;

		if (realm.ruler != null && children < CHILDREN && random().nextDouble() < chance) {
			Kin child = new Kin(state.court().takeId(), someName(realm, court, realm.culture), realm.dynasty, someNature(), 0, Kin.Tie.CHILD);
			court.family().add(child);
			Chronicle.tell(server, realm, Component.translatable("message.kingdoms.court.born", child.fullName()));
		}

		if (court.family().size() > FAMILY) {
			court.family().stream().filter(kin -> kin.tie() == Kin.Tie.RELATIVE && state.court().match(realm.id, kin.id) == null && kin.id != court.heir() && !isAbsent(state, kin.id)).max(Comparator.comparingInt(Kin::age))
					.ifPresent(court::lose);
		}

		for (Settlement town : state.settlementsOf(realm)) {
			if (court.nobles().stream().noneMatch(noble -> noble.town == town.id) && random().nextDouble() < 0.12) {
				Noble noble = ennoble(state, realm, court, town);
				Chronicle.tell(server, realm, Component.translatable("message.kingdoms.court.new_house", noble.fullName(), town.name));
			}
		}
	}

	/** What a villager king does to keep his crown. */
	private static void manage(MinecraftServer server, KingdomsState state, Realm realm, Court court) {
		Plot plot = court.plot;
		court.setWatch(plot != null && plot.rumoured() && realm.treasury > 20 ? 3 : realm.treasury > 80 ? 1 : 0);

		if (plot != null && plot.exposed()) {
			arrestPlotter(server, state, realm);
			return;
		}

		seated(state, court).stream().min(Comparator.comparingDouble(Noble::loyalty)).filter(noble -> noble.loyalty() < Intrigue.DISLOYAL + 8).ifPresent(noble -> {
			if (realm.treasury > 120 && !noble.title().isHighest()) {
				promote(server, state, realm, noble);
			} else if (realm.treasury > 50) {
				gift(state, realm, noble, 12);
			}
		});

		// A wise king thinks of tomorrow: without children he picks the most loyal of his nobles.
		if (heir(state, realm).isEmpty() && realm.personality != Personality.AMBITIOUS) {
			List<Noble> loyal = new ArrayList<>(seated(state, court));
			loyal.stream().filter(noble -> noble.loyalty() > 70).max(Comparator.comparingDouble(Noble::loyalty)).ifPresent(noble -> {
				if (random().nextDouble() < 0.1) {
					court.name(noble.id);
				}
			});
		}
	}
}
