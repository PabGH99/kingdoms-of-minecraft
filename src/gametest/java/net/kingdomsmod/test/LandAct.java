package net.kingdomsmod.test;

import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.client.gui.MapScreen;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.land.Deposit;
import net.kingdomsmod.land.Outpost;
import net.kingdomsmod.land.Survey.Hurdle;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.war.Cause;
import net.kingdomsmod.work.Lands;
import net.kingdomsmod.work.Military;
import net.kingdomsmod.work.Statesman;
import net.kingdomsmod.work.Wars;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

/** The map, an outpost from the first plan to its fall, borders, and kings with plans of their own. */
final class LandAct {
	private final ReignScenario reign;
	private final ClientGameTestContext context;
	/** Something that went wrong, but not enough to stop at once. */
	private String problem = "";

	LandAct(ReignScenario reign, ClientGameTestContext context) {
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

	private void succeeds(String command) {
		int result = onServer(server -> {
			try {
				return server.getCommands().getDispatcher().execute(command, player(server).createCommandSourceStack());
			} catch (CommandSyntaxException e) {
				Kingdoms.LOGGER.warn("/{}: {}", command, e.getMessage());
				return -1;
			}
		});
		ReignScenario.check(result > 0, "/" + command + " should work, but returned " + result);
	}

	private void open() {
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_M);
		context.waitForScreen(MapScreen.class);
		context.waitTicks(60);
	}

	private void look(double x, double z, int zoom) {
		context.runOnClient(client -> ((MapScreen) client.gui.screen()).look(x, z, zoom));
		context.waitTicks(40);
	}

	private void close() {
		context.setScreen(() -> null);
		context.waitTicks(2);
	}

	/** Presses the right button on the middle of the map, after it has been moved to a place. */
	private void rightClick() {
		double[] spot = context.computeOnClient(client -> {
			MapScreen screen = (MapScreen) client.gui.screen();
			double scale = client.getWindow().getGuiScale();
			return new double[] {screen.middleX() * scale, screen.middleY() * scale};
		});
		context.getInput().setCursorPos(spot[0], spot[1]);
		context.waitTick();
		context.getInput().pressMouse(1);
		context.waitTicks(5);
	}

	/** @return the outpost, for checks after a restart */
	int run(int home) {
		reign.command("time set 2000");
		reign.command("gamemode spectator @a");
		double[] center = onServer(server -> {
			Settlement town = state(server).settlement(home);
			state(server).realmOf(town).treasury = 1500;
			town.satisfaction = 80;
			// What people have proposed meanwhile would stand in the way.
			java.util.List.copyOf(state(server).lands().plans()).forEach(state(server).lands()::refuse);

			for (Resource resource : Resource.values()) {
				town.stock.put(resource, 500.0);
			}

			return new double[] {town.site.center().getX(), town.site.center().getY(), town.site.center().getZ()};
		});
		reign.go(center[0] + 30, center[1] + 30, center[2] + 30, 135, 35);

		open();
		reign.shoot("130_map");
		look(center[0], center[2], 8);
		context.waitTicks(80);
		reign.shoot("131_map_world");
		look(center[0], center[2], 3);
		reign.shoot("132_map_town");

		int[] site = site(home);
		look(site[0], site[1], 3);
		reign.shoot("133_map_place");
		reign.click("gui.kingdoms.map.found");
		context.waitTicks(10);
		int post = onServer(server -> {
			ReignScenario.check(state(server).lands().outpostsOf(home).size() == 1, "the outpost should have been founded");
			return state(server).lands().outpostsOf(home).getFirst().id;
		});
		reign.shoot("134_map_founded");
		close();

		build(home, post);
		company(home, post);
		kings();
		fall(home, post);
		ReignScenario.check(problem.isEmpty(), problem);
		return post;
	}

	/** Somewhere an outpost may stand, if possible with something to dig up. */
	private int[] site(int home) {
		return onServer(server -> {
			KingdomsState state = state(server);
			Settlement town = state.settlement(home);

			for (Deposit deposit : Lands.around(town)) {
				Kingdoms.LOGGER.info("{} at {}, {}: {}", deposit.riches(), deposit.x(), deposit.z(), Lands.hurdle(state, town, deposit.x(), deposit.z()));
			}

			for (Deposit deposit : Lands.around(town)) {
				if (Lands.hurdle(state, town, deposit.x(), deposit.z()) == Hurdle.NONE) {
					return new int[] {deposit.x(), deposit.z()};
				}
			}

			for (int distance = 260; distance < 900; distance += 60) {
				for (int turn = 0; turn < 12; turn++) {
					int x = town.site.center().getX() + (int) (Math.cos(turn * Math.PI / 6) * distance);
					int z = town.site.center().getZ() + (int) (Math.sin(turn * Math.PI / 6) * distance);

					if (Lands.hurdle(state, town, x, z) == Hurdle.NONE) {
						return new int[] {x, z};
					}
				}
			}

			throw new AssertionError("Nowhere to put an outpost");
		});
	}

	private void build(int home, int id) {
		int before = onServer(server -> Lands.of(state(server)).tract(home).cells());
		int[] place = onServer(server -> new int[] {state(server).lands().outpost(id).x, state(server).lands().outpost(id).z});
		reign.command("kingdoms day 1");
		double progress = onServer(server -> state(server).lands().outpost(id).progress());
		Kingdoms.LOGGER.info("After a day the outpost is at {}", progress);
		ReignScenario.check(progress > 0 && progress < 1, "an outpost should take some days, but stands at " + progress);
		doOnServer(server -> Lands.finishAll(server, state(server), state(server).settlement(home)));
		int after = onServer(server -> Lands.of(state(server)).tract(home).cells());
		Kingdoms.LOGGER.info("The province grows from {} to {} squares", before, after);
		ReignScenario.check(after > before, "the province should grow");
		reign.go(place[0] + 0.5, 150, place[1] + 20, 180, 60);

		for (int i = 0; i < 120 && !onServer(server -> state(server).lands().outpost(id).raised); i++) {
			context.waitTicks(10);
		}

		doOnServer(server -> Kingdoms.LOGGER.info("The palisade: {} {}, ticking {}", state(server).lands().outpost(id).plot, state(server).lands().outpost(id).raised,
				server.overworld().isPositionEntityTicking(new net.minecraft.core.BlockPos(place[0], 64, place[1]))));
		reign.shoot("135_outpost_above");
		boolean raised = onServer(server -> state(server).lands().outpost(id).raised);
		problem = raised ? problem : "the palisade never rose";
		doOnServer(server -> {
			if (state(server).lands().outpost(id).plot != null) {
				place[0] = state(server).lands().outpost(id).plot.x() + 6;
				place[1] = state(server).lands().outpost(id).plot.z() + 6;
			}
		});
		double height = onServer(server -> ground(server.overworld(), place[0], place[1]));
		reign.go(place[0] + 14, height + 10, place[1] + 14, 135, 32);
		context.waitTicks(40);
		reign.shoot("135_outpost");
		reign.go(place[0] + 1, height + 2, place[1] + 16, 180, 5);
		context.waitTicks(10);
		reign.shoot("136_outpost_near");
		succeeds("kingdoms land");
		succeeds("kingdoms outposts");
		succeeds("kingdoms powers");
		doOnServer(server -> player(server).setGameMode(net.minecraft.world.level.GameType.CREATIVE));
		border();
	}

	/** Ten blocks this side of the first border to the east. */
	private double[] edge() {
		return onServer(server -> {
			KingdomsState state = state(server);
			ServerPlayer player = player(server);
			int town = owner(state, player.getX(), player.getZ());

			for (double way = 0; way < 1500; way += 2) {
				if (owner(state, player.getX() + way, player.getZ()) != town) {
					Kingdoms.LOGGER.info("A border at {}, {}", player.getX() + way, player.getZ());
					return new double[] {player.getX() + way - 10, ground(server.overworld(), player.getX() + way - 10, player.getZ()) + 4, player.getZ()};
				}
			}

			throw new AssertionError("A land without end");
		});
	}

	private static int owner(KingdomsState state, double x, double z) {
		net.kingdomsmod.land.Land.Claim claim = Lands.at(state, x, z);
		return claim == null ? 0 : claim.realm();
	}

	/** Walks to the nearest border and has a look at it. */
	private void border() {
		double[] spot = edge();
		reign.command("gamemode spectator @a");
		reign.go(spot[0], spot[1], spot[2], -90, 20);
		// Whoever lives nearby has just come into the books, and the border with them.
		context.waitTicks(60);
		spot = edge();
		reign.go(spot[0], spot[1], spot[2], -90, 20);
		succeeds("kingdoms borders");
		context.waitTicks(80);
		reign.shoot("137_border");
		String count = context.computeOnClient(client -> client.particleEngine.countParticles() + " " + client.options.particles().get());
		Kingdoms.LOGGER.info("Particles: {}", count);
		reign.go(spot[0] - 14, spot[1] + 22, spot[2], -90, 45);
		context.waitTicks(40);
		reign.shoot("137_border_above");
		doOnServer(server -> server.getCommands().performPrefixedCommand(player(server).createCommandSourceStack(), "kingdoms borders"));
	}

	private static int ground(ServerLevel level, double x, double z) {
		level.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
	}

	private void company(int home, int id) {
		int squad = onServer(server -> {
			Settlement town = state(server).settlement(home);

			while (town.army.size() < 8) {
				Military.enlist(town);
			}

			return town.army.squads().isEmpty() ? town.army.form(town.level.index(), Military.units(), 12).orElseThrow().id : town.army.squads().getFirst().id;
		});
		int[] places = onServer(server -> {
			Settlement town = state(server).settlement(home);
			Outpost post = state(server).lands().outpost(id);
			return new int[] {town.site.center().getX(), town.site.center().getZ(), post.x, post.z};
		});
		open();
		look(places[0], places[1], 3);
		reign.shoot("138_map_own_town");
		// The town stays chosen while the map is moved.
		context.runOnClient(client -> ((MapScreen) client.gui.screen()).move(places[2], places[3]));
		rightClick();
		context.waitTicks(50);
		reign.shoot("139_map_company");
		doOnServer(server -> {
			Squad company = state(server).settlement(home).army.squad(squad);
			ReignScenario.check(company.order() == Squad.Order.HOLD, "the company should be on its way, but has " + company.order());
			ReignScenario.check(Math.hypot(company.goalX() - places[2], company.goalZ() - places[3]) < 40, "it should go to the outpost");
			company.x = places[2];
			company.z = places[3];
			ReignScenario.check(Lands.campOf(state(server), state(server).realmOf(state(server).settlement(home)), company) != null, "the outpost should take it in");
		});
		close();
	}

	/** Two months in the lives of other kings. */
	private void kings() {
		doOnServer(server -> describe(state(server)));
		long before = onServer(server -> state(server).lands().outposts().stream().count());

		for (int i = 0; i < 6; i++) {
			// The player looks after his people meanwhile.
			doOnServer(server -> state(server).settlementsOf(state(server).realmRuledBy(player(server).getUUID())).forEach(town -> {
				town.satisfaction = 85;
				town.stock.put(Resource.FOOD, 500.0);
				state(server).realmOf(town).tax = net.kingdomsmod.rule.TaxLevel.LOW;
			}));
			reign.command("kingdoms day 10");
			context.waitTicks(2);
		}

		doOnServer(server -> describe(state(server)));
		Map<String, Integer> aims = onServer(server -> {
			Map<String, Integer> found = new TreeMap<>();
			state(server).realms().stream().filter(Realm::hasVillagerRuler).forEach(realm -> found.merge(Statesman.aim(state(server), realm).id(), 1, Integer::sum));
			return found;
		});
		long after = onServer(server -> state(server).lands().outposts().stream().count());
		Kingdoms.LOGGER.info("Aims: {}; outposts {} -> {}", aims, before, after);
		ReignScenario.check(!aims.isEmpty(), "kings should have something in mind");
		ReignScenario.check(after > before, "some king should have founded an outpost");
		open();
		look(onServer(server -> player(server).getX()), onServer(server -> player(server).getZ()), 7);
		context.waitTicks(40);
		reign.shoot("140_map_later");
		int[] foreign = onServer(server -> state(server).settlements().stream().filter(town -> state(server).realmOf(town).hasVillagerRuler()).findFirst()
				.map(town -> new int[] {town.site.center().getX(), town.site.center().getZ()}).orElseThrow());
		look(foreign[0], foreign[1], 5);
		reign.shoot("141_map_foreign");
		close();
	}

	private static void describe(KingdomsState state) {
		for (Realm realm : state.realms()) {
			Settlement capital = state.settlement(realm.capitalId);
			Kingdoms.LOGGER.info("{}: {} wants {}, {} coins, {} people, {} soldiers, power {}, {} outposts, pays {}", realm.name, realm.personality, Statesman.aim(state, realm), Math.round(realm.treasury),
					capital.population, capital.soldiers(), Math.round(Statesman.power(state, realm)), state.settlementsOf(realm).stream().mapToInt(town -> state.lands().outpostsOf(town.id).size()).sum(),
					Math.round(Lands.control(state, capital) * 100));
		}
	}

	/** The player takes an outpost from somebody else, and his own sees the enemy coming. */
	private void fall(int home, int own) {
		int id = onServer(server -> {
			KingdomsState state = state(server);
			Settlement town = state.settlement(home);
			Outpost post = state.lands().outposts().stream().filter(each -> each.town != home && each.isReady()).findFirst().orElseThrow();
			Settlement enemy = state.settlement(post.town);
			// Nobody at home over there: this is about the outpost, not about the battle.
			enemy.army.soldiers().stream().map(soldier -> soldier.id).toList().forEach(enemy.army::remove);
			enemy.army.setQuota(0);
			Wars.begin(server, state, state.realmOf(town), state.realmOf(enemy), Cause.AMBITION);
			ReignScenario.check(Wars.areAtWar(state, state.realmOf(enemy), state.realmOf(town)), "there should be war");
			Squad squad = town.army.squads().getFirst();
			ReignScenario.check(Military.command(state, state.realmOf(town), town, squad, Squad.Order.HOLD, new net.minecraft.core.BlockPos(post.x, 64, post.z), 0, null), "the company should go");
			squad.x = post.x;
			squad.z = post.z;
			return post.id;
		});
		context.waitTicks(40);
		open();
		look(onServer(server -> (double) state(server).lands().outpost(id).x), onServer(server -> (double) state(server).lands().outpost(id).z), 4);
		reign.shoot("142_map_attack");
		close();
		reign.until("the outpost to fall", 1500, server -> state(server).lands().outpost(id) != null && state(server).lands().outpost(id).town == home);
		open();
		look(onServer(server -> (double) state(server).lands().outpost(id).x), onServer(server -> (double) state(server).lands().outpost(id).z), 4);
		reign.shoot("143_map_taken");
		close();
		doOnServer(server -> {
			KingdomsState state = state(server);
			state.wars().wars().stream().toList().forEach(war -> Wars.settle(server, state, war, net.kingdomsmod.war.Terms.WHITE));
		});
		KingdomsConfig.get().aiWars = false;
		// A spectator cannot wear a crown, and the next act needs one who can.
		reign.command("gamemode creative @a");
	}
}
