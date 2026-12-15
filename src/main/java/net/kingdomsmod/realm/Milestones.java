package net.kingdomsmod.realm;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.api.KingdomsEvents;
import net.kingdomsmod.work.Courts;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Advancements of a ruler. They double as a guide for who has just started, so each says how it is done. What lasts is
 * looked at from time to time, and so are realms from before there were milestones; what passes is caught as it happens.
 */
public final class Milestones {
	private static final int PACE = 100;
	private static final int TOWNS_OF_AN_EMPIRE = 4;
	private static final double RICH = 2000;
	private static final double BELOVED = 85;

	/** Chronicle entries that are a success for the realm named in one of their arguments. */
	private static final Map<String, Integer> DEEDS = Map.of("discovery", 0, "town_taken", 1, "wonder_built", 0);
	private static final Map<String, String> NAMES = Map.of("discovery", "discovery", "town_taken", "victory", "wonder_built", "wonder");
	/** The same for entries that name two realms, both of them pleased. */
	private static final Map<String, String> SHARED = Map.of("contract", "trade", "wedding", "wedding", "wedding_noble", "wedding", "treaty.alliance", "alliance", "treaty.union", "alliance");

	private Milestones() {
	}

	public static void register() {
		KingdomsEvents.CHRONICLED.register(Milestones::chronicled);
		KingdomsEvents.BUILDING_FINISHED.register((server, realm, town, building, level) -> {
			Realm owner = KingdomsState.get(server).realm(realm.id());

			if (owner != null) {
				award(server, owner, "building");
			}
		});
	}

	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % PACE == 0) {
			KingdomsState state = KingdomsState.get(server);

			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				Realm realm = state.realmRuledBy(player.getUUID());

				if (realm != null) {
					look(player, state, realm);
				}
			}
		}
	}

	private static void look(ServerPlayer player, KingdomsState state, Realm realm) {
		List<Settlement> towns = state.settlementsOf(realm);
		award(player, "arrival");
		award(player, "crown");
		award(player, "expedition", towns.stream().anyMatch(town -> !town.workforce.parties().isEmpty()));
		award(player, "company", towns.stream().anyMatch(town -> !town.army.squads().isEmpty()));
		award(player, "treaty", !state.diplomacy().pactsOf(realm.id).isEmpty());
		award(player, "outpost", towns.stream().anyMatch(town -> !state.lands().outpostsOf(town.id).isEmpty()));
		award(player, "second_town", towns.size() >= 2);
		award(player, "empire", towns.size() >= TOWNS_OF_AN_EMPIRE);
		award(player, "rich", realm.treasury >= RICH);
		award(player, "beloved", towns.size() >= 2 && towns.stream().allMatch(town -> town.satisfaction >= BELOVED));
		award(player, "heir", Courts.heir(state, realm).isPresent());
	}

	private static void chronicled(MinecraftServer server, String kind, List<String> args) {
		KingdomsState state = KingdomsState.get(server);
		Integer place = DEEDS.get(kind);
		String shared = SHARED.get(kind);

		if (place == null && shared == null) {
			return;
		}

		for (Realm realm : List.copyOf(state.realms())) {
			if (place != null && place < args.size() && args.get(place).equals(realm.name)) {
				award(server, realm, NAMES.get(kind));
			} else if (shared != null && args.contains(realm.name)) {
				award(server, realm, shared);
			}
		}
	}

	private static void award(MinecraftServer server, Realm realm, String name) {
		UUID ruler = realm.ruler != null && realm.ruler.isPlayer() ? realm.ruler.player().orElse(null) : null;
		ServerPlayer player = ruler == null ? null : server.getPlayerList().getPlayer(ruler);

		if (player != null) {
			award(player, name);
		}
	}

	private static void award(ServerPlayer player, String name, boolean earned) {
		if (earned) {
			award(player, name);
		}
	}

	public static void award(ServerPlayer player, String name) {
		AdvancementHolder milestone = player.level().getServer().getAdvancements().get(Kingdoms.id("reign/" + name));

		if (milestone != null && !player.getAdvancements().getOrStartProgress(milestone).isDone()) {
			player.getAdvancements().award(milestone, "done");
		}
	}
}
