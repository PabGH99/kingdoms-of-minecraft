package net.kingdomsmod.world;

import java.util.List;
import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.feature.AbstractHugeMushroomFeature;
import net.minecraft.world.level.levelgen.feature.BambooFeature;
import net.minecraft.world.level.levelgen.feature.BlockBlobFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Keeps wild trees out of settlements. Vanilla only has villages in open country; forest, jungle and
 * swamp villages would otherwise disappear under the canopy, because trees grow after the houses.
 */
public final class TreeClearing {
	private static final ThreadLocal<List<BoundingBox>> AREAS = ThreadLocal.withInitial(List::of);

	private TreeClearing() {
	}

	/** Collects the settlements around the chunk this thread is about to decorate. */
	public static void begin(StructureManager structures, ChunkPos chunk) {
		AREAS.set(structures.startsForStructure(chunk, KingdomVillageStructure.class::isInstance).stream()
				.map(StructureStart::getBoundingBox)
				// The stored box includes 12 blocks of terrain blending; trees may stand closer than that.
				.map(box -> box.inflatedBy(-8, 64, -8))
				.toList());
	}

	public static void end() {
		AREAS.remove();
	}

	public static boolean blocks(Feature<?> feature, BlockPos pos) {
		List<BoundingBox> areas = AREAS.get();

		if (areas.isEmpty() || !(feature instanceof TreeFeature || feature instanceof BambooFeature || feature instanceof BlockBlobFeature
				|| feature instanceof AbstractHugeMushroomFeature)) {
			return false;
		}

		for (BoundingBox area : areas) {
			if (area.isInside(pos)) {
				return true;
			}
		}

		return false;
	}

	/** The village's own decorative trees go through the same code path and must be let through. */
	public static <T> T without(Supplier<T> action) {
		List<BoundingBox> areas = AREAS.get();
		AREAS.set(List.of());

		try {
			return action.get();
		} finally {
			AREAS.set(areas);
		}
	}
}
