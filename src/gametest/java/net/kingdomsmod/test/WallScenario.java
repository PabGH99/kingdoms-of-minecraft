package net.kingdomsmod.test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.world.GatePiece;
import net.kingdomsmod.world.KingdomPiece;
import net.kingdomsmod.world.RampartPiece;
import net.kingdomsmod.world.TowerPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The north side of a town wall of every people, on a flat world: {@code -Pscenario=walls -Ponly=royal,nordic4}.
 * Walks the walls as a guard would and photographs them.
 */
final class WallScenario {
	private static final int APART = 80;
	/** The grass: walls start in the ground, not on it. */
	private static final int GROUND = -61;

	private final ClientGameTestContext context;
	private final List<String> problems = new ArrayList<>();

	WallScenario(ClientGameTestContext context) {
		this.context = context;
	}

	private record Model(String name, int x, int width) {
	}

	void run() {
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(client -> {
			client.options.renderDistance().set(8);
			client.options.guiScale().set(1);
		});

		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			game.getServer().runCommand("gamerule send_command_feedback false");
			game.getServer().runCommand("gamemode spectator @a");
			context.waitTicks(220);
			game.getServer().runCommand("gamerule advance_time false");
			game.getServer().runCommand("time set 2000");
			List<Model> models = game.getServer().computeOnServer(server -> raise(server.overworld()));

			for (Model model : models) {
				double mid = model.x + model.width / 2.0;
				shoot(game, model, "a_outside", mid - 22, 15, -24, -38, 14);
				shoot(game, model, "b_gate", mid + 3, 5, -20, 8, -8);
				shoot(game, model, "c_town", mid + 20, 17, 30, 143, 18);
			}

			if (!problems.isEmpty()) {
				throw new AssertionError(String.join("; ", problems));
			}
		}
	}

	private List<Model> raise(ServerLevel level) {
		List<Model> models = new ArrayList<>();
		List<String> only = List.of(System.getProperty("kingdoms.only", "").split(","));

		for (Culture culture : Culture.values()) {
			for (int size = 3; size <= 4; size++) {
				String name = culture.id() + size;

				if (only.contains(name) || only.contains(culture.id())) {
					models.add(raise(level, name, culture, models.size() * APART, size == 4));
				}
			}
		}

		return models;
	}

	private Model raise(ServerLevel level, String name, Culture culture, int x, boolean mighty) {
		Heraldry heraldry = Heraldry.random(culture, new Random(name.hashCode()));
		int size = mighty ? 9 : 7;
		int thick = mighty ? 6 : 4;
		int high = mighty ? 9 : 6;
		Direction in = Direction.SOUTH;
		int gateAt = x + size + 8;
		int east = gateAt + GatePiece.WIDTH + 8;
		int far = east + size - 1;
		List<KingdomPiece> pieces = new ArrayList<>();
		// The left stretch is a step higher, like on a slope.
		pieces.add(new RampartPiece(x + size, GROUND + 1, 1, in, 8, thick, high, -1, -1, culture, heraldry));
		pieces.add(new RampartPiece(gateAt + GatePiece.WIDTH, GROUND, 1, in, 8, thick, high, 0, 0, culture, heraldry));
		pieces.add(new RampartPiece(x + 1, GROUND, size, Direction.EAST, 8, thick, high, 0, 0, culture, heraldry));
		pieces.add(new RampartPiece(far - thick, GROUND, size, Direction.WEST, 8, thick, high, 0, 0, culture, heraldry));
		TowerPiece left = new TowerPiece(x, GROUND, 0, in, 1, size, high + 8, high, thick, culture, heraldry);
		TowerPiece right = new TowerPiece(east, GROUND, 0, in, -1, size, high + 8, high, thick, culture, heraldry);
		GatePiece gate = new GatePiece(gateAt, GROUND, 0, in, thick, high, culture, heraldry);
		pieces.add(left);
		pieces.add(right);
		pieces.add(gate);

		for (int cx = x - 24 >> 4; cx <= far + 24 >> 4; cx++) {
			for (int cz = -2; cz <= 3; cz++) {
				level.getChunk(cx, cz);
			}
		}

		pieces.forEach(piece -> piece.raise(level));
		Set<BlockPos> reached = walk(level, left.lookoutPos(), new BoundingBox(x - 1, GROUND + 1, -4, far + 1, GROUND + 40, 30));
		BoundingBox bars = gate.portcullis();
		BlockPos road = new BlockPos(gateAt + 6, GROUND + 1, -3);
		expect(reached, name, "the other lookout", right.lookoutPos());
		expect(reached, name, "the left guard", gate.guardPos(true));
		expect(reached, name, "the right guard", gate.guardPos(false));
		expect(reached, name, "the walkway in the west", new BlockPos(x + 3, GROUND + high + 1, size + 4));
		expect(reached, name, "the road outside", road);

		if (BlockPos.betweenClosedStream(bars).anyMatch(pos -> !level.getBlockState(pos).isAir())) {
			problems.add(name + ": something stands where the portcullis comes down");
		}

		// Along the walkway alone, without climbing down at one end and up again at the other.
		Set<BlockPos> above = walk(level, left.lookoutPos(), new BoundingBox(x, GROUND + high + 1, 0, far, GROUND + 40, 30));
		expect(above, name, "the other lookout along the walkway", right.lookoutPos());

		// With the portcullis down the postern has to do.
		BlockPos.betweenClosedStream(bars).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.IRON_BARS.defaultBlockState()));
		Set<BlockPos> below = walk(level, gate.guardPos(true), new BoundingBox(gateAt, GROUND + 1, -4, gateAt + 12, GROUND + 3, thick + 3));
		expect(below, name, "the road outside through the postern", road);
		BlockPos.betweenClosedStream(bars).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
		Kingdoms.LOGGER.info("WALLS {} walked, {} places", name, reached.size());
		return new Model(name, x, far - x + 1);
	}

	private void expect(Set<BlockPos> reached, String name, String what, BlockPos pos) {
		if (!reached.contains(pos)) {
			problems.add(name + ": nobody can get to " + what + " at " + pos.toShortString());
		}
	}

	/** Every place a person can get to on foot, by stairs, ladders and doors. */
	static Set<BlockPos> walk(ServerLevel level, BlockPos start, BoundingBox box) {
		Set<BlockPos> seen = new HashSet<>();
		Deque<BlockPos> open = new ArrayDeque<>();

		if (stands(level, start)) {
			seen.add(start);
			open.add(start);
		}

		while (!open.isEmpty()) {
			BlockPos here = open.poll();
			List<BlockPos> next = new ArrayList<>();

			for (Direction to : Direction.Plane.HORIZONTAL) {
				for (int dy = -1; dy <= 1; dy++) {
					next.add(here.relative(to).above(dy));
				}
			}

			if (level.getBlockState(here).is(Blocks.LADDER) || level.getBlockState(here.below()).is(Blocks.LADDER)) {
				next.add(here.above());
				next.add(here.below());
			}

			for (BlockPos pos : next) {
				if (box.isInside(pos) && !seen.contains(pos) && stands(level, pos)) {
					seen.add(pos);
					open.add(pos);
				}
			}
		}

		return seen;
	}

	private static boolean stands(ServerLevel level, BlockPos pos) {
		BlockState feet = level.getBlockState(pos);
		BlockState ground = level.getBlockState(pos.below());

		if (!low(level, pos, 0.6) && !(feet.getBlock() instanceof StairBlock) || !low(level, pos.above(), 0.1)) {
			return false;
		}

		return feet.is(Blocks.LADDER) || ground.is(Blocks.LADDER) || !low(level, pos.below(), 0.1) || !low(level, pos, 0.1);
	}

	/** Whether a block leaves room above the given height. */
	private static boolean low(ServerLevel level, BlockPos pos, double most) {
		BlockState state = level.getBlockState(pos);
		VoxelShape shape = state.getCollisionShape(level, pos);
		return shape.isEmpty() || state.getBlock() instanceof DoorBlock || state.is(Blocks.LADDER) || shape.max(Direction.Axis.Y) <= most;
	}

	private void shoot(TestSingleplayerContext game, Model model, String view, double x, int up, double z, float yaw, float pitch) {
		Camera.moveTo(context, game, x, GROUND + up, z, yaw, pitch);
		context.takeScreenshot(TestScreenshotOptions.of("wall_" + model.name + "_" + view).disableCounterPrefix());
	}
}
