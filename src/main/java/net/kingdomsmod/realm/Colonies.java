package net.kingdomsmod.realm;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import net.kingdomsmod.land.Outpost;
import net.kingdomsmod.rule.Aim;
import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.SettlementLevel;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.Scholars;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** New settlements (GDD ch. 17): an outpost where families move in becomes a village of its own. */
public final class Colonies {
	public static final int COINS = 90;
	public static final int WOOD = 120;
	public static final int STONE = 60;
	public static final int FOOD = 60;
	public static final int PEOPLE = 8;
	/** People who have to stay behind. */
	private static final int STAY = 14;
	private static final double RESERVE = 60;
	/** Half the length of a side of what counts as the middle of the place. */
	private static final int CORE = 9;
	/** Added to the chunk that tells villages apart. No real one is that far out. */
	private static final int ELSEWHERE = 4_000_000;

	/** The order is sent to clients. */
	public enum Hurdle {
		NONE,
		/** The outpost is not finished, or nobody has paid its people. */
		UNREADY,
		/** A small village does not found others. */
		LEVEL,
		/** Nobody settles on a battlefield. */
		WAR,
		PEOPLE,
		COINS,
		MATERIALS;

		public String translationKey() {
			return "gui.kingdoms.colony.hurdle." + name().toLowerCase(Locale.ROOT);
		}
	}

	private Colonies() {
	}

	public static Hurdle hurdle(KingdomsState state, Outpost post) {
		Settlement town = state.settlement(post.town);

		if (town == null || !post.isReady() || post.unpaid) {
			return Hurdle.UNREADY;
		}

		Realm realm = state.realmOf(town);
		return town.level.index() < 1 ? Hurdle.LEVEL
				: state.wars().isAtWar(realm.id) || state.isOccupied(town) ? Hurdle.WAR
				: town.population < PEOPLE + STAY ? Hurdle.PEOPLE
				: realm.treasury < COINS ? Hurdle.COINS
				: has(town, Resource.WOOD, WOOD) && has(town, Resource.STONE, STONE) && has(town, Resource.FOOD, FOOD) ? Hurdle.NONE : Hurdle.MATERIALS;
	}

	private static boolean has(Settlement town, Resource resource, double amount) {
		return town.stock.getOrDefault(resource, 0.0) >= amount;
	}

	/** Families leave for the outpost with everything they need. The sovereign has said yes. */
	public static Optional<Settlement> found(MinecraftServer server, KingdomsState state, Outpost post) {
		if (hurdle(state, post) != Hurdle.NONE) {
			return Optional.empty();
		}

		Settlement mother = state.settlement(post.town);
		Realm realm = state.realmOf(mother);
		realm.treasury -= COINS;
		mother.population -= PEOPLE;
		mother.stock.merge(Resource.WOOD, (double) -WOOD, Double::sum);
		mother.stock.merge(Resource.STONE, (double) -STONE, Double::sum);
		mother.stock.merge(Resource.FOOD, (double) -FOOD, Double::sum);

		BlockPos center = center(server.overworld(), post);
		BoundingBox area = new BoundingBox(center.getX() - CORE, -64, center.getZ() - CORE, center.getX() + CORE, 320, center.getZ() + CORE);
		Site site = new Site(center, area, Optional.empty(), List.of(), List.of(), List.of());
		Settlement town = new Settlement(state.takeId(), ChunkPos.pack((center.getX() >> 4) + ELSEWHERE, center.getZ() >> 4), post.name, SettlementLevel.byIndex(0), mother.culture, realm.heraldry, site, realm.id);
		town.population = PEOPLE;
		town.satisfaction = 70;
		town.stock.put(Resource.FOOD, (double) FOOD);

		// The first houses go up as soon as somebody is there to see them.
		for (String type : List.of("kingdoms:house", "kingdoms:farm", "kingdoms:house")) {
			if (Construction.catalogue().containsKey(type)) {
				town.works.found(type);
			}
		}

		state.add(town, realm);
		state.lands().abandon(post);
		Chronicle.proclaim(server, List.of(realm), "town_founded", town.name, mother.name, realm.name);
		Scholars.refresh(state);
		return Optional.of(town);
	}

	private static BlockPos center(ServerLevel level, Outpost post) {
		if (post.plot != null) {
			return Posts.entrance(level, post);
		}

		// Nobody has ever been there, but the land itself knows how high it is.
		int y = level.getChunkSource().getGenerator().getBaseHeight(post.x, post.z, Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
		return new BlockPos(post.x, y, post.z);
	}

	/** Villager kings with big plans do it too, when their barns are full. */
	public static void passDay(MinecraftServer server, KingdomsState state) {
		for (Outpost post : List.copyOf(state.lands().outposts())) {
			Settlement town = state.settlement(post.town);
			Realm realm = town == null ? null : state.realmOf(town);

			if (realm == null || !realm.hasVillagerRuler() || realm.treasury < COINS + RESERVE) {
				continue;
			}

			int towns = state.settlementsOf(realm).size();
			Settlement capital = state.settlement(realm.capitalId);

			// The world is to have wilderness left in a year from now.
			if (capital == null || towns > capital.level.index() + 1) {
				continue;
			}

			boolean eager = realm.personality == Personality.EXPANSIONIST || realm.personality == Personality.AMBITIOUS || state.lands().affairs(realm.id).aim() == Aim.EXPAND;

			if (ThreadLocalRandom.current().nextDouble() < (eager ? 0.04 : 0.01) / towns) {
				found(server, state, post);
			}
		}
	}
}
