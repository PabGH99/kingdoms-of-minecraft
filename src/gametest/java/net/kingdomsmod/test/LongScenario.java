package net.kingdomsmod.test;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.api.KingdomsApi;
import net.kingdomsmod.api.KingdomsEvents;
import net.kingdomsmod.net.Payloads;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Ruler;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.realm.Simulation;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Resource;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Many realms for many days: what it costs, where the numbers end up, what add-ons see, and who obeys whom. */
final class LongScenario {
	private static final int DAYS = Integer.getInteger("kingdoms.days", 240);
	private static final int MONTH = 30;

	private final ClientGameTestContext context;
	private final Map<String, Integer> chronicled = new TreeMap<>();
	private TestSingleplayerContext game;
	private int daysHeard;
	private int buildingsHeard;

	LongScenario(ClientGameTestContext context) {
		this.context = context;
	}

	private <T> T onServer(Function<MinecraftServer, T> question) {
		return game.getServer().computeOnServer(question::apply);
	}

	void run() {
		KingdomsEvents.DAY_PASSED.register((server, day) -> daysHeard++);
		KingdomsEvents.CHRONICLED.register((server, kind, args) -> chronicled.merge(kind, 1, Integer::sum));
		KingdomsEvents.BUILDING_FINISHED.register((server, realm, town, building, level) -> buildingsHeard++);
		game = TourScenario.newWorld(context);

		try {
			addon();
			settle();
			obedience();
			live();
		} finally {
			game.close();
		}
	}

	/** The culture of the example add-on has villages of its own, and looks like nobody else. */
	private void addon() {
		Culture culture = Culture.byId("example:volcanic");
		ReignScenario.check(onServer(server -> culture.isKnown() && Culture.values().contains(culture)), "the culture of the add-on should be known");
		List<Survey.Find> finds = onServer(server -> Survey.around(server.overworld(), 8, Identifier.parse("example:villages")));
		Kingdoms.LOGGER.info("The add-on has {} villages nearby", finds.size());
		Survey.Find find = finds.stream().filter(each -> each.level() >= 2).min(Comparator.comparingDouble(each -> each.start().getBoundingBox().getCenter().distSqr(BlockPos.ZERO))).orElse(finds.getFirst());
		ReignScenario.check(find.culture() == culture, "its villages should have its culture");
		game.getServer().runCommand("gamemode spectator @a");
		game.getServer().runCommand("time set noon");
		BoundingBox box = find.start().getBoundingBox();
		BlockPos center = box.getCenter();
		int ground = find.castle().getBoundingBox().minY();
		double reach = Math.max(box.getXSpan(), box.getZSpan()) * 0.42;
		Camera.moveTo(context, game, center.getX(), ground + reach * 0.95, center.getZ() + reach * 1.45, 180, 37);
		shoot("addon_overview");
		Direction back = find.castle().getOrientation();
		BlockPos door = find.castle().entrancePos();
		Camera.moveTo(context, game, door.getX() - back.getStepX() * 26 + 0.5, ground + 11, door.getZ() - back.getStepZ() * 26 + 0.5, back.toYRot(), 8);
		shoot("addon_castle");
		KingdomsApi.TownInfo town = onServer(server -> KingdomsApi.townAt(server, door)).orElseThrow();
		ReignScenario.check(town.culture().equals("example:volcanic"), "the town should be on the books with its culture");
		Kingdoms.LOGGER.info("The add-on: {}", town);
		game.getServer().runOnServer(server -> {
			KingdomsState state = KingdomsState.get(server);
			Realm realm = state.realm(town.realm());
			realm.ruler = Ruler.player("Player", server.getPlayerList().getPlayers().getFirst().getUUID(), state.lastDay());
			state.setDirty();
		});
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_K);
		context.waitForScreen(net.kingdomsmod.client.gui.RegisterScreen.class);
		context.waitTicks(5);
		shoot("addon_register");
		press("gui.kingdoms.tab.court");
		shoot("addon_court");
		press("gui.kingdoms.tab.build");
		shoot("addon_works");
		context.setScreen(() -> null);
	}

	private void press(String key) {
		context.runOnClient(client -> client.gui.screen().children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
				.filter(button -> button.getMessage().getString().startsWith(net.minecraft.network.chat.Component.translatable(key).getString())).findFirst().ifPresent(button -> button.onPress(null)));
		context.waitTicks(5);
	}

	/** Puts every realm around on the books. */
	private void settle() {
		int regions = Integer.getInteger("kingdoms.regions", 5);
		List<Survey.Find> finds = onServer(server -> Survey.around(server.overworld(), regions));

		for (Survey.Find find : finds) {
			game.getServer().runOnServer(server -> server.overworld().getChunk(find.start().getChunkPos().x(), find.start().getChunkPos().z(), ChunkStatus.FULL));
			context.waitTicks(1);
		}

		int known = onServer(server -> KingdomsApi.realms(server).size());
		Kingdoms.LOGGER.info("{} realms on the books", known);
	}

	/** Somebody else's towns do not listen, whatever the client sends. */
	private void obedience() {
		int theirs = onServer(server -> {
			KingdomsState state = KingdomsState.get(server);
			Realm realm = state.realms().stream().filter(each -> each.hasVillagerRuler()).findFirst().orElseThrow();
			realm.ruler = Ruler.player("Rival", UUID.nameUUIDFromBytes(new byte[] {7}), state.lastDay());
			realm.treasury = 5000;
			Settlement town = state.settlement(realm.capitalId);

			for (Resource resource : Resource.values()) {
				town.stock.put(resource, 100.0);
			}

			return realm.capitalId;
		});
		String before = onServer(server -> describe(KingdomsState.get(server), theirs));
		send(new Payloads.BuildOrder(theirs, Payloads.BuildOrder.Kind.BUILD, "kingdoms:house", 0));
		send(new Payloads.ArmyOrder(theirs, Payloads.ArmyOrder.Kind.QUOTA, "", 1, 0));
		send(new Payloads.WorkOrder(theirs, "kingdoms:farmer", Payloads.WorkOrder.Kind.WANTED, 9));
		send(new Payloads.WarehouseOrder(theirs, 0, Payloads.WarehouseOrder.Kind.WITHDRAW, 64));
		send(new Payloads.WarehouseOrder(theirs, 0, Payloads.WarehouseOrder.Kind.GOAL, 1));
		context.waitTicks(10);
		String after = onServer(server -> describe(KingdomsState.get(server), theirs));
		ReignScenario.check(before.equals(after), "a stranger gave orders: " + before + " became " + after);
		context.setScreen(() -> null);
		game.getServer().runOnServer(server -> {
			KingdomsState state = KingdomsState.get(server);
			// Two players rule at the same time, and each finds his own realm.
			ReignScenario.check(state.realmRuledBy(UUID.nameUUIDFromBytes(new byte[] {7})) != state.realmRuledBy(server.getPlayerList().getPlayers().getFirst().getUUID()), "two rulers, two realms");

			for (Realm realm : state.realms()) {
				if (!realm.hasVillagerRuler()) {
					realm.ruler = Ruler.villager("Prova", realm.dynasty, state.lastDay());
				}
			}
		});
	}

	private void send(CustomPacketPayload payload) {
		context.runOnClient(client -> ClientPlayNetworking.send(payload));
	}

	private static String describe(KingdomsState state, int id) {
		Settlement town = state.settlement(id);
		return town.works.projects().size() + " sites, army " + town.army.wanted(net.kingdomsmod.work.Military.conditions(state.realmOf(town), town)) + ", farmers " + town.workforce.orders("kingdoms:farmer") + ", "
				+ town.stock + ", " + state.realmOf(town).treasury;
	}

	private void live() {
		report(0);
		long worst = 0;
		long total = 0;

		for (int day = 1; day <= DAYS; day++) {
			long took = onServer(server -> {
				long begin = System.nanoTime();
				Simulation.passExtraDay(server, KingdomsState.get(server));
				return System.nanoTime() - begin;
			});
			worst = Math.max(worst, took);
			total += took;

			if (took > 250_000_000) {
				Kingdoms.LOGGER.info("LONG day {} took {} ms", day, took / 1_000_000);
			}

			// Armies march and caravans travel by the tick.
			context.waitTicks(4);

			if (day % MONTH == 0) {
				double tick = onServer(server -> server.getAverageTickTimeNanos() / 1e6);
				Kingdoms.LOGGER.info("LONG day {}: {} ms a day, the worst {} ms, a tick {} ms", day, String.format(Locale.ROOT, "%.1f", total / 1e6 / MONTH), worst / 1_000_000,
						String.format(Locale.ROOT, "%.2f", tick));
				worst = 0;
				total = 0;
				report(day);
			}
		}

		context.waitTicks(30);
		Kingdoms.LOGGER.info("LONG chronicle {}", chronicled);
		Kingdoms.LOGGER.info("LONG add-ons heard {} days, {} buildings", daysHeard, buildingsHeard);
		ReignScenario.check(daysHeard >= DAYS, "add-ons should hear of every day");
		ReignScenario.check(!chronicled.isEmpty(), "add-ons should hear what happens");
	}

	private void report(int day) {
		game.getServer().runOnServer(server -> {
			KingdomsState state = KingdomsState.get(server);
			Kingdoms.LOGGER.info("LONG day {}: {} realms, {} towns, {} wars, {} sites, {} buildings", day, state.realms().size(), state.settlements().size(), state.wars().wars().size(),
					state.settlements().stream().mapToInt(town -> town.works.projects().size()).sum(), state.settlements().stream().mapToInt(town -> town.works.buildings().size()).sum());
			Kingdoms.LOGGER.info("LONG   treasury {}", spread(state.realms(), realm -> realm.treasury));
			Kingdoms.LOGGER.info("LONG   legitimacy {}", spread(state.realms(), realm -> realm.legitimacy));
			Kingdoms.LOGGER.info("LONG   mood {}", spread(state.settlements(), town -> town.satisfaction));
			Kingdoms.LOGGER.info("LONG   soldiers {}", spread(state.settlements(), Settlement::soldiers));

			for (int level = 0; level <= 4; level++) {
				int wanted = level;
				List<Settlement> towns = state.settlements().stream().filter(town -> town.level.index() == wanted).toList();

				if (!towns.isEmpty()) {
					Kingdoms.LOGGER.info("LONG   L{} x{} people {} of {}", level, towns.size(), spread(towns, town -> town.population), spread(towns, Simulation::capacity));
				}
			}

			for (Resource resource : Resource.values()) {
				Kingdoms.LOGGER.info("LONG   {} a head {}", resource, spread(state.settlements(), town -> town.stock.getOrDefault(resource, 0.0) / town.population));
			}

			Map<String, Double> moods = state.settlements().stream().collect(Collectors.groupingBy(town -> town.culture.id(), TreeMap::new,
					Collectors.averagingDouble(town -> Math.round(town.satisfaction))));
			Kingdoms.LOGGER.info("LONG   mood by culture {}", moods);
		});
	}

	/** The least, a quarter of the way up, the middle, three quarters, the most. */
	private static <T> String spread(java.util.Collection<T> things, ToDoubleFunction<T> value) {
		double[] sorted = things.stream().mapToDouble(value).sorted().toArray();
		return java.util.stream.IntStream.rangeClosed(0, 4).mapToObj(i -> String.format(Locale.ROOT, "%.1f", sorted[(sorted.length - 1) * i / 4])).collect(Collectors.joining(" / "));
	}

	private void shoot(String name) {
		context.takeScreenshot(TestScreenshotOptions.of("long_" + name).disableCounterPrefix());
	}
}
