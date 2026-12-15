package net.kingdomsmod.test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.army.Walls;
import net.kingdomsmod.client.gui.MapScreen;
import net.kingdomsmod.client.gui.RegisterScreen;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.entity.SoldierEntity;
import net.kingdomsmod.net.KingdomsNetwork;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Ruler;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.war.Cause;
import net.kingdomsmod.work.Military;
import net.kingdomsmod.work.Wars;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Pictures for the mod's pages: castles of every people at dawn, dusk and night, a siege, a king on his throne and the main screens.
 * With {@code -Pshaders=<folder>} the folder's mods (Iris, Sodium) join the game and its shader pack is switched on.
 */
final class ShowcaseScenario {
	private static final int WIDTH = 1920;
	private static final int HEIGHT = 1080;
	private static final int MORNING = 1500;
	private static final int NOON = 5000;
	private static final int SUNSET = 12400;
	private static final int NIGHT = 18000;

	private final ClientGameTestContext context;
	private TestSingleplayerContext game;
	private int count;

	ShowcaseScenario(ClientGameTestContext context) {
		this.context = context;
	}

	private <T> T onServer(Function<MinecraftServer, T> question) {
		return game.getServer().computeOnServer(question::apply);
	}

	private static Settlement town(MinecraftServer server, int id) {
		return KingdomsState.get(server).settlement(id);
	}

	private static Realm realm(MinecraftServer server, int town) {
		return KingdomsState.get(server).realmOf(town(server, town));
	}

	void run() {
		KingdomsConfig.get().aiWars = false;
		game = TourScenario.newWorld(context);

		try {
			context.getInput().resizeWindow(WIDTH, HEIGHT);
			context.runOnClient(client -> {
				client.options.fov().set(60);
				client.options.renderDistance().set(16);
				if (!client.gui.hud.isHidden()) {
					client.gui.hud.toggle();
				}
			});
			shaders();
			game.getServer().runCommand("gamemode spectator @a");
			game.getServer().runCommand("weather clear");
			List<Survey.Find> finds = onServer(server -> Survey.around(server.overworld(), Integer.getInteger("kingdoms.regions", 7)));
			finds.sort(Comparator.comparingDouble(find -> find.start().getBoundingBox().getCenter().distSqr(BlockPos.ZERO)));
			List<Survey.Find> chosen = new ArrayList<>();
			String only = System.getProperty("kingdoms.only", "");

			for (Survey.Find find : finds.stream().sorted(Comparator.comparingInt(Survey.Find::level).reversed()).toList()) {
				if (chosen.stream().noneMatch(each -> each.culture() == find.culture()) && (only.isEmpty() || only.contains(find.culture().id()))) {
					chosen.add(find);
				}
			}

			Kingdoms.LOGGER.info("SHOWCASE {}", chosen.stream().map(find -> find.culture().id() + find.level()).toList());
			String parts = System.getProperty("kingdoms.parts", "castles,throne,field,siege,screens");

			if (parts.contains("castles")) {
				chosen.forEach(this::castle);
			}

			if (parts.contains("throne")) {
				chosen.stream().limit(3).forEach(this::throne);
			}

			if (parts.contains("field")) {
				field();
			}

			if (parts.contains("siege")) {
				siege(finds);
			}

			if (parts.contains("screens")) {
				screens(chosen.getFirst());
			}
		} finally {
			game.close();
		}
	}

	/** Switches the shader pack on, through Iris itself: the test run starts from an empty game folder every time. */
	private void shaders() {
		String pack = System.getProperty("kingdoms.shaderPack", "");

		if (pack.isEmpty()) {
			return;
		}

		context.runOnClient(client -> {
			try {
				Path from = Path.of(pack);
				Path folder = client.gameDirectory.toPath().resolve("shaderpacks");
				Files.createDirectories(folder);
				Files.copy(from, folder.resolve(from.getFileName()), StandardCopyOption.REPLACE_EXISTING);
				Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
				Object config = iris.getMethod("getIrisConfig").invoke(null);
				config.getClass().getMethod("setShaderPackName", String.class).invoke(config, from.getFileName().toString());
				config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, true);
				config.getClass().getMethod("save").invoke(config);
				iris.getMethod("reload").invoke(null);
				Kingdoms.LOGGER.info("SHOWCASE shaders on: {}", iris.getMethod("getCurrentPackName").invoke(null));
			} catch (ReflectiveOperationException | java.io.IOException e) {
				throw new AssertionError("Iris would not take the shader pack", e);
			}
		});
		context.waitTicks(60);
	}

	private void time(int time) {
		game.getServer().runCommand("time set " + time);
	}

	private void look(double x, double y, double z, double atX, double atY, double atZ) {
		double dx = atX - x;
		double dz = atZ - z;
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(atY - y, Math.sqrt(dx * dx + dz * dz)));
		Camera.moveTo(context, game, x, y, z, yaw, pitch);
	}

	private void shoot(String name) {
		context.waitTicks(30);
		count++;
		context.takeScreenshot(TestScreenshotOptions.of(String.format(Locale.ROOT, "%02d_%s", count, name)).disableCounterPrefix().withSize(WIDTH, HEIGHT));
	}

	private int ground(double x, double z) {
		return onServer(server -> {
			ServerLevel level = server.overworld();
			level.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4, ChunkStatus.FULL);
			return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
		});
	}

	/** A castle from three sides and three times of day, the way a painter would. */
	private void castle(Survey.Find find) {
		BoundingBox box = find.castle().getBoundingBox();
		Direction in = find.castle().getOrientation();
		Direction right = in.getClockWise();
		BlockPos center = box.getCenter();
		int floor = box.minY();
		double reach = Math.max(box.getXSpan(), box.getZSpan());
		double top = floor + box.getYSpan() * 0.45;
		String name = find.culture().id();
		// Along the axis, across it, height above the floor; all in castle widths.
		double[][] spots = {{-1.25, 0.85, 0.45}, {-1.6, -0.55, 0.25}, {-0.85, 0.4, 0.8}, {-1.3, 1.0, 0.3}};
		int[] times = {SUNSET, MORNING, NOON, NIGHT};
		String[] names = {"dusk", "morning", "aerial", "night"};

		for (int i = 0; i < spots.length; i++) {
			double[] spot = spots[i];
			double x = center.getX() + 0.5 + (in.getStepX() * spot[0] + right.getStepX() * spot[1]) * reach;
			double z = center.getZ() + 0.5 + (in.getStepZ() * spot[0] + right.getStepZ() * spot[1]) * reach;
			double y = clear(x, Math.max(floor + spot[2] * reach, ground(x, z) + 3), z, box, top);
			time(times[i]);
			look(x, y, z, center.getX() + 0.5, top, center.getZ() + 0.5);
			shoot(name + "_" + names[i]);
		}

		// The whole town from high up, with the castle in the middle.
		BoundingBox town = find.start().getBoundingBox();
		double span = Math.max(town.getXSpan(), town.getZSpan());
		double x = center.getX() + 0.5 - (in.getStepX() * 0.75 - right.getStepX() * 0.5) * span;
		double z = center.getZ() + 0.5 - (in.getStepZ() * 0.75 - right.getStepZ() * 0.5) * span;
		time(NOON);
		look(x, Math.max(floor + span * 0.3, ground(x, z) + 6), z, center.getX() + 0.5, floor, center.getZ() + 0.5);
		shoot(name + "_town");
	}

	/** Climbs until nothing but the castle stands between the camera and the castle. */
	private double clear(double x, double y, double z, BoundingBox box, double top) {
		BoundingBox near = box.inflatedBy(2);

		for (int tries = 0; tries < 10; tries++, y += 5) {
			double height = y;
			boolean free = onServer(server -> {
				ServerLevel level = server.overworld();
				Vec3 from = new Vec3(x, height, z);
				Vec3 to = new Vec3(box.getCenter().getX() + 0.5, top, box.getCenter().getZ() + 0.5);
				BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
				return hit.getType() == HitResult.Type.MISS || near.isInside(hit.getBlockPos());
			});

			if (free) {
				return y;
			}
		}

		return y;
	}

	/** The king on his throne, from the far end of the hall. */
	private void throne(Survey.Find find) {
		time(MORNING);
		BlockPos throne = find.castle().thronePos();
		Direction facing = find.castle().throneFacing();
		double x = throne.getX() + 0.5 + facing.getStepX() * 7;
		double z = throne.getZ() + 0.5 + facing.getStepZ() * 7;
		look(x, throne.getY() + 2.2, z, throne.getX() + 0.5, throne.getY() + 1.2, throne.getZ() + 0.5);
		context.waitTicks(100);
		shoot(find.culture().id() + "_throne");
	}

	/** One realm storms the walled town of another; the camera follows from the hill, the gate and the square. */
	private void siege(List<Survey.Find> finds) {
		int[] pair = onServer(server -> {
			KingdomsState state = KingdomsState.get(server);
			List<Settlement> walled = state.settlements().stream().filter(town -> !town.site.gates().isEmpty() && state.realmOf(town).hasVillagerRuler())
					.sorted(Comparator.comparingInt((Settlement town) -> town.level.index()).reversed()).toList();

			for (Settlement goal : walled) {
				Settlement from = state.settlements().stream().filter(town -> town.realmId != goal.realmId)
						.min(Comparator.comparingDouble(town -> town.site.center().distSqr(goal.site.center()))).orElse(null);

				if (from != null) {
					return new int[] {from.id, goal.id};
				}
			}

			return null;
		});

		if (pair == null) {
			Kingdoms.LOGGER.warn("SHOWCASE no walled town to besiege");
			return;
		}

		int from = pair[0];
		int goal = pair[1];
		onServer(server -> {
			KingdomsState state = KingdomsState.get(server);

			for (int id : pair) {
				Settlement town = town(server, id);
				town.satisfaction = 80;
				realm(server, id).treasury = 3000;

				for (Resource resource : Resource.values()) {
					town.stock.put(resource, 600.0);
				}
			}

			muster(town(server, from), 72);
			muster(town(server, goal), 30);
			Wars.begin(server, state, realm(server, from), realm(server, goal), Cause.AMBITION);
			Kingdoms.LOGGER.info("SHOWCASE {} storms {}", town(server, from).name, town(server, goal).name);
			return null;
		});
		Walls.Gate gate = onServer(server -> town(server, goal).site.walls().gates().getFirst());
		Walls.Point door = gate.along(2);
		time(SUNSET - 1200);
		// From the hill behind the attackers, before they set off.
		Walls.Point hill = gate.along(70);
		double sideX = gate.outZ();
		double sideZ = gate.outX();
		look(hill.x() + sideX * 18, ground(hill.x(), hill.z()) + 14, hill.z() + sideZ * 18, door.x(), ground(door.x(), door.z()) + 4, door.z());
		onServer(server -> {
			Walls.Point start = gate.along(45);
			Settlement home = town(server, from);

			for (Squad squad : home.army.squads()) {
				Military.command(KingdomsState.get(server), realm(server, from), home, squad, Squad.Order.MARCH, null, 0, town(server, goal));
				squad.x = start.x();
				squad.z = start.z();
			}

			return null;
		});
		context.waitTicks(160);
		shoot("siege_march");
		// Low, beside the gate, as they come.
		Walls.Point near = gate.along(14);
		int low = ground(near.x() + sideX * 9, near.z() + sideZ * 9);
		look(near.x() + sideX * 9, low + 2.5, near.z() + sideZ * 9, gate.along(32).x(), low + 1, gate.along(32).z());
		context.waitTicks(80);
		shoot("siege_charge");
		battle(from, gate, "battle_column", 9, -7, 2);
		waitFor(server -> gateLeft(server, goal) < 85, 1200);
		battle(from, gate, "battle_at_the_gate", 8, 6, 4);
		Walls.Point eye = gate.along(24);
		look(eye.x() + sideX * 12, ground(eye.x(), eye.z()) + 10, eye.z() + sideZ * 12, door.x(), ground(door.x(), door.z()) + 2, door.z());
		shoot("siege_gate");
		battle(from, gate, "battle_close", 4, 3, 1.6);
		waitFor(server -> gateLeft(server, goal) <= 0 || KingdomsState.get(server).isOccupied(town(server, goal)), 2500);
		battle(from, gate, "battle_breach", 7, 7, 5);
		context.waitTicks(400);
		battle(from, gate, "battle_streets", 8, 8, 6);
		time(NIGHT);
		battle(from, gate, "battle_night", 6, 6, 4);
	}

	/** Frames the attackers wherever they are: beside them by {@code side}, behind them by {@code back}, above them by {@code up}. */
	private void battle(int from, Walls.Gate gate, String name, double side, double back, double up) {
		double[] middle = onServer(server -> {
			List<SoldierEntity> bodies = town(server, from).army.soldiers().stream().filter(soldier -> soldier.squad() != 0 && soldier.body != null)
					.map(soldier -> server.overworld().getEntity(soldier.body)).filter(SoldierEntity.class::isInstance).map(SoldierEntity.class::cast).filter(SoldierEntity::isAlive).toList();

			if (bodies.size() < 3) {
				return null;
			}

			return new double[] {bodies.stream().mapToDouble(SoldierEntity::getX).average().orElseThrow(), bodies.stream().mapToDouble(SoldierEntity::getY).average().orElseThrow(),
					bodies.stream().mapToDouble(SoldierEntity::getZ).average().orElseThrow()};
		});

		if (middle == null) {
			Kingdoms.LOGGER.warn("SHOWCASE nobody to see for {}", name);
			return;
		}

		double aheadX = -gate.outX();
		double aheadZ = -gate.outZ();
		double x = middle[0] - aheadZ * side - aheadX * back;
		double z = middle[2] + aheadX * side - aheadZ * back;
		double y = sight(x, Math.max(middle[1] + up, ground(x, z) + 2), z, middle[0], middle[1] + 1, middle[2]);
		look(x, y, z, middle[0], middle[1] + 1, middle[2]);
		shoot(name);
	}

	/** Climbs until the camera sees the point, or something within three blocks of it. */
	private double sight(double x, double y, double z, double atX, double atY, double atZ) {
		for (int tries = 0; tries < 8; tries++, y += 3) {
			double height = y;
			boolean free = onServer(server -> {
				BlockHitResult hit = server.overworld().clip(new ClipContext(new Vec3(x, height, z), new Vec3(atX, atY, atZ), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
				return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(new Vec3(atX, atY, atZ)) < 3;
			});

			if (free) {
				return y;
			}
		}

		return y;
	}

	/** Bodies of the soldiers of these towns that are out with a company. */
	private static List<SoldierEntity> bodies(MinecraftServer server, int... towns) {
		List<SoldierEntity> found = new ArrayList<>();

		for (int id : towns) {
			town(server, id).army.soldiers().stream().filter(soldier -> soldier.squad() != 0 && soldier.body != null).map(soldier -> server.overworld().getEntity(soldier.body))
					.filter(SoldierEntity.class::isInstance).map(SoldierEntity.class::cast).filter(SoldierEntity::isAlive).forEach(found::add);
		}

		return found;
	}

	/** Two armies meet in the open, on the flattest meadow between their towns. */
	private void field() {
		double[] plan = onServer(server -> {
			KingdomsState state = KingdomsState.get(server);
			ServerLevel level = server.overworld();
			List<Settlement> towns = state.settlements().stream().filter(town -> state.realmOf(town).hasVillagerRuler()).toList();
			double[] best = null;

			for (Settlement one : towns) {
				for (Settlement other : towns) {
					double distance = Math.sqrt(one.site.center().distSqr(other.site.center()));

					if (one.realmId == other.realmId || distance < 140 || distance > 520 || one.id > other.id) {
						continue;
					}

					for (double along = 0.3; along <= 0.7; along += 0.05) {
						double x = one.site.center().getX() + (other.site.center().getX() - one.site.center().getX()) * along;
						double z = one.site.center().getZ() + (other.site.center().getZ() - one.site.center().getZ()) * along;
						double spread = spread(level, state, x, z);

						if (best == null || spread < best[2]) {
							best = new double[] {x, z, spread, one.id, other.id};
						}
					}
				}
			}

			return best;
		});

		if (plan == null) {
			Kingdoms.LOGGER.warn("SHOWCASE no field for a battle");
			return;
		}

		int one = (int) plan[3];
		int other = (int) plan[4];
		double cx = plan[0];
		double cz = plan[1];
		double[] toward = onServer(server -> {
			BlockPos a = town(server, one).site.center();
			BlockPos b = town(server, other).site.center();
			double length = Math.hypot(b.getX() - a.getX(), b.getZ() - a.getZ());
			return new double[] {(b.getX() - a.getX()) / length, (b.getZ() - a.getZ()) / length};
		});
		Kingdoms.LOGGER.info("SHOWCASE field at {} {}, unevenness {}", Math.round(cx), Math.round(cz), plan[2]);
		time(SUNSET - 1600);
		int floor = ground(cx, cz);
		// The camera goes first: companies only take bodies where somebody can see them.
		look(cx - toward[1] * 34, floor + 9, cz + toward[0] * 34, cx, floor + 1, cz);
		onServer(server -> {
			KingdomsState state = KingdomsState.get(server);

			for (int id : new int[] {one, other}) {
				Settlement town = town(server, id);
				town.satisfaction = 80;
				realm(server, id).treasury = 3000;

				for (Resource resource : Resource.values()) {
					town.stock.put(resource, 600.0);
				}

				muster(town, 48);
			}

			Wars.begin(server, state, realm(server, one), realm(server, other), Cause.AMBITION);
			march(server, one, other, cx - toward[0] * 16, cz - toward[1] * 16);
			march(server, other, one, cx + toward[0] * 16, cz + toward[1] * 16);
			return null;
		});
		waitFor(server -> bodies(server, one, other).size() >= 40, 600);
		context.waitTicks(40);
		shoot("field_armies");
		look(cx - toward[0] * 30 - toward[1] * 6, floor + 4, cz - toward[1] * 30 + toward[0] * 6, cx, floor + 1.5, cz);
		shoot("field_behind_the_line");
		waitFor(server -> town(server, one).army.squads().stream().anyMatch(net.kingdomsmod.work.Campaign::isEngaged), 600);
		context.waitTicks(60);

		for (int i = 0; i < 5; i++) {
			double[] middle = onServer(server -> {
				List<SoldierEntity> all = bodies(server, one, other);
				return all.isEmpty() ? null : new double[] {all.stream().mapToDouble(SoldierEntity::getX).average().orElseThrow(), all.stream().mapToDouble(SoldierEntity::getY).average().orElseThrow(),
						all.stream().mapToDouble(SoldierEntity::getZ).average().orElseThrow()};
			});

			if (middle == null) {
				break;
			}

			// Round the fight, closer and lower each time.
			double angle = Math.atan2(toward[1], toward[0]) + Math.PI / 2 + (i - 2) * 0.55;
			double distance = 24 - i * 3.5;
			double x = middle[0] + Math.cos(angle) * distance;
			double z = middle[2] + Math.sin(angle) * distance;
			double y = sight(x, Math.max(middle[1] + 6 - i, ground(x, z) + 1.7), z, middle[0], middle[1] + 1, middle[2]);
			look(x, y, z, middle[0], middle[1] + 1, middle[2]);
			shoot("field_clash_" + (i + 1));
			context.waitTicks(40);
		}

		onServer(server -> {
			var war = KingdomsState.get(server).wars().between(realm(server, one).id, realm(server, other).id);

			if (war != null) {
				Wars.settle(server, KingdomsState.get(server), war, net.kingdomsmod.war.Terms.WHITE);
			}

			return null;
		});
	}

	private static void march(MinecraftServer server, int home, int goal, double x, double z) {
		Settlement town = town(server, home);

		for (Squad squad : town.army.squads()) {
			Military.command(KingdomsState.get(server), realm(server, home), town, squad, Squad.Order.MARCH, null, 0, town(server, goal));
			squad.x = x;
			squad.z = z;
		}
	}

	/** How uneven, wet or wooded the ground is around a place: the lower the better for a battle. */
	private static double spread(ServerLevel level, KingdomsState state, double x, double z) {
		if (state.settlements().stream().anyMatch(town -> town.site.area().inflatedBy(24).isInside(BlockPos.containing(x, town.site.center().getY(), z)))) {
			return Double.MAX_VALUE;
		}

		int low = Integer.MAX_VALUE;
		int high = Integer.MIN_VALUE;
		int bad = 0;

		for (int dx = -16; dx <= 16; dx += 8) {
			for (int dz = -16; dz <= 16; dz += 8) {
				int px = (int) Math.floor(x) + dx;
				int pz = (int) Math.floor(z) + dz;
				level.getChunk(px >> 4, pz >> 4, ChunkStatus.FULL);
				int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, px, pz);
				int bare = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
				int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, px, pz);
				low = Math.min(low, bare);
				high = Math.max(high, bare);
				bad += (top != bare ? 1 : 0) + (floor != bare ? 3 : 0);
			}
		}

		return high - low + bad * 2;
	}

	private static double gateLeft(MinecraftServer server, int town) {
		var siege = KingdomsState.get(server).wars().siege(town);
		return siege == null ? 100 : siege.gate();
	}

	private void waitFor(java.util.function.Predicate<MinecraftServer> done, int ticks) {
		for (int waited = 0; waited < ticks && !onServer(done::test); waited += 20) {
			context.waitTicks(20);
		}
	}

	private static void muster(Settlement home, int people) {
		while (home.army.size() < people) {
			Military.enlist(home);
		}

		while (home.army.form(home.level.index(), Military.units(), 12).isPresent()) {
			// As many companies as the town may have.
		}
	}

	/** The register and the map, in English, as somebody who has just taken a crown sees them. */
	private void screens(Survey.Find find) {
		context.runOnClient(client -> {
			if (client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
			client.options.guiScale().set(4);
			client.options.languageCode = "en_us";
			client.getLanguageManager().setSelected("en_us");
			client.reloadResourcePacks();
		});
		context.waitTicks(40);
		context.waitFor(client -> client.gui.overlay() == null, 2400);
		int town = onServer(server -> {
			KingdomsState state = KingdomsState.get(server);
			Settlement seat = state.settlements().stream().filter(each -> each.site.area().intersects(find.castle().getBoundingBox())).findFirst().orElseThrow();
			Realm realm = state.realmOf(seat);
			realm.ruler = Ruler.player("Player0", server.getPlayerList().getPlayers().getFirst().getUUID(), state.lastDay());
			realm.treasury = 1840;
			state.setDirty();
			return seat.id;
		});
		time(MORNING);
		BlockPos center = onServer(server -> town(server, town).site.center());
		look(center.getX() + 30, center.getY() + 24, center.getZ() + 30, center.getX(), center.getY(), center.getZ());
		game.getServer().runCommand("kingdoms day 2");
		context.waitTicks(240);

		for (String page : List.of("REALM", "BUILD", "ARMY", "DIPLOMACY", "COURT", "PROGRESS")) {
			onServer(server -> {
				KingdomsNetwork.openPage(server.getPlayerList().getPlayers().getFirst(), page);
				return 0;
			});
			context.waitForScreen(RegisterScreen.class);
			context.getInput().setCursorPos(2, 2);
			context.runOnClient(client -> client.gui.toastManager().clear());
			context.waitTicks(10);
			shoot("screen_" + page.toLowerCase(Locale.ROOT));
		}

		context.setScreen(() -> null);
		onServer(server -> {
			KingdomsNetwork.openMap(server.getPlayerList().getPlayers().getFirst());
			return 0;
		});
		context.waitForScreen(MapScreen.class);
		context.waitTicks(20);
		shoot("screen_map");
		context.setScreen(() -> null);
	}
}
