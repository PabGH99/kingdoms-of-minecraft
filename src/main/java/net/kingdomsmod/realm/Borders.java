package net.kingdomsmod.realm;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.kingdomsmod.land.Land;
import net.kingdomsmod.work.Lands;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

/** Lets players notice borders: a word when they cross one and, for those who ask, a line of lights along it. */
public final class Borders {
	private static final int NOBODY = 0;
	private static final int CONTESTED = -1;
	private static final int REACH = 40;
	private static final int STEP = 2;
	private static final int CONTESTED_COLOR = 0xFFF2F2F2;

	/** Realm on whose land each player was last seen. */
	private static final Map<UUID, Integer> WHEREABOUTS = new HashMap<>();
	/** Players who want to see the borders. */
	private static final Set<UUID> WATCHERS = new HashSet<>();

	private Borders() {
	}

	public static void reset() {
		WHEREABOUTS.clear();
		WATCHERS.clear();
	}

	public static void forget(UUID player) {
		WHEREABOUTS.remove(player);
		WATCHERS.remove(player);
	}

	/** @return whether he sees them from now on */
	public static boolean toggle(ServerPlayer player) {
		return !WATCHERS.remove(player.getUUID()) && WATCHERS.add(player.getUUID());
	}

	private static int owner(Land.@Nullable Claim claim) {
		return claim == null ? NOBODY : claim.contested() ? CONTESTED : claim.realm();
	}

	/** "Land of X, province of Y", or whose quarrel it is. */
	public static Component describe(KingdomsState state, Land.@Nullable Claim claim) {
		if (claim == null || state.realm(claim.realm()) == null) {
			return Component.translatable("message.kingdoms.land.nobody");
		}

		Realm realm = state.realm(claim.realm());
		Realm rival = state.realm(claim.rival());

		if (claim.contested() && rival != null) {
			return Component.translatable("message.kingdoms.land.contested", realm.name, rival.name);
		}

		Settlement town = state.settlement(claim.town());
		return town == null || town.name.equals(realm.name) ? Component.translatable("message.kingdoms.land.realm", realm.name) : Component.translatable("message.kingdoms.land.province", realm.name, town.name);
	}

	/** Once a second for every player. */
	public static void track(MinecraftServer server, ServerPlayer player, boolean inTown) {
		if (player.level().dimension() != Level.OVERWORLD) {
			WHEREABOUTS.remove(player.getUUID());
			return;
		}

		KingdomsState state = KingdomsState.get(server);

		if (state.settlements().isEmpty()) {
			return;
		}

		Land.Claim claim = Lands.at(state, player.getX(), player.getZ());
		int now = owner(claim);
		Integer before = WHEREABOUTS.put(player.getUUID(), now);

		// In town there is a banner for it already.
		if (before != null && before != now && !inTown) {
			Realm own = state.realmRuledBy(player.getUUID());
			ChatFormatting color = now == NOBODY ? ChatFormatting.GRAY : now == CONTESTED ? ChatFormatting.GOLD : own == null || own.id == now ? ChatFormatting.GREEN : ChatFormatting.YELLOW;
			player.sendOverlayMessage(describe(state, claim).copy().withStyle(color));
		}
	}

	/** Twice a second. */
	public static void shine(ServerLevel level) {
		if (WATCHERS.isEmpty()) {
			return;
		}

		KingdomsState state = KingdomsState.get(level.getServer());
		Land land = Lands.of(state);

		for (ServerPlayer player : level.players()) {
			if (WATCHERS.contains(player.getUUID())) {
				shine(level, state, land, player);
			}
		}
	}

	private static void shine(ServerLevel level, KingdomsState state, Land land, ServerPlayer player) {
		int originX = Math.floorDiv(player.getBlockX(), STEP) - REACH / STEP;
		int originZ = Math.floorDiv(player.getBlockZ(), STEP) - REACH / STEP;
		int size = 2 * REACH / STEP;
		int[] owners = new int[(size + 1) * (size + 1)];

		for (int x = 0; x <= size; x++) {
			for (int z = 0; z <= size; z++) {
				owners[x * (size + 1) + z] = owner(land.at((originX + x) * STEP + 1.0, (originZ + z) * STEP + 1.0));
			}
		}

		for (int x = 0; x < size; x++) {
			for (int z = 0; z < size; z++) {
				int here = owners[x * (size + 1) + z];
				int east = owners[(x + 1) * (size + 1) + z];
				int south = owners[x * (size + 1) + z + 1];

				if (here == east && here == south) {
					continue;
				}

				int other = here != east ? east : south;
				int owner = here == NOBODY ? other : here;
				Realm realm = state.realm(owner);
				int color = realm == null ? CONTESTED_COLOR : realm.color();
				double px = (originX + x + 1) * STEP;
				double pz = (originZ + z + 1) * STEP;
				int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) px, (int) pz);

				if (Math.abs(y - player.getY()) < 40) {
					// He has asked for them: they show even to those who keep particles to a minimum.
					level.sendParticles(player, new DustParticleOptions(color & 0xFFFFFF, 1.8F), true, true, px, y + 0.9, pz, 3, 0.05, 0.5, 0.05, 0);
				}
			}
		}
	}
}
