package net.kingdomsmod.api;

import java.util.List;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.kingdomsmod.api.KingdomsApi.RealmInfo;
import net.kingdomsmod.api.KingdomsApi.TownInfo;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.minecraft.server.MinecraftServer;

/** What other mods can listen to, on the server thread. */
public final class KingdomsEvents {
	@FunctionalInterface
	public interface DayPassed {
		void onDayPassed(MinecraftServer server, int day);
	}

	@FunctionalInterface
	public interface Chronicled {
		/**
		 * @param kind what it was, the end of a language key that starts with {@code chronicle.kingdoms.}
		 * @param args who and where, in the order of the text
		 */
		void onChronicled(MinecraftServer server, String kind, List<String> args);
	}

	@FunctionalInterface
	public interface BuildingFinished {
		/** @param building identifier of its file, such as {@code kingdoms:forge} */
		void onBuildingFinished(MinecraftServer server, RealmInfo realm, TownInfo town, String building, int level);
	}

	/** After every realm has had its day: wages, harvests, decisions. */
	public static final Event<DayPassed> DAY_PASSED = EventFactory.createArrayBacked(DayPassed.class, listeners -> (server, day) -> {
		for (DayPassed listener : listeners) {
			listener.onDayPassed(server, day);
		}
	});

	/** Whatever is worth writing down: wars, peace, coronations, deaths, conquests, discoveries, wonders. Told within a second. */
	public static final Event<Chronicled> CHRONICLED = EventFactory.createArrayBacked(Chronicled.class, listeners -> (server, kind, args) -> {
		for (Chronicled listener : listeners) {
			listener.onChronicled(server, kind, args);
		}
	});

	/** A new building, or one that has been improved. */
	public static final Event<BuildingFinished> BUILDING_FINISHED = EventFactory.createArrayBacked(BuildingFinished.class, listeners -> (server, realm, town, building, level) -> {
		for (BuildingFinished listener : listeners) {
			listener.onBuildingFinished(server, realm, town, building, level);
		}
	});

	private KingdomsEvents() {
	}

	/** For the mod itself. */
	public static void finished(MinecraftServer server, Realm realm, Settlement town, String building, int level) {
		BUILDING_FINISHED.invoker().onBuildingFinished(server, KingdomsApi.info(realm), KingdomsApi.info(town), building, level);
	}
}
