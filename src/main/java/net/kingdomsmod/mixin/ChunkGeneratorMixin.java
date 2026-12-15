package net.kingdomsmod.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.kingdomsmod.world.TreeClearing;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ChunkGenerator.class)
public class ChunkGeneratorMixin {
	@WrapMethod(method = "applyBiomeDecoration")
	private void kingdoms$clearTreesAroundSettlements(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager, Operation<Void> original) {
		TreeClearing.begin(structureManager, chunk.getPos());

		try {
			original.call(level, chunk, structureManager);
		} finally {
			TreeClearing.end();
		}
	}
}
