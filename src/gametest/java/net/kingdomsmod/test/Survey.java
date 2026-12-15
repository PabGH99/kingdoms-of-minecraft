package net.kingdomsmod.test;

import java.util.ArrayList;
import java.util.List;

import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.world.CastlePiece;
import net.kingdomsmod.world.KingdomVillageStructure;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/** Finds generated settlements without loading the terrain around them. */
final class Survey {
	record Find(Culture culture, int level, StructureStart start, CastlePiece castle) {
	}

	private Survey() {
	}

	static List<Find> around(ServerLevel level, int regions) {
		return around(level, regions, Identifier.withDefaultNamespace("villages"));
	}

	static List<Find> around(ServerLevel level, int regions, Identifier set) {
		StructureSet villages = level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET)
				.getOrThrow(ResourceKey.create(Registries.STRUCTURE_SET, set)).value();
		RandomSpreadStructurePlacement placement = (RandomSpreadStructurePlacement) villages.placement();
		List<Find> finds = new ArrayList<>();

		for (int rx = -regions; rx <= regions; rx++) {
			for (int rz = -regions; rz <= regions; rz++) {
				ChunkPos pos = placement.getPotentialStructureChunk(level.getSeed(), rx * placement.spacing(), rz * placement.spacing());
				ChunkAccess chunk = level.getChunk(pos.x(), pos.z(), ChunkStatus.STRUCTURE_STARTS);
				chunk.getAllStarts().forEach((structure, start) -> {
					if (structure instanceof KingdomVillageStructure village && start.isValid()) {
						CastlePiece castle = start.getPieces().stream().filter(CastlePiece.class::isInstance).map(CastlePiece.class::cast).findFirst().orElse(null);

						if (castle != null) {
							finds.add(new Find(village.culture(), castle.level().index(), start, castle));
						}
					}
				});
			}
		}

		return finds;
	}
}
