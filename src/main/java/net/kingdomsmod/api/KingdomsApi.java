package net.kingdomsmod.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Ruler;
import net.kingdomsmod.realm.Settlement;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;

/**
 * What other mods can ask about the realms, on the server thread. Answers are copies of how things are
 * at that moment: they can be kept, and changing them changes nothing.
 *
 * <p>Everything in this package stays as it is from one version to the next. The rest of the mod does not.
 */
public final class KingdomsApi {
	/**
	 * @param culture identifier without a namespace for those of the mod, such as {@code royal} or {@code example:volcanic}
	 * @param ruler   his name, if the throne is not empty
	 * @param player  who he is, if a player
	 * @param capital identifier of a {@link TownInfo}
	 */
	public record RealmInfo(int id, String name, String culture, Optional<String> ruler, Optional<UUID> player, double treasury, double legitimacy, int capital) {
	}

	/** @param level from 0, a hamlet, to 4, a superpower's city */
	public record TownInfo(int id, String name, int level, String culture, int realm, BlockPos center, int population, double satisfaction) {
	}

	private KingdomsApi() {
	}

	static RealmInfo info(Realm realm) {
		Optional<Ruler> ruler = Optional.ofNullable(realm.ruler);
		return new RealmInfo(realm.id, realm.name, realm.culture.id(), ruler.map(Ruler::fullName), ruler.flatMap(Ruler::player), realm.treasury, realm.legitimacy, realm.capitalId);
	}

	static TownInfo info(Settlement town) {
		return new TownInfo(town.id, town.name, town.level.index(), town.culture.id(), town.realmId, town.site.center(), town.population, town.satisfaction);
	}

	/** Realms somebody has come near to. The others are not on the books yet. */
	public static List<RealmInfo> realms(MinecraftServer server) {
		return KingdomsState.get(server).realms().stream().map(KingdomsApi::info).toList();
	}

	public static List<TownInfo> towns(MinecraftServer server) {
		return KingdomsState.get(server).settlements().stream().map(KingdomsApi::info).toList();
	}

	public static Optional<RealmInfo> realm(MinecraftServer server, int id) {
		return Optional.ofNullable(KingdomsState.get(server).realm(id)).map(KingdomsApi::info);
	}

	public static Optional<TownInfo> town(MinecraftServer server, int id) {
		return Optional.ofNullable(KingdomsState.get(server).settlement(id)).map(KingdomsApi::info);
	}

	/** The town a place of the overworld belongs to. */
	public static Optional<TownInfo> townAt(MinecraftServer server, BlockPos pos) {
		return Optional.ofNullable(KingdomsState.get(server).settlementAt(pos)).map(KingdomsApi::info);
	}

	public static Optional<RealmInfo> realmOf(MinecraftServer server, UUID player) {
		return Optional.ofNullable(KingdomsState.get(server).realmRuledBy(player)).map(KingdomsApi::info);
	}

	public static boolean areAtWar(MinecraftServer server, int realm, int other) {
		return KingdomsState.get(server).wars().areAtWar(realm, other);
	}
}
