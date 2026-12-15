package net.kingdomsmod.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.work.BuildingType.Look;
import net.kingdomsmod.work.BuildingType.Shape;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.build.Plot;
import net.kingdomsmod.world.BuildingPiece;
import net.kingdomsmod.world.CottagePiece;
import net.kingdomsmod.world.KingdomPiece;
import net.kingdomsmod.world.StorehousePiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * A street of houses and a row of workplaces for every people, on a flat world: {@code -Pscenario=houses -Ponly=royal,nordic}.
 * Walks into every house and up to its top floor, and takes photographs.
 */
final class HouseScenario {
	private static final int APART = 96;
	private static final int GROUND = -61;

	private final ClientGameTestContext context;
	private final List<String> problems = new ArrayList<>();

	HouseScenario(ClientGameTestContext context) {
		this.context = context;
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
			List<String> names = game.getServer().computeOnServer(server -> raise(server.overworld()));

			for (int i = 0; i < names.size(); i++) {
				int x = i * APART;
				String name = names.get(i);
				shoot(game, name + "_a_cottages", x + 14, 12, -20, -8, 20);
				shoot(game, name + "_b_halls", x + 62, 15, -24, 8, 18);
				shoot(game, name + "_c_works", x + 18, 18, 78, 170, 25);
				shoot(game, name + "_d_works", x + 56, 18, 78, 190, 25);
				shoot(game, name + "_e_inside", x + 41, 2, 2.6, -15, 12);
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
				for (int cz = -2; cz <= 5; cz++) {
					level.getChunk(cx, cz);
				}
			}

			Heraldry heraldry = Heraldry.random(culture, new Random(culture.id().hashCode()));
			cottage(level, culture, new CottagePiece(x, GROUND, 0, Direction.SOUTH, 7, 7, 1, 3, "", 1, culture, heraldry), 3, 1);
			cottage(level, culture, new CottagePiece(x + 10, GROUND, 0, Direction.SOUTH, 9, 9, 1, 3, "weapon", 0, culture, heraldry), 3, 1);
			cottage(level, culture, new CottagePiece(x + 22, GROUND, 0, Direction.SOUTH, 9, 12, 2, 5, "", 4, culture, heraldry), 5, 2);
			hall(level, culture, heraldry, "barracks", x + 35, 1);
			hall(level, culture, heraldry, "forge", x + 51, 1);
			hall(level, culture, heraldry, "town_hall", x + 63, 1);
			hall(level, culture, heraldry, "library", x + 79, 2);
			// The workplaces stand behind, turned the other way.
			works(level, culture, heraldry, "stables", x, 30);
			works(level, culture, heraldry, "mine", x + 18, 30);
			works(level, culture, heraldry, "farm", x + 32, 30);
			works(level, culture, heraldry, "training_ground", x + 50, 30);
			BuildingPiece.of(new Plot(x + 66, GROUND, 30, Direction.NORTH.get2DDataValue()), new Look(Shape.OUTPOST, 13, 13, 1, true, List.of()), 1, culture, heraldry).raise(level);
			new StorehousePiece(x + 34, GROUND, 48, Direction.NORTH, culture, heraldry).raise(level);
			works(level, culture, heraldry, "tower", x + 24, 50);
			names.add(culture.id());
		}

		return names;
	}

	private void cottage(ServerLevel level, Culture culture, CottagePiece piece, int door, int storeys) {
		piece.raise(level);
		BoundingBox box = piece.getBoundingBox();
		visit(level, culture.id() + " cottage", box, door, storeys);
	}

	private void hall(ServerLevel level, Culture culture, Heraldry heraldry, String type, int x, int buildingLevel) {
		Look look = Construction.type(level.getServer(), "kingdoms:" + type).look();
		KingdomPiece piece = BuildingPiece.of(new Plot(x, GROUND, 0, Direction.SOUTH.get2DDataValue()), look, buildingLevel, culture, heraldry);
		piece.raise(level);
		visit(level, culture.id() + " " + type, piece.getBoundingBox(), look.width() / 2, look.storeys() + buildingLevel - 1);
	}

	private static void works(ServerLevel level, Culture culture, Heraldry heraldry, String type, int x, int z) {
		BuildingPiece.of(new Plot(x, GROUND, z, Direction.NORTH.get2DDataValue()), Construction.type(level.getServer(), "kingdoms:" + type).look(), 2, culture, heraldry).raise(level);
	}

	/** In at the door, through the room, and up the ladder. */
	private void visit(ServerLevel level, String name, BoundingBox box, int door, int storeys) {
		BlockPos street = new BlockPos(box.minX() + door, GROUND + 1, box.minZ() - 1);
		Set<BlockPos> reached = WallScenario.walk(level, street, new BoundingBox(box.minX(), GROUND + 1, box.minZ() - 1, box.maxX(), GROUND + storeys * 4, box.maxZ()));

		for (int storey = 0; storey < storeys; storey++) {
			int y = GROUND + storey * 4 + 1;
			long places = reached.stream().filter(pos -> pos.getY() == y && pos.getZ() > box.minZ() + 1).count();

			if (places < 4) {
				problems.add(name + ": only " + places + " places to stand on floor " + storey);
			}
		}
	}

	private void shoot(TestSingleplayerContext game, String name, double x, double up, double z, float yaw, float pitch) {
		Camera.moveTo(context, game, x, GROUND + up, z, yaw, pitch);
		context.takeScreenshot(TestScreenshotOptions.of("house_" + name).disableCounterPrefix());
	}
}
