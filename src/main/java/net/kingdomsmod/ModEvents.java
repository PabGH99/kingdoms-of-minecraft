package net.kingdomsmod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.kingdomsmod.net.Herald;
import net.kingdomsmod.api.KingdomsEvents;
import net.kingdomsmod.command.KingdomsCommand;
import net.kingdomsmod.command.LocateVillageCommand;
import net.kingdomsmod.net.KingdomsNetwork;
import net.kingdomsmod.realm.Borders;
import net.kingdomsmod.realm.Caravans;
import net.kingdomsmod.realm.Discovery;
import net.kingdomsmod.realm.Field;
import net.kingdomsmod.realm.Garrison;
import net.kingdomsmod.realm.Gates;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Milestones;
import net.kingdomsmod.realm.Posts;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Roadworks;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.realm.Simulation;
import net.kingdomsmod.work.Atlas;
import net.kingdomsmod.work.Campaign;
import net.kingdomsmod.work.Cartographer;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.Diplomacy;
import net.kingdomsmod.work.Lands;
import net.kingdomsmod.work.Military;
import net.kingdomsmod.work.Scholars;
import net.kingdomsmod.work.Ways;
import net.kingdomsmod.world.Palette;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** Hooks the mod's systems into the game loop, each at its own unhurried pace. */
final class ModEvents {
	private static final int NOWHERE = 0;
	/** Settlement each player was last seen in. */
	private static final Map<UUID, Integer> WHEREABOUTS = new HashMap<>();

	private ModEvents() {
	}

	static void register() {
		KingdomsNetwork.register();
		Discovery.register();
		CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
			KingdomsCommand.register(dispatcher);
			LocateVillageCommand.register(dispatcher);
		});
		// Fails at startup instead of in the middle of generating a chunk.
		ServerLifecycleEvents.SERVER_STARTING.register(server -> {
			Ways.load(server.registryAccess());
			Palette.loadAll();
		});
		ServerLifecycleEvents.SERVER_STARTED.register(Construction::load);
		ServerLifecycleEvents.SERVER_STARTED.register(Military::load);
		ServerLifecycleEvents.SERVER_STARTED.register(Atlas::open);
		ServerLifecycleEvents.SERVER_STARTED.register(Lands::open);
		ServerLifecycleEvents.SERVER_STARTED.register(Scholars::load);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			WHEREABOUTS.clear();
			Garrison.reset();
			Construction.clear();
			Military.clear();
			Scholars.clear();
			Atlas.close();
			Lands.close();
			Cartographer.close();
			Diplomacy.reset();
			Herald.clear();
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> Herald.welcome(handler.player));
		KingdomsEvents.DAY_PASSED.register((server, day) -> Herald.dayPassed());
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			WHEREABOUTS.remove(handler.player.getUUID());
			Borders.forget(handler.player.getUUID());
		});
		ServerTickEvents.END_SERVER_TICK.register(ModEvents::tick);
		Milestones.register();
	}

	private static void tick(MinecraftServer server) {
		int tick = server.getTickCount();

		if (tick % 20 == 0) {
			Simulation.tick(server);
			Construction.tick(server);
			Diplomacy.tick(server);
			Posts.tick(server.overworld());
			server.getPlayerList().getPlayers().forEach(player -> trackArrival(server, player));
			KingdomsState.get(server).takeNews().forEach(entry -> KingdomsEvents.CHRONICLED.invoker().onChronicled(server, entry.event(), entry.args()));
			Herald.tick(server);
			Milestones.tick(server);
		}

		if (tick % 40 == 7) {
			Garrison.tick(server.overworld());
		}

		if (tick % Field.PACE == 1) {
			Field.tick(server.overworld());
			Campaign.tick(server.overworld());
			Caravans.tick(server.overworld());
		}

		if (tick % 10 == 4) {
			Borders.shine(server.overworld());
		}

		if (tick % 40 == 27) {
			Roadworks.tick(server.overworld());
		}

		if (tick % 12 == 3) {
			Gates.tick(server.overworld());
		}
	}

	private static void trackArrival(MinecraftServer server, ServerPlayer player) {
		KingdomsState state = KingdomsState.get(server);
		Settlement settlement = player.level().dimension() == Level.OVERWORLD ? state.settlementAt(player.blockPosition()) : null;
		int now = settlement == null ? NOWHERE : settlement.id;
		Integer before = WHEREABOUTS.put(player.getUUID(), now);
		Borders.track(server, player, settlement != null);

		if (settlement != null && (before == null || before != now)) {
			Realm realm = state.realmOf(settlement);
			KingdomsNetwork.announceArrival(player, realm, settlement);
			Milestones.award(player, "arrival");

			if (state.isOccupied(settlement)) {
				player.sendOverlayMessage(Component.translatable("message.kingdoms.war.held", settlement.name, state.holder(settlement).name));
			}

			if (realm.awaitingCultureChoice && realm.isRuledBy(player.getUUID())) {
				KingdomsNetwork.askCulture(player, realm);
			}
		}
	}
}
