package net.kingdomsmod.test;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.build.Obstacle;
import net.kingdomsmod.client.gui.MapScreen;
import net.kingdomsmod.client.gui.RegisterScreen;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.land.Outpost;
import net.kingdomsmod.progress.Happening;
import net.kingdomsmod.progress.Research;
import net.kingdomsmod.realm.ChronicleEntry;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.TaxLevel;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.Events;
import net.kingdomsmod.work.Lands;
import net.kingdomsmod.work.Scholars;
import net.kingdomsmod.work.Wonders;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** Scholars at work, good and bad days, robbers at the gates, a wonder and a village that was not there before. */
final class ProgressAct {
	private static final String COLOSSUS = "kingdoms:colossus";

	private final ReignScenario reign;
	private final ClientGameTestContext context;

	ProgressAct(ReignScenario reign, ClientGameTestContext context) {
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

	private void succeeds(String command) {
		int result = run(command);
		ReignScenario.check(result > 0, "/" + command + " should work, but returned " + result);
	}

	private void open(String part) {
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_K);
		context.waitForScreen(RegisterScreen.class);
		reign.click("gui.kingdoms.tab.progress");
		context.computeOnClient(client -> {
			// With something waiting the label carries a number, and is no longer the plain text.
			client.gui.screen().children().stream().filter(net.minecraft.client.gui.components.AbstractButton.class::isInstance).map(net.minecraft.client.gui.components.AbstractButton.class::cast)
					.filter(button -> button.getMessage().getString().startsWith(net.minecraft.network.chat.Component.translatable("gui.kingdoms.progress." + part).getString())).findFirst().orElseThrow().onPress(null);
			return null;
		});
		context.waitTicks(3);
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

	private void feed(int home) {
		doOnServer(server -> {
			KingdomsState state = state(server);
			Realm realm = mine(state, home);
			realm.treasury = Math.max(realm.treasury, 2000);
			realm.tax = TaxLevel.LOW;
			state.settlementsOf(realm).forEach(town -> {
				town.satisfaction = Math.max(town.satisfaction, 75);

				for (Resource resource : Resource.values()) {
					town.stock.merge(resource, 900.0, Math::max);
				}
			});
		});
	}

	private void days(int home, int count) {
		for (int left = count; left > 0; left -= 5) {
			feed(home);
			reign.command("kingdoms day " + Math.min(5, left));
		}

		context.waitTicks(10);
	}

	private void above(int town, double height) {
		double[] center = onServer(server -> {
			var site = state(server).settlement(town).site.center();
			return new double[] {site.getX(), site.getY(), site.getZ()};
		});
		reign.go(center[0] + 26, center[1] + height, center[2] + 26, 135, 35);
		context.waitTicks(20);
	}

	void run(int village, int city) {
		KingdomsConfig.get().aiWars = false;
		KingdomsConfig.get().events = false;
		reign.command("time set 2000");
		reign.command("gamemode spectator @a");
		above(city, 22);
		feed(city);
		research(city);
		badDays(city);
		goodDays(city);
		robbers(city);
		wonders(city);
		settlers(village);
		manyDays(city);
	}

	// --- research -------------------------------------------------------------------------------

	private void research(int city) {
		Kingdoms.LOGGER.info("The realm knows {} and learns {} a day", onServer(server -> Scholars.of(state(server), mine(state(server), city)).known()), onServer(server -> Scholars.insight(state(server), mine(state(server), city))));
		open("research");
		reign.shoot("170_research");
		reign.click("gui.kingdoms.progress.begin");
		context.waitTicks(10);
		check("the scholars should have something to do", state -> !Scholars.of(state, mine(state, city)).current().isEmpty());
		reign.shoot("171_research_begun");
		close();
		String subject = onServer(server -> Scholars.of(state(server), mine(state(server), city)).current());
		int days = 0;

		while (days < 60 && !onServer(server -> Scholars.of(state(server), mine(state(server), city)).knows(subject))) {
			days(city, 2);
			days += 2;
		}

		Kingdoms.LOGGER.info("{} took about {} days", subject, days);
		check("the scholars should have understood " + subject, state -> Scholars.of(state, mine(state, city)).knows(subject));
		check("everybody should have heard of it", state -> chronicle(state, "discovery"));
		check("nobody builds what nobody understands", state -> Scholars.knows(state, mine(state, city), "kingdoms:engineering")
				|| Construction.obstacle(state, mine(state, city), state.settlement(city), COLOSSUS, 0) == Obstacle.TECHNOLOGY);
		check("villager kings should study too", state -> state.realms().stream().filter(Realm::hasVillagerRuler).anyMatch(realm -> !Scholars.of(state, realm).current().isEmpty()));
		run("kingdoms learn all");
		check("there should be nothing left to learn", state -> Scholars.of(state, mine(state, city)).known().size() == Scholars.catalogue().size());
		check("knowledge should be of use", state -> Construction.effects(state.settlement(city)).output().getOrDefault("kingdoms:farmer", 0.0) >= 0.3 && Construction.effects(state.settlement(city)).learning() >= 0.5);
		succeeds("kingdoms research");
		open("research");
		reign.shoot("172_research_done");
		close();
	}

	private static boolean chronicle(KingdomsState state, String event) {
		return state.chronicle().stream().map(ChronicleEntry::event).anyMatch(event::equals);
	}

	private static Happening happening(KingdomsState state, int town, String event) {
		return state.progress().in(town).stream().filter(each -> each.event().equals("kingdoms:" + event)).findFirst().orElse(null);
	}

	// --- events ---------------------------------------------------------------------------------

	private void badDays(int city) {
		double farmers = onServer(server -> Construction.effects(state(server).settlement(city)).output().getOrDefault("kingdoms:farmer", 0.0));
		double food = onServer(server -> state(server).settlement(city).stock.get(Resource.FOOD));
		succeeds("kingdoms event famine");
		check("the fields should yield less", state -> Construction.effects(state.settlement(city)).output().getOrDefault("kingdoms:farmer", 0.0) < farmers);
		check("food should have rotted", state -> state.settlement(city).stock.get(Resource.FOOD) < food);
		ReignScenario.check(run("kingdoms event famine") <= 0, "one famine at a time");
		int people = onServer(server -> state(server).settlement(city).population);
		succeeds("kingdoms event epidemic");
		check("an epidemic should cost lives", state -> state.settlement(city).population < people);
		succeeds("kingdoms event fire");
		run("kingdoms event trade_crisis");
		succeeds("kingdoms events");
		feed(city);
		open("events");
		reign.shoot("173_events");
		int before = onServer(server -> state(server).progress().in(city).size());
		reign.click("gui.kingdoms.progress.relieve");
		context.waitTicks(10);
		check("the ruler should have done something about it", state -> state.progress().in(city).size() == before - 1 && chronicle(state, "relief"));
		reign.shoot("174_events_relieved");
		close();
		days(city, 12);
		check("bad days should pass", state -> state.progress().in(city).isEmpty());
		check("and leave nothing behind", state -> Math.abs(Construction.effects(state.settlement(city)).output().getOrDefault("kingdoms:farmer", 0.0) - farmers) < 1e-6);
	}

	private void goodDays(int city) {
		int finds = onServer(server -> state(server).lands().finds().size());
		succeeds("kingdoms event new_deposit");
		check("something should have been found", state -> state.lands().finds().size() == finds + 1);
		ReignScenario.check(onServer(server -> Lands.around(state(server).settlement(city)).contains(state(server).lands().finds().getLast())), "the new deposit should be on the map");
		doOnServer(server -> state(server).settlement(city).population -= 10);
		int people = onServer(server -> state(server).settlement(city).population);
		succeeds("kingdoms event immigration");
		check("somebody should have come", state -> state.settlement(city).population > people);
		succeeds("kingdoms event bumper_harvest");
		succeeds("kingdoms event prosperity");
		run("kingdoms event goodwill");
		run("kingdoms event incident");
		check("the neighbours should have been heard of", state -> chronicle(state, "goodwill") && chronicle(state, "incident"));
		open("events");
		reign.shoot("175_good_events");
		close();
		days(city, 12);
	}

	private static List<AbstractIllager> robbers(MinecraftServer server, int town) {
		return server.overworld().getEntitiesOfClass(AbstractIllager.class, new AABB(state(server).settlement(town).site.center()).inflate(140, 80, 140), robber -> robber.isAlive());
	}

	private void robbers(int city) {
		Difficulty difficulty = onServer(server -> server.overworld().getDifficulty());
		reign.command("difficulty normal");
		reign.command("gamemode creative @a");
		reign.command("time set 2000");
		above(city, 12);
		succeeds("kingdoms event raiders");
		int size = onServer(server -> happening(state(server), city, "raiders").size());
		reign.until("robbers", 400, server -> !robbers(server, city).isEmpty());
		double[] spot = onServer(server -> {
			AbstractIllager robber = robbers(server, city).getFirst();
			Kingdoms.LOGGER.info("{} of {} robbers have come", robbers(server, city).size(), size);
			return new double[] {robber.getX(), robber.getY(), robber.getZ()};
		});
		reign.command("gamemode spectator @a");
		reign.go(spot[0] + 7, spot[1] + 5, spot[2] + 7, 135, 30);
		context.waitTicks(10);
		reign.shoot("176_robbers");
		open("events");
		reign.shoot("177_raid");
		close();
		doOnServer(server -> robbers(server, city).forEach(robber -> robber.kill(server.overworld())));
		reign.until("the end of the raid", 400, server -> happening(state(server), city, "raiders") == null);
		check("the robbers should have been beaten", state -> chronicle(state, "raid_beaten"));

		// The same where nobody is looking: numbers decide.
		int far = onServer(server -> {
			KingdomsState state = state(server);
			Settlement town = state.settlements().stream().filter(each -> each.realmId != mine(state, city).id && each.population >= 14).findFirst().orElseThrow();
			ReignScenario.check(Events.strike(server, state, town, "kingdoms:raiders"), "robbers should come there too");
			return town.id;
		});
		days(city, 1);
		check("somebody should have won", state -> happening(state, far, "raiders") == null);
		ReignScenario.check(onServer(server -> robbers(server, far).isEmpty()), "nobody should be left standing around");
		reign.command("difficulty " + difficulty.getSerializedName());
	}

	// --- wonders --------------------------------------------------------------------------------

	private void wonders(int city) {
		doOnServer(server -> {
			Settlement town = state(server).settlement(city);
			Construction.finishAll(server, mine(state(server), city), town);
		});
		feed(city);
		above(city, 22);
		open("wonders");
		reign.shoot("178_wonders");
		int place = onServer(server -> Construction.catalogue().entrySet().stream().filter(entry -> entry.getValue().wonder()).map(Map.Entry::getKey).toList().indexOf(COLOSSUS));
		row(place);

		// The page looks for a town that suits it; going once round all of them leads back there.
		int towns = onServer(server -> state(server).settlementsOf(mine(state(server), city)).size());

		for (int i = 0; towns > 1 && i < towns; i++) {
			reign.clickRow(">", 1);
		}

		reign.shoot("179_wonder_chosen");
		reign.click("gui.kingdoms.progress.build");
		context.waitTicks(10);
		check("work should have begun", state -> Wonders.site(state.settlement(city), COLOSSUS) != null && chronicle(state, "wonder_begun"));
		reign.shoot("180_wonder_begun");
		close();
		check("one wonder at a time", state -> Construction.obstacle(state, mine(state, city), state.settlement(city), "kingdoms:great_cathedral", 0) == Obstacle.WONDER);
		// Somebody else dreams of the same.
		int rival = onServer(server -> {
			KingdomsState state = state(server);
			Settlement town = state.settlements().stream().filter(each -> each.realmId != mine(state, city).id && each.level.index() >= 2).findFirst().orElse(null);

			if (town == null) {
				return 0;
			}

			Realm realm = state.realmOf(town);
			Scholars.teach(server, state, realm, "kingdoms:engineering");
			realm.treasury = 3000;
			Construction.finishAll(server, realm, town);

			for (Resource resource : Resource.values()) {
				town.stock.put(resource, 5000.0);
			}

			Obstacle obstacle = Construction.obstacle(state, realm, town, COLOSSUS, 0);
			ReignScenario.check(Construction.authorise(server, realm, town, COLOSSUS, 0), "the rival should begin: " + obstacle);
			return town.id;
		});
		double comfort = onServer(server -> Construction.effects(state(server).settlement(city)).comfort());
		doOnServer(server -> Construction.finishAll(server, mine(state(server), city), state(server).settlement(city)));
		check("the wonder should stand", state -> Wonders.home(state, COLOSSUS) == state.settlement(city) && chronicle(state, "wonder_built"));
		check("it should please the whole realm", state -> Construction.effects(state.settlement(city)).comfort() > comfort
				&& state.settlementsOf(mine(state, city)).stream().allMatch(town -> town.bonus.comfort() >= 3));
		check("the rival should have given up", state -> rival == 0 || Wonders.site(state.settlement(rival), COLOSSUS) == null && Construction.obstacle(state, state.realmOf(state.settlement(rival)), state.settlement(rival), COLOSSUS, 0) == Obstacle.TAKEN);
		check("a monument asks for a victory", state -> state.progress().victories(mine(state, city).id) > 0
				|| Construction.obstacle(state, mine(state, city), state.settlement(city), "kingdoms:victory_monument", 0) == Obstacle.TRIUMPH);
		succeeds("kingdoms wonders");
		reign.photograph(city, COLOSSUS, 1);

		for (String type : List.of("kingdoms:great_cathedral", "kingdoms:impregnable_fortress", "kingdoms:victory_monument", "kingdoms:imperial_library", "kingdoms:great_harbour")) {
			// The test is in a hurry: these fall from the sky.
			doOnServer(server -> state(server).settlement(city).works.found(type));
			above(city, 30);
			reign.photograph(city, type, 1);
		}

		open("wonders");
		reign.shoot("181_wonders_built");
		close();
	}

	// --- a new village --------------------------------------------------------------------------

	private void settlers(int home) {
		int post = onServer(server -> {
			KingdomsState state = state(server);
			Settlement town = state.settlement(home);
			List.copyOf(state.lands().outpostsOf(home)).forEach(old -> Lands.abandon(server, state, old));
			town.population = Math.max(town.population, 30);

			for (int distance = 200; distance < 900; distance += 40) {
				for (int turn = 0; turn < 16; turn++) {
					int x = town.site.center().getX() + (int) (Math.cos(turn * Math.PI / 8) * distance);
					int z = town.site.center().getZ() + (int) (Math.sin(turn * Math.PI / 8) * distance);

					if (Lands.hurdle(state, town, x, z) == net.kingdomsmod.land.Survey.Hurdle.NONE) {
						Lands.found(server, state, town, x, z);
						return state.lands().outpostsOf(home).getFirst().id;
					}
				}
			}

			return 0;
		});
		ReignScenario.check(post != 0, "there should be room for an outpost");
		feed(home);
		doOnServer(server -> Lands.finishAll(server, state(server), state(server).settlement(home)));
		int[] place = onServer(server -> {
			Outpost outpost = state(server).lands().outpost(post);
			return new int[] {outpost.x, outpost.z};
		});
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_M);
		context.waitForScreen(MapScreen.class);
		context.waitTicks(40);
		context.runOnClient(client -> ((MapScreen) client.gui.screen()).look(place[0], place[1], 3));
		context.waitTicks(20);
		double[] spot = context.computeOnClient(client -> {
			MapScreen screen = (MapScreen) client.gui.screen();
			double scale = client.getWindow().getGuiScale();
			return new double[] {screen.middleX() * scale, screen.middleY() * scale};
		});
		context.getInput().setCursorPos(spot[0], spot[1]);
		context.waitTick();
		context.getInput().pressMouse(0);
		context.waitTicks(5);
		reign.shoot("182_map_settle");
		int before = onServer(server -> state(server).settlementsOf(mine(state(server), home)).size());
		reign.click("gui.kingdoms.map.settle");
		context.waitTicks(10);
		reign.shoot("183_map_settled");
		close();
		check("there should be one more town", state -> state.settlementsOf(mine(state, home)).size() == before + 1 && state.lands().outpost(post) == null && chronicle(state, "town_founded"));
		int village = onServer(server -> state(server).settlementsOf(mine(state(server), home)).getLast().id);
		double height = onServer(server -> {
			server.overworld().getChunk(place[0] >> 4, place[1] >> 4);
			return (double) server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, place[0], place[1]);
		});
		reign.go(place[0] + 26, height + 18, place[1] + 26, 135, 32);

		for (int i = 0; i < 120 && !onServer(server -> state(server).settlement(village).works.buildings().stream().allMatch(building -> building.raised)); i++) {
			context.waitTicks(10);
		}

		Kingdoms.LOGGER.info("The new village: {} people, {}", onServer(server -> state(server).settlement(village).population),
				onServer(server -> state(server).settlement(village).works.buildings().stream().map(building -> building.type + " " + building.plot + " " + building.raised).toList()));
		Kingdoms.LOGGER.info("Its middle is {}, a tick takes {} ms", onServer(server -> state(server).settlement(village).site.center()), onServer(server -> server.getAverageTickTimeNanos() / 1e6));
		net.kingdomsmod.build.Plot house = onServer(server -> state(server).settlement(village).works.buildings().stream().map(building -> building.plot).filter(java.util.Objects::nonNull).findFirst().orElseThrow());
		reign.facePlot(village, "kingdoms:house", 1, house);
		context.waitTicks(60);
		reign.shoot("184_new_village");
		check("its first houses should stand", state -> state.settlement(village).works.buildings().stream().filter(building -> building.raised).count() >= 2);
		days(home, 5);
		check("people should live there", state -> state.settlement(village) != null && state.settlement(village).population > 0);
	}

	// --- a long time ----------------------------------------------------------------------------

	private void manyDays(int city) {
		KingdomsConfig.get().events = true;
		KingdomsConfig.get().eventFrequency = 2;
		Map<String, Integer> seen = new TreeMap<>();
		int known = onServer(server -> state(server).realms().stream().mapToInt(realm -> Scholars.of(state(server), realm).known().size()).sum());

		for (int i = 0; i < 40; i++) {
			days(city, 1);
			doOnServer(server -> state(server).progress().happenings().forEach(each -> seen.merge(each.event() + "#" + each.id(), 1, Integer::sum)));
		}

		KingdomsConfig.get().events = false;
		KingdomsConfig.get().eventFrequency = 1;
		Map<String, Integer> kinds = new TreeMap<>();
		seen.keySet().forEach(each -> kinds.merge(each.substring(0, each.indexOf('#')), 1, Integer::sum));
		Kingdoms.LOGGER.info("In forty days there was {}", kinds);
		ReignScenario.check(!kinds.isEmpty(), "something should have happened in forty days");
		int later = onServer(server -> state(server).realms().stream().mapToInt(realm -> Scholars.of(state(server), realm).known().size()).sum());
		Kingdoms.LOGGER.info("The realms knew {} things and know {}", known, later);
		ReignScenario.check(later > known, "the realms should have learnt something");
		doOnServer(server -> state(server).realms().forEach(realm -> {
			Research research = Scholars.of(state(server), realm);
			Kingdoms.LOGGER.info("{} knows {} things and studies {}; victories {}", realm.name, research.known().size(), research.current(), state(server).progress().victories(realm.id));
		}));
		context.setScreen(() -> null);
	}
}
