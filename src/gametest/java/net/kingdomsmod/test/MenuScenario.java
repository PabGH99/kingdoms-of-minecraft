package net.kingdomsmod.test;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.client.gui.GovernScreen;
import net.kingdomsmod.client.gui.MapScreen;
import net.kingdomsmod.client.gui.MorningCard;
import net.kingdomsmod.client.gui.OptionsScreen;
import net.kingdomsmod.client.gui.RegisterScreen;
import net.kingdomsmod.client.gui.WarehouseScreen;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.net.KingdomsNetwork;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Ruler;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Resource;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Leafs through every page of the mod's screens, with the mouse and with the keyboard, on a small and on a wide screen. */
final class MenuScenario {
	private static final List<String> PAGES = List.of("realm", "settlements", "economy", "work", "build", "army", "diplomacy", "court", "progress", "world", "chronicle");

	private final ClientGameTestContext context;
	private TestSingleplayerContext game;

	MenuScenario(ClientGameTestContext context) {
		this.context = context;
	}

	private <T> T onServer(Function<MinecraftServer, T> question) {
		return game.getServer().computeOnServer(question::apply);
	}

	void run() {
		KingdomsConfig.get().aiWars = false;
		game = TourScenario.newWorld(context);

		try {
			List<Survey.Find> finds = onServer(server -> Survey.around(server.overworld(), 4));
			finds.sort(Comparator.comparingDouble(find -> find.start().getBoundingBox().getCenter().distSqr(BlockPos.ZERO)));
			finds.stream().limit(12).forEach(find -> {
				game.getServer().runOnServer(server -> server.overworld().getChunk(find.start().getChunkPos().x(), find.start().getChunkPos().z(), ChunkStatus.FULL));
				context.waitTicks(1);
			});
			int town = reign();
			game.getServer().runCommand("time set 1000");
			game.getServer().runCommand("kingdoms day 4");
			context.waitFor(client -> MorningCard.isShown(), 200);
			context.waitTicks(25);
			shoot("00_morning");

			press(InputConstants.KEY_K);
			context.waitForScreen(RegisterScreen.class);
			context.waitTicks(4);

			for (String page : PAGES) {
				click("gui.kingdoms.tab." + page);
				shoot("1_" + page);
			}

			keyboard();
			notices();
			search();
			options();
			govern(town);
			// The automatic size of the interface on a small window leaves less room than anything else.
			context.runOnClient(client -> {
				client.options.guiScale().set(3);
				client.resizeGui();
			});
			context.waitTicks(3);

			for (String page : List.of("realm", "settlements", "build", "world")) {
				click("gui.kingdoms.tab." + page);
				shoot("2_small_" + page);
			}

			context.setScreen(() -> null);
			context.runOnClient(client -> {
				client.options.guiScale().set(2);
				client.resizeGui();
			});
			warehouse(town);
		} finally {
			game.close();
		}
	}

	/** Gives the player two towns, one of them with troubles. */
	private int reign() {
		int town = onServer(server -> {
			KingdomsState state = KingdomsState.get(server);
			Settlement seat = state.settlements().stream().max(Comparator.comparingInt(each -> each.level.index())).orElseThrow();
			Realm realm = state.realmOf(seat);
			realm.ruler = Ruler.player("Player0", server.getPlayerList().getPlayers().getFirst().getUUID(), state.lastDay());
			realm.treasury = 640;
			Settlement second = state.settlements().stream().filter(each -> each.realmId != realm.id && each.level.index() >= 1).findFirst().orElseThrow();
			second.realmId = realm.id;
			second.satisfaction = 22;
			second.stock.put(Resource.FOOD, 3.0);
			state.setDirty();
			Kingdoms.LOGGER.info("The player reigns over {} and {}", seat.name, second.name);
			return seat.id;
		});
		BlockPos middle = onServer(server -> KingdomsState.get(server).settlement(town).site.center());
		Camera.moveTo(context, game, middle.getX() + 0.5, middle.getY() + 25, middle.getZ() + 0.5, 30, 30);
		context.waitTicks(60);
		return town;
	}

	private void keyboard() {
		press(InputConstants.KEY_3);
		ReignScenario.check(opened().equals("ECONOMY"), "3 should open the economy, not " + opened());
		press(InputConstants.KEY_PAGEDOWN);
		ReignScenario.check(opened().equals("WORK"), "page down should open the next page, not " + opened());
		press(InputConstants.KEY_K);
		context.waitTicks(3);
		ReignScenario.check(context.computeOnClient(client -> client.gui.screen() == null), "the key that opens the register should close it");
		press(InputConstants.KEY_K);
		context.waitForScreen(RegisterScreen.class);
		context.waitTicks(3);
		ReignScenario.check(opened().equals("WORK"), "the register should open where it was closed, not on " + opened());
		press(InputConstants.KEY_M);
		context.waitForScreen(MapScreen.class);
		context.waitTicks(10);
		press(InputConstants.KEY_ESCAPE);
		context.waitForScreen(RegisterScreen.class);
		game.getServer().runOnServer(server -> KingdomsNetwork.openPage(server.getPlayerList().getPlayers().getFirst(), "court"));
		context.waitTicks(6);
		ReignScenario.check(opened().equals("COURT"), "the command should turn to a page, not stay on " + opened());
	}

	private void notices() {
		press(InputConstants.KEY_1);
		String where = context.computeOnClient(client -> client.gui.screen().children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
				.filter(each -> key(each).startsWith("gui.kingdoms.notice.")).findFirst().map(MenuScenario::key).orElse(""));
		ReignScenario.check(!where.isEmpty(), "a town without food should be on the list");
		click(where);
		Kingdoms.LOGGER.info("{} leads to {}", where, opened());
		ReignScenario.check(!opened().equals("REALM"), "a notice should lead to its page");
		shoot("3_after_notice");
	}

	private void search() {
		click("gui.kingdoms.tab.world");
		context.runOnClient(client -> client.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow().setValue("re"));
		context.waitTicks(3);
		shoot("3_search");
	}

	private void options() {
		double before = KingdomsConfig.get().eventFrequency;
		click("gui.kingdoms.options");
		context.waitForScreen(OptionsScreen.class);
		context.waitTicks(3);
		shoot("4_options");
		click("gui.kingdoms.options.off");
		context.runOnClient(client -> client.gui.screen().children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
				.filter(each -> each.getMessage().getString().equals("100%")).findFirst().orElseThrow());
		clickText("100%");
		context.waitTicks(5);
		shoot("4_options_changed");
		ReignScenario.check(KingdomsConfig.get().aiWars, "the switch should turn the wars on again");
		ReignScenario.check(KingdomsConfig.get().warFrequency == 1.5 && KingdomsConfig.get().eventFrequency == before, "a click should take the next value, and touch nothing else");
		KingdomsConfig.get().warFrequency = 1;
		KingdomsConfig.save();
		press(InputConstants.KEY_ESCAPE);
		context.waitForScreen(RegisterScreen.class);
	}

	private void govern(int town) {
		click("gui.kingdoms.tab.realm");
		context.waitTicks(3);
		click("gui.kingdoms.govern");
		context.waitForScreen(GovernScreen.class);
		context.waitTicks(3);
		shoot("6_govern");
		rename(0, "  Monte §cAlto! ");
		rename(1, "Porto Vecchio");
		clickText(Component.translatable("gui.kingdoms.options.off").getString());
		context.waitTicks(5);
		shoot("6_govern_changed");
		String taken = onServer(server -> KingdomsState.get(server).realms().stream().map(realm -> realm.name).filter(name -> !name.equals("Monte cAlto")).findFirst().orElseThrow());
		rename(0, taken);
		Realm realm = onServer(server -> {
			KingdomsState state = KingdomsState.get(server);
			return state.realm(state.settlement(town).realmId);
		});
		ReignScenario.check(realm.name.equals("Monte cAlto"), "the realm should have its tidy new name, not " + realm.name);
		ReignScenario.check(onServer(server -> KingdomsState.get(server).settlementNames().contains("Porto Vecchio")), "a town should have its new name");
		ReignScenario.check(realm.leavesToSteward(Realm.STEWARD_BUILDS) && !realm.leavesToSteward(Realm.STEWARD_STUDIES), "the steward should see to buildings only");
		int before = onServer(server -> undertaken(KingdomsState.get(server).settlement(town)));
		onServer(server -> {
			Settlement seat = KingdomsState.get(server).settlement(town);
			realm.treasury = 5000;
			seat.satisfaction = 80;

			for (Resource resource : Resource.values()) {
				seat.stock.put(resource, 600.0);
			}

			return 0;
		});
		game.getServer().runCommand("kingdoms day 4");
		context.waitTicks(10);
		ReignScenario.check(onServer(server -> undertaken(KingdomsState.get(server).settlement(town))) > before, "a steward with full coffers should have approved something in four days");
		List<String> earned = context.computeOnClient(client -> List.copyOf(client.player.connection.getAdvancements().getTree().nodes().stream().map(node -> node.holder().id().toString()).filter(id -> id.startsWith("kingdoms:")).toList()));
		Kingdoms.LOGGER.info("Milestones on show: {}", earned);
		ReignScenario.check(onServer(server -> server.getPlayerList().getPlayers().getFirst().getAdvancements().getOrStartProgress(server.getAdvancements().get(Kingdoms.id("reign/second_town"))).isDone()), "two towns should be a milestone");
		press(InputConstants.KEY_ESCAPE);
		context.waitForScreen(RegisterScreen.class);
		press(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		context.setScreen(() -> new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(net.minecraft.client.Minecraft.getInstance().player.connection.getAdvancements()));
		context.waitTicks(5);
		shoot("7_milestones");
		onServer(server -> {
			KingdomsNetwork.openPage(server.getPlayerList().getPlayers().getFirst(), "REALM");
			return 0;
		});
		context.waitForScreen(RegisterScreen.class);
		context.waitTicks(3);
	}

	private static int undertaken(Settlement town) {
		return town.works.projects().size() + town.works.buildings().stream().mapToInt(building -> building.level).sum();
	}

	private void rename(int box, String name) {
		context.runOnClient(client -> {
			List<EditBox> boxes = client.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
			boxes.get(box).setValue(name);
			List<net.minecraft.client.gui.components.AbstractButton> buttons = client.gui.screen().children().stream().filter(net.minecraft.client.gui.components.AbstractButton.class::isInstance).map(net.minecraft.client.gui.components.AbstractButton.class::cast)
					.filter(button -> key(button).equals("gui.kingdoms.govern.rename")).toList();
			ReignScenario.check(buttons.get(box).active, "a new name should be accepted for sending");
			buttons.get(box).onPress(null);
		});
		context.waitTicks(5);
	}

	private void warehouse(int town) {
		BlockPos desk = onServer(server -> {
			Settlement seat = KingdomsState.get(server).settlement(town);
			seat.stock.put(Resource.STONE, 0.0);
			return seat.storehouse == null ? null : seat.storehouse.desk();
		});

		if (desk == null) {
			Kingdoms.LOGGER.warn("No desk in this town");
			return;
		}

		Camera.moveTo(context, game, desk.getX() + 0.5, desk.getY() + 1, desk.getZ() + 0.5, 0, 20);
		game.getServer().runCommand("clear @a");
		game.getServer().runCommand("item replace entity @a hotbar.0 with minecraft:cobblestone 10");
		game.getServer().runCommand("item replace entity @a inventory.3 with minecraft:cobblestone 40");
		game.getServer().runCommand("item replace entity @a inventory.4 with minecraft:golden_apple 2");
		game.getServer().runOnServer(server -> KingdomsNetwork.openWarehouse(server.getPlayerList().getPlayers().getFirst(), KingdomsState.get(server).settlement(town)));
		context.waitForScreen(WarehouseScreen.class);
		context.waitTicks(3);
		click("gui.kingdoms.warehouse.everything");
		context.waitTicks(6);
		shoot("5_warehouse");
		double stone = onServer(server -> KingdomsState.get(server).settlement(town).stock.get(Resource.STONE));
		Map<Integer, Integer> left = onServer(server -> Map.of(0, server.getPlayerList().getPlayers().getFirst().getInventory().getItem(0).getCount(),
				13, server.getPlayerList().getPlayers().getFirst().getInventory().getItem(13).getCount()));
		ReignScenario.check(stone == 40 && left.get(0) == 10 && left.get(13) == 2, "only the bag should be emptied, but not of rare things: " + stone + " " + left);
		context.setScreen(() -> null);
	}

	// --- helpers --------------------------------------------------------------------------------

	private static String key(AbstractWidget widget) {
		return widget.getMessage().getContents() instanceof TranslatableContents text ? text.getKey() : "";
	}

	private String opened() {
		return context.computeOnClient(client -> client.gui.screen() instanceof RegisterScreen open ? open.page() : "nothing");
	}

	private void press(int key) {
		context.getInput().pressKey(key);
		context.waitTicks(10);
	}

	private void click(String key) {
		click(each -> key(each).equals(key), key);
	}

	private void clickText(String text) {
		click(each -> each.getMessage().getString().equals(text), text);
	}

	private void click(java.util.function.Predicate<AbstractWidget> wanted, String name) {
		double[] spot = context.computeOnClient(client -> {
			AbstractWidget widget = client.gui.screen().children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
					.filter(each -> each.visible && each.active && wanted.test(each)).findFirst().orElseThrow(() -> new AssertionError("No usable button " + name));
			double scale = client.getWindow().getGuiScale();
			return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
		});
		context.getInput().setCursorPos(spot[0], spot[1]);
		context.waitTick();
		context.getInput().pressMouse(0);
		context.waitTicks(5);
		// Out of the way, or tooltips cover the page.
		context.getInput().setCursorPos(2, 2);
		context.waitTicks(2);
	}

	private void shoot(String name) {
		context.takeScreenshot(TestScreenshotOptions.of("menu_" + name).disableCounterPrefix());
	}
}
