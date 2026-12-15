package net.kingdomsmod.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.army.Formation;
import net.kingdomsmod.army.Hurdle;
import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.client.gui.RegisterScreen;
import net.kingdomsmod.entity.SoldierEntity;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.work.Military;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;

/** The army of a player's realm, from training to mercenaries, and every command a player can type. */
final class ArmyAct {
	private final ReignScenario reign;
	private final ClientGameTestContext context;

	ArmyAct(ReignScenario reign, ClientGameTestContext context) {
		this.reign = reign;
		this.context = context;
	}

	// --- helpers --------------------------------------------------------------------------------

	private <T> T onServer(Function<MinecraftServer, T> question) {
		return reign.game().getServer().computeOnServer(question::apply);
	}

	private static Settlement town(MinecraftServer server, int id) {
		return KingdomsState.get(server).settlement(id);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	/** Types a command as the player and returns its result. */
	private int type(String command) {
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
		int result = type(command);
		ReignScenario.check(result > 0, "/" + command + " should work, but returned " + result);
	}

	private static List<SoldierEntity> bodies(MinecraftServer server, Settlement town, Squad squad) {
		List<SoldierEntity> bodies = new ArrayList<>();

		for (Soldier soldier : squad == null ? town.army.soldiers() : town.army.members(squad)) {
			if (soldier.body != null && server.overworld().getEntity(soldier.body) instanceof SoldierEntity entity && entity.isAlive()) {
				bodies.add(entity);
			}
		}

		return bodies;
	}

	private static int ground(ServerLevel level, double x, double z) {
		level.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
	}

	/** Looks at a company from its front, slightly from above. */
	private void faceSquad(int id, int squadId, double distance, double height) {
		double[] view = onServer(server -> {
			Squad squad = town(server, id).army.squad(squadId);
			double angle = Math.toRadians(squad.yaw);
			double x = squad.x - Math.sin(angle) * distance;
			double z = squad.z + Math.cos(angle) * distance;
			return new double[] {x, Math.max(ground(server.overworld(), x, z), ground(server.overworld(), squad.x, squad.z)) + height, z, squad.yaw + 180};
		});
		reign.go(view[0], view[1], view[2], (float) view[3], (float) Math.toDegrees(Math.atan2(height, distance + 3)));
	}

	// --- acts -----------------------------------------------------------------------------------

	void commands(int first, int city) {
		reign.command("gamemode creative @a");
		String name = onServer(server -> town(server, city).name);
		String small = onServer(server -> town(server, first).name);

		for (String literal : List.of("structure", "biome", "poi", "village")) {
			ReignScenario.check(onServer(server -> server.getCommands().getDispatcher().getRoot().getChild("locate").getChild(literal) != null), "/locate " + literal + " is missing");
		}

		reign.command("gamerule send_command_feedback true");

		for (int level = 0; level <= 4; level++) {
			long start = System.nanoTime();
			int wanted = level;
			int distance = type("locate village " + level);
			Kingdoms.LOGGER.info("/locate village {}: {} blocks in {} ms", level, distance, (System.nanoTime() - start) / 1_000_000);
			ReignScenario.check(distance > 0, "a village of level " + wanted + " should be found");
		}

		for (String search : List.of("3 desert", "2 maritime", "4 nordic")) {
			long start = System.nanoTime();
			int distance = type("locate village " + search);
			Kingdoms.LOGGER.info("/locate village {}: {} blocks in {} ms", search, distance, (System.nanoTime() - start) / 1_000_000);
		}

		context.waitTicks(10);
		reign.shoot("80_locate");
		ReignScenario.check(type("locate village 7") < 0, "there is no level 7");
		ReignScenario.check(type("locate village 2 martian") <= 0, "there is no such culture");
		ReignScenario.check(type("locate biome minecraft:plains") >= 0 && type("locate structure #minecraft:village") >= 0, "the game's own locate must go on working");

		for (String command : List.of("help", "list", "list mine", "list level 1", "near", "near 1", "home", "stock", "stock " + small, "tax low", "tax normal", "find " + name.substring(0, 3).toLowerCase(),
				"army", "treasury set 5000", "treasury add 1000", "soldiers 8", "mood 90")) {
			if (!command.equals("army")) {
				succeeds("kingdoms " + command);
			}
		}

		ReignScenario.check(type("kingdoms find zzzz") < 0, "nothing is called like that");
		ReignScenario.check(type("kingdoms army 999 patrol") < 0, "nobody has that many companies");
		succeeds("kingdoms tp " + name);
		reign.until("arrival", 100, server -> town(server, city).site.center().closerThan(player(server).blockPosition(), 200));

		for (String good : List.of("food", "wood", "stone", "iron", "tools")) {
			succeeds("kingdoms stores add " + good + " 2000");
		}

		succeeds("kingdoms soldiers 10");
		context.waitTicks(10);
		type("kingdoms help");
		context.waitTicks(5);
		context.getInput().pressKey(InputConstants.KEY_T);
		context.waitTicks(10);
		reign.shoot("81_help");
		context.setScreen(() -> null);
		succeeds("kingdoms stock");
		type("kingdoms list");
		context.waitTicks(5);
		context.getInput().pressKey(InputConstants.KEY_T);
		context.waitTicks(10);
		reign.shoot("82_list");
		context.setScreen(() -> null);
		reign.command("gamerule send_command_feedback false");
		succeeds("kingdoms info " + name);
		context.waitForScreen(RegisterScreen.class);
		context.setScreen(() -> null);
		succeeds("kingdoms register");
		context.waitForScreen(RegisterScreen.class);
		context.setScreen(() -> null);
	}

	void training(int city) {
		reign.command("time set 2000");
		onServer(server -> {
			Settlement town = town(server, city);

			for (String type : List.of("kingdoms:barracks", "kingdoms:stables", "kingdoms:armoury", "kingdoms:training_ground")) {
				if (town.works.count(type) == 0) {
					town.works.found(type);
				}
			}

			return null;
		});
		context.getInput().pressKey(InputConstants.KEY_K);
		context.waitForScreen(RegisterScreen.class);
		reign.click("gui.kingdoms.tab.army");
		context.waitTicks(3);

		// The register opens on the town nearest to the player.
		for (int i = 0; i < 4 && context.computeOnClient(client -> ((RegisterScreen) client.gui.screen()).town()) != city; i++) {
			reign.clickRow(">", 1);
		}

		reign.shoot("83_army_soldiers");
		int learning = onServer(server -> learning(town(server, city)));
		reign.click("gui.kingdoms.army.train");
		context.waitTicks(10);
		ReignScenario.check(onServer(server -> learning(town(server, city))) == learning + 1, "the button should send somebody to train");
		context.setScreen(() -> null);

		onServer(server -> {
			Settlement town = town(server, city);
			Realm realm = KingdomsState.get(server).realmOf(town);

			for (int i = 0; i < 2; i++) {
				for (String unit : List.of("kingdoms:archer", "kingdoms:swordsman", "kingdoms:cavalry")) {
					Hurdle hurdle = Military.hurdle(KingdomsState.get(server), realm, town, unit);
					ReignScenario.check(Military.train(KingdomsState.get(server), realm, town, unit).isPresent(), unit + " cannot be trained: " + hurdle);
				}
			}

			ReignScenario.check(Military.hurdle(KingdomsState.get(server), realm, town, "kingdoms:royal_guard") == Hurdle.CAPITAL, "royal guards belong in the capital");
			return null;
		});
		reign.command("kingdoms day 4");
		ReignScenario.check(onServer(server -> town(server, city).army.count("kingdoms:cavalry")) >= 2, "there should be cavalry by now");
		onServer(server -> {
			Settlement town = town(server, city);
			town.satisfaction = 90;
			Map<String, Integer> classes = new java.util.TreeMap<>();
			town.army.soldiers().forEach(soldier -> classes.merge(soldier.unit(), 1, Integer::sum));
			Kingdoms.LOGGER.info("Army of {}: {}", town.name, classes);
			return null;
		});
	}

	private static int learning(Settlement town) {
		return (int) town.army.soldiers().stream().filter(soldier -> soldier.course() != null).count();
	}

	void mercenaries(int city) {
		boolean hired = false;

		for (int day = 0; day < 20 && !hired; day++) {
			hired = onServer(server -> Military.hire(server, KingdomsState.get(server).realmOf(town(server, city)), town(server, city)));

			if (!hired) {
				reign.command("kingdoms day 1");
			}
		}

		ReignScenario.check(hired, "a band should turn up sooner or later");
	}

	/** One of each kind, side by side on a platform in the sky. */
	void lineUp(int city) {
		BlockPos center = onServer(server -> town(server, city).site.center());
		reign.go(center.getX() + 0.5, center.getY() + 14, center.getZ() + 0.5, 0, 60);
		reign.until("bodies for the whole garrison", 3000, server -> {
			Settlement town = town(server, city);
			return bodies(server, town, null).stream().map(SoldierEntity::unit).distinct().count() >= town.army.soldiers().stream().map(Soldier::unit).distinct().count();
		});
		int y = center.getY() + 40;
		onServer(server -> {
			ServerLevel level = server.overworld();

			for (int x = -9; x <= 9; x++) {
				for (int z = -3; z <= 2; z++) {
					level.setBlockAndUpdate(center.offset(x, 39, z), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
				}
			}

			List<String> seen = new ArrayList<>();

			for (SoldierEntity soldier : bodies(server, town(server, city), null)) {
				if (!seen.contains(soldier.unit())) {
					Entity body = soldier.getVehicle() == null ? soldier : soldier.getVehicle();
					ReignScenario.check(!soldier.unit().equals("kingdoms:cavalry") || body instanceof Horse, "cavalry should ride");
					body.snapTo(center.getX() - 6.5 + seen.size() * 2.2, y, center.getZ() + 0.5, 180, 0);

					if (body instanceof Horse horse) {
						horse.setNoAi(true);
						horse.setYBodyRot(180);
						horse.setYHeadRot(180);
					}

					soldier.setNoAi(true);
					soldier.setYRot(180);
					soldier.setYHeadRot(180);
					soldier.setYBodyRot(180);
					seen.add(soldier.unit());
				}
			}

			Kingdoms.LOGGER.info("Line-up: {}", seen);
			return null;
		});
		reign.command("gamemode spectator @a");
		reign.go(center.getX() + 0.5, y + 0.3, center.getZ() - 6.5, 0, 4);
		context.waitTicks(20);
		reign.shoot("84_units");
		reign.go(center.getX() - 3.5, y, center.getZ() - 2.8, 0, 4);
		reign.shoot("85_units_left");
		reign.go(center.getX() + 4.5, y, center.getZ() - 2.8, 0, 4);
		reign.shoot("86_units_right");
		onServer(server -> {
			bodies(server, town(server, city), null).forEach(soldier -> {
				if (soldier.isNoAi()) {
					soldier.discard();
				}
			});

			for (BlockPos pos : BlockPos.betweenClosed(center.offset(-9, 39, -3), center.offset(9, 39, 2))) {
				server.overworld().removeBlock(pos, false);
			}

			return null;
		});
		context.waitTicks(5);
		ReignScenario.check(onServer(server -> server.overworld().getEntitiesOfClass(Horse.class, new net.minecraft.world.phys.AABB(center).inflate(20, 60, 20), Horse::isNoAi).isEmpty()),
				"a horse should leave with its rider");
	}

	void companies(int first, int city) {
		context.getInput().pressKey(InputConstants.KEY_K);
		context.waitForScreen(RegisterScreen.class);
		reign.click("gui.kingdoms.tab.army");

		// The register opens on the town nearest to the player.
		for (int i = 0; i < 4 && context.computeOnClient(client -> ((RegisterScreen) client.gui.screen()).town()) != city; i++) {
			reign.clickRow(">", 1);
		}

		reign.click("gui.kingdoms.army.part.bands");
		context.waitTicks(5);
		reign.shoot("87_army_bands");
		reign.click("gui.kingdoms.army.part.companies");
		int before = onServer(server -> town(server, city).army.ownSquads());
		reign.click("gui.kingdoms.army.form");
		context.waitTicks(10);
		ReignScenario.check(onServer(server -> town(server, city).army.ownSquads()) == before + 1, "a company should have been formed");
		reign.click("gui.kingdoms.army.formation");
		context.waitTicks(10);
		Squad squad = onServer(server -> town(server, city).army.squads().stream().filter(each -> each.contract() == 0).reduce((a, b) -> b).orElseThrow());
		ReignScenario.check(squad.formation == Formation.COLUMN, "the formation should have changed to the next one");
		reign.shoot("88_army_companies");
		reign.click("order.kingdoms.patrol.command");
		context.waitTicks(10);
		ReignScenario.check(squad.order() == Squad.Order.PATROL && squad.isAway(), "the company should be on patrol");
		reign.click("gui.kingdoms.army.general");
		context.waitTicks(10);
		reign.shoot("89_army_patrol");
		context.setScreen(() -> null);

		// On their rounds.
		reign.command("gamemode spectator @a");
		faceSquad(city, squad.id, 14, 6);
		reign.until("a patrol in the flesh", 1200, server -> bodies(server, town(server, city), squad).size() == town(server, city).army.members(squad).size());
		double[] from = {squad.x, squad.z};
		reign.until("a patrol that moves", 1200, server -> squad.distanceTo(from[0], from[1]) > 10);
		faceSquad(city, squad.id, 11, 5);
		context.waitTicks(30);
		reign.shoot("90_patrol");
		reign.until("people in their ranks", 1200, server -> bodies(server, town(server, city), squad).stream().filter(entity -> entity.distanceToPlace() < 6).count() * 3
				>= town(server, city).army.members(squad).size() * 2L);

		// Out with the sovereign.
		reign.command("gamemode creative @a");
		double[] spot = onServer(server -> field(server, town(server, city)));
		reign.command("tp @a " + (int) spot[0] + " " + (int) spot[1] + " " + (int) spot[2]);
		onServer(server -> {
			server.overworld().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, player(server).getBoundingBox().inflate(60)).forEach(Entity::discard);
			Settlement town = town(server, city);
			Realm realm = KingdomsState.get(server).realmOf(town);

			for (Squad each : town.army.squads()) {
				each.formation = each.contract() == 0 ? Formation.LINE : Formation.LOOSE;
				ReignScenario.check(Military.command(KingdomsState.get(server), realm, town, each, Squad.Order.FOLLOW, null, 0, null), "they should follow");
			}

			return null;
		});
		reign.until("everybody at the sovereign's side", 4000, server -> town(server, city).army.squads().stream().allMatch(each -> each.distanceTo(player(server).getX(), player(server).getZ()) < (each.contract() == 0 ? 20 : 12)
				&& bodies(server, town(server, city), each).size() == town(server, city).army.members(each).size()));
		context.waitTicks(100);
		faceSquad(city, squad.id, 9, 3);
		context.waitTicks(60);
		reign.shoot("91_following");

		// The rally key makes them halt where they are.
		context.getInput().pressKey(InputConstants.KEY_G);
		context.waitTicks(10);
		ReignScenario.check(onServer(server -> town(server, city).army.squads().stream().allMatch(each -> each.order() == Squad.Order.HOLD)), "the rally key should halt them");
		reign.command("gamemode spectator @a");

		for (Formation formation : Formation.values()) {
			onServer(server -> squad.formation = formation);
			context.waitTicks(120);
			faceSquad(city, squad.id, 9, 5);
			context.waitTicks(20);
			double[] off = onServer(server -> new double[] {bodies(server, town(server, city), squad).stream().mapToDouble(SoldierEntity::distanceToPlace).max().orElse(99)});
			Kingdoms.LOGGER.info("{}: worst distance from a place {}", formation, off[0]);
			reign.shoot("92_formation_" + formation.id());
		}

		battle(city, squad);
		march(first, city, squad);
	}

	/** A dry and fairly flat place outside the town. */
	private static double[] field(MinecraftServer server, Settlement town) {
		ServerLevel level = server.overworld();
		BlockPos center = town.site.center();
		double[] best = null;
		int bestSpread = Integer.MAX_VALUE;

		for (int reach = 130; reach <= 190; reach += 30) {
			for (int step = 0; step < 24; step++) {
				double angle = step * Math.PI / 12;
				int x = center.getX() + (int) (Math.cos(angle) * reach);
				int z = center.getZ() + (int) (Math.sin(angle) * reach);
				int low = Integer.MAX_VALUE;
				int high = Integer.MIN_VALUE;
				int water = 0;

				for (int dx = -16; dx <= 16; dx += 4) {
					for (int dz = -16; dz <= 16; dz += 4) {
						int y = ground(level, x + dx, z + dz);
						low = Math.min(low, y);
						high = Math.max(high, y);
						water += level.getFluidState(new BlockPos(x + dx, y - 1, z + dz)).isEmpty() ? 0 : 20;
						water += level.getHeight(Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz) > y ? 8 : 0;
						water += level.getBlockState(new BlockPos(x + dx, y, z + dz)).isAir() ? 0 : 1;
					}
				}

				if (high - low + water < bestSpread) {
					bestSpread = high - low + water;
					best = new double[] {x, ground(level, x, z), z};
				}
			}
		}

		Kingdoms.LOGGER.info("Field at {} {} {}, unevenness {}", best[0], best[1], best[2], bestSpread);
		return best;
	}

	private void battle(int city, Squad squad) {
		List<Zombie> enemies = onServer(server -> {
			ServerLevel level = server.overworld();
			List<Zombie> raised = new ArrayList<>();
			double angle = Math.toRadians(squad.yaw);

			for (int i = 0; i < 6; i++) {
				double x = squad.x - Math.sin(angle) * 11 + Math.cos(angle) * (i - 3) * 2;
				double z = squad.z + Math.cos(angle) * 11 + Math.sin(angle) * (i - 3) * 2;
				Zombie zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
				zombie.snapTo(x, ground(level, x, z), z, 0, 0);
				zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				zombie.setPersistenceRequired();
				level.addFreshEntity(zombie);
				raised.add(zombie);
			}

			return raised;
		});
		int people = onServer(server -> town(server, city).army.size());
		context.waitTicks(35);
		reign.shoot("93_battle");
		reign.until("the company wins", 1600, server -> enemies.stream().noneMatch(Entity::isAlive));
		Kingdoms.LOGGER.info("Lost {} of {} in the fight", people - onServer(server -> town(server, city).army.size()), people);
		reign.until("order restored", 800, server -> town(server, city).army.squad(squad.id) == null
				|| bodies(server, town(server, city), squad).stream().allMatch(entity -> entity.distanceToPlace() < 3));
	}

	private void march(int first, int city, Squad squad) {
		// Far from anybody's eyes, at walking pace.
		onServer(server -> {
			Settlement town = town(server, city);
			ReignScenario.check(Military.command(KingdomsState.get(server), KingdomsState.get(server).realmOf(town), town, squad, Squad.Order.MARCH, null, 0, town(server, first)), "they should march");
			return null;
		});
		BlockPos center = onServer(server -> town(server, city).site.center());
		reign.command("gamemode creative @a");
		reign.command("tp @a " + (center.getX() - 2000) + " 200 " + (center.getZ() - 2000));
		context.waitTicks(40);
		double[] from = onServer(server -> new double[] {squad.x, squad.z});
		context.waitTicks(400);
		double walked = onServer(server -> squad.distanceTo(from[0], from[1]));
		Kingdoms.LOGGER.info("Marched {} blocks in 20 seconds", walked);
		ReignScenario.check(walked > 50 && walked < 160, "twenty seconds of marching should take them about 100 blocks, not " + walked);
		ReignScenario.check(onServer(server -> town(server, city).army.members(squad).stream().allMatch(soldier -> soldier.body == null || server.overworld().getEntity(soldier.body) == null)),
				"nobody needs a body where nobody is looking");
		// On to the goal.
		onServer(server -> {
			BlockPos goal = town(server, first).site.center();
			squad.x = goal.getX() + 40;
			squad.z = goal.getZ();
			return null;
		});
		reign.until("arrival at the other town", 600, server -> squad.distanceTo(town(server, first).site.center().getX(), town(server, first).site.center().getZ()) < 13);
		reign.command("gamemode spectator @a");
		faceSquad(city, squad.id, 10, 6);
		reign.until("guests in town", 1200, server -> bodies(server, town(server, city), squad).size() == town(server, city).army.members(squad).size());
		context.waitTicks(40);
		reign.shoot("94_guests");
		double food = onServer(server -> squad.provisions());
		reign.command("kingdoms day 1");
		ReignScenario.check(onServer(server -> squad.provisions()) >= food - 0.01, "a friendly town should feed them");
		// And back home.
		onServer(server -> {
			Settlement town = town(server, city);

			for (Squad each : town.army.squads()) {
				Military.command(KingdomsState.get(server), KingdomsState.get(server).realmOf(town), town, each, Squad.Order.GARRISON, null, 0, null);
				each.x = town.site.center().getX() + 5;
				each.z = town.site.center().getZ();
			}

			return null;
		});
		reign.until("everybody home", 200, server -> town(server, city).army.squads().stream().noneMatch(Squad::isAway));
		reign.go(center.getX() + 0.5, center.getY() + 14, center.getZ() + 0.5, 0, 60);
		reign.until("everybody back at their posts", 3000, server -> bodies(server, town(server, city), null).size() == town(server, city).army.size());
		reign.shoot("95_home");
	}

	void betrayal(int city) {
		if (onServer(server -> town(server, city).army.contracts().isEmpty())) {
			Kingdoms.LOGGER.warn("The band has already left, nobody to betray");
			return;
		}

		String band = onServer(server -> town(server, city).army.contracts().getFirst().name);

		for (int day = 0; day < 6 && onServer(server -> !town(server, city).army.contracts().isEmpty()); day++) {
			onServer(server -> {
				Realm realm = KingdomsState.get(server).realmOf(town(server, city));
				realm.treasury = 0;
				realm.tax = net.kingdomsmod.rule.TaxLevel.NONE;
				return null;
			});
			reign.command("kingdoms day 1");
		}

		onServer(server -> {
			Realm realm = KingdomsState.get(server).realmOf(town(server, city));
			realm.treasury = 2000;
			realm.tax = net.kingdomsmod.rule.TaxLevel.NORMAL;
			return null;
		});
		boolean told = onServer(server -> KingdomsState.get(server).chronicle().stream().anyMatch(entry -> entry.toString().contains("betrayal") || entry.text().getString().contains(band)));
		BlockPos center = onServer(server -> town(server, city).site.center());
		int raiders = onServer(server -> server.overworld().getEntitiesOfClass(AbstractIllager.class, new net.minecraft.world.phys.AABB(center).inflate(120)).size());
		Kingdoms.LOGGER.info("{} turned on us: {} raiders, in the chronicle: {}", band, raiders, told);
		ReignScenario.check(told && raiders > 0, "unpaid mercenaries should turn on their employer");
		reign.shoot("96_betrayal");
		reign.command("kingdoms mood 90");
	}
}
