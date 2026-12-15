package net.kingdomsmod.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.ModContent;
import net.kingdomsmod.client.gui.ArrivalBanner;
import net.kingdomsmod.client.gui.CultureScreen;
import net.kingdomsmod.client.gui.GovernScreen;
import net.kingdomsmod.client.gui.MapScreen;
import net.kingdomsmod.client.gui.MorningCard;
import net.kingdomsmod.client.gui.OptionsScreen;
import net.kingdomsmod.client.gui.RegisterScreen;
import net.kingdomsmod.client.gui.WarehouseScreen;
import net.kingdomsmod.client.render.CourtierRenderer;
import net.kingdomsmod.client.render.KingRenderer;
import net.kingdomsmod.client.render.SoldierRenderer;
import net.kingdomsmod.client.render.WorkerRenderer;
import net.kingdomsmod.net.Payloads;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.work.Ways;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.network.chat.Component;

public final class KingdomsClient implements ClientModInitializer {
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Kingdoms.id("kingdoms"));
	private static final KeyMapping REGISTER = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.kingdoms.register", InputConstants.KEY_K, CATEGORY));
	private static final KeyMapping RALLY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.kingdoms.rally", InputConstants.KEY_G, CATEGORY));

	private static final KeyMapping MAP = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.kingdoms.map", InputConstants.KEY_M, CATEGORY));

	/** What the player has to press for the register. */
	public static Component registerKey() {
		return REGISTER.getTranslatedKeyMessage();
	}

	/** Whether a key pressed in one of the mod's screens is the one that opens the register. */
	public static boolean isRegisterKey(KeyEvent event) {
		return REGISTER.matches(event);
	}

	public static boolean isMapKey(KeyEvent event) {
		return MAP.matches(event);
	}

	@Override
	public void onInitializeClient() {
		EntityRendererRegistry.register(ModContent.SEAT, NoopRenderer::new);
		EntityRendererRegistry.register(ModContent.KING, KingRenderer::new);
		EntityRendererRegistry.register(ModContent.COURTIER, CourtierRenderer::new);
		EntityRendererRegistry.register(ModContent.SOLDIER, SoldierRenderer::new);
		ModelLayerRegistry.registerModelLayer(WorkerRenderer.OUTFIT, WorkerRenderer::createOutfit);
		EntityRendererRegistry.register(ModContent.WORKER, WorkerRenderer::new);
		EntityRendererRegistry.register(ModContent.GUIDE, WorkerRenderer::new);
		HudElementRegistry.addLast(Kingdoms.id("arrival"), ArrivalBanner::extract);
		HudElementRegistry.addLast(Kingdoms.id("morning"), MorningCard::extract);
		ClientOptions.load();

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (REGISTER.consumeClick()) {
				if (client.player != null && ClientPlayNetworking.canSend(Payloads.RequestRegister.TYPE)) {
					ClientPlayNetworking.send(new Payloads.RequestRegister());
				}
			}

			while (MAP.consumeClick()) {
				if (client.player != null && ClientPlayNetworking.canSend(Payloads.RequestMap.TYPE)) {
					ClientPlayNetworking.send(new Payloads.RequestMap(false));
				}
			}

			while (RALLY.consumeClick()) {
				if (client.player != null && ClientPlayNetworking.canSend(Payloads.ArmyOrder.TYPE)) {
					ClientPlayNetworking.send(new Payloads.ArmyOrder(0, Payloads.ArmyOrder.Kind.RALLY, "", 0, 0));
				}
			}
		});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> Ways.load(handler.registryAccess()));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			ArrivalBanner.clear();
			MorningCard.clear();
			RegisterScreen.forget();
			client.execute(MapScreen::forget);
		});

		ClientPlayNetworking.registerGlobalReceiver(Payloads.Arrival.TYPE, (payload, context) -> {
			if (ClientOptions.get().arrivalRibbon) {
				ArrivalBanner.show(payload);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.DayNews.TYPE, (payload, context) -> MorningCard.show(payload));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.ShowOptions.TYPE, (payload, context) -> {
			Screen current = context.client().gui.screen();

			if (current instanceof OptionsScreen open) {
				open.update(payload);
			} else {
				context.client().gui.setScreen(new OptionsScreen(current, payload));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.ChooseCulture.TYPE,
				(payload, context) -> context.client().gui.setScreen(new CultureScreen(payload.realm(), Culture.byId(payload.current()))));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.MapSheet.TYPE, (payload, context) -> MapScreen.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.ShowMap.TYPE, (payload, context) -> {
			if (context.client().gui.screen() instanceof MapScreen open) {
				open.update(payload.view());
			} else if (!payload.refresh()) {
				context.client().gui.setScreen(new MapScreen(payload.view(), context.client().gui.screen() instanceof RegisterScreen));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.OpenWarehouse.TYPE, (payload, context) -> {
			Screen current = context.client().gui.screen();

			if (current instanceof WarehouseScreen open && open.isAbout(payload.view())) {
				open.update(payload.view());
			} else {
				context.client().gui.setScreen(new WarehouseScreen(current, payload.view()));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.OpenRegister.TYPE, (payload, context) -> {
			if (context.client().gui.screen() instanceof RegisterScreen open && open.isAbout(payload.register())) {
				open.update(payload.register(), payload.page());
			} else if (context.client().gui.screen() instanceof GovernScreen open && payload.page().isEmpty()) {
				open.update(payload.register());
			} else {
				context.client().gui.setScreen(new RegisterScreen(payload.register(), payload.page()));
			}
		});
	}
}
