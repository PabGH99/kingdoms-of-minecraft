package net.kingdomsmod.net;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Tells rulers every morning, and when they come back, how their realm is doing. */
public final class Herald {
	/** Treasuries as they were this morning, by realm. */
	private static final Map<Integer, Double> MORNING = new HashMap<>();
	/** Rulers who have just arrived and the tick they are to be told at. */
	private static final Map<UUID, Integer> ARRIVING = new HashMap<>();
	private static final int PATIENCE = 100;
	private static boolean dawn;

	private Herald() {
	}

	/** Several days can pass at once: the news are told once. */
	public static void dayPassed() {
		dawn = true;
	}

	public static void welcome(ServerPlayer player) {
		ARRIVING.put(player.getUUID(), player.level().getServer().getTickCount() + PATIENCE);
	}

	public static void clear() {
		MORNING.clear();
		ARRIVING.clear();
		dawn = false;
	}

	public static void tick(MinecraftServer server) {
		KingdomsState state = KingdomsState.get(server);
		Set<UUID> told = new HashSet<>();

		if (dawn) {
			dawn = false;

			for (Realm realm : List.copyOf(state.realms())) {
				if (realm.ruler != null && realm.ruler.isPlayer()) {
					ServerPlayer player = server.getPlayerList().getPlayer(realm.ruler.player().orElseThrow());

					if (player != null) {
						tell(player, realm, false);
						told.add(player.getUUID());
					}

					MORNING.put(realm.id, realm.treasury);
				}
			}
		}

		ARRIVING.entrySet().removeIf(entry -> {
			if (entry.getValue() > server.getTickCount()) {
				return false;
			}

			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			Realm realm = state.realmRuledBy(entry.getKey());

			if (player != null && realm != null && !told.contains(entry.getKey())) {
				tell(player, realm, true);
				MORNING.putIfAbsent(realm.id, realm.treasury);
			}

			return true;
		});
	}

	private static void tell(ServerPlayer player, Realm realm, boolean returning) {
		if (ServerPlayNetworking.canSend(player, Payloads.DayNews.TYPE)) {
			Views.Register books = Views.register(player, realm, 0, 0, 0, Optional.empty());
			List<Notice> notices = Notice.of(books);
			Double before = MORNING.get(realm.id);
			ServerPlayNetworking.send(player, new Payloads.DayNews(books.day(), realm.treasury, before == null ? Optional.empty() : Optional.of(realm.treasury - before), books.realm().population(),
					books.realm().soldiers(), notices.size(), notices.stream().findFirst().map(Notice::text), !notices.isEmpty() && notices.getFirst().urgent(), returning));
		}
	}
}
