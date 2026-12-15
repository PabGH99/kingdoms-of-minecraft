package net.kingdomsmod.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.kingdomsmod.build.Plot;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.work.BuildingType.Look;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.world.BuildingPiece;
import net.kingdomsmod.world.KingdomPiece;
import net.kingdomsmod.world.OrnamentPiece;
import net.kingdomsmod.world.RoadPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The great works, a market and a lit street of every people, on a flat world: {@code -Pscenario=wonders -Ponly=royal,nordic}.
 * Walks into those that have an inside, and takes photographs.
 */
final class WonderScenario {
	private static final int APART = 144;
	private static final int GROUND = -61;

	private final ClientGameTestContext context;
	private final List<String> problems = new ArrayList<>();

	WonderScenario(ClientGameTestContext context) {
		this.context = context;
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
			List<String> names = game.getServer().computeOnServer(server -> raise(server.overworld()));

			for (int i = 0; i < names.size(); i++) {
				int x = i * APART;
				String name = names.get(i);
				shoot(game, name + "_a_cathedral", x - 14, 24, -24, -38, 14);
				shoot(game, name + "_b_nave", x + 10.5, 2.5, 5.5, 0, 0);
				shoot(game, name + "_c_colossus", x + 33, 16, -19, -14, 5);
				shoot(game, name + "_d_fortress", x + 50, 30, -24, -38, 28);
				shoot(game, name + "_e_monument", x + 89, 15, -15, -18, 8);
				shoot(game, name + "_f_street", x + 22, 10, -47, -52, 20);
			}

			if (!problems.isEmpty()) {
				throw new AssertionError(String.join("; ", problems));
			}
		}
	}

	private List<String> raise(ServerLevel level) {
		List<String> names = new ArrayList<>();
		List<String> only = List.of(System.getProperty("kingdoms.only", "").split(","));

		for (Culture culture : Culture.values()) {
			if (!only.contains(culture.id())) {
				continue;
			}

			int x = names.size() * APART;

			for (int cx = x - 24 >> 4; cx <= x + APART >> 4; cx++) {
				for (int cz = -5; cz <= 3; cz++) {
					level.getChunk(cx, cz);
				}
			}

			Heraldry heraldry = Heraldry.random(culture, new Random(culture.id().hashCode()));
			BoundingBox church = build(level, culture, heraldry, "great_cathedral", x, 0, Direction.SOUTH, 1);
			visit(level, culture.id() + " cathedral", church, 10, 60, church.minZ() + 12);
			build(level, culture, heraldry, "colossus", x + 32, 0, Direction.SOUTH, 1);
			BoundingBox fortress = build(level, culture, heraldry, "impregnable_fortress", x + 58, 0, Direction.SOUTH, 1);
			visit(level, culture.id() + " fortress", fortress, 13, 60, fortress.minZ() + 10);
			build(level, culture, heraldry, "victory_monument", x + 94, 0, Direction.SOUTH, 1);
			BoundingBox market = build(level, culture, heraldry, "market", x + 32, -38, Direction.SOUTH, 2);
			visit(level, culture.id() + " market", market, 6, 24, market.minZ() + 4);

			// A street past the market, with lamps and two statues.
			new RoadPiece(new BoundingBox(x + 24, GROUND, -43, x + 62, GROUND + 60, -41), culture, heraldry).raise(level);

			for (int i = 0; i < 4; i++) {
				new OrnamentPiece(OrnamentPiece.Kind.LAMP, new BlockPos(x + 27 + i * 10, GROUND, i % 2 == 0 ? -45 : -39), i % 2 == 0 ? Direction.SOUTH : Direction.NORTH, culture, heraldry).raise(level);
			}

			new OrnamentPiece(OrnamentPiece.Kind.STATUE, new BlockPos(x + 50, GROUND, -36), Direction.NORTH, culture, heraldry).raise(level);
			new OrnamentPiece(OrnamentPiece.Kind.STATUE, new BlockPos(x + 58, GROUND, -36), Direction.NORTH, culture, heraldry).raise(level);
			names.add(culture.id());
		}

		return names;
	}

	private static BoundingBox build(ServerLevel level, Culture culture, Heraldry heraldry, String type, int x, int z, Direction facing, int rank) {
		Look look = Construction.type(level.getServer(), "kingdoms:" + type).look();
		KingdomPiece piece = BuildingPiece.of(new Plot(x, GROUND, z, facing.get2DDataValue()), look, rank, culture, heraldry);
		piece.raise(level);
		return piece.getBoundingBox();
	}

	/** In from the street; counts the places on the ground floor that lie further in than {@code beyond}. */
	private void visit(ServerLevel level, String name, BoundingBox box, int door, int wanted, int beyond) {
		BlockPos street = new BlockPos(box.minX() + door, GROUND + 1, box.minZ() - 1);
		Set<BlockPos> reached = WallScenario.walk(level, street, new BoundingBox(box.minX() + 1, GROUND + 1, box.minZ() - 1, box.maxX() - 1, GROUND + 24, box.maxZ() - 1));
		long places = reached.stream().filter(pos -> pos.getZ() > beyond).count();
		net.kingdomsmod.Kingdoms.LOGGER.info("WALK {}: {} places, up to {}", name, places, reached.stream().mapToInt(pos -> pos.getY() - GROUND).max().orElse(0));

		if (places < wanted) {
			problems.add(name + ": only " + places + " places to stand inside");
		}
	}

	private void shoot(TestSingleplayerContext game, String name, double x, double up, double z, float yaw, float pitch) {
		Camera.moveTo(context, game, x, GROUND + up, z, yaw, pitch);
		context.takeScreenshot(TestScreenshotOptions.of("wonder_" + name).disableCounterPrefix());
	}
}
