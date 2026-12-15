package net.kingdomsmod.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.ModContent;
import net.kingdomsmod.block.ThroneBlock;
import net.kingdomsmod.build.Building;
import net.kingdomsmod.build.Plot;
import net.kingdomsmod.build.Proposal;
import net.kingdomsmod.build.Works;
import net.kingdomsmod.client.gui.CultureScreen;
import net.kingdomsmod.client.gui.RegisterScreen;
import net.kingdomsmod.client.gui.WarehouseScreen;
import net.kingdomsmod.entity.KingEntity;
import net.kingdomsmod.entity.SoldierEntity;
import net.kingdomsmod.entity.WorkerEntity;
import net.kingdomsmod.labour.Orders;
import net.kingdomsmod.labour.Priority;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.realm.Storehouse;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.work.Atlas;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.Labour;
import net.kingdomsmod.world.BuildingPiece;
import net.kingdomsmod.work.Workplaces;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Plays through a conquest: slay the king, take the crown, rule, annex a second realm, lose it all. */
final class ReignScenario {
	private final ClientGameTestContext context;
	private TestSingleplayerContext game;
	private UUID playerId;

	ReignScenario(ClientGameTestContext context) {
		this.context = context;
	}

	void run() {
		// Villager kings have their wars in an act of their own, and leave the player alone.
		KingdomsConfig.get().aiWars = false;
		KingdomsConfig.get().peacefulDays = 100_000;
		// Good and bad days have an act of their own too.
		KingdomsConfig.get().events = false;
		game = TourScenario.newWorld(context);

		try {
			playerId = game.getServer().computeOnServer(server -> player(server).getUUID());
			command("time set 2000");
			List<Survey.Find> finds = game.getServer().computeOnServer(server -> Survey.around(server.overworld(), Integer.getInteger("kingdoms.regions", 3)));
			finds.sort(Comparator.comparingDouble(find -> find.start().getBoundingBox().getCenter().distSqr(BlockPos.ZERO)));
			Survey.Find small = finds.stream().filter(find -> find.level() == 1).findFirst().orElseThrow();
			Survey.Find city = finds.stream().filter(find -> find.level() >= 3).findFirst().orElseThrow();

			int first = conquerSmallVillage(small);

			if (!Boolean.getBoolean("kingdoms.skipLabour")) {
				labour(first);
			}

			if (!Boolean.getBoolean("kingdoms.skipBuild")) {
				building(first, finds.stream().filter(find -> find != small && find != city && find.level() >= 1).findFirst().orElseThrow());
			}

			if (!Boolean.getBoolean("kingdoms.skipDiplomacy") || !Boolean.getBoolean("kingdoms.skipWar") || !Boolean.getBoolean("kingdoms.skipLand") || !Boolean.getBoolean("kingdoms.skipCourt") || !Boolean.getBoolean("kingdoms.skipProgress")) {
				// Only realms somebody has come near to are on the books.
				List<Survey.Find> others = new ArrayList<>(finds.stream().filter(find -> find != small && find != city && find.level() >= 1).toList());
				List<Survey.Find> near = new ArrayList<>(others.subList(0, Math.min(5, others.size())));
				others.removeAll(near);
				others.stream().filter(find -> game.getServer().computeOnServer(server -> Atlas.isCoastal(find.start().getBoundingBox().getCenter()))).limit(4).forEach(near::add);
				Kingdoms.LOGGER.info("Visiting {} of {} places", near.size(), others.size() + near.size());
				near.forEach(find -> {
					BlockPos center = find.start().getBoundingBox().getCenter();
					int known = state(state -> state.settlements().size());
					command("gamemode spectator @a");
					go(center.getX(), center.getY() + 40, center.getZ(), 0, 80);

					for (int i = 0; i < 60 && state(state -> state.settlements().size()) == known; i++) {
						context.waitTicks(10);
					}
				});
				command("gamemode creative @a");
			}

			if (!Boolean.getBoolean("kingdoms.skipDiplomacy")) {
				new DiplomacyAct(this, context).run(first);
			}

			if (!Boolean.getBoolean("kingdoms.skipLand")) {
				new LandAct(this, context).run(first);

				if (Boolean.getBoolean("kingdoms.landOnly")) {
					reload(first, first);
					return;
				}
			}

			if (!Boolean.getBoolean("kingdoms.skipCourt")) {
				CourtAct court = new CourtAct(this, context);
				court.run(first);

				if (Boolean.getBoolean("kingdoms.courtOnly")) {
					reload(first, first);
					court.abdicate(first);
					return;
				}
			}

			int second = annexCity(city, first);

			if (Boolean.getBoolean("kingdoms.progressOnly")) {
				new ProgressAct(this, context).run(first, second);
				reload(first, second);
				return;
			}

			cityWork(second);
			gates(second);
			defence(second);

			if (!Boolean.getBoolean("kingdoms.skipArmy")) {
				ArmyAct army = new ArmyAct(this, context);
				army.commands(first, second);
				army.training(second);
				army.mercenaries(second);
				army.lineUp(second);
				army.companies(first, second);
				army.betrayal(second);
			}

			if (!Boolean.getBoolean("kingdoms.skipWar")) {
				new WarAct(this, context).run(first, second);
			}

			if (!Boolean.getBoolean("kingdoms.skipProgress")) {
				new ProgressAct(this, context).run(first, second);
			}

			reload(first, second);
			revolts(first, second);
			oldWorld(first);
		} finally {
			game.close();
		}
	}

	// --- helpers --------------------------------------------------------------------------------

	TestSingleplayerContext game() {
		return game;
	}

	void command(String command) {
		game.getServer().runCommand(command);
	}

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}

	private <T> T state(Function<KingdomsState, T> question) {
		return game.getServer().computeOnServer(server -> question.apply(KingdomsState.get(server)));
	}

	void until(String what, int ticks, Predicate<MinecraftServer> condition) {
		// Loading the world takes as long as ever, however fast the clock runs.
		for (int i = 0; i < ticks * Math.max(1, TourScenario.RATE / 20); i += 5) {
			if (game.getServer().computeOnServer(condition::test)) {
				return;
			}

			context.waitTicks(5);
		}

		throw new AssertionError("Timed out waiting for: " + what);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	void shoot(String name) {
		context.takeScreenshot(TestScreenshotOptions.of("reign_" + name).disableCounterPrefix());
	}

	/** Presses a button of the open screen with a real mouse click. */
	void click(String key) {
		double[] spot = context.computeOnClient(client -> {
			AbstractWidget widget = client.gui.screen().children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
					.filter(each -> each.visible && each.active && each.getMessage().getContents() instanceof TranslatableContents text && text.getKey().equals(key)).findFirst()
					.orElseThrow(() -> new AssertionError("No usable button " + key));
			double scale = client.getWindow().getGuiScale();
			return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
		});
		context.getInput().setCursorPos(spot[0], spot[1]);
		context.waitTick();
		context.getInput().pressMouse(0);
		context.waitTicks(3);
	}

	void go(double x, double y, double z, float yaw, float pitch) {
		Camera.moveTo(context, game, x, y, z, yaw, pitch);
	}

	private void standInHall(Survey.Find find, int distance) {
		BlockPos hall = find.castle().hallPos();
		Direction toThrone = find.castle().throneFacing().getOpposite();
		go(hall.getX() - toThrone.getStepX() * distance + 0.5, hall.getY(), hall.getZ() - toThrone.getStepZ() * distance + 0.5, toThrone.toYRot(), 5);
	}

	private int settlementId(Survey.Find find) {
		BlockPos hall = find.castle().hallPos();
		until("settlement discovered", 400, server -> KingdomsState.get(server).settlementAt(hall) != null);
		return state(state -> state.settlementAt(hall).id);
	}

	private static KingEntity king(MinecraftServer server, int settlement) {
		KingdomsState state = KingdomsState.get(server);
		Realm realm = state.realmOf(state.settlement(settlement));
		return realm.ruler == null || realm.ruler.entity().isEmpty() ? null : (KingEntity) server.overworld().getEntity(realm.ruler.entity().get());
	}

	private ItemStack slayKing(int settlement) {
		until("king present", 600, server -> king(server, settlement) != null);
		return game.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			KingEntity king = king(server, settlement);
			BlockPos where = king.blockPosition();
			king.hurtServer(level, level.damageSources().playerAttack(player(server)), 1000);
			KingdomsState state = KingdomsState.get(server);
			check(state.realmOf(state.settlement(settlement)).ruler == null, "the throne should be empty");
			List<ItemEntity> crowns = level.getEntitiesOfClass(ItemEntity.class, new AABB(where).inflate(6), item -> item.getItem().is(ModContent.CROWN));
			check(crowns.size() == 1, "exactly one crown should drop, found " + crowns.size());
			ItemStack crown = crowns.getFirst().getItem().copy();
			crowns.getFirst().discard();
			return crown;
		});
	}

	private void wear(ItemStack crown) {
		game.getServer().runOnServer(server -> player(server).setItemSlot(EquipmentSlot.HEAD, crown.copy()));
		context.waitTicks(25);
	}

	// --- acts -----------------------------------------------------------------------------------

	private static long embodied(Settlement settlement) {
		return settlement.army.soldiers().stream().filter(soldier -> soldier.body != null).count();
	}

	private int conquerSmallVillage(Survey.Find find) {
		standInHall(find, 2);
		int id = settlementId(find);
		context.waitTicks(20);
		shoot("01_arrival");
		until("king on his throne", 1200, server -> king(server, id) != null && king(server, id).isPassenger());
		context.waitTicks(20);
		shoot("02_king_enthroned");
		until("full garrison", 1200, server -> embodied(KingdomsState.get(server).settlement(id)) == KingdomsState.get(server).settlement(id).soldiers());

		game.getServer().runOnServer(server -> {
			SoldierEntity soldier = server.overworld().getEntitiesOfClass(SoldierEntity.class, AABB.of(KingdomsState.get(server).settlement(id).site.area())).getFirst();
			BlockPos hall = find.castle().hallPos();
			soldier.setNoAi(true);
			soldier.snapTo(hall.getX() + 0.5, hall.getY(), hall.getZ() + 0.5, 180, 0);
			soldier.setYHeadRot(180);
			soldier.setYBodyRot(180);
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f 0 5", hall.getX() + 0.5, (double) hall.getY(), hall.getZ() - 2.1));
		});
		context.waitTicks(30);
		shoot("03_soldier");
		game.getServer().runOnServer(server -> server.overworld().getEntitiesOfClass(SoldierEntity.class, AABB.of(KingdomsState.get(server).settlement(id).site.area()))
				.forEach(soldier -> soldier.setNoAi(false)));

		standInHall(find, 2);
		game.getServer().runOnServer(server -> player(server).interactOn(king(server, id), net.minecraft.world.InteractionHand.MAIN_HAND, king(server, id).position()));
		context.waitForScreen(RegisterScreen.class);
		context.waitTicks(5);
		shoot("04_visitor_register");
		context.setScreen(() -> null);

		ItemStack crown = slayKing(id);
		wear(crown);
		check(state(state -> state.realmOf(state.settlement(id)).isRuledBy(playerId)), "wearing the crown should make the player king");
		context.waitForScreen(CultureScreen.class);
		context.waitTicks(5);
		shoot("05_culture_choice");
		click("culture.kingdoms.maritime");
		click("gui.kingdoms.culture.confirm");
		context.waitTicks(10);
		check(state(state -> state.settlement(id).culture.id()).equals("maritime"), "the chosen culture should be adopted");

		command("give @a minecraft:emerald 200");
		game.getServer().runOnServer(server -> KingdomsState.get(server).settlement(id).stock.put(Resource.IRON, 500.0));
		command("kingdoms day 3");
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_K);
		context.waitForScreen(RegisterScreen.class);
		context.waitTicks(5);
		shoot("06_register_realm");
		click("gui.kingdoms.tab.settlements");
		context.waitTicks(3);
		shoot("07_register_settlements");
		click("gui.kingdoms.tab.economy");
		context.waitTicks(3);
		double before = state(state -> state.realmOf(state.settlement(id)).treasury);
		click("tax.kingdoms.high");
		context.waitTicks(5);
		click("gui.kingdoms.deposit");
		context.waitTicks(10);
		shoot("08_register_economy");
		check(state(state -> state.realmOf(state.settlement(id)).tax.id()).equals("high"), "the tax decree should be carried out");
		check(state(state -> state.realmOf(state.settlement(id)).treasury) == before + 16, "the deposit should reach the treasury");
		click("gui.kingdoms.tab.world");
		context.waitTicks(3);
		shoot("09_register_world");
		click("gui.kingdoms.tab.chronicle");
		context.waitTicks(3);
		shoot("10_register_chronicle");
		context.setScreen(() -> null);

		BlockPos throne = find.castle().thronePos();
		game.getServer().runOnServer(server -> check(ThroneBlock.sit(server.overworld(), throne, server.overworld().getBlockState(throne), player(server)), "the ruler should be able to sit"));
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		context.waitTicks(20);
		shoot("11_player_enthroned");
		context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		game.getServer().runOnServer(server -> player(server).stopRiding());
		return id;
	}

	private static List<WorkerEntity> bodies(MinecraftServer server, int settlement) {
		return server.overworld().getEntitiesOfClass(WorkerEntity.class, AABB.of(KingdomsState.get(server).settlement(settlement).site.area()).inflate(40, 40, 40), LivingEntity::isAlive);
	}

	/** Stands before the open side of the warehouse and looks in. */
	private void faceWarehouse(int settlement, double distance) {
		double[] view = state(state -> {
			Storehouse store = state.settlement(settlement).storehouse;
			BlockPos desk = store.desk();
			BlockPos back = store.slots().get(Resource.FOOD).getFirst();
			boolean alongX = Math.abs(back.getX() - desk.getX()) > Math.abs(back.getZ() - desk.getZ());
			int dx = alongX ? Integer.signum(back.getX() - desk.getX()) : 0;
			int dz = alongX ? 0 : Integer.signum(back.getZ() - desk.getZ());
			return new double[] {desk.getX() + 0.5 - dx * distance, desk.getY(), desk.getZ() + 0.5 - dz * distance, Math.toDegrees(Math.atan2(-dx, dz))};
		});
		go(view[0], view[1] + (distance > 6 ? 3 : 0), view[2], (float) view[3], distance > 6 ? 12 : 15);
	}

	private void labour(int id) {
		BlockPos center = state(state -> state.settlement(id).site.center());
		command("time set 2000");
		until("a warehouse", 1200, server -> KingdomsState.get(server).settlement(id).storehouse != null);
		command("gamemode spectator @a");
		faceWarehouse(id, 11);
		context.waitTicks(20);
		shoot("20_warehouse");
		faceWarehouse(id, 3);
		shoot("21_warehouse_inside");
		until("workers about", 1600, server -> bodies(server, id).size() >= 6);

		// A line-up, to see the clothes.
		game.getServer().runOnServer(server -> {
			Storehouse store = KingdomsState.get(server).settlement(id).storehouse;
			List<WorkerEntity> people = bodies(server, id);

			for (int i = 0; i < Math.min(6, people.size()); i++) {
				WorkerEntity worker = people.get(i);
				worker.setNoAi(true);
				worker.snapTo(store.desk().getX() - 3 + i * 1.3, store.desk().getY() + 20, store.desk().getZ() + 0.5, 180, 0);
				worker.setYHeadRot(180);
				worker.setYBodyRot(180);
				Kingdoms.LOGGER.info("Line-up {}: {}", i, worker.trade());
			}
		});
		BlockPos desk = state(state -> state.settlement(id).storehouse.desk());
		go(desk.getX() + 0.7, desk.getY() + 20, desk.getZ() - 4.5, 0, 5);
		context.waitTicks(10);
		shoot("22_worker_lineup");
		game.getServer().runOnServer(server -> bodies(server, id).stream().filter(WorkerEntity::isNoAi).forEach(worker -> {
			worker.setNoAi(false);
			BlockPos store = KingdomsState.get(server).settlement(id).storehouse.desk();
			BlockPos free = net.kingdomsmod.work.Workplaces.beside(server.overworld(), store).stand();
			worker.snapTo(free.getX() + 0.5, free.getY(), free.getZ() + 0.5, 0, 0);
		}));

		go(center.getX() + 0.5, center.getY() + 16, center.getZ() - 14, 0, 45);
		context.waitTicks(400);
		shoot("23_town_at_work");
		List<String> seen = new ArrayList<>();

		// Catch as many different trades as possible with their hands full.
		for (int i = 0; i < 120 && seen.size() < 5; i++) {
			context.waitTicks(10);
			double[] spot = game.getServer().computeOnServer(server -> bodies(server, id).stream()
					.filter(worker -> !seen.contains(worker.trade()) && (worker.swinging || worker.isAggressive())).findFirst()
					.map(worker -> {
						seen.add(worker.trade());
						return new double[] {worker.getX(), worker.getY(), worker.getZ(), worker.getYRot()};
					}).orElse(null));

			if (spot != null) {
				double side = Math.toRadians(spot[3] + 50);
				double x = spot[0] - Math.sin(side) * 3.5;
				double z = spot[2] + Math.cos(side) * 3.5;
				command(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f facing %.2f %.2f %.2f", x, spot[1] + 1, z, spot[0], spot[1] + 1, spot[2]));
				context.waitTicks(8);
				shoot("24_at_work_" + seen.getLast().replace(':', '_'));
			}
		}

		Kingdoms.LOGGER.info("Trades caught at work: {}", seen);
		game.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			Settlement settlement = KingdomsState.get(server).settlement(id);

			for (int i = 0; i < 60; i++) {
				Workplaces.Spot tree = Workplaces.find(level, settlement, Labour.profession(server, "kingdoms:lumberjack").work());

				if (tree != null) {
					Workplaces.fell(level, tree.target());
					check(level.getBlockState(tree.target()).getBlock() instanceof net.minecraft.world.level.block.SaplingBlock, "a felled tree should be replanted at " + tree.target() + ", found " + level.getBlockState(tree.target()));
					Kingdoms.LOGGER.info("Felled a tree at {}", tree.target());
					return;
				}
			}

			Kingdoms.LOGGER.warn("No tree to fell near the village");
		});
		check(seen.size() >= 2, "people should be seen working");
		command("gamemode creative @a");

		faceWarehouse(id, 2.5);
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_K);
		context.waitForScreen(RegisterScreen.class);
		click("gui.kingdoms.tab.work");
		context.waitTicks(3);
		shoot("25_register_work");
		click("priority.kingdoms.normal");
		context.waitTicks(5);
		check(state(state -> state.settlement(id).workforce.orders("kingdoms:farmer").priority()) == Priority.HIGH, "a click should raise the priority of farming");
		context.getInput().scroll(-1);
		context.waitTicks(2);
		context.getInput().scroll(-1);
		context.waitTicks(2);
		context.getInput().scroll(-1);
		context.waitTicks(5);
		shoot("26_register_work_scrolled");
		game.getServer().runOnServer(server -> Labour.order(server, KingdomsState.get(server).settlement(id), "kingdoms:miner", new Orders(Priority.URGENT, 4, 1)));
		game.getServer().runOnServer(server -> {
			Settlement settlement = KingdomsState.get(server).settlement(id);
			Kingdoms.LOGGER.info("Workers {}, miners {}, targets {}", settlement.workforce.workers().size(), settlement.workforce.count("kingdoms:miner"),
					settlement.workforce.targets(Labour.trades(server), Labour.conditions(server, settlement)));
		});
		check(state(state -> state.settlement(id).workforce.count("kingdoms:miner")) >= 2, "people should take up mining when told to");
		context.setScreen(() -> null);
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_K);
		context.waitForScreen(RegisterScreen.class);
		click("gui.kingdoms.tab.work");
		context.getInput().scroll(-1);
		context.waitTicks(2);
		context.getInput().scroll(-1);
		context.waitTicks(2);
		int before = state(state -> state.settlement(id).workforce.parties().size());
		click("gui.kingdoms.work.send");
		context.waitTicks(10);
		shoot("27_expedition");
		check(state(state -> state.settlement(id).workforce.parties().size()) == before + 1, "an expedition should set out");
		context.setScreen(() -> null);

		game.getServer().runOnServer(server -> {
			Settlement settlement = KingdomsState.get(server).settlement(id);
			settlement.stock.put(Resource.WOOD, 10.0);
			player(server).getInventory().add(new ItemStack(net.minecraft.world.item.Items.OAK_LOG, 64));
			BlockPos at = settlement.storehouse.desk();
			player(server).gameMode.useItemOn(player(server), server.overworld(), ItemStack.EMPTY, net.minecraft.world.InteractionHand.MAIN_HAND,
					new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at), Direction.UP, at, false));
		});
		context.waitForScreen(WarehouseScreen.class);
		context.waitTicks(5);
		shoot("28_warehouse_screen");
		check(clickRow("16", 2) && state(state -> state.settlement(id).stock.get(Resource.WOOD)) == 26, "sixteen logs should be handed in");
		shoot("29_warehouse_deposit");
		context.setScreen(() -> null);

		// Goods torn from a pile leave the books and drop on the floor.
		game.getServer().runOnServer(server -> {
			Settlement settlement = KingdomsState.get(server).settlement(id);
			settlement.stock.put(Resource.STONE, 200.0);
		});
		until("a pile of stone", 400, server -> KingdomsState.get(server).settlement(id).storehouse.slots().get(Resource.STONE).stream()
				.anyMatch(pos -> server.overworld().getBlockState(pos).is(ModContent.GOODS)));
		game.getServer().runOnServer(server -> {
			Settlement settlement = KingdomsState.get(server).settlement(id);
			BlockPos pile = settlement.storehouse.slots().get(Resource.STONE).getFirst();
			player(server).gameMode.destroyBlock(pile);
			check(settlement.stock.get(Resource.STONE) == 184, "a broken pile should leave the books, but there is " + settlement.stock.get(Resource.STONE));
			check(!server.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(pile).inflate(3), item -> item.getItem().is(net.minecraft.world.item.Items.COBBLESTONE)).isEmpty(), "cobblestone should drop");
		});

		int iron = (int) Math.floor(state(state -> state.settlement(id).stock.get(Resource.IRON)));
		int days = state(state -> state.settlement(id).workforce.parties().getLast().daysLeft());
		command("kingdoms day " + days);
		Kingdoms.LOGGER.info("Iron {} -> {}", iron, state(state -> state.settlement(id).stock.get(Resource.IRON)));
		context.waitTicks(10);
		shoot("30_expedition_back");

		command("time set 12500");
		context.waitTicks(1300);
		game.getServer().runOnServer(server -> bodies(server, id).forEach(worker -> Kingdoms.LOGGER.info("Still up: {} at {}, ticking {}, target {}, asleep hour {}", worker.trade(),
				worker.blockPosition(), server.overworld().isPositionEntityTicking(worker.blockPosition()), worker.getTarget(), server.overworld().getOverworldClockTime())));
		until("the workers go to bed", 1800, server -> bodies(server, id).stream().allMatch(worker -> worker.trade().equals("kingdoms:guard")));
		command("time set 1000");
		until("the workers get up", 800, server -> bodies(server, id).size() >= 3);

		int people = state(state -> state.settlement(id).workforce.workers().size());
		game.getServer().runOnServer(server -> {
			WorkerEntity victim = bodies(server, id).getFirst();
			victim.hurtServer(server.overworld(), server.overworld().damageSources().generic(), 1000);
		});
		check(state(state -> state.settlement(id).workforce.workers().size()) == people - 1, "a dead worker should be gone from the books");
	}

	private void register(String tab) {
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_K);
		context.waitForScreen(RegisterScreen.class);
		click("gui.kingdoms.tab." + tab);
		context.waitTicks(3);
	}

	private <T> T works(int id, Function<Works, T> question) {
		return state(state -> question.apply(state.settlement(id).works));
	}

	/** Flies to where a building can be seen best, rather from the front and from above. */
	void facePlot(int id, String type, int level, Plot plot) {
		command("gamemode spectator @a");
		double[] view = game.getServer().computeOnServer(server -> {
			Settlement town = KingdomsState.get(server).settlement(id);
			BoundingBox box = BuildingPiece.of(plot, Construction.type(server, type).look(), level, town.culture, town.heraldry).getBoundingBox();
			Vec3 middle = new Vec3((box.minX() + box.maxX() + 1) / 2.0, plot.y() + (box.maxY() - plot.y()) * 0.4, (box.minZ() + box.maxZ() + 1) / 2.0);
			double front = Math.toRadians(Direction.from2DDataValue(plot.facing()).getOpposite().toYRot());
			double best = -1;
			double[] chosen = new double[5];

			for (int turn : new int[] {25, -25, 50, -50, 0, 80, -80, 130, -130, 180}) {
				for (int height : new int[] {6, 10, 15}) {
					double angle = front + Math.toRadians(turn);
					double away = Math.max(box.getXSpan(), box.getZSpan()) + 8;
					Vec3 eye = new Vec3(middle.x - Math.sin(angle) * away, plot.y() + height, middle.z + Math.cos(angle) * away);
					double seen = server.overworld().getBlockState(BlockPos.containing(eye)).isAir() ? 0 : -20;

					for (int x = box.minX(); x <= box.maxX(); x += 2) {
						for (int z = box.minZ(); z <= box.maxZ(); z += 2) {
							for (int y = plot.y() + 1; y <= box.maxY(); y += 2) {
								Vec3 hit = server.overworld().clip(new ClipContext(eye, new Vec3(x + 0.5, y + 0.5, z + 0.5), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player(server))).getLocation();
								seen += box.inflatedBy(1).isInside(BlockPos.containing(hit)) ? 1 : 0;
							}
						}
					}

					seen *= Math.abs(turn) > 90 ? 0.7 : 1;

					if (seen > best) {
						best = seen;
						chosen = new double[] {eye.x, eye.y, eye.z, Math.toDegrees(Math.atan2(eye.x - middle.x, middle.z - eye.z)), Math.toDegrees(Math.atan2(eye.y - middle.y, away))};
					}
				}
			}

			return chosen;
		});
		go(view[0], view[1] - 1.6, view[2], (float) view[3], (float) view[4]);
	}

	private void building(int id, Survey.Find abroad) {
		command("gamemode creative @a");
		command("time set 1500");
		game.getServer().runOnServer(server -> {
			KingdomsState state = KingdomsState.get(server);
			Settlement settlement = state.settlement(id);
			state.realmOf(settlement).treasury = 900;
			settlement.satisfaction = 65;

			for (Resource resource : Resource.values()) {
				settlement.stock.put(resource, 400.0);
			}

			List.copyOf(settlement.works.proposals()).forEach(settlement.works::refuse);
			settlement.works.propose("kingdoms:house", 0, Proposal.Reason.HOMES).orElseThrow();
			settlement.works.propose("kingdoms:barracks", 0, Proposal.Reason.SAFETY).orElseThrow();
		});
		check(works(id, works -> works.projects().isEmpty()), "nothing should be under construction without an order");
		register("build");
		shoot("50_proposals");
		double treasury = state(state -> state.realmOf(state.settlement(id)).treasury);
		click("gui.kingdoms.build.approve");
		context.waitTicks(10);
		check(works(id, works -> works.projects().size()) == 1, "the approved house should have a site");
		check(state(state -> state.realmOf(state.settlement(id)).treasury) == treasury - 12, "the house should be paid for");
		check(state(state -> state.settlement(id).stock.get(Resource.WOOD)) == 370, "the wood should be set aside");
		check(state(state -> state.settlement(id).workforce.count("kingdoms:builder")) > 0, "builders should be called");
		click("gui.kingdoms.build.refuse");
		context.waitTicks(10);
		check(works(id, works -> works.proposals().isEmpty() && works.isRefused("kingdoms:barracks", 0)), "the barracks should be refused");
		shoot("51_site_open");
		click("gui.kingdoms.build.part.offers");
		context.waitTicks(3);
		shoot("52_catalogue");
		context.getInput().scroll(-1);
		context.waitTicks(2);
		click("gui.kingdoms.build.order");
		context.waitTicks(10);
		check(works(id, works -> works.projects().size()) == 2, "the ruler should be able to order by himself");
		click("gui.kingdoms.build.part.paths");
		context.waitTicks(3);
		shoot("53_specialization");
		context.setScreen(() -> null);

		until("ground for the house", 900, server -> KingdomsState.get(server).settlement(id).works.projects().getFirst().plot != null);
		Plot plot = works(id, works -> works.projects().getFirst().plot);
		facePlot(id, "kingdoms:house", 2, plot);
		// The clock of test worlds stands still: hours only go by when told to.
		command("time set 11000");
		until("half a house", 2000, server -> {
			List<net.kingdomsmod.build.Project> open = KingdomsState.get(server).settlement(id).works.projects();
			return open.size() < 2 || open.getFirst().progress() > 0.3;
		});
		Kingdoms.LOGGER.info("House {} at {}, builders {}", works(id, works -> works.projects().getFirst().progress()), plot,
				game.getServer().computeOnServer(server -> bodies(server, id).stream().filter(worker -> worker.trade().equals("kingdoms:builder")).map(worker -> worker.blockPosition() + (worker.swinging ? " busy" : "")).toList().toString()));
		shoot("54_under_construction");
		until("builders on the site", 2000, server -> bodies(server, id).stream().anyMatch(worker -> worker.trade().equals("kingdoms:builder") && worker.swinging));
		double[] spot = game.getServer().computeOnServer(server -> bodies(server, id).stream().filter(worker -> worker.trade().equals("kingdoms:builder") && worker.swinging).findFirst()
				.map(worker -> new double[] {worker.getX(), worker.getY(), worker.getZ(), worker.getYRot()}).orElseThrow());
		double side = Math.toRadians(spot[3] + 130);
		command(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f facing %.2f %.2f %.2f", spot[0] - Math.sin(side) * 4, spot[1] + 2, spot[2] + Math.cos(side) * 4, spot[0], spot[1] + 1, spot[2]));
		context.waitTicks(8);
		shoot("55_builder");
		register("build");
		shoot("56_sites_with_progress");
		context.setScreen(() -> null);

		command("time set 2000");
		command("kingdoms day 3");
		until("the house stands", 900, server -> KingdomsState.get(server).settlement(id).works.buildings().stream().anyMatch(building -> building.type.equals("kingdoms:house") && building.raised));
		facePlot(id, "kingdoms:house", 2, plot);
		context.waitTicks(20);
		shoot("57_house");

		// One more storey.
		game.getServer().runOnServer(server -> {
			KingdomsState state = KingdomsState.get(server);
			Settlement settlement = state.settlement(id);
			Building house = settlement.works.buildings().stream().filter(building -> building.type.equals("kingdoms:house")).findFirst().orElseThrow();
			state.realmOf(settlement).treasury = 900;
			settlement.stock.replaceAll((resource, amount) -> 400.0);
			List.copyOf(settlement.works.projects()).forEach(project -> Construction.cancel(state.realmOf(settlement), settlement, project));
			check(Construction.authorise(server, state.realmOf(settlement), settlement, house.type, house.id), "the house should be improved");
		});
		command("kingdoms day 4");
		until("the taller house stands", 900, server -> KingdomsState.get(server).settlement(id).works.buildings().stream().anyMatch(building -> building.level == 2 && building.raised));
		context.waitTicks(20);
		shoot("58_house_improved");

		// Work called off leaves nothing behind.
		game.getServer().runOnServer(server -> {
			KingdomsState state = KingdomsState.get(server);
			Settlement settlement = state.settlement(id);
			List.copyOf(settlement.works.projects()).forEach(project -> Construction.cancel(state.realmOf(settlement), settlement, project));
			check(Construction.authorise(server, state.realmOf(settlement), settlement, "kingdoms:forge", 0), "a forge should be possible");
		});
		command("time set 10000");
		until("the forge under way", 3000, server -> KingdomsState.get(server).settlement(id).works.projects().getFirst().plot != null && KingdomsState.get(server).settlement(id).works.projects().getFirst().progress() > 0.1);
		context.waitTicks(60);
		Plot forge = works(id, works -> works.projects().getFirst().plot);
		facePlot(id, "kingdoms:forge", 1, forge);
		context.waitTicks(10);
		shoot("59_forge_started");
		game.getServer().runOnServer(server -> {
			KingdomsState state = KingdomsState.get(server);
			Construction.cancel(state.realmOf(state.settlement(id)), state.settlement(id), state.settlement(id).works.projects().getFirst());
		});
		until("the ground cleared", 400, server -> KingdomsState.get(server).settlement(id).works.rubble().isEmpty());
		context.waitTicks(20);
		shoot("60_forge_called_off");

		// Everything in the catalogue, to look at it.
		game.getServer().runOnServer(server -> Construction.catalogue().keySet().stream().filter(type -> !type.equals("kingdoms:house") && !type.equals("kingdoms:harbour")).forEach(KingdomsState.get(server).settlement(id).works::found));

		for (String type : game.getServer().computeOnServer(server -> List.copyOf(Construction.catalogue().keySet()))) {
			if (!type.equals("kingdoms:house") && !type.equals("kingdoms:harbour")) {
				photograph(id, type, 1);
			}
		}

		command("gamemode creative @a");
		register("build");
		click("gui.kingdoms.build.part.buildings");
		context.waitTicks(3);
		shoot("62_buildings");
		click("gui.kingdoms.build.part.paths");
		context.waitTicks(3);
		click("gui.kingdoms.build.adopt");
		context.waitTicks(10);
		shoot("63_shift");
		check(works(id, works -> works.shift() != null), "the settlement should be changing");
		context.setScreen(() -> null);
		register("economy");
		shoot("64_economy");
		context.setScreen(() -> null);

		game.getServer().runOnServer(server -> KingdomsState.get(server).settlement(id).works.buildings().forEach(building -> {
			building.level = 2;
			building.raised = false;
		}));

		for (String type : List.of("kingdoms:farm", "kingdoms:tower", "kingdoms:market", "kingdoms:mine", "kingdoms:town_hall")) {
			photograph(id, type, 2);
		}

		// Kings of other realms go through the same procedure.
		BlockPos hall = abroad.castle().hallPos();
		go(hall.getX(), hall.getY() + 25, hall.getZ(), 0, 60);
		int other = settlementId(abroad);
		until("the storehouse abroad", 900, server -> KingdomsState.get(server).settlement(other).storehouse != null);
		command("kingdoms day 15");
		String others = state(state -> {
			StringBuilder text = new StringBuilder();
			state.settlements().stream().filter(settlement -> state.realmOf(settlement).hasVillagerRuler()).forEach(settlement -> text.append(settlement.name).append(": built ")
					.append(settlement.works.buildings().stream().map(building -> building.type + building.level).toList()).append(", open ").append(settlement.works.projects().stream().map(project -> project.type).toList())
					.append(", proposed ").append(settlement.works.proposals().stream().map(Proposal::type).toList()).append(", treasury ").append(Math.round(state.realmOf(settlement).treasury)).append("; "));
			return text.toString();
		});
		Kingdoms.LOGGER.info("Other realms: {}", others);
		List<Building> built = works(other, works -> List.copyOf(works.buildings()));
		check(!built.isEmpty(), "villager kings should build too: " + others);
		built.stream().limit(3).forEach(building -> photograph(other, building.type, building.level));
		command("gamemode creative @a");
	}

	void photograph(int id, String type, int level) {
		Function<MinecraftServer, Building> find = server -> KingdomsState.get(server).settlement(id).works.buildings().stream().filter(building -> building.type.equals(type)).findFirst().orElseThrow();

		for (int i = 0; i < 400 && !game.getServer().computeOnServer(server -> find.apply(server).raised); i++) {
			context.waitTicks(5);

			if (i == 160 && game.getServer().computeOnServer(server -> find.apply(server).plot == null)) {
				break;
			}

			if (i == 60) {
				Plot plot = game.getServer().computeOnServer(server -> find.apply(server).plot);

				if (plot != null) {
					facePlot(id, type, level, plot);
				}
			}
		}

		Plot plot = game.getServer().computeOnServer(server -> find.apply(server).plot);

		if (plot == null) {
			Kingdoms.LOGGER.warn("No ground for {}", type);
			return;
		}

		Kingdoms.LOGGER.info("{} level {} at {}, raised {}", type, level, plot, game.getServer().computeOnServer(server -> find.apply(server).raised));
		facePlot(id, type, level, plot);
		context.waitTicks(30);
		shoot("61_" + type.substring(9) + "_" + level);

		if (level == 1 && List.of("kingdoms:hospital", "kingdoms:forge", "kingdoms:library", "kingdoms:barracks", "kingdoms:craft_depot").contains(type)) {
			double[] inside = game.getServer().computeOnServer(server -> {
				Settlement town = KingdomsState.get(server).settlement(id);
				BoundingBox box = BuildingPiece.of(plot, Construction.type(server, type).look(), level, town.culture, town.heraldry).getBoundingBox();
				Direction inward = Direction.from2DDataValue(plot.facing());
				double half = (inward.getAxis() == Direction.Axis.X ? box.getXSpan() : box.getZSpan()) / 2.0 - 2.4;
				return new double[] {(box.minX() + box.maxX() + 1) / 2.0 - inward.getStepX() * half, plot.y() + 1.6, (box.minZ() + box.maxZ() + 1) / 2.0 - inward.getStepZ() * half, inward.toYRot()};
			});
			go(inside[0], inside[1], inside[2], (float) inside[3], 15);
			context.waitTicks(5);
			shoot("65_inside_" + type.substring(9));
		}
	}

	private void cityWork(int id) {
		command("time set 2000");
		until("a warehouse in the city", 1600, server -> KingdomsState.get(server).settlement(id).storehouse != null);
		command("gamemode spectator @a");
		faceWarehouse(id, 11);
		until("workers in the city", 1600, server -> bodies(server, id).size() >= 10);
		shoot("31_city_warehouse");
		command("gamemode creative @a");
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_K);
		context.waitForScreen(RegisterScreen.class);
		click("gui.kingdoms.tab.work");
		context.waitTicks(3);
		shoot("32_two_settlements");
		context.setScreen(() -> null);
	}

	/** Clicks the n-th active button, counting from 1, that carries a literal text. */
	boolean clickRow(String text, int which) {
		double[] spot = context.computeOnClient(client -> {
			AbstractWidget widget = client.gui.screen().children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
					.filter(each -> each.active && each.getMessage().getString().equals(text) && (text.equals(">") || each.getX() < client.gui.screen().width / 2 + 90)).skip(which - 1).findFirst().orElseThrow();
			double scale = client.getWindow().getGuiScale();
			return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
		});
		context.getInput().setCursorPos(spot[0], spot[1]);
		context.waitTick();
		context.getInput().pressMouse(0);
		context.waitTicks(10);
		return true;
	}

	private int annexCity(Survey.Find find, int own) {
		standInHall(find, 3);
		int id = settlementId(find);
		int realm = state(state -> state.settlement(own).realmId);
		until("king on his throne", 1600, server -> king(server, id) != null && king(server, id).isPassenger());
		context.waitTicks(20);
		shoot("12_city_king");
		wear(slayKing(id));
		check(state(state -> state.settlement(id).realmId) == realm, "the city should join the player's realm");
		check(state(state -> state.settlement(id).culture.id()).equals("maritime"), "the city should take the conqueror's culture");
		check(state(state -> state.settlement(id).oldLoyalty) > 0, "the people should remember their old realm");
		until("banners replaced", 800, server -> !KingdomsState.get(server).settlement(id).bannersOutdated);
		// The far gates are out of reach of the hall: soldiers only turn up where the world is awake.
		BlockPos middle = state(state -> state.settlement(id).site.center());
		go(middle.getX() + 0.5, middle.getY() + 1, middle.getZ() + 0.5, 0, 0);
		until("full garrison", 2400, server -> embodied(KingdomsState.get(server).settlement(id)) == KingdomsState.get(server).settlement(id).soldiers());
		standInHall(find, 3);
		context.waitTicks(20);
		shoot("13_city_annexed");
		return id;
	}

	private void gates(int city) {
		BoundingBox gate = state(state -> state.settlement(city).site.gates().getFirst());
		BlockPos center = gate.getCenter();
		BlockPos town = state(state -> state.settlement(city).site.center());
		double dx = gate.getXSpan() > gate.getZSpan() ? 0 : Math.signum(center.getX() - town.getX());
		double dz = gate.getXSpan() > gate.getZSpan() ? Math.signum(center.getZ() - town.getZ()) : 0;
		float yaw = (float) Math.toDegrees(Math.atan2(dx, -dz));
		command("gamemode spectator @a");
		go(center.getX() + dx * 17 + 0.5, gate.minY() + 5, center.getZ() + dz * 17 + 0.5, yaw, 8);
		context.waitTicks(60);
		shoot("14_gate_open");
		command("time set 14000");
		until("portcullis down", 600, server -> server.overworld().getBlockState(new BlockPos(center.getX(), gate.minY(), center.getZ())).is(Blocks.IRON_BARS));
		command("effect give @a minecraft:night_vision 60 0 true");
		context.waitTicks(20);
		shoot("15_gate_closed");
		command("time set 2000");
		until("portcullis up", 600, server -> server.overworld().getBlockState(new BlockPos(center.getX(), gate.minY(), center.getZ())).isAir());
		command("gamemode creative @a");
	}

	private void defence(int city) {
		BlockPos center = state(state -> state.settlement(city).site.center());
		go(center.getX() + 0.5, center.getY() + 12, center.getZ() + 0.5, 0, 60);
		Zombie zombie = game.getServer().computeOnServer(server -> {
			SoldierEntity soldier = server.overworld().getEntitiesOfClass(SoldierEntity.class, AABB.of(KingdomsState.get(server).settlement(city).site.area()),
					each -> !each.isArcher() && each.getHomeRadius() > 10).getFirst();
			Zombie spawned = EntityTypes.ZOMBIE.create(server.overworld(), EntitySpawnReason.COMMAND);
			spawned.snapTo(soldier.getX() + 3, soldier.getY(), soldier.getZ(), 0, 0);
			spawned.setItemSlot(EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.LEATHER_HELMET));
			server.overworld().addFreshEntity(spawned);
			return spawned;
		});
		until("the garrison deals with a zombie", 1200, server -> !zombie.isAlive());

		// A stranger who strikes a soldier is hunted; the ruler is not.
		boolean ruler = game.getServer().computeOnServer(server -> {
			player(server).setGameMode(GameType.SURVIVAL);
			SoldierEntity soldier = server.overworld().getEntitiesOfClass(SoldierEntity.class, AABB.of(KingdomsState.get(server).settlement(city).site.area())).getFirst();
			soldier.hurtServer(server.overworld(), server.overworld().damageSources().playerAttack(player(server)), 1);
			return soldier.canAttack(player(server));
		});
		check(!ruler, "soldiers must never turn on their own ruler");
		game.getServer().runOnServer(server -> player(server).setGameMode(GameType.CREATIVE));
	}

	/** Looks at what is in the save before the first tick of the new game, so that nobody has had the time to do anything. */
	private void reload(int first, int second) {
		java.util.concurrent.atomic.AtomicReference<String> before = new java.util.concurrent.atomic.AtomicReference<>("");
		java.util.concurrent.atomic.AtomicReference<String> after = new java.util.concurrent.atomic.AtomicReference<>("");
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(server -> before.compareAndSet("", describe(KingdomsState.get(server), first, second)));
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(server -> after.compareAndSet("", describe(KingdomsState.get(server), first, second)));
		var save = game.getWorldSave();
		game.close();
		game = save.open();
		TourScenario.hurry(game);
		context.waitTicks(40);
		int treaties = state(state -> state.diplomacy().pacts().size());
		Kingdoms.LOGGER.info("Reloaded with {} treaties, {} letters to compare", treaties, before.get().length());
		check(!before.get().isEmpty() && before.get().equals(after.get()), "politics should survive a restart:\n" + before + "\n" + after);
	}

	private static String describe(KingdomsState state, int first, int second) {
		StringBuilder text = new StringBuilder();

		for (int id : new int[] {first, second}) {
			Settlement s = state.settlement(id);
			Realm r = state.realmOf(s);
			text.append(s.name).append(s.level).append(s.culture).append(s.population).append(s.soldiers()).append(s.stock).append(s.oldLoyalty).append(s.heraldry).append(s.army.soldiers().stream().map(soldier -> soldier.id + soldier.name + soldier.unit() + soldier.squad() + soldier.experience()).toList())
					.append(s.army.squads().stream().map(squad -> squad.id + " " + squad.captain() + squad.formation + squad.order() + squad.isAway()).toList()).append(s.storehouse)
					.append(s.workforce.workers().stream().map(worker -> worker.id + worker.name + worker.trade() + worker.grade()).toList()).append(s.workforce.parties().size())
					.append(Works.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, s.works).getOrThrow())
					.append(r.id).append(r.name).append(r.ruler).append(r.treasury).append(r.tax).append(r.crownSerial).append(r.legitimacy).append('\n');
		}

		text.append(net.kingdomsmod.diplomacy.Ledger.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, state.diplomacy()).getOrThrow()).append('\n');
		text.append(net.kingdomsmod.war.WarBook.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, state.wars()).getOrThrow()).append('\n');
		text.append(net.kingdomsmod.court.CourtBook.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, state.court()).getOrThrow()).append('\n');
		text.append(net.kingdomsmod.land.LandBook.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, state.lands()).getOrThrow()).append('\n');
		text.append(net.kingdomsmod.progress.ProgressBook.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, state.progress()).getOrThrow()).append('\n');
		return text.append(state.realms().size()).append(' ').append(state.chronicle()).toString();
	}

	/** Takes out of the save whatever version 0.1.0 did not write, and sees whether the town picks itself up. */
	private void oldWorld(int id) {
		var save = game.getWorldSave();
		game.close();

		try (var files = Files.walk(save.getSaveDirectory())) {
			Path file = files.filter(path -> path.endsWith(Path.of("kingdoms", "world.dat"))).findFirst().orElseThrow();
			CompoundTag data = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
			int removed = strip(data);
			check(removed > 0, "nothing to take out of " + file);
			NbtIo.writeCompressed(data, file);
			Kingdoms.LOGGER.info("Took {} entries out of {}", removed, file.getFileName());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		game = save.open();
		TourScenario.hurry(game);
		context.waitTicks(40);
		BlockPos center = state(state -> state.settlement(id).site.center());
		check(state(state -> state.settlement(id).storehouse) == null, "the old save should know no warehouse");
		command("time set 2000");
		go(center.getX() + 0.5, center.getY() + 14, center.getZ() - 14, 0, 45);
		until("an old town to take up work", 1600, server -> KingdomsState.get(server).settlement(id).storehouse != null && bodies(server, id).size() >= 4);
		command("kingdoms day 2");
		check(state(state -> state.settlement(id).army.soldiers().size()) > 0, "soldiers of an old save should have got names");
		shoot("40_old_world");
	}

	private static int strip(Tag tag) {
		int removed = 0;

		if (tag instanceof CompoundTag compound) {
			for (String key : List.of("workforce", "storehouse", "tools", "change", "mood_order", "trade", "works", "upkeep", "army", "diplomacy", "wars")) {
				if (compound.contains(key)) {
					compound.remove(key);
					removed++;
				}
			}

			for (String key : List.copyOf(compound.keySet())) {
				removed += strip(compound.get(key));
			}
		} else if (tag instanceof ListTag list) {
			for (Tag each : list) {
				removed += strip(each);
			}
		}

		return removed;
	}

	private void revolts(int first, int second) {
		game.getServer().runOnServer(server -> KingdomsState.get(server).settlement(second).satisfaction = 0);

		for (int i = 0; i < 6 && state(state -> state.settlement(second).realmId == state.settlement(first).realmId); i++) {
			game.getServer().runOnServer(server -> KingdomsState.get(server).settlement(second).satisfaction = 0);
			command("kingdoms day 1");
		}

		check(state(state -> state.settlement(second).realmId != state.settlement(first).realmId), "an angry province should break away");
		check(state(state -> state.realmOf(state.settlement(second)).hasVillagerRuler()), "the free city should have its own king");

		for (int i = 0; i < 6 && state(state -> state.realmOf(state.settlement(first)).ruler != null); i++) {
			game.getServer().runOnServer(server -> KingdomsState.get(server).settlement(first).satisfaction = 0);
			command("kingdoms day 1");
		}

		check(state(state -> state.realmOf(state.settlement(first)).ruler == null), "an angry capital should depose its ruler");
		command("kingdoms day 4");
		check(state(state -> state.realmOf(state.settlement(first)).hasVillagerRuler()), "a successor should be crowned after the interregnum");
		context.waitTicks(30);
		check(state(state -> state.realmRuledBy(playerId)) == null, "the obsolete crown must not give the throne back");
		shoot("16_after_the_revolt");
	}
}
