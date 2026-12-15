package net.kingdomsmod.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.ModContent;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.SettlementLevel;
import net.kingdomsmod.world.CastlePiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Raises castles side by side on a flat world and photographs them, which takes a fraction of the time a
 * real world needs: {@code -Pscenario=castles -Ponly=royal,nordic3}.
 */
final class CastleScenario {
	private static final int APART = 96;
	private static final int GROUND = -60;

	private final ClientGameTestContext context;

	CastleScenario(ClientGameTestContext context) {
		this.context = context;
	}

	private record Model(String name, CastlePiece castle) {
	}

	void run() {
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(client -> {
			client.options.renderDistance().set(9);
			client.options.guiScale().set(1);
		});

		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			game.getServer().runCommand("gamerule send_command_feedback false");
			game.getServer().runCommand("gamemode spectator @a");
			context.waitTicks(220);
			game.getServer().runCommand("gamerule advance_time false");
			game.getServer().runCommand("time set 2000");
			List<Model> models = game.getServer().computeOnServer(server -> raise(server.overworld()));
			models.forEach(model -> portray(game, model));
		}
	}

	private static List<Model> raise(ServerLevel level) {
		List<Model> models = new ArrayList<>();
		List<String> only = List.of(System.getProperty("kingdoms.only", "").split(","));

		for (Culture culture : Culture.values()) {
			for (SettlementLevel size : SettlementLevel.values()) {
				String name = culture.id() + size.index();

				if (!only.contains(name) && !only.contains(culture.id())) {
					continue;
				}

				int index = models.size();
				// Every way a castle can face, so that nothing is drawn for one of them only.
				Direction facing = Direction.from2DDataValue(index);
				CastlePiece castle = new CastlePiece(index * APART, GROUND, 0, facing, size, culture, Heraldry.random(culture, new Random(name.hashCode())));
				BoundingBox box = castle.getBoundingBox();

				for (int x = box.minX() - 16 >> 4; x <= box.maxX() + 16 >> 4; x++) {
					for (int z = box.minZ() - 16 >> 4; z <= box.maxZ() + 16 >> 4; z++) {
						level.getChunk(x, z);
					}
				}

				castle.raise(level);
				check(level, name, castle);
				models.add(new Model(name, castle));
			}
		}

		return models;
	}

	/** The throne has to be where the kingdom will look for it, and people must be able to reach it. */
	private static void check(ServerLevel level, String name, CastlePiece castle) {
		BlockPos throne = castle.thronePos();

		if (!level.getBlockState(throne).is(ModContent.THRONE)) {
			throw new AssertionError(name + " has no throne at " + throne.toShortString());
		}

		// The treasure: one chest by the throne of the small castles, two in the strongroom of the others.
		long chests = BlockPos.betweenClosedStream(castle.getBoundingBox()).filter(pos -> level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.CHEST)).count();

		if (chests < (castle.level().index() >= 2 ? 2 : 1)) {
			throw new AssertionError(name + " has only " + chests + " chests");
		}

		// Straight from the gate to the foot of the dais, two blocks of headroom all the way.
		Direction in = castle.getOrientation();
		BlockPos pos = castle.entrancePos().relative(in);
		int steps = Math.abs(throne.get(in.getAxis()) - pos.get(in.getAxis())) - 4;

		for (int i = 0; i < steps; i++, pos = pos.relative(in)) {
			for (BlockPos cell : List.of(pos, pos.above())) {
				boolean free = level.getBlockState(cell).getCollisionShape(level, cell).isEmpty() || level.getBlockState(cell).getBlock() instanceof net.minecraft.world.level.block.DoorBlock
						|| level.getBlockState(cell).getCollisionShape(level, cell).max(Direction.Axis.Y) < 0.2;

				if (!free) {
					throw new AssertionError(name + ": " + level.getBlockState(cell) + " is in the way " + i + " blocks behind the gate");
				}
			}

			if (level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) {
				throw new AssertionError(name + ": hole in the way " + i + " blocks behind the gate");
			}
		}

		Kingdoms.LOGGER.info("CASTLE {} is sound, box {}", name, castle.getBoundingBox());
	}

	private void portray(TestSingleplayerContext game, Model model) {
		CastlePiece castle = model.castle;
		BoundingBox box = castle.getBoundingBox();
		Direction in = castle.getOrientation();
		Direction right = in.getClockWise();
		BlockPos center = box.getCenter();
		double reach = Math.max(box.getXSpan(), box.getZSpan());
		boolean great = castle.level().index() >= 3;

		shoot(game, model, "a_quarter", center, in, right, new double[] {-0.95, 0.75, 0.55, -38, 14}, reach);

		if (great) {
			shoot(game, model, "b_front", center, in, right, new double[] {-1.15, 0, 0.35, 0, 4}, reach);
			shoot(game, model, "c_back", center, in, right, new double[] {0.9, -0.75, 0.55, 142, 16}, reach);
			shoot(game, model, "d_court", center, in, right, new double[] {-0.43, -0.12, 0.13, 12, 0}, reach);
		}

		BlockPos throne = castle.thronePos();
		double back = Math.min(castle.level().index() == 1 ? 10 : castle.level().index() == 2 ? 13 : 17, Math.abs(throne.get(in.getAxis()) - castle.entrancePos().get(in.getAxis())) - 5);
		Camera.moveTo(context, game, throne.getX() + 0.5 - in.getStepX() * back, GROUND + 2.6, throne.getZ() + 0.5 - in.getStepZ() * back, in.toYRot(), -2);
		context.takeScreenshot(TestScreenshotOptions.of(model.name + "_e_hall").disableCounterPrefix());
	}

	private void shoot(TestSingleplayerContext game, Model model, String view, BlockPos center, Direction in, Direction right, double[] shot, double reach) {
		double x = center.getX() + 0.5 + (in.getStepX() * shot[0] + right.getStepX() * shot[1]) * reach;
		double z = center.getZ() + 0.5 + (in.getStepZ() * shot[0] + right.getStepZ() * shot[1]) * reach;
		Camera.moveTo(context, game, x, GROUND + 1 + shot[2] * reach, z, in.toYRot() + (float) shot[3], (float) shot[4]);
		context.takeScreenshot(TestScreenshotOptions.of(model.name + "_" + view).disableCounterPrefix());
	}
}
