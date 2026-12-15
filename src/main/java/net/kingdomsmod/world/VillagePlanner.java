package net.kingdomsmod.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.SettlementLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/** Decides where the castle, towers, ramparts, gates and roads go around an already laid out village. */
final class VillagePlanner {
	/** Pieces further than this from the start chunk would be cut off by the structure reference range. */
	private static final int REACH = 112;
	private static final int MAX_RAISE = 6;

	private final Structure.GenerationContext context;
	private final SettlementLevel level;
	private final Culture culture;
	private final Heraldry heraldry;
	private final BlockPos center;
	private final StructurePiece square;
	private final List<StructurePiece> village;
	private final List<StructurePiece> added = new ArrayList<>();

	VillagePlanner(Structure.GenerationContext context, SettlementLevel level, Culture culture, Heraldry heraldry, List<StructurePiece> village) {
		this.context = context;
		this.level = level;
		this.culture = culture;
		this.heraldry = heraldry;
		this.village = new ArrayList<>(village);
		this.square = village.getFirst();
		this.center = square.getBoundingBox().getCenter();
	}

	/** Returns the village's own pieces, minus any the castle displaced, followed by the new ones. */
	List<StructurePiece> plan() {
		CastlePiece castle = placeCastle();
		displace(castle.getBoundingBox(), 1);
		added.add(castle);

		BoundingBox bounds = castle.getBoundingBox();

		for (StructurePiece piece : village) {
			bounds = BoundingBox.encapsulating(bounds, piece.getBoundingBox());
		}

		if (level.walled()) {
			ramparts(clampToReach(bounds.inflatedBy(5)), castle.getBoundingBox());
		} else if (level.towers() == 1) {
			loneTower(castle);
		} else if (level.towers() > 1) {
			cornerTowers(clampToReach(bounds.inflatedBy(4)));
		}

		castleRoad(castle);
		adorn(castle);

		List<StructurePiece> result = new ArrayList<>(village);
		result.addAll(added);
		return result;
	}

	private int height(int x, int z) {
		return context.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
	}

	private BoundingBox clampToReach(BoundingBox box) {
		int cx = context.chunkPos().getMiddleBlockX();
		int cz = context.chunkPos().getMiddleBlockZ();
		return new BoundingBox(Math.max(box.minX(), cx - REACH), box.minY(), Math.max(box.minZ(), cz - REACH),
				Math.min(box.maxX(), cx + REACH), box.maxY(), Math.min(box.maxZ(), cz + REACH));
	}

	private static boolean overlaps(BoundingBox a, BoundingBox b, int margin) {
		return a.intersects(b.minX() - margin, b.minZ() - margin, b.maxX() + margin, b.maxZ() + margin);
	}

	private void displace(BoundingBox footprint, int margin) {
		village.removeIf(piece -> piece != square && overlaps(piece.getBoundingBox(), footprint, margin));
	}

	// --- castle ---------------------------------------------------------------------------------

	private record Site(int minX, int minZ, Direction orientation, double cost) {
	}

	private CastlePiece placeCastle() {
		int width = CastlePiece.width(level, culture);
		int depth = CastlePiece.depth(level, culture);
		List<Site> sites = new ArrayList<>();

		for (Direction direction : Direction.Plane.HORIZONTAL) {
			boolean alongZ = direction.getAxis() == Direction.Axis.Z;
			int sizeX = alongZ ? width : depth;
			int sizeZ = alongZ ? depth : width;

			for (int distance = 14; distance <= 70; distance += 4) {
				for (int lateral = -28; lateral <= 28; lateral += 7) {
					// The entrance faces back toward the town centre.
					int doorX = center.getX() + direction.getStepX() * distance + (alongZ ? lateral : 0);
					int doorZ = center.getZ() + direction.getStepZ() * distance + (alongZ ? 0 : lateral);
					int minX = alongZ ? doorX - sizeX / 2 : direction == Direction.EAST ? doorX : doorX - sizeX + 1;
					int minZ = alongZ ? direction == Direction.SOUTH ? doorZ : doorZ - sizeZ + 1 : doorZ - sizeZ / 2;
					BoundingBox footprint = new BoundingBox(minX, 0, minZ, minX + sizeX - 1, 1, minZ + sizeZ - 1);

					if (!clampToReach(footprint).equals(footprint)) {
						continue;
					}

					double cost = displacementCost(footprint);

					if (cost < 1000) {
						sites.add(new Site(minX, minZ, direction, cost + distance * 0.8 + Math.abs(lateral) * 0.5));
					}
				}
			}
		}

		sites.sort(Comparator.comparingDouble(Site::cost));
		CastlePiece best = null;
		double bestCost = Double.MAX_VALUE;

		// Terrain queries are the slow part, so only the most promising sites are surveyed.
		for (Site site : sites.subList(0, Math.min(12, sites.size()))) {
			// Sites come cheapest first, and the terrain can only add to the cost.
			if (site.cost >= bestCost) {
				break;
			}

			BoundingBox flat = CastlePiece.footprint(site.minX, 0, site.minZ, site.orientation, level, culture);
			int[] heights = {
					height(flat.minX(), flat.minZ()), height(flat.maxX(), flat.minZ()), height(flat.minX(), flat.maxZ()),
					height(flat.maxX(), flat.maxZ()), height(flat.getCenter().getX(), flat.getCenter().getZ())
			};
			Arrays.sort(heights);
			double cost = site.cost + (heights[4] - heights[0]) * 4.0 + (heights[2] < context.chunkGenerator().getSeaLevel() ? 60 : 0);

			if (cost < bestCost) {
				bestCost = cost;
				best = new CastlePiece(site.minX, heights[2], site.minZ, site.orientation, level, culture, heraldry);
			}
		}

		if (best == null) {
			// Cramped in every direction: build just north of the centre and displace what is there.
			int minX = center.getX() - width / 2;
			int minZ = square.getBoundingBox().minZ() - 4 - depth;
			int base = height(center.getX(), minZ + depth / 2);
			best = new CastlePiece(minX, base, minZ, Direction.NORTH, level, culture, heraldry);
		}

		return best;
	}

	private double displacementCost(BoundingBox footprint) {
		double cost = 0;

		for (StructurePiece piece : village) {
			BoundingBox box = piece.getBoundingBox();

			if (!overlaps(box, footprint, 1)) {
				continue;
			}

			if (piece == square) {
				return 1000;
			}

			boolean street = piece instanceof PoolElementStructurePiece pool && pool.getElement().getProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING;
			boolean decoration = box.getXSpan() * box.getZSpan() <= 9;
			cost += decoration ? 1 : street ? 14 : 18;
		}

		return cost;
	}

	// --- towers ---------------------------------------------------------------------------------

	private void loneTower(CastlePiece castle) {
		int size = TowerPiece.sizeFor(level);
		int half = size / 2;
		Site best = null;

		for (int dx = -44; dx <= 44; dx += 4) {
			for (int dz = -44; dz <= 44; dz += 4) {
				BoundingBox box = square(center.getX() + dx, center.getZ() + dz, size);
				double distance = Math.sqrt(dx * dx + dz * dz);

				if (distance > 12 && !overlaps(box, castle.getBoundingBox(), 2)) {
					double cost = displacementCost(box) * 4 + Math.abs(distance - 24);

					if (best == null || cost < best.cost) {
						best = new Site(box.minX(), box.minZ(), Direction.SOUTH, cost);
					}
				}
			}
		}

		if (best != null) {
			int towardX = center.getX() - best.minX - half;
			int towardZ = center.getZ() - best.minZ - half;
			Direction inward = Math.abs(towardX) > Math.abs(towardZ)
					? towardX > 0 ? Direction.EAST : Direction.WEST
					: towardZ > 0 ? Direction.SOUTH : Direction.NORTH;
			displace(square(best.minX, best.minZ, size), 0);
			tower(best.minX, best.minZ, inward, 1, size, 0, 0, height(best.minX + half, best.minZ + half));
		}
	}

	private static BoundingBox square(int minX, int minZ, int size) {
		return new BoundingBox(minX, 0, minZ, minX + size - 1, 1, minZ + size - 1);
	}

	private void cornerTowers(BoundingBox bounds) {
		int size = TowerPiece.sizeFor(level);
		int half = size / 2;
		int farX = bounds.maxX() - size + 1;
		int farZ = bounds.maxZ() - size + 1;
		tower(bounds.minX(), bounds.minZ(), Direction.SOUTH, 1, size, 0, 0, height(bounds.minX() + half, bounds.minZ() + half));
		tower(farX, bounds.minZ(), Direction.SOUTH, -1, size, 0, 0, height(farX + half, bounds.minZ() + half));
		tower(bounds.minX(), farZ, Direction.NORTH, 1, size, 0, 0, height(bounds.minX() + half, farZ + half));
		tower(farX, farZ, Direction.NORTH, -1, size, 0, 0, height(farX + half, farZ + half));
	}

	private void tower(int minX, int minZ, Direction orientation, int side, int size, int walkway, int thickness, int base) {
		int height = walkway > 0 ? walkway + 8 : 14;
		added.add(new TowerPiece(minX, base, minZ, orientation, side, size, height, walkway, thickness, culture, heraldry));
	}

	// --- ramparts -------------------------------------------------------------------------------

	private enum Kind {
		TOWER,
		WALL,
		GATE
	}

	/** One element of the wall ring, in clockwise order starting from the north-west tower. */
	private static final class Link {
		final Kind kind;
		final Direction inward;
		/** First coordinate along the wall (always the lower one) and length. */
		final int from;
		final int length;
		final int ground;
		int base;

		Link(Kind kind, Direction inward, int from, int length, int ground) {
			this.kind = kind;
			this.inward = inward;
			this.from = from;
			this.length = length;
			this.ground = ground;
			this.base = ground;
		}
	}

	private void ramparts(BoundingBox bounds, BoundingBox castle) {
		boolean mighty = level == SettlementLevel.SUPERPOWER;
		int size = TowerPiece.sizeFor(level);
		int half = size / 2;
		int thickness = mighty ? 6 : 4;
		int wallHeight = mighty ? 9 : 6;
		// Outer faces of the wall; towers stick out one block further.
		int west = bounds.minX() + 1;
		int north = bounds.minZ() + 1;
		int east = bounds.maxX() - 1;
		int south = bounds.maxZ() - 1;
		int towerWest = west - 1;
		int towerNorth = north - 1;
		int towerEast = east + 2 - size;
		int towerSouth = south + 2 - size;

		List<Link> ring = new ArrayList<>();
		ring.add(new Link(Kind.TOWER, Direction.SOUTH, towerWest, size, height(towerWest + half, towerNorth + half)));
		side(ring, Direction.SOUTH, towerWest + size, towerEast - 1, true, gateAt(castle, Direction.SOUTH, towerWest + size, towerEast - 1), north, true);
		ring.add(new Link(Kind.TOWER, Direction.WEST, towerEast, size, height(towerEast + half, towerNorth + half)));
		side(ring, Direction.WEST, towerNorth + size, towerSouth - 1, true, gateAt(castle, Direction.WEST, towerNorth + size, towerSouth - 1), east, mighty);
		ring.add(new Link(Kind.TOWER, Direction.NORTH, towerEast, size, height(towerEast + half, towerSouth + half)));
		side(ring, Direction.NORTH, towerWest + size, towerEast - 1, false, gateAt(castle, Direction.NORTH, towerWest + size, towerEast - 1), south, true);
		ring.add(new Link(Kind.TOWER, Direction.EAST, towerWest, size, height(towerWest + half, towerSouth + half)));
		side(ring, Direction.EAST, towerNorth + size, towerSouth - 1, false, gateAt(castle, Direction.EAST, towerNorth + size, towerSouth - 1), west, mighty);
		smooth(ring);

		// Towers and gates lean out over the walls beside them, so they have to come last.
		List<StructurePiece> strongholds = new ArrayList<>();
		int corner = 0;

		for (int i = 0; i < ring.size(); i++) {
			Link link = ring.get(i);

			if (link.kind == Kind.TOWER) {
				switch (corner++) {
					case 0 -> tower(towerWest, towerNorth, Direction.SOUTH, 1, size, wallHeight, thickness, link.base);
					case 1 -> tower(towerEast, towerNorth, Direction.SOUTH, -1, size, wallHeight, thickness, link.base);
					case 2 -> tower(towerEast, towerSouth, Direction.NORTH, -1, size, wallHeight, thickness, link.base);
					default -> tower(towerWest, towerSouth, Direction.NORTH, 1, size, wallHeight, thickness, link.base);
				}

				strongholds.add(added.removeLast());
				continue;
			}

			boolean gate = link.kind == Kind.GATE;
			int depth = gate ? thickness + 2 : thickness;
			int apron = gate ? 1 : 0;
			int minX = switch (link.inward) {
				case EAST -> west - apron;
				case WEST -> east - depth + 1 + apron;
				default -> link.from;
			};
			int minZ = switch (link.inward) {
				case SOUTH -> north - apron;
				case NORTH -> south - depth + 1 + apron;
				default -> link.from;
			};

			if (gate) {
				GatePiece piece = new GatePiece(minX, link.base, minZ, link.inward, thickness, wallHeight, culture, heraldry);
				strongholds.add(piece);
				gateRoad(piece, link.inward);
				continue;
			}

			int previous = ring.get((i + ring.size() - 1) % ring.size()).base - link.base;
			int next = ring.get((i + 1) % ring.size()).base - link.base;
			// The south and west sides are walked against their coordinate, so the neighbours swap.
			boolean reversed = link.inward == Direction.NORTH || link.inward == Direction.EAST;
			added.add(new RampartPiece(minX, link.base, minZ, link.inward, link.length, thickness, wallHeight,
					reversed ? next : previous, reversed ? previous : next, culture, heraldry));
		}

		added.addAll(strongholds);
	}

	/**
	 * Where along a side the gate belongs: in line with the town centre, or as close to it as the castle allows.
	 * A gate right behind the castle would open onto its moat.
	 */
	private int gateAt(BoundingBox castle, Direction inward, int from, int to) {
		boolean alongX = inward.getAxis() == Direction.Axis.Z;
		int wanted = alongX ? center.getX() : center.getZ();
		int across = alongX ? center.getZ() : center.getX();
		boolean positive = inward.getAxisDirection() == Direction.AxisDirection.POSITIVE;

		// Only a castle between this wall and the centre is in the way.
		if (positive ? (alongX ? castle.minZ() : castle.minX()) >= across : (alongX ? castle.maxZ() : castle.maxX()) <= across) {
			return wanted;
		}

		int low = (alongX ? castle.minX() : castle.minZ()) - 4;
		int high = (alongX ? castle.maxX() : castle.maxZ()) + 4;

		if (wanted <= low || wanted >= high) {
			return wanted;
		}

		int half = GatePiece.WIDTH / 2;
		boolean before = low >= from + half;
		boolean after = high <= to - half;

		if (before && (!after || wanted - low <= high - wanted)) {
			return low;
		}

		return after ? high : wanted;
	}

	/** Splits one side of the wall into stretches, with an optional gate in line with the town centre. */
	private void side(List<Link> ring, Direction inward, int from, int to, boolean ascending, int gateAt, int line, boolean withGate) {
		List<Link> links = new ArrayList<>();

		if (withGate && to - from + 1 >= GatePiece.WIDTH) {
			int gateFrom = Math.clamp(gateAt - GatePiece.WIDTH / 2, from, to - GatePiece.WIDTH + 1);
			stretch(links, inward, from, gateFrom - 1, line);
			links.add(new Link(Kind.GATE, inward, gateFrom, GatePiece.WIDTH, sample(inward, gateFrom + GatePiece.WIDTH / 2, line)));
			stretch(links, inward, gateFrom + GatePiece.WIDTH, to, line);
		} else {
			stretch(links, inward, from, to, line);
		}

		ring.addAll(ascending ? links : links.reversed());
	}

	private void stretch(List<Link> links, Direction inward, int from, int to, int line) {
		for (int at = from; at <= to; at += 8) {
			int length = Math.min(8, to - at + 1);
			links.add(new Link(Kind.WALL, inward, at, length, sample(inward, at + length / 2, line)));
		}
	}

	private int sample(Direction inward, int along, int line) {
		return inward.getAxis() == Direction.Axis.Z ? height(along, line + inward.getStepZ() * 2) : height(line + inward.getStepX() * 2, along);
	}

	/**
	 * Raises low stretches until neighbours differ by at most one block, so the walkway can be walked
	 * all the way round, but never lifts a stretch absurdly far above its own ground.
	 */
	private static void smooth(List<Link> ring) {
		int size = ring.size();

		for (int pass = 0; pass < size; pass++) {
			boolean changed = false;

			for (int i = 0; i < size; i++) {
				Link link = ring.get(i);
				int wanted = Math.max(ring.get((i + 1) % size).base, ring.get((i + size - 1) % size).base) - 1;
				int raised = Math.min(wanted, link.ground + MAX_RAISE);

				if (raised > link.base) {
					link.base = raised;
					changed = true;
				}
			}

			if (!changed) {
				return;
			}
		}
	}

	// --- roads ----------------------------------------------------------------------------------

	private void gateRoad(GatePiece gate, Direction inward) {
		BoundingBox box = gate.footprint();
		BlockPos middle = box.getCenter();
		BoundingBox core = square.getBoundingBox();

		int x = middle.getX();
		int z = middle.getZ();

		switch (inward) {
			case SOUTH -> road(x, box.maxZ() + 1, x, core.minZ() - 1);
			case NORTH -> road(x, core.maxZ() + 1, x, box.minZ() - 1);
			case EAST -> road(box.maxX() + 1, z, core.minX() - 1, z);
			default -> road(core.maxX() + 1, z, box.minX() - 1, z);
		}

		// A gate beside the castle is out of line with the centre: the last stretch goes sideways.
		if (inward.getAxis() == Direction.Axis.Z && (x < core.minX() || x > core.maxX())) {
			int at = inward == Direction.SOUTH ? core.minZ() - 1 : core.maxZ() + 1;
			road(x, at, center.getX(), at);
		} else if (inward.getAxis() == Direction.Axis.X && (z < core.minZ() || z > core.maxZ())) {
			int at = inward == Direction.EAST ? core.minX() - 1 : core.maxX() + 1;
			road(at, z, at, center.getZ());
		}
	}

	/** From the castle door straight out to the level of the centre, then sideways to it. */
	private void castleRoad(CastlePiece castle) {
		BlockPos door = castle.entrancePos();

		if (castle.getOrientation().getAxis() == Direction.Axis.Z) {
			road(door.getX(), door.getZ(), door.getX(), center.getZ());
			road(door.getX(), center.getZ(), center.getX(), center.getZ());
		} else {
			road(door.getX(), door.getZ(), center.getX(), door.getZ());
			road(center.getX(), door.getZ(), center.getX(), center.getZ());
		}
	}

	// --- lamps and statues ----------------------------------------------------------------------

	/** Statues where the way to the castle begins, lamps along all straight roads. */
	private void adorn(CastlePiece castle) {
		List<BoundingBox> roads = added.stream().filter(RoadPiece.class::isInstance).map(StructurePiece::getBoundingBox).toList();
		BlockPos door = castle.entrancePos();
		Direction out = castle.getOrientation().getOpposite();
		int statues = level.index();

		for (int far = 5; far <= 45 && statues > 0; far += 4) {
			for (int side = -1; side <= 1 && statues > 0; side += 2) {
				Direction to = side < 0 ? out.getClockWise() : out.getCounterClockWise();
				BlockPos at = door.relative(out, far).relative(to, 5);

				if (ornament(OrnamentPiece.Kind.STATUE, at.getX(), at.getZ(), to.getOpposite())) {
					statues--;
				}
			}

			if (statues > 0 && statues < level.index()) {
				far += 6;
			}
		}

		int apart = 13 - level.index();

		for (BoundingBox road : roads) {
			boolean alongX = road.getXSpan() > road.getZSpan();
			int length = alongX ? road.getXSpan() : road.getZSpan();

			for (int at = 4, i = 0; at < length - 3; at += apart, i++) {
				Direction to = alongX ? i % 2 == 0 ? Direction.NORTH : Direction.SOUTH : i % 2 == 0 ? Direction.WEST : Direction.EAST;
				int x = (alongX ? road.minX() + at : road.minX() + 1) + to.getStepX() * 3;
				int z = (alongX ? road.minZ() + 1 : road.minZ() + at) + to.getStepZ() * 3;

				if (!ornament(OrnamentPiece.Kind.LAMP, x, z, to.getOpposite())) {
					// Then perhaps across the road.
					ornament(OrnamentPiece.Kind.LAMP, x - to.getStepX() * 6, z - to.getStepZ() * 6, to);
				}
			}
		}
	}

	/** Only on level dry ground that nobody else has asked for. */
	private boolean ornament(OrnamentPiece.Kind kind, int x, int z, Direction toward) {
		int half = kind == OrnamentPiece.Kind.STATUE ? 2 : 1;
		BoundingBox box = new BoundingBox(x - half, 0, z - half, x + half, 1, z + half);

		// Houses of other peoples are a block larger than those they replace.
		if (!clampToReach(box).equals(box) || village.stream().anyMatch(piece -> overlaps(piece.getBoundingBox(), box, 1)) || added.stream().anyMatch(piece -> overlaps(piece.getBoundingBox(), box, 0))) {
			return false;
		}

		int ground = height(x, z);

		for (int[] corner : new int[][] {{-half, -half}, {half, -half}, {-half, half}, {half, half}, {toward.getStepX() * 3, toward.getStepZ() * 3}}) {
			if (Math.abs(height(x + corner[0], z + corner[1]) - ground) > 2) {
				return false;
			}
		}

		if (context.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()) < ground) {
			return false;
		}

		added.add(new OrnamentPiece(kind, new BlockPos(x, ground, z), toward, culture, heraldry));
		return true;
	}

	private void road(int fromX, int fromZ, int toX, int toZ) {
		if (fromX == toX && fromZ == toZ) {
			return;
		}

		BoundingBox box = new BoundingBox(Math.min(fromX, toX) - 1, context.heightAccessor().getMinY(), Math.min(fromZ, toZ) - 1,
				Math.max(fromX, toX) + 1, context.heightAccessor().getMaxY(), Math.max(fromZ, toZ) + 1);
		added.add(new RoadPiece(box, culture, heraldry));
	}
}
