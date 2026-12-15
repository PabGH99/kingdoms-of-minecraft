package net.kingdomsmod.test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.realm.Garrison;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.rule.Culture;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Flies over one settlement per level and one per culture and photographs them. */
final class TourScenario {
	static final String SEED = System.getProperty("kingdoms.seed", "20261211");

	private final ClientGameTestContext context;

	TourScenario(ClientGameTestContext context) {
		this.context = context;
	}

	/** Ticks a second in the tests. Everything is measured in ticks, so a faster clock only saves waiting. */
	static final int RATE = Integer.getInteger("kingdoms.tickRate", 60);

	static void hurry(TestSingleplayerContext game) {
		game.getServer().runCommand("tick rate " + RATE);
	}

	static TestSingleplayerContext newWorld(ClientGameTestContext context) {
		context.runOnClient(client -> {
			client.options.renderDistance().set(11);
			client.options.simulationDistance().set(7);
			client.options.guiScale().set(2);
			// The author plays in Italian, and Italian words are the longer ones.
			client.options.languageCode = "it_it";
			client.getLanguageManager().setSelected("it_it");
			client.reloadResourcePacks();
		});
		context.waitTicks(40);
		context.waitFor(client -> client.gui.overlay() == null, 2400);
		context.getInput().resizeWindow(1280, 720);
		TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(state -> {
			state.setSeed(SEED);
			state.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			state.setAllowCommands(true);
		}).create();
		game.getServer().runCommand("gamerule send_command_feedback false");
		game.getServer().runCommand("gamerule advance_time false");
		game.getServer().runCommand("gamerule advance_weather false");
		hurry(game);
		return game;
	}

	void run() {
		try (TestSingleplayerContext game = newWorld(context)) {
			List<Survey.Find> finds = game.getServer().computeOnServer(server -> Survey.around(server.overworld(), Integer.getInteger("kingdoms.regions", 7)));
			finds.sort(Comparator.comparingDouble(find -> find.start().getBoundingBox().getCenter().distSqr(BlockPos.ZERO)));
			finds.forEach(find -> Kingdoms.LOGGER.info("SURVEY {} L{} at {} pieces {} box {}", find.culture(), find.level(), find.start().getBoundingBox().getCenter().toShortString(),
					find.start().getPieces().size(), find.start().getBoundingBox()));
			List<Survey.Find> chosen = new ArrayList<>();

			for (int level = 4; level >= 0; level--) {
				int wanted = level;
				finds.stream().filter(find -> find.level() == wanted && chosen.stream().noneMatch(c -> c.culture() == find.culture())).findFirst().ifPresent(chosen::add);
			}

			for (Culture culture : Culture.values()) {
				if (chosen.stream().noneMatch(find -> find.culture() == culture)) {
					finds.stream().filter(find -> find.culture() == culture).max(Comparator.comparingInt(Survey.Find::level)).ifPresent(chosen::add);
				}
			}

			game.getServer().runCommand("gamemode spectator @a");
			int limit = Integer.getInteger("kingdoms.photos", 20);
			String only = System.getProperty("kingdoms.only", "");

			if (!only.isEmpty()) {
				// "royal4,desert" portrays the nearest royal castle of level 4 and the nearest of the desert from all sides.
				for (String wanted : only.split(",")) {
					finds.stream().filter(find -> (find.culture().id() + find.level()).startsWith(wanted)).findFirst().ifPresentOrElse(find -> portray(game, find),
							() -> Kingdoms.LOGGER.warn("No castle of {} around", wanted));
				}

				return;
			}

			chosen.stream().limit(limit).forEach(find -> photograph(game, find));
		}
	}

	/** Every gate and tower of the town has to have room for the soldier who guards it. */
	private static void inspectPosts(TestSingleplayerContext game, Survey.Find find) {
		game.getServer().runOnServer(server -> {
			net.minecraft.server.level.ServerLevel level = server.overworld();
			KingdomsState.get(server).settlements().stream().filter(town -> town.site.area().intersects(find.castle().getBoundingBox())).forEach(town -> {
				List<BlockPos> posts = new ArrayList<>(town.site.guardPosts());
				posts.addAll(town.site.lookouts());

				for (BlockPos post : posts) {
					level.getChunkAt(post);
					BlockPos hall = find.castle().hallPos();
					int away = Math.max(Math.abs((post.getX() >> 4) - (hall.getX() >> 4)), Math.abs((post.getZ() >> 4) - (hall.getZ() >> 4)));
					Kingdoms.LOGGER.info("POST {} is {} chunks from the hall", post.toShortString(), away);

					if (!Garrison.canStand(level, post)) {
						Kingdoms.LOGGER.warn("POST {} of {} is blocked: {} on {}, castle {}", post.toShortString(), town.name, level.getBlockState(post), level.getBlockState(post.below()), find.castle().getBoundingBox());
					}
				}

				Kingdoms.LOGGER.info("POSTS {} of {} looked at, {} soldiers of {} have a body", posts.size(), town.name,
						town.army.soldiers().stream().filter(soldier -> soldier.body != null).count(), town.soldiers());
			});
		});
	}

	private void portray(TestSingleplayerContext game, Survey.Find find) {
		game.getServer().runCommand("time set 2000");
		BoundingBox box = find.castle().getBoundingBox();
		Direction in = find.castle().getOrientation();
		Direction right = in.getClockWise();
		BlockPos center = box.getCenter();
		int ground = box.minY();
		double reach = Math.max(box.getXSpan(), box.getZSpan());
		// Along the axis of the castle, across it, height, yaw away from it, pitch.
		double[][] shots = {
				{-1.2, 0, 0.5, 0, 10}, {-0.95, 0.72, 0.55, -38, 14}, {-0.9, -0.7, 0.4, 38, 8}, {0.85, 0.6, 0.55, -140, 26},
				{-0.72, 0, 0.06, 0, -8}, {-0.1, 0, 0.75, 0, 80}, {-0.33, 0, 0.09, 0, -14}, {-0.145, 0, 0.14, 180, 12}, {0, 0.95, 0.3, -90, 14}, {-0.5, 0, 0.22, 180, 14}
		};
		String[] names = {"front", "right", "left", "back", "bridge", "above", "court", "yard", "side", "town"};

		for (int i = 0; i < shots.length; i++) {
			double[] shot = shots[i];
			double x = center.getX() + 0.5 + (in.getStepX() * shot[0] + right.getStepX() * shot[1]) * reach;
			double z = center.getZ() + 0.5 + (in.getStepZ() * shot[0] + right.getStepZ() * shot[1]) * reach;
			Camera.moveTo(context, game, x, ground + 1 + shot[2] * reach, z, in.toYRot() + (float) shot[3], (float) shot[4]);
			shoot(find.culture().id() + find.level() + "_" + (i + 1) + "_" + names[i]);
		}

		BlockPos throne = find.castle().thronePos();
		Camera.moveTo(context, game, throne.getX() + 0.5 - in.getStepX() * 19, ground + 4, throne.getZ() + 0.5 - in.getStepZ() * 19, in.toYRot(), 2);
		context.waitTicks(40);
		shoot(find.culture().id() + find.level() + "_hall");
		inspectPosts(game, find);
		game.getServer().runCommand("time set midnight");
		double[] shot = shots[1];
		Camera.moveTo(context, game, center.getX() + (in.getStepX() * shot[0] + right.getStepX() * shot[1]) * reach, ground + 1 + shot[2] * reach * 0.6,
				center.getZ() + (in.getStepZ() * shot[0] + right.getStepZ() * shot[1]) * reach, in.toYRot() + (float) shot[3], 14);
		shoot(find.culture().id() + find.level() + "_night");
	}

	private void photograph(TestSingleplayerContext game, Survey.Find find) {
		game.getServer().runCommand("time set noon");
		BoundingBox box = find.start().getBoundingBox();
		BlockPos center = box.getCenter();
		int ground = find.castle().getBoundingBox().minY();
		String name = "L" + find.level() + "_" + find.culture().id();
		double reach = Math.max(box.getXSpan(), box.getZSpan()) * 0.42;
		Camera.moveTo(context, game, center.getX(), ground + reach * 0.95, center.getZ() + reach * 1.45, 180, 37);
		shoot(name + "_1_overview");

		Direction back = find.castle().getOrientation();
		BlockPos door = find.castle().entrancePos();
		double distance = 16 + find.level() * 5;
		Camera.moveTo(context, game, door.getX() - back.getStepX() * distance + 0.5, ground + 7 + find.level() * 2, door.getZ() - back.getStepZ() * distance + 0.5, back.toYRot(), 8);
		shoot(name + "_2_castle");

		BlockPos hall = find.castle().hallPos();
		Direction toThrone = find.castle().throneFacing().getOpposite();
		Camera.moveTo(context, game, hall.getX() - toThrone.getStepX() * 3 + 0.5, hall.getY() + 0.6, hall.getZ() - toThrone.getStepZ() * 3 + 0.5, toThrone.toYRot(), 4);
		context.waitTicks(60);
		shoot(name + "_3_throne");
	}

	private void shoot(String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
