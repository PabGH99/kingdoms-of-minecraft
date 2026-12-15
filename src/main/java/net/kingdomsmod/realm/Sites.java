package net.kingdomsmod.realm;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import net.kingdomsmod.build.Building;
import net.kingdomsmod.build.Plot;
import net.kingdomsmod.build.Project;
import net.kingdomsmod.build.Works;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.work.BuildingType;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.Workplaces;
import net.kingdomsmod.world.BuildingPiece;
import net.kingdomsmod.world.BuildingSite;
import net.kingdomsmod.world.KingdomPiece;
import net.kingdomsmod.world.TowerPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Makes the world look like the books of {@link Works} while players are around: finds ground for
 * new buildings and lays as many blocks as the work done so far is worth.
 */
public final class Sites {
	private static final int BLOCKS_PER_PASS = 400;
	/** Passes between two searches for a plot, which are not free. */
	private static final int SEARCH_PAUSE = 10;
	/** Passes without getting anywhere before a last missing block is written off. */
	private static final int PATIENCE = 15;
	/** How far trees stick out above a new building. */
	private static final int TREETOP = 24;

	/** Properties that depend on the neighbours or change by themselves: no reason to lay a block again. */
	private static final Set<String> FICKLE = Set.of("north", "east", "south", "west", "up", "down", "waterlogged", "shape", "age", "moisture", "in_wall", "open", "powered",
			"occupied", "lit", "distance", "persistent", "snowy", "level", "level_composter", "triggered", "enabled", "has_book");

	/** One block of a building, in the order they are laid. */
	private record Step(BlockPos pos, BlockState state) {
	}

	/**
	 * A building as it should become. Every block is laid once: what players break or carry off stays gone,
	 * or building sites would be endless quarries.
	 */
	private static final class Sheet {
		final int level;
		final Plot plot;
		final BoundingBox box;
		final List<Step> steps;
		/** The first steps only make room: done at once, so that the walls keep pace with the work. */
		final int clearing;
		final BitSet laid = new BitSet();
		int stalled;

		Sheet(int level, Plot plot, BoundingBox box, List<Step> steps) {
			this.level = level;
			this.plot = plot;
			this.box = box;
			this.steps = steps;
			this.clearing = (int) steps.stream().filter(step -> step.state.isAir()).count();
		}
	}

	private static final Map<Long, Sheet> SHEETS = new HashMap<>();
	private static final Map<Integer, Integer> SEARCHES = new HashMap<>();

	private Sites() {
	}

	static void reset() {
		SHEETS.clear();
		SEARCHES.clear();
	}

	// --- plots ----------------------------------------------------------------------------------

	private static @Nullable KingdomPiece piece(ServerLevel level, Settlement settlement, String type, int buildingLevel, Plot plot) {
		BuildingType kind = Construction.type(level.getServer(), type);
		return kind == null ? null : BuildingPiece.of(plot, kind.look(), buildingLevel, settlement.culture, settlement.heraldry);
	}

	private static List<BoundingBox> taken(ServerLevel level, Settlement settlement) {
		List<BoundingBox> taken = new ArrayList<>();
		settlement.works.buildings().stream().filter(building -> building.plot != null).map(building -> piece(level, settlement, building.type, building.level, building.plot))
				.filter(Objects::nonNull).forEach(piece -> taken.add(piece.getBoundingBox()));
		settlement.works.projects().stream().filter(project -> project.plot != null).map(project -> piece(level, settlement, project.type, project.level, project.plot))
				.filter(Objects::nonNull).forEach(piece -> taken.add(piece.getBoundingBox()));
		return taken;
	}

	private static @Nullable Plot search(ServerLevel level, Settlement settlement, String type) {
		BuildingType kind = Construction.type(level.getServer(), type);
		if (kind == null) {
			return null;
		}

		int width = BuildingPiece.width(kind.look());
		int depth = BuildingPiece.depth(kind.look());
		return kind.blueprint().coastal() ? BuildingSite.findShore(level, settlement, width, depth, taken(level, settlement)) : BuildingSite.find(level, settlement, width, depth, taken(level, settlement));
	}

	private static boolean isTimeToSearch(Settlement settlement) {
		return SEARCHES.merge(settlement.id, 1, Integer::sum) % SEARCH_PAUSE == 1;
	}

	// --- laying blocks --------------------------------------------------------------------------

	static void tend(ServerLevel level, KingdomsState state, Settlement settlement) {
		Works works = settlement.works;

		for (Works.Rubble rubble : List.copyOf(works.rubble())) {
			if (clear(level, settlement, rubble)) {
				works.rubble().remove(rubble);
				state.setDirty();
			}
		}

		for (Project project : works.projects()) {
			if (project.plot == null && isTimeToSearch(settlement)) {
				project.plot = search(level, settlement, project.type);
				state.setDirty();
			}

			// The ground is marked out as soon as work can begin, so that everybody sees where it will be.
			if (project.plot != null && project.progress() > 0) {
				lay(level, settlement, project.type, project.level, project.plot, project.progress());
			}
		}

		for (Building building : works.buildings()) {
			if (building.raised || works.projects().stream().anyMatch(project -> project.building == building.id)) {
				continue;
			}

			if (building.plot == null && isTimeToSearch(settlement)) {
				building.plot = search(level, settlement, building.type);
				state.setDirty();
			}

			if (building.plot != null && lay(level, settlement, building.type, building.level, building.plot, 1)) {
				building.raised = true;
				forget(building.plot);
				state.setDirty();
			}
		}
	}

	private static long key(Plot plot) {
		return BlockPos.asLong(plot.x(), plot.y(), plot.z());
	}

	static void forget(Plot plot) {
		SHEETS.remove(key(plot));
	}

	private static @Nullable Sheet sheet(ServerLevel level, Supplier<@Nullable KingdomPiece> drawing, int buildingLevel, Plot plot) {
		Sheet known = SHEETS.get(key(plot));

		if (known != null && known.level == buildingLevel && known.plot.equals(plot)) {
			return known;
		}

		KingdomPiece piece = drawing.get();

		if (piece == null || !isLoaded(level, piece.getBoundingBox())) {
			return null;
		}

		List<Step> steps = new ArrayList<>();
		piece.plan(level).forEach((pos, block) -> steps.add(new Step(pos, block)));
		fell(level, piece.getBoundingBox(), steps);
		// Clear the ground from the top, build from the bottom, and leave for last what hangs on something else.
		steps.sort(Comparator.<Step>comparingInt(step -> step.state.isAir() ? 0 : isAttached(step.state) ? 2 : 1)
				.thenComparingInt(step -> step.state.isAir() ? -step.pos.getY() : step.pos.getY()));
		Sheet sheet = new Sheet(buildingLevel, plot, piece.getBoundingBox(), steps);
		SHEETS.put(key(plot), sheet);
		return sheet;
	}

	/** Treetops would be left hanging over the roof. The leaves wither on their own. */
	private static void fell(ServerLevel level, BoundingBox box, List<Step> steps) {
		for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.maxY() + 1, box.minZ(), box.maxX(), box.maxY() + TREETOP, box.maxZ())) {
			if (BuildingSite.isTrunk(level, pos)) {
				steps.add(new Step(pos.immutable(), Blocks.AIR.defaultBlockState()));
			}
		}
	}

	private static boolean isAttached(BlockState state) {
		return !state.isSolid() || !state.canOcclude() && !state.is(Blocks.FARMLAND) && state.getLightEmission() > 0 || state.getBlock() instanceof BedBlock
				|| state.getBlock() instanceof DoorBlock;
	}

	private static boolean isLoaded(ServerLevel level, BoundingBox box) {
		return level.hasChunksAt(box.minX(), box.minZ(), box.maxX(), box.maxZ());
	}

	private static boolean matches(BlockState planned, BlockState actual) {
		if (planned == actual) {
			return true;
		}

		if (planned.getBlock() != actual.getBlock()) {
			return false;
		}

		for (Property<?> property : planned.getProperties()) {
			if (!FICKLE.contains(property.getName()) && !planned.getValue(property).equals(actual.getValue(property))) {
				return false;
			}
		}

		return true;
	}

	/**
	 * Lays every block up to a given stage of the work.
	 *
	 * @return whether nothing is left to do
	 */
	private static boolean lay(ServerLevel level, Settlement settlement, String type, int buildingLevel, Plot plot, double progress) {
		return lay(level, settlement.heraldry, () -> piece(level, settlement, type, buildingLevel, plot), buildingLevel, plot, progress);
	}

	/** The same for anything else that is drawn as a piece. */
	static boolean lay(ServerLevel level, Heraldry heraldry, Supplier<@Nullable KingdomPiece> drawing, int buildingLevel, Plot plot, double progress) {
		Sheet sheet = sheet(level, drawing, buildingLevel, plot);

		if (sheet == null || !isLoaded(level, sheet.box)) {
			return false;
		}

		int until = sheet.clearing + (int) Math.ceil((sheet.steps.size() - sheet.clearing) * progress);
		List<BlockPos> laid = new ArrayList<>();
		boolean missing = false;

		for (int i = 0; i < until && laid.size() < BLOCKS_PER_PASS; i++) {
			if (sheet.laid.get(i)) {
				continue;
			}

			Step step = sheet.steps.get(i);
			BlockState actual = level.getBlockState(step.pos);

			if (matches(step.state, actual)) {
				sheet.laid.set(i);
				continue;
			}

			// Never over somebody's chest, never through somebody's head.
			if (level.getBlockEntity(step.pos) != null && actual.getBlock() != step.state.getBlock() && !isOurs(actual)) {
				sheet.laid.set(i);
				continue;
			}

			if (!step.state.getCollisionShape(level, step.pos).isEmpty() && !level.getEntitiesOfClass(LivingEntity.class, new AABB(step.pos)).isEmpty()) {
				missing = true;
				continue;
			}

			level.setBlock(step.pos, step.state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			laid.add(step.pos);
			sheet.laid.set(i);

			if (level.getBlockEntity(step.pos) instanceof BannerBlockEntity banner) {
				banner.applyComponentsFromItemStack(heraldry.toBanner(level.registryAccess()));
				banner.setChanged();
				level.sendBlockUpdated(step.pos, step.state, step.state, Block.UPDATE_CLIENTS);
			}
		}

		laid.forEach(pos -> join(level, pos));

		if (!laid.isEmpty() && laid.size() < 60) {
			BlockPos last = laid.getLast();
			level.playSound(null, last, level.getBlockState(last).getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.8F, 0.9F);
		}

		sheet.stalled = laid.isEmpty() ? sheet.stalled + 1 : 0;
		return progress >= 1 && laid.isEmpty() && (!missing || sheet.stalled > PATIENCE);
	}

	/** Furniture that moves when a building gets a new floor. */
	private static boolean isOurs(BlockState state) {
		return state.getBlock() instanceof AbstractBannerBlock || state.getBlock() instanceof BedBlock;
	}

	/** Fences, panes and stairs adapt to what stands next to them. */
	private static void join(ServerLevel level, BlockPos pos) {
		for (int i = -1; i < 6; i++) {
			BlockPos each = i < 0 ? pos : pos.relative(Direction.from3DDataValue(i));
			BlockState state = level.getBlockState(each);
			BlockState joined = Block.updateFromNeighbourShapes(state, level, each);

			// A door without its upper half, or a lamp without its beam, only has to wait a little.
			if (joined != state && joined.getBlock() == state.getBlock()) {
				level.setBlock(each, joined, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
	}

	/** Takes down what was built for work that has been called off. */
	private static boolean clear(ServerLevel level, Settlement settlement, Works.Rubble rubble) {
		KingdomPiece built = piece(level, settlement, rubble.type(), rubble.builtLevel(), rubble.plot());

		if (built == null) {
			return true;
		}

		if (!isLoaded(level, built.getBoundingBox())) {
			return false;
		}

		KingdomPiece before = rubble.level() == 0 ? null : piece(level, settlement, rubble.type(), rubble.level(), rubble.plot());
		Set<BlockPos> kept = before == null ? Set.of() : before.plan(level).keySet();
		BoundingBox box = built.getBoundingBox();
		BlockPos beside = new BlockPos(box.minX() - 1, rubble.plot().y(), box.minZ() - 1);
		BlockState turf = level.getBlockState(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, beside).below());
		BlockState ground = turf.isCollisionShapeFullBlock(level, beside) ? turf : Blocks.GRASS_BLOCK.defaultBlockState();

		// Footings and steps went into thin air, the floor into the ground. Once laid they cannot be told apart from it any more.
		Sheet sheet = SHEETS.get(key(rubble.plot()));
		Map<BlockPos, BlockState> blocks = new HashMap<>();

		if (sheet != null && sheet.level == rubble.builtLevel()) {
			sheet.steps.forEach(step -> blocks.put(step.pos, step.state));
		} else {
			blocks.putAll(built.plan(level));
		}

		blocks.forEach((pos, state) -> {
			if (!kept.contains(pos) && !state.isAir() && level.getBlockState(pos).getBlock() == state.getBlock()) {
				boolean wasGround = box.isInside(pos) && pos.getY() == rubble.plot().y() && !blocks.containsKey(pos.below(2));
				boolean wasDitch = box.isInside(pos) && pos.getY() == rubble.plot().y() - 1 && !blocks.containsKey(pos.below());
				level.setBlock(pos, wasGround || wasDitch ? ground : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
			}
		});
		forget(rubble.plot());
		return true;
	}

	// --- people ---------------------------------------------------------------------------------

	/** Where a builder can lend a hand, or null if there is no work in the world to be seen. */
	public static Workplaces.@Nullable Spot spot(ServerLevel level, Settlement settlement) {
		List<Project> open = settlement.works.active(Construction.effects(settlement)).stream().filter(project -> project.plot != null && !project.isStuck()).toList();

		if (open.isEmpty()) {
			return null;
		}

		RandomSource random = level.getRandom();
		Project project = open.get(random.nextInt(open.size()));
		KingdomPiece piece = piece(level, settlement, project.type, project.level, project.plot);

		if (piece == null) {
			return null;
		}

		BoundingBox box = piece.getBoundingBox();

		for (int i = 0; i < 24; i++) {
			boolean alongX = random.nextBoolean();
			boolean low = random.nextBoolean();
			int x = alongX ? random.nextIntBetweenInclusive(box.minX(), box.maxX()) : low ? box.minX() - 1 : box.maxX() + 1;
			int z = alongX ? low ? box.minZ() - 1 : box.maxZ() + 1 : random.nextIntBetweenInclusive(box.minZ(), box.maxZ());

			if (!level.hasChunk(x >> 4, z >> 4)) {
				continue;
			}

			BlockPos stand = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);

			if (Math.abs(stand.getY() - box.minY() - 1) <= 4 && level.isPositionEntityTicking(stand) && Garrison.canStand(level, stand)) {
				return new Workplaces.Spot(new BlockPos(Math.clamp(x, box.minX(), box.maxX()), stand.getY() + 1, Math.clamp(z, box.minZ(), box.maxZ())), stand);
			}
		}

		return null;
	}

	/** Platforms of the towers built since the world was made. */
	static List<BlockPos> lookouts(ServerLevel level, Settlement settlement) {
		List<BlockPos> lookouts = new ArrayList<>();

		for (Building building : settlement.works.buildings()) {
			if (building.raised && building.plot != null && piece(level, settlement, building.type, building.level, building.plot) instanceof TowerPiece tower) {
				lookouts.add(tower.lookoutPos());
			}
		}

		return lookouts;
	}
}
