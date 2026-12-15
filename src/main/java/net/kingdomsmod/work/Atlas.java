package net.kingdomsmod.work;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.kingdomsmod.army.Walls;
import net.kingdomsmod.build.Building;
import net.kingdomsmod.land.Land;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.travel.Route;
import net.kingdomsmod.travel.Route.Point;
import net.kingdomsmod.travel.Router;
import net.kingdomsmod.travel.Terrain;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import org.jspecify.annotations.Nullable;

/**
 * The map travellers go by. Like {@link Countryside} it asks the biome source and never a chunk, so
 * planning a journey generates nothing.
 */
public final class Atlas {
	private static final int COAST = 128;
	/** Sea has to be this common around a town for a harbour to make sense. */
	private static final int COAST_SAMPLES = 4;
	/** A ship is quicker than a string of llamas, so a detour by sea may pay. */
	private static final double SEA_SPEED = 1.6;

	private static @Nullable ServerLevel level;
	private static final Map<Long, Terrain> CELLS = new HashMap<>();
	private static final Map<Integer, Boolean> COASTAL = new HashMap<>();

	private Atlas() {
	}

	public static void open(MinecraftServer server) {
		close();
		level = server.overworld();
	}

	public static void close() {
		level = null;
		CELLS.clear();
		COASTAL.clear();
	}

	private static Terrain survey(int x, int z) {
		if (level == null) {
			return Terrain.LAND;
		}

		Holder<Biome> biome = level.getChunkSource().getGenerator().getBiomeSource()
				.getNoiseBiome(x >> 2, level.getSeaLevel() + 4 >> 2, z >> 2, level.getChunkSource().randomState().sampler());
		return biome.is(BiomeTags.IS_OCEAN) ? Terrain.SEA : biome.is(BiomeTags.IS_RIVER) ? Terrain.RIVER : biome.is(BiomeTags.IS_MOUNTAIN) ? Terrain.ROUGH : Terrain.LAND;
	}

	public static boolean isSea(BlockPos pos) {
		return survey(pos.getX(), pos.getZ()) == Terrain.SEA;
	}

	public static Terrain terrain(int cellX, int cellZ) {
		return CELLS.computeIfAbsent((long) cellX << 32 | cellZ & 0xFFFFFFFFL, key -> survey(cellX * Router.CELL + Router.CELL / 2, cellZ * Router.CELL + Router.CELL / 2));
	}

	/** Whether a town is close enough to the sea for a harbour. */
	public static boolean isCoastal(Settlement settlement) {
		return level != null && COASTAL.computeIfAbsent(settlement.id, id -> isCoastal(settlement.site.center()));
	}

	public static boolean isCoastal(BlockPos center) {
		int found = 0;

		for (int dx = -COAST; dx <= COAST; dx += 32) {
			for (int dz = -COAST; dz <= COAST; dz += 32) {
				found += survey(center.getX() + dx, center.getZ() + dz) == Terrain.SEA ? 1 : 0;
			}
		}

		return found >= COAST_SAMPLES;
	}

	public static Point square(Settlement settlement) {
		return new Point(settlement.site.center().getX() + 0.5, settlement.site.center().getZ() + 0.5);
	}

	private static Router.Chart chart(KingdomsState state, Realm traveller, @Nullable Settlement from, @Nullable Settlement to) {
		Set<Integer> closed = new HashSet<>();
		Land land = Lands.of(state);

		for (Settlement settlement : state.settlements()) {
			boolean open = from == null && to == null ? Diplomacy.mayCross(state, traveller, settlement) : Diplomacy.mayEnter(state, traveller, settlement);

			if (settlement != from && settlement != to && !open) {
				closed.add(settlement.id);
			}
		}

		return new Router.Chart() {
			@Override
			public Terrain at(int cellX, int cellZ) {
				return terrain(cellX, cellZ);
			}

			@Override
			public boolean isUnwelcome(int cellX, int cellZ) {
				// What is contested is nobody's to close.
				Land.Claim claim = closed.isEmpty() ? null : land.at(cellX * Router.CELL + Router.CELL / 2.0, cellZ * Router.CELL + Router.CELL / 2.0);
				return claim != null && !claim.contested() && closed.contains(claim.town());
			}
		};
	}

	/** The way for a company, which can cross the sea if it must. */
	public static Route march(KingdomsState state, Realm realm, Point from, Point to) {
		return Router.find(chart(state, realm, null, null), from, to, Router.Way.MARCH).orElseGet(() -> new Route(List.of(from, to), false));
	}

	/** The way goods go from one town to another: by road, or by ship between two harbours if that is quicker. */
	public static Optional<Route> trade(KingdomsState state, Realm realm, Settlement from, Settlement to) {
		Router.Chart chart = chart(state, realm, from, to);
		Optional<Route> road = road(state, realm, from, to);

		if (Construction.effects(from).harbour() == 0 || Construction.effects(to).harbour() == 0) {
			return road;
		}

		Optional<Route> sea = Router.find(chart, square(from), square(to), Router.Way.SAIL).map(route -> fromPiers(route, from, to));
		return sea.isPresent() && (road.isEmpty() || sea.get().length() / SEA_SPEED < road.get().length()) ? sea : road;
	}

	/** The way a road between two towns would take. */
	public static Optional<Route> road(KingdomsState state, Realm realm, Settlement from, Settlement to) {
		return Router.find(chart(state, realm, from, to), square(from), square(to), Router.Way.ROAD).map(route -> throughGates(route, from, to));
	}

	/** Walled towns are left and entered where there is a gate. */
	private static Route throughGates(Route route, Settlement from, Settlement to) {
		List<Point> points = new ArrayList<>(route.points());
		points.addAll(1, out(from, points.get(1)));
		points.addAll(points.size() - 1, out(to, points.get(points.size() - 2)).reversed());
		return new Route(points, false);
	}

	private static List<Point> out(Settlement town, Point toward) {
		Walls walls = town.site.walls();
		List<Point> way = new ArrayList<>();
		double x = square(town).x();
		double z = square(town).z();

		for (int i = 0; i < 8; i++) {
			Walls.Point next = walls.next(x, z, toward.x(), toward.z());

			if (next.x() == toward.x() && next.z() == toward.z()) {
				break;
			}

			x = next.x();
			z = next.z();
			way.add(new Point(x, z));
		}

		return way;
	}

	private static Route fromPiers(Route route, Settlement from, Settlement to) {
		List<Point> points = new ArrayList<>(route.points());
		pier(from).ifPresent(points::addFirst);
		pier(to).ifPresent(points::addLast);
		return new Route(points, true);
	}

	/** The water at the end of the pier, where ships moor, once the harbour has been built in the world. */
	private static Optional<Point> pier(Settlement town) {
		for (Building building : town.works.buildings()) {
			if (building.plot != null && Construction.catalogue().containsKey(building.type) && Construction.catalogue().get(building.type).coastal() && level != null) {
				BuildingType type = Construction.type(level.getServer(), building.type);

				if (type != null) {
					Direction out = Direction.from2DDataValue(building.plot.facing());
					boolean alongZ = out.getAxis() == Direction.Axis.Z;
					double sizeX = alongZ ? type.look().width() : type.look().depth();
					double sizeZ = alongZ ? type.look().depth() : type.look().width();
					return Optional.of(new Point(building.plot.x() + sizeX / 2 + out.getStepX() * (sizeX / 2 + 5), building.plot.z() + sizeZ / 2 + out.getStepZ() * (sizeZ / 2 + 5)));
				}
			}
		}

		return Optional.empty();
	}
}
