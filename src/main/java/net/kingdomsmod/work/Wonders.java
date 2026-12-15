package net.kingdomsmod.work;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import net.kingdomsmod.build.Blueprint;
import net.kingdomsmod.build.Obstacle;
import net.kingdomsmod.build.Project;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/** The great works of the age, one of each in the whole world (GDD ch. 20). Whoever finishes first has it. */
public final class Wonders {
	private static final double DREAM = 0.05;
	/** Coins a villager king keeps when he begins one. */
	private static final double RESERVE = 80;
	private static final double FAME = 8;
	private static final double MAJESTY = 12;
	private static final double PRIDE = 6;
	private static final double ADMIRATION = 4;

	private Wonders() {
	}

	/** The town a wonder stands in, or null. */
	public static @Nullable Settlement home(KingdomsState state, String type) {
		return state.settlements().stream().filter(town -> town.works.buildings().stream().anyMatch(building -> building.type.equals(type))).findFirst().orElse(null);
	}

	/** Towns where somebody is working on it. */
	public static List<Settlement> sites(KingdomsState state, String type) {
		return state.settlements().stream().filter(town -> site(town, type) != null).toList();
	}

	public static @Nullable Project site(Settlement town, String type) {
		return town.works.projects().stream().filter(project -> project.type.equals(type)).findFirst().orElse(null);
	}

	private static boolean isWonder(String type) {
		Blueprint blueprint = Construction.catalogue().get(type);
		return blueprint != null && blueprint.wonder();
	}

	/** What keeps a realm from a wonder besides the usual. */
	static Obstacle obstacle(KingdomsState state, Realm realm, String type) {
		return home(state, type) != null ? Obstacle.TAKEN
				: state.settlementsOf(realm).stream().anyMatch(town -> town.works.projects().stream().anyMatch(project -> isWonder(project.type))) ? Obstacle.WONDER
				: Construction.catalogue().get(type).triumph() && state.progress().victories(realm.id) == 0 ? Obstacle.TRIUMPH : Obstacle.NONE;
	}

	static void begun(MinecraftServer server, Realm realm, Settlement town, String type) {
		if (isWonder(type)) {
			Chronicle.proclaim(server, "wonder_begun", realm.name, BuildingType.word(type), town.name);
		}
	}

	/** Everybody has heard of it by tomorrow, and nobody else needs to bother any more. */
	static void finished(MinecraftServer server, KingdomsState state, Realm realm, Settlement town, String type) {
		if (!isWonder(type)) {
			return;
		}

		Chronicle.proclaim(server, "wonder_built", realm.name, BuildingType.word(type), town.name);
		realm.legitimacy = Math.min(100, realm.legitimacy + MAJESTY);
		state.settlementsOf(realm).forEach(each -> each.satisfaction = Math.min(100, each.satisfaction + PRIDE));
		state.diplomacy().honour(realm.id, FAME);
		Diplomacy.neighbours(state, realm).forEach(other -> state.diplomacy().sway(realm.id, other.id, ADMIRATION));

		for (Settlement site : sites(state, type)) {
			Realm loser = state.realmOf(site);
			Construction.cancel(loser, site, site(site, type));
			Chronicle.tell(server, loser, Component.translatable("message.kingdoms.wonder.late", BuildingType.name(type), town.name, site.name));
		}

		Scholars.refresh(state);
		state.setDirty();
	}

	public static void passDay(MinecraftServer server, KingdomsState state) {
		ThreadLocalRandom random = ThreadLocalRandom.current();

		for (Realm realm : List.copyOf(state.realms())) {
			if (!realm.hasVillagerRuler() || state.wars().isAtWar(realm.id) || random.nextDouble() >= DREAM * vanity(realm)) {
				continue;
			}

			List<String> dreams = new ArrayList<>(Construction.catalogue().keySet().stream().filter(Wonders::isWonder).toList());
			Collections.shuffle(dreams, random);
			begin(server, state, realm, dreams);
		}
	}

	private static void begin(MinecraftServer server, KingdomsState state, Realm realm, List<String> dreams) {
		List<Settlement> towns = state.settlementsOf(realm).stream().filter(town -> !state.isOccupied(town) && town.works.projects().isEmpty())
				.sorted(Comparator.comparingInt((Settlement town) -> -town.level.index())).toList();

		for (Settlement town : towns) {
			Map<String, Blueprint> catalogue = Construction.catalogue(town);

			for (String dream : dreams) {
				if (realm.treasury >= RESERVE + catalogue.get(dream).bill(1, town.works.focus()).coins() && Construction.authorise(server, realm, town, dream, 0)) {
					return;
				}
			}
		}
	}

	private static double vanity(Realm realm) {
		return switch (realm.personality) {
			case AMBITIOUS -> 2.5;
			case MERCANTILE, PEACEFUL, EXPANSIONIST -> 1.2;
			default -> 0.8;
		};
	}
}
