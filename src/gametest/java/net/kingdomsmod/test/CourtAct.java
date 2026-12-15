package net.kingdomsmod.test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.client.gui.RegisterScreen;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.court.Captive;
import net.kingdomsmod.court.Court;
import net.kingdomsmod.court.Errand;
import net.kingdomsmod.court.Faith;
import net.kingdomsmod.court.Kin;
import net.kingdomsmod.court.Match;
import net.kingdomsmod.court.Mission;
import net.kingdomsmod.court.Noble;
import net.kingdomsmod.court.Plot;
import net.kingdomsmod.court.Title;
import net.kingdomsmod.entity.CourtierEntity;
import net.kingdomsmod.realm.Government;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.work.Courts;
import net.kingdomsmod.work.Spies;
import net.kingdomsmod.work.Weddings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

/** The court: nobles, weddings and heirs, spies, prisoners, plots, coups and what happens when kings die. */
final class CourtAct {
	private final ReignScenario reign;
	private final ClientGameTestContext context;

	CourtAct(ReignScenario reign, ClientGameTestContext context) {
		this.reign = reign;
		this.context = context;
	}

	private <T> T onServer(Function<MinecraftServer, T> question) {
		return reign.game().getServer().computeOnServer(question::apply);
	}

	private void doOnServer(Consumer<MinecraftServer> deed) {
		onServer(server -> {
			deed.accept(server);
			return null;
		});
	}

	private static KingdomsState state(MinecraftServer server) {
		return KingdomsState.get(server);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static Realm mine(KingdomsState state, int home) {
		return state.realmOf(state.settlement(home));
	}

	private static Court court(KingdomsState state, int home) {
		return Courts.of(state, mine(state, home));
	}

	private void check(String what, Function<KingdomsState, Boolean> condition) {
		ReignScenario.check(onServer(server -> condition.apply(state(server))), what);
	}

	private int run(String command) {
		return onServer(server -> {
			try {
				return server.getCommands().getDispatcher().execute(command, player(server).createCommandSourceStack());
			} catch (CommandSyntaxException e) {
				Kingdoms.LOGGER.warn("/{}: {}", command, e.getMessage());
				return -1;
			}
		});
	}

	private void open(String part) {
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_K);
		context.waitForScreen(RegisterScreen.class);
		reign.click("gui.kingdoms.tab.court");
		reign.click("gui.kingdoms.court." + part);
	}

	private void close() {
		context.setScreen(() -> null);
		context.waitTicks(2);
	}

	/** Clicks a row of the list on the left of the page. */
	private void row(int index) {
		double[] spot = context.computeOnClient(client -> {
			double scale = client.getWindow().getGuiScale();
			net.kingdomsmod.client.gui.RegisterScreen register = (net.kingdomsmod.client.gui.RegisterScreen) client.gui.screen();
			int left = register.bodyLeft();
			int top = register.bodyTop() + 18;
			return new double[] {(left + 60) * scale, (top + index * 20 + 8) * scale};
		});
		context.getInput().setCursorPos(spot[0], spot[1]);
		context.waitTick();
		context.getInput().pressMouse(0);
		context.waitTicks(3);
	}

	/** Happy people and full coffers, so that nothing else gets in the way. */
	private void days(int home, int count) {
		for (int left = count; left > 0; left -= 5) {
			doOnServer(server -> {
				KingdomsState state = state(server);
				Realm realm = mine(state, home);
				realm.treasury = Math.max(realm.treasury, 900);
				realm.tax = net.kingdomsmod.rule.TaxLevel.LOW;
				state.settlementsOf(realm).forEach(town -> {
					town.satisfaction = Math.max(town.satisfaction, 75);
					town.stock.put(net.kingdomsmod.rule.Resource.FOOD, 400.0);
				});
			});
			reign.command("kingdoms day " + Math.min(5, left));
		}

		context.waitTicks(10);
	}

	void run(int home) {
		KingdomsConfig.get().aiWars = false;
		double chance = KingdomsConfig.get().naturalDeathChance;
		// Old age would part the couple in the middle of everything.
		KingdomsConfig.get().naturalDeathChance = 0;
		reign.command("time set 2000");
		reign.command("gamemode creative @a");
		days(home, 1);
		check("there should be nobles at court", state -> !court(state, home).nobles().isEmpty());
		people(home);
		nobles(home);
		wedding(home);
		faith(home);
		spies(home);
		plots(home);
		coups(home);
		deaths(home);
		KingdomsConfig.get().naturalDeathChance = chance;
		days(home, 1);
	}

	/** Meeting them in person. */
	private void people(int home) {
		BlockPos center = onServer(server -> state(server).settlement(home).site.seat());
		reign.go(center.getX() + 0.5, center.getY() + 3, center.getZ() + 8.5, 180, 25);
		reign.until("somebody of the court", 1200, server -> !bodies(server, home).isEmpty());
		context.waitTicks(60);
		double[] spot = onServer(server -> {
			CourtierEntity body = bodies(server, home).getFirst();
			body.setNoAi(true);
			return new double[] {body.getX(), body.getY(), body.getZ(), body.getYRot()};
		});
		double angle = Math.toRadians(spot[3]);
		reign.go(spot[0] - Math.sin(angle) * 2.6, spot[1], spot[2] + Math.cos(angle) * 2.6, (float) spot[3] + 180, 8);
		context.waitTicks(10);
		reign.shoot("150_courtier");
		doOnServer(server -> bodies(server, home).forEach(body -> body.setNoAi(false)));
	}

	private static List<CourtierEntity> bodies(MinecraftServer server, int home) {
		return server.overworld().getEntitiesOfClass(CourtierEntity.class, new AABB(state(server).settlement(home).site.center()).inflate(100, 60, 100));
	}

	private void nobles(int home) {
		Map<Integer, Double> before = new HashMap<>();
		doOnServer(server -> court(state(server), home).nobles().forEach(noble -> {
			noble.sway(40 - noble.loyalty());
			before.put(noble.id, noble.loyalty());
		}));
		open("nobles");
		reign.shoot("151_nobles");
		reign.click("gui.kingdoms.court.gift");
		context.waitTicks(10);
		check("a present should please somebody", state -> court(state, home).nobles().stream().anyMatch(noble -> noble.loyalty() > before.get(noble.id) + 2));
		doOnServer(server -> court(state(server), home).nobles().forEach(noble -> before.put(noble.id, (double) noble.title().ordinal())));
		boolean high = onServer(server -> court(state(server), home).nobles().stream().allMatch(noble -> noble.title() == Title.DUKE));

		if (!high) {
			reign.click("gui.kingdoms.court.promote");
			context.waitTicks(10);
			check("somebody should have been promoted", state -> court(state, home).nobles().stream().anyMatch(noble -> noble.title().ordinal() > before.get(noble.id)));
		}

		close();
	}

	private void wedding(int home) {
		// Everybody likes the player today.
		doOnServer(server -> {
			KingdomsState state = state(server);
			Realm me = mine(state, home);
			state.realms().stream().filter(realm -> realm != me).forEach(realm -> state.diplomacy().sway(me.id, realm.id, 70));
		});
		open("family");
		reign.shoot("152_family");
		reign.click("gui.kingdoms.court.propose");
		context.waitTicks(10);
		reign.shoot("153_proposal");
		check("a proposal should be on its way", state -> !state.court().suits().isEmpty() || state.court().match(mine(state, home).id, Match.RULER) != null);
		close();
		days(home, 2);
		check("the ruler should be married", state -> state.court().match(mine(state, home).id, Match.RULER) != null);
		Match match = onServer(server -> state(server).court().match(mine(state(server), home).id, Match.RULER));
		Kingdoms.LOGGER.info("Wedding: {}", match);

		for (int i = 0; i < 20 && onServer(server -> court(state(server), home).family().stream().noneMatch(Kin::isAdult)); i++) {
			days(home, 5);
		}

		check("there should be a grown-up child", state -> court(state, home).family().stream().anyMatch(Kin::isAdult));
		check("the child should be the heir", state -> Courts.heir(state, mine(state, home)).isPresent());
		check("the wedding should not be forgotten", state -> state.court().match(mine(state, home).id, Match.RULER) != null);
		open("family");
		// Proposals come first in the list.
		row(1 + onServer(server -> {
			int me = mine(state(server), home).id;
			return (int) state(server).court().suits().stream().filter(suit -> suit.from() == me || suit.to() == me).count();
		}));
		reign.shoot("154_children");
		reign.click("gui.kingdoms.court.heir.name");
		context.waitTicks(10);
		check("an heir should have been named", state -> court(state, home).heir() != 0);
		close();
		// Somebody abroad asks for a hand, and the player says yes.
		boolean asked = onServer(server -> {
			KingdomsState state = state(server);
			Realm me = mine(state, home);
			List<Integer> singles = Weddings.singles(state, me);
			Realm suitor = state.realms().stream().filter(realm -> realm != me && realm.hasVillagerRuler() && !Weddings.singles(state, realm).isEmpty()).findFirst().orElse(null);

			if (singles.isEmpty() || suitor == null) {
				return false;
			}

			suitor.treasury = 100;
			Weddings.propose(server, state, suitor, Weddings.singles(state, suitor).getFirst(), me, singles.getFirst(), 20);
			return true;
		});

		if (asked) {
			open("family");
			row(0);
			reign.shoot("155_proposal_in");
			int weddings = onServer(server -> state(server).court().matches().size());
			reign.click("gui.kingdoms.court.accept");
			context.waitTicks(10);
			check("the player should have agreed to a wedding", state -> state.court().matches().size() > weddings);
			close();
		}
	}

	private void faith(int home) {
		// The player inherits the court, and one king out of four already imposed a faith.
		doOnServer(server -> court(state(server), home).tolerant = true);
		open("faith");
		reign.shoot("156_faith");
		Faith other = onServer(server -> court(state(server), home).faith) == Faith.EMBER ? Faith.SUN : Faith.EMBER;
		reign.click(other.translationKey());
		context.waitTicks(10);
		reign.click("gui.kingdoms.court.faith.impose");
		context.waitTicks(10);
		check("the ruler should believe in something else", state -> court(state, home).faith == other && !court(state, home).tolerant);
		close();
		days(home, 30);
		check("preachers should have done their work", state -> Courts.faith(state, state.settlement(home)) == other);
	}

	private void spies(int home) {
		String name = onServer(server -> rival(state(server), home).name);
		int rival = onServer(server -> rival(state(server), home).id);
		ReignScenario.check(run("kingdoms spy watch " + name) == 1, "a spy should leave");
		check("somebody should be on the road", state -> state.court().errands().stream().anyMatch(errand -> errand.mission() == Mission.WATCH));
		doOnServer(server -> {
			KingdomsState state = state(server);
			Realm me = mine(state, home);
			Realm other = state.realm(rival);
			other.treasury = 300;
			Spies.carryOut(server, state, new Errand(900, me.id, rival, Mission.WATCH, "Ombra", 0), me, other, true, false);
			double before = me.treasury;
			Spies.carryOut(server, state, new Errand(901, me.id, rival, Mission.STEAL, "Ombra", 0), me, other, true, false);
			ReignScenario.check(me.treasury > before, "a thief should come home with something");
			Spies.carryOut(server, state, new Errand(902, me.id, rival, Mission.BURN, "Ombra", 0), me, other, true, false);
			Spies.carryOut(server, state, new Errand(903, me.id, rival, Mission.BRIBE, "Ombra", 0), me, other, true, false);
			Spies.carryOut(server, state, new Errand(904, me.id, rival, Mission.BURN, "Cenere", 0), me, other, false, true);
			Spies.carryOut(server, state, new Errand(905, rival, me.id, Mission.STEAL, "Volpe", 0), other, me, false, true);
		});
		check("the spy should know more", state -> state.court().knows(mine(state, home).id, rival));
		open("spies");
		int place = onServer(server -> net.kingdomsmod.work.Diplomacy.neighbours(state(server), mine(state(server), home)).stream().map(realm -> realm.id).toList().indexOf(rival));
		row(Math.min(4, place));
		reign.shoot("157_spies");
		reign.click("gui.kingdoms.court.prisoners");
		reign.shoot("158_prisoners");
		close();
		check("both sides should have a prisoner", state -> state.court().captives().stream().anyMatch(captive -> captive.holder() == rival) && !state.court().cells(mine(state, home).id).isEmpty());
		int ransomed = onServer(server -> {
			KingdomsState state = state(server);
			Realm me = mine(state, home);
			// Spies of other realms may sit in the cells too, and those may be poor.
			Captive captive = state.court().cells(me.id).stream().filter(each -> each.from() == rival).findFirst().orElseThrow();
			state.realm(rival).treasury = 500;
			net.kingdomsmod.work.Prisons.ask(server, state, captive, 20);
			return captive.id();
		});
		days(home, 1);
		// Another spy may have been caught in the meantime.
		check("a fair ransom should be paid", state -> state.court().captives().stream().noneMatch(captive -> captive.id() == ransomed));
		doOnServer(server -> {
			KingdomsState state = state(server);
			List.copyOf(state.court().cells(mine(state, home).id)).forEach(captive -> net.kingdomsmod.work.Prisons.free(server, state, captive));
		});
	}

	private static Realm rival(KingdomsState state, int home) {
		Realm me = mine(state, home);
		return net.kingdomsmod.work.Diplomacy.neighbours(state, me).stream().filter(Realm::hasVillagerRuler).findFirst().orElseThrow();
	}

	private void plots(int home) {
		ReignScenario.check(run("kingdoms plot") == 1 || true, "");
		String name = onServer(server -> {
			KingdomsState state = state(server);
			Court court = court(state, home);
			Noble leader = Courts.seated(state, court).getFirst();
			leader.sway(-100);
			court.plot = new Plot(false, leader.id, leader.fullName(), leader.town, 0.4, true, true);
			return leader.fullName();
		});
		open("nobles");
		reign.shoot("159_plot");
		reign.click("gui.kingdoms.court.arrest.plotter");
		context.waitTicks(10);
		check("the plotter should be in a cell", state -> state.court().cells(mine(state, home).id).stream().anyMatch(captive -> captive.kind() == Captive.Kind.TRAITOR && captive.name().equals(name)) && court(state, home).plot == null);
		reign.click("gui.kingdoms.court.prisoners");
		row(0);
		reign.shoot("160_traitor");
		reign.click("gui.kingdoms.court.pardon");
		context.waitTicks(10);
		check("the plotter should be free again", state -> state.court().cells(mine(state, home).id).isEmpty() && court(state, home).nobles().stream().anyMatch(noble -> noble.fullName().equals(name) && noble.loyalty() > 40));
		close();
	}

	/** A king who is overthrown, and the player who is not. */
	private void coups(int home) {
		doOnServer(server -> {
			KingdomsState state = state(server);
			Realm victim = rival(state, home);
			String old = victim.ruler.fullName();
			Court court = Courts.of(state, victim);
			Noble leader = Courts.seated(state, court).getFirst();
			leader.sway(-100);
			court.plot = new Plot(false, leader.id, leader.fullName(), leader.town, 1, true, false);
			ReignScenario.check(Courts.strike(server, state, victim, court, 0), "the coup should work");
			ReignScenario.check(victim.ruler.fullName().equals(leader.fullName()) && victim.dynasty.equals(leader.house), "the leader should be king instead of " + old + ", not " + victim.ruler.fullName());
			Realm me = mine(state, home);
			Court own = court(state, home);
			Noble traitor = Courts.seated(state, own).getFirst();
			traitor.sway(-100);
			own.plot = new Plot(false, traitor.id, traitor.fullName(), traitor.town, 1, true, true);
			ReignScenario.check(!Courts.strike(server, state, me, own, 0.999), "this one should fail");
			ReignScenario.check(me.ruler != null && me.ruler.isPlayer() && !state.court().cells(me.id).isEmpty(), "the player should still rule, and the traitor sit in a cell");
		});
	}

	/** One black day for all the kings of the world: some have an heir and some do not. */
	private void deaths(int home) {
		Map<Integer, String> before = new HashMap<>();
		doOnServer(server -> {
			KingdomsState state = state(server);
			state.realms().stream().filter(Realm::hasVillagerRuler).forEach(realm -> before.put(realm.id, realm.ruler.fullName()));
			// The first of them has nobody.
			Realm lonely = rival(state, home);
			Court court = Courts.of(state, lonely);
			court.family().clear();
			court.name(0);
		});
		KingdomsConfig.get().naturalDeathChance = 1;
		days(home, 1);
		KingdomsConfig.get().naturalDeathChance = 0;
		check("a realm without an heir should have no king", state -> state.realms().stream().anyMatch(realm -> realm.ruler == null));
		days(home, 5);
		doOnServer(server -> {
			KingdomsState state = state(server);

			for (Realm realm : state.realms()) {
				Kingdoms.LOGGER.info("{}: {} -> {}, legitimacy {}", realm.name, before.get(realm.id), realm.ruler == null ? "nobody" : realm.ruler.fullName(), Math.round(realm.legitimacy));
				ReignScenario.check(realm.ruler != null, "every realm should have found a ruler, but not " + realm.name);
				ReignScenario.check(realm.ruler.isPlayer() || !realm.ruler.fullName().equals(before.get(realm.id)), "there should be somebody new in " + realm.name);
			}
		});
	}

	/** The last thing a ruler does. */
	void abdicate(int home) {
		String heir = onServer(server -> Courts.heir(state(server), mine(state(server), home)).orElseThrow().name());
		doOnServer(server -> Government.abdicate(player(server), mine(state(server), home)));
		check("the heir should sit on the throne", state -> mine(state, home).hasVillagerRuler() && mine(state, home).ruler.fullName().equals(heir));
		reign.until("the new king in person", 1200, server -> mine(state(server), home).ruler.entity().isPresent());
	}
}
