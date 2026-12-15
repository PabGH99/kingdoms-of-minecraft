package net.kingdomsmod.test;

import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.army.Walls;
import net.kingdomsmod.build.Plot;
import net.kingdomsmod.client.gui.RegisterScreen;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.diplomacy.Treaty;
import net.kingdomsmod.ModContent;
import net.kingdomsmod.entity.SoldierEntity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.kingdomsmod.net.KingdomsNetwork;
import net.kingdomsmod.realm.Government;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.TaxLevel;
import net.kingdomsmod.war.Cause;
import net.kingdomsmod.war.Siege;
import net.kingdomsmod.war.Terms;
import net.kingdomsmod.war.War;
import net.kingdomsmod.work.BuildingType;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.Military;
import net.kingdomsmod.work.Wars;
import net.kingdomsmod.world.BuildingPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

/** A declaration, a siege nobody sees and one that can be seen, peace, a call to arms and years of other people's wars. */
final class WarAct {
	private final ReignScenario reign;
	private final ClientGameTestContext context;

	WarAct(ReignScenario reign, ClientGameTestContext context) {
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

	private static Settlement town(MinecraftServer server, int id) {
		return state(server).settlement(id);
	}

	private static Realm realm(MinecraftServer server, int town) {
		return state(server).realmOf(town(server, town));
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static int ground(ServerLevel level, double x, double z) {
		level.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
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

	private void openWar(int other) {
		doOnServer(server -> KingdomsNetwork.openDiplomacy(player(server), state(server).realmRuledBy(player(server).getUUID()), realm(server, other)));
		context.waitForScreen(RegisterScreen.class);
		reign.click("gui.kingdoms.diplomacy.part.war");
		context.waitTicks(3);
	}

	private void close() {
		context.setScreen(() -> null);
		context.waitTicks(2);
	}

	// --- acts -----------------------------------------------------------------------------------

	/**
	 * @param home capital of the player
	 * @param city another town of his
	 */
	void run(int home, int city) {
		KingdomsConfig.get().aiWars = false;
		reign.command("gamemode creative @a");
		reign.command("time set 2000");
		List<Integer> others = onServer(server -> state(server).settlements().stream().filter(town -> realm(server, town.id).hasVillagerRuler())
				.sorted(Comparator.comparingDouble(town -> town.site.center().distSqr(town(server, city).site.center()))).map(town -> town.id).toList());
		Kingdoms.LOGGER.info("{} towns of other realms", others.size());
		int victim = others.stream().filter(id -> onServer(server -> town(server, id).site.gates().isEmpty())).findFirst().orElse(others.getFirst());
		arm(home, city);

		if (Boolean.getBoolean("kingdoms.kingsOnly")) {
			kings();
			keep(city);
			years(home, city);
			KingdomsConfig.get().aiWars = false;
			return;
		}

		duel(city, victim);
		declaration(victim);
		farAway(city, victim);
		peace(city, victim);
		int fortress = others.stream().filter(id -> id != victim && onServer(server -> !town(server, id).site.gates().isEmpty() && realm(server, id).hasVillagerRuler())).findFirst().orElse(0);

		if (fortress == 0) {
			Kingdoms.LOGGER.warn("No walled town but the player's own: he will have to win that back");
			reconquest(home, city, others.stream().filter(id -> id != victim).findFirst().orElseThrow());
		} else {
			siege(city, fortress);
		}

		call(city, others.stream().filter(id -> id != victim && id != fortress && onServer(server -> realm(server, id).hasVillagerRuler())).toList());
		surrender(home, city, others);
		keep(city);
		kings();
		years(home, city);
		KingdomsConfig.get().aiWars = false;
	}

	/** Two soldiers with their swords crossed when peace breaks out. Once this brought the whole game down. */
	private void duel(int city, int victim) {
		doOnServer(server -> {
			KingdomsState state = state(server);
			SoldierEntity one = soldier(server, city);
			SoldierEntity other = soldier(server, victim);
			War war = state.wars().declare(Cause.AMBITION, realm(server, city).id, realm(server, victim).id, victim, state.lastDay(), 1, 1);
			one.setTarget(other);
			other.setTarget(one);
			ReignScenario.check(one.getTarget() == other && other.getTarget() == one, "enemies should fight");
			state.wars().wars().remove(war);
			ReignScenario.check(one.getTarget() == null && other.getTarget() == null, "soldiers should stop when the war is over");
			one.setTarget(null);
			other.setTarget(null);
			one.setTarget(other);
			ReignScenario.check(one.getTarget() == null, "soldiers should leave strangers alone");
		});
	}

	private static SoldierEntity soldier(MinecraftServer server, int town) {
		SoldierEntity soldier = ModContent.SOLDIER.create(server.overworld(), EntitySpawnReason.EVENT);
		soldier.serve(town(server, town));
		return soldier;
	}

	private void arm(int home, int city) {
		doOnServer(server -> {
			KingdomsState state = state(server);
			Realm me = realm(server, city);
			me.treasury = 2000;
			me.tax = TaxLevel.NORMAL;

			for (int id : new int[] {home, city}) {
				town(server, id).satisfaction = 80;

				for (Resource resource : Resource.values()) {
					town(server, id).stock.put(resource, 600.0);
				}
			}

			muster(server, city, 45);
			Kingdoms.LOGGER.info("Strength of the player: {}", Wars.strength(state, me));
		});
	}

	/** Puts as many people as that under arms, in as many companies as the town may have. */
	private static void muster(MinecraftServer server, int town, int people) {
		Settlement home = town(server, town);

		while (home.army.size() < people) {
			Military.enlist(home);
		}

		while (home.army.form(home.level.index(), Military.units(), 12).isPresent()) {
			// As many as there can be.
		}

		Kingdoms.LOGGER.info("{} has {} soldiers in {} companies", home.name, home.army.size(), home.army.squads().size());
	}

	private void declaration(int victim) {
		openWar(victim);
		reign.shoot("120_war_at_peace");
		double before = onServer(server -> state(server).realmRuledBy(player(server).getUUID()).treasury);
		reign.click("gui.kingdoms.war.declare");
		context.waitTicks(2);
		reign.shoot("121_war_sure");
		reign.click("gui.kingdoms.war.declare.confirm");
		context.waitTicks(10);
		ReignScenario.check(onServer(server -> state(server).wars().areAtWar(state(server).realmRuledBy(player(server).getUUID()).id, realm(server, victim).id)), "war should have been declared");
		ReignScenario.check(onServer(server -> state(server).realmRuledBy(player(server).getUUID()).treasury) < before, "mobilising should cost something");
		reign.shoot("122_war_declared");
		close();
		succeeds("kingdoms wars");
	}

	/** Sets all companies of a town down somewhere, on the march to another. */
	private static void send(MinecraftServer server, int home, int goal, double x, double z) {
		Settlement from = town(server, home);

		for (Squad squad : from.army.squads()) {
			ReignScenario.check(Military.command(state(server), realm(server, home), from, squad, Squad.Order.MARCH, null, 0, town(server, goal)), "they should march against the enemy");
			squad.x = x;
			squad.z = z;
		}
	}

	private void farAway(int city, int victim) {
		// Nobody is there to see it.
		BlockPos center = onServer(server -> town(server, city).site.center());
		reign.command("gamemode spectator @a");
		reign.go(center.getX(), center.getY() + 40, center.getZ(), 0, 80);
		doOnServer(server -> {
			Settlement goal = town(server, victim);
			Kingdoms.LOGGER.info("{} soldiers defend {}, strength {}", goal.army.size(), goal.name, Wars.strength(state(server), realm(server, victim)));
			send(server, city, victim, goal.site.area().minX() - 60, goal.site.center().getZ());
		});
		reign.until("the town to fall", 6000, server -> state(server).isOccupied(town(server, victim)));
		doOnServer(server -> {
			War war = state(server).wars().wars().getFirst();
			Kingdoms.LOGGER.info("Taken: score {}, lost {} to {}, {} soldiers left here, {} there", war.score(war.first), war.lost(1), war.lost(-1), town(server, city).army.size(), town(server, victim).army.size());
		});
		openWar(victim);
		reign.shoot("123_war_won");
		close();
	}

	private void peace(int city, int victim) {
		String name = onServer(server -> town(server, victim).name);
		doOnServer(server -> {
			War war = state(server).wars().wars().getFirst();
			Realm loser = realm(server, victim);
			Kingdoms.LOGGER.info("{} would put up with {}", loser.name, Wars.patience(state(server), war, loser, Terms.WHITE));
		});
		openWar(victim);

		// The other side may have asked for peace already.
		if (onServer(server -> state(server).wars().wars().getFirst().proposal) != null) {
			reign.shoot("124_peace_offer");
			reign.click("gui.kingdoms.diplomacy.accept");
		} else {
			reign.clickRow("+ " + name, 1);
			reign.shoot("124_peace_terms");
			reign.click("gui.kingdoms.war.propose");
		}

		context.waitTicks(10);
		reign.shoot("125_peace_made");
		close();

		if (onServer(server -> state(server).wars().isAtWar(realm(server, city).id))) {
			Kingdoms.LOGGER.warn("They would not give up {}: white peace then", name);
			doOnServer(server -> Wars.settle(server, state(server), state(server).wars().wars().getFirst(), Terms.WHITE));
		}

		ReignScenario.check(onServer(server -> !state(server).wars().isAtWar(realm(server, city).id) && !state(server).isOccupied(town(server, victim))), "the war should be over, and nothing occupied");
		Kingdoms.LOGGER.info("{} belongs to {} now", name, onServer(server -> realm(server, victim).name));
		reign.until("the companies to go home", 200, server -> town(server, city).army.squads().stream().noneMatch(squad -> squad.order() == Squad.Order.MARCH && squad.target() == victim && realm(server, victim) != realm(server, city)));
	}

	/** The player storms a walled town. */
	private void siege(int city, int fortress) {
		doOnServer(server -> {
			muster(server, city, 60);
			Wars.begin(server, state(server), realm(server, city), realm(server, fortress), Cause.AMBITION);
		});
		storm(city, fortress);
		openWar(fortress);
		reign.shoot("131_siege_page");
		close();
		doOnServer(server -> {
			War war = state(server).wars().between(realm(server, city).id, realm(server, fortress).id);

			if (war != null) {
				Wars.settle(server, state(server), war, Terms.WHITE);
			}
		});
	}

	/** The player's own walled city has gone over to somebody else, and he wants it back. */
	private void reconquest(int home, int city, int enemy) {
		doOnServer(server -> {
			Realm me = realm(server, city);
			Realm other = realm(server, enemy);
			Settlement walled = town(server, city);
			walled.army.squads().forEach(Squad::arriveHome);
			Government.handOver(state(server), other, walled);
			// Enough of them to shut the gate, not enough to win.
			List.copyOf(walled.army.soldiers()).forEach(soldier -> walled.army.remove(soldier.id));

			for (int i = 0; i < 6; i++) {
				Military.enlist(walled);
			}

			muster(server, home, 40);
			Wars.begin(server, state(server), me, other, Wars.causes(state(server), me, other).getFirst());
		});
		storm(home, city);
		openWar(enemy);
		reign.shoot("131_siege_page");
		close();
		doOnServer(server -> {
			Realm me = realm(server, home);
			War war = state(server).wars().between(me.id, realm(server, enemy).id);
			ReignScenario.check(war != null, "there should still be a war to end");
			Wars.settle(server, state(server), war, new Terms(me.id, List.of(city), 0, 0));
			ReignScenario.check(realm(server, city) == me, "a ceded town should change hands");
		});
	}

	/** Somebody attacks, and the player gives up at once. */
	private void surrender(int home, int city, List<Integer> others) {
		int enemy = others.stream().filter(id -> onServer(server -> realm(server, id).hasVillagerRuler())).findFirst().orElse(0);

		if (enemy == 0) {
			return;
		}

		Realm me = onServer(server -> realm(server, home));
		doOnServer(server -> Wars.begin(server, state(server), realm(server, enemy), me, Cause.AMBITION));
		openWar(enemy);
		reign.click("gui.kingdoms.war.surrender");
		reign.shoot("134_surrender");
		reign.click("gui.kingdoms.war.surrender.confirm");
		context.waitTicks(10);
		close();
		ReignScenario.check(onServer(server -> !state(server).wars().isAtWar(me.id)), "whoever surrenders is at peace");
		doOnServer(server -> {
			Kingdoms.LOGGER.info("After the surrender {} belongs to {}, {} coins are left", town(server, city).name, realm(server, city).name, me.treasury);

			// The acts that follow need it.
			if (realm(server, city) != me) {
				Government.handOver(state(server), me, town(server, city));
			}
		});
	}

	private void storm(int from, int goal) {
		reign.command("time set 3000");
		reign.command("gamemode spectator @a");
		Walls.Gate gate = onServer(server -> town(server, goal).site.walls().gates().getFirst());
		double[] view = onServer(server -> {
			Walls.Point eye = gate.along(26);
			double x = eye.x() + gate.outZ() * 12;
			double z = eye.z() + gate.outX() * 12;
			double floor = ground(server.overworld(), gate.along(6).x(), gate.along(6).z());
			return new double[] {x, Math.max(ground(server.overworld(), x, z), floor) + 9, z, Math.toDegrees(Math.atan2(-(gate.x() - x), gate.z() - z))};
		});
		reign.go(view[0], view[1], view[2], (float) view[3], 20);
		doOnServer(server -> {
			Walls.Point start = gate.along(55);
			send(server, from, goal, start.x(), start.z());
			Kingdoms.LOGGER.info("{} against {}: {} soldiers against {}", town(server, from).name, town(server, goal).name, town(server, from).army.size(), town(server, goal).army.size());
		});
		reign.until("the attackers in the flesh", 1200, server -> seen(server, from) > 5);
		context.waitTicks(120);
		reign.shoot("126_siege_begins");
		reign.until("blows at the gate", 1500, server -> gate(server, goal) < 70 || state(server).isOccupied(town(server, goal)) || town(server, from).army.squads().isEmpty());
		reign.shoot("127_siege_gate");
		log(from, goal);
		reign.until("a broken gate", 2500, server -> gate(server, goal) <= 0 || state(server).isOccupied(town(server, goal)) || idle(server, from));
		context.waitTicks(40);
		reign.shoot("128_siege_breach");
		log(from, goal);
		BlockPos center = onServer(server -> town(server, goal).site.center());
		reign.go(center.getX() + 0.5, center.getY() + 22, center.getZ() - 20, 0, 50);

		for (int i = 0; i < 12 && onServer(server -> !state(server).isOccupied(town(server, goal)) && !idle(server, from)); i++) {
			context.waitTicks(300);
			log(from, goal);

			if (i == 1) {
				reign.shoot("129_siege_streets");
			}
		}

		context.waitTicks(60);
		reign.shoot("130_siege_over");
		ReignScenario.check(onServer(server -> state(server).isOccupied(town(server, goal)) || idle(server, from)), "a siege should come to an end");
	}

	/** Nobody is left to go on with it. */
	private static boolean idle(MinecraftServer server, int from) {
		return town(server, from).army.squads().stream().noneMatch(squad -> squad.order() == Squad.Order.MARCH);
	}

	private static double gate(MinecraftServer server, int town) {
		Siege siege = state(server).wars().siege(town);
		return siege == null ? Siege.GATE : siege.gate();
	}

	private static long seen(MinecraftServer server, int home) {
		return town(server, home).army.soldiers().stream().filter(soldier -> soldier.squad() != 0 && soldier.body != null && server.overworld().getEntity(soldier.body) instanceof SoldierEntity entity && entity.isAlive()).count();
	}

	private void log(int from, int goal) {
		doOnServer(server -> {
			Settlement home = town(server, from);
			Kingdoms.LOGGER.info("  Gate {}, attackers {} ({} in the flesh), defenders {}, held by {}; {}", Math.round(gate(server, goal)), home.army.squads().stream().mapToInt(squad -> home.army.members(squad).size()).sum(),
					seen(server, from), town(server, goal).army.size(), state(server).holder(town(server, goal)).name,
					home.army.squads().stream().map(squad -> squad.order() + " " + Math.round(squad.distanceTo(town(server, goal).site.center().getX(), town(server, goal).site.center().getZ()))).toList());
			BlockPos square = town(server, goal).site.center();
			Siege siege = state(server).wars().siege(goal);
			Kingdoms.LOGGER.info("    Held for {}; others around: {}", siege == null ? 0 : siege.held(), state(server).settlements().stream().filter(town -> town.id != from)
					.flatMap(town -> town.army.squads().stream().filter(squad -> squad.isAway() && squad.distanceTo(square.getX(), square.getZ()) < 250)
							.map(squad -> town.name + " " + town.army.members(squad).size() + " " + squad.order() + " " + Math.round(squad.distanceTo(square.getX(), square.getZ())))).toList());
		});
	}

	private void call(int city, List<Integer> others) {
		if (others.size() < 2 || onServer(server -> state(server).realmRuledBy(player(server).getUUID()) == null)) {
			Kingdoms.LOGGER.warn("Nobody left to call");
			return;
		}

		int friend = others.get(0);
		int enemy = others.get(1);
		doOnServer(server -> {
			Realm me = state(server).realmRuledBy(player(server).getUUID());
			state(server).diplomacy().sign(Treaty.ALLIANCE, me.id, realm(server, friend).id, 0, 0, state(server).lastDay());
			Wars.begin(server, state(server), realm(server, enemy), realm(server, friend), Cause.BORDER);
		});
		context.waitTicks(10);
		openWar(friend);
		reign.shoot("132_called");
		reign.click("gui.kingdoms.war.join");
		context.waitTicks(10);
		ReignScenario.check(onServer(server -> state(server).wars().areAtWar(state(server).realmRuledBy(player(server).getUUID()).id, realm(server, enemy).id)), "whoever answers the call is at war");
		reign.shoot("133_joined");
		close();
		doOnServer(server -> List.copyOf(state(server).wars().wars()).forEach(war -> Wars.settle(server, state(server), war, Terms.WHITE)));
	}

	/** What the new building looks like, on the grass outside the gate. */
	private void keep(int city) {
		Walls.Gate gate = onServer(server -> town(server, city).site.walls().gates().getFirst());
		double[] view = onServer(server -> {
			Settlement town = town(server, city);
			BuildingType kind = Construction.type(server, "kingdoms:keep");
			Walls.Point spot = gate.along(45);
			int y = ground(server.overworld(), spot.x(), spot.z());
			Plot plot = new Plot((int) spot.x(), y, (int) spot.z(), 0);
			BuildingPiece.of(plot, kind.look(), 2, town.culture, town.heraldry).raise(server.overworld());
			return new double[] {spot.x() + 5, y + 8, spot.z() + 30};
		});
		reign.command("gamemode spectator @a");
		reign.go(view[0], view[1], view[2], 180, 15);
		context.waitTicks(40);
		reign.shoot("135_keep");
	}

	/** One villager king against another, from the first march to the peace, without anybody helping. */
	private void kings() {
		List<Integer> capitals = onServer(server -> state(server).realms().stream().filter(Realm::hasVillagerRuler).map(realm -> realm.capitalId).toList());

		if (capitals.size() < 2) {
			Kingdoms.LOGGER.warn("Not enough kings left");
			return;
		}

		int strong = capitals.get(0);
		int weak = capitals.stream().skip(1).min(Comparator.comparingDouble(id -> onServer(server -> town(server, id).site.center().distSqr(town(server, strong).site.center())))).orElseThrow();
		int before = onServer(server -> {
			int entries = state(server).chronicle().size();

			while (town(server, strong).army.size() < 30) {
				Military.enlist(town(server, strong));
			}

			return entries;
		});
		succeeds(onServer(server -> "kingdoms war between \"" + realm(server, strong).name + "\" \"" + realm(server, weak).name + "\""));
		int loser = onServer(server -> realm(server, weak).id);

		for (int i = 0; i < 30 && onServer(server -> !state(server).wars().wars().isEmpty() && state(server).settlements().stream().noneMatch(town -> town.realmId == loser && state(server).isOccupied(town))); i++) {
			context.waitTicks(400);

			// Two kings of the same strength may well stay behind their walls: no use in watching them.
			if (i >= 4 && onServer(server -> state(server).settlements().stream().filter(town -> town.realmId == loser || town.id == strong).flatMap(town -> town.army.squads().stream()).noneMatch(squad -> squad.order() == net.kingdomsmod.army.Squad.Order.MARCH))) {
				break;
			}

			doOnServer(server -> state(server).wars().wars().forEach(war -> {
				for (int id : new int[] {war.first, war.second}) {
					Realm each = state(server).realm(id);
					Kingdoms.LOGGER.info("  {} ({}), strength {}, score {}:", each.name, each.personality, Math.round(Wars.strength(state(server), each)), Math.round(war.score(id)));
					state(server).settlementsOf(each).forEach(town -> Kingdoms.LOGGER.info("    {} held by {}, level {}, {} soldiers; {}", town.name, state(server).holder(town).name, town.level.index(), town.army.size(),
							town.army.squads().stream().map(squad -> town.army.members(squad).size() + " " + squad.order() + " to " + (squad.target() == 0 ? "-" : town(server, squad.target()).name + " "
									+ Math.round(squad.distanceTo(town(server, squad.target()).site.center().getX(), town(server, squad.target()).site.center().getZ()))) + " hungry " + squad.hungryDays()).toList()));
				}
			}));
		}

		for (int i = 0; i < 12 && onServer(server -> !state(server).wars().wars().isEmpty()); i++) {
			reign.command("kingdoms day 1");
			context.waitTicks(20);
		}

		doOnServer(server -> state(server).chronicle().stream().skip(before).map(entry -> entry.text().getString()).forEach(text -> Kingdoms.LOGGER.info("  Kings: {}", text)));
		ReignScenario.check(onServer(server -> state(server).wars().wars().isEmpty()), "kings should come to an agreement in the end");
	}

	/** Lets the villager kings get at each other for a while. */
	private void years(int home, int city) {
		KingdomsConfig.get().aiWars = true;
		KingdomsConfig.get().warFrequency = 4;
		int before = onServer(server -> state(server).chronicle().size());
		long start = System.nanoTime();
		int most = 0;

		for (int i = 0; i < 15; i++) {
			doOnServer(server -> {
				for (int id : new int[] {home, city}) {
					town(server, id).satisfaction = 80;
					town(server, id).stock.put(Resource.FOOD, 600.0);
				}

				// The player's own adventures are over for now.
				Realm me = state(server).realmRuledBy(player(server).getUUID());

				if (me != null) {
					List.copyOf(state(server).wars().of(me.id)).forEach(war -> Wars.settle(server, state(server), war, Terms.WHITE));
				}
			});
			reign.command("kingdoms day 1");
			context.waitTicks(30);
			most = Math.max(most, onServer(server -> state(server).wars().wars().size()));
		}

		KingdomsConfig.get().warFrequency = 1;
		int wars = most;
		doOnServer(server -> {
			KingdomsState state = state(server);
			Kingdoms.LOGGER.info("Fifteen days in {} ms, at most {} wars at once", (System.nanoTime() - start) / 1_000_000, wars);
			state.realms().forEach(realm -> Kingdoms.LOGGER.info("  {}: {}, {} towns, strength {}, {} coins, weariness {}", realm.name, realm.personality, state.settlementsOf(realm).size(),
					Math.round(Wars.strength(state, realm)), Math.round(realm.treasury), Math.round(state.wars().weariness(realm.id))));
			state.chronicle().stream().skip(Math.min(before, Math.max(0, state.chronicle().size() - 80))).map(entry -> entry.text().getString()).forEach(text -> Kingdoms.LOGGER.info("  Chronicle: {}", text));
		});
	}
}
