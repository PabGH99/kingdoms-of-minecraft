package net.kingdomsmod.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.kingdomsmod.world.TreeClearing;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.FeaturePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(FeaturePoolElement.class)
public class FeaturePoolElementMixin {
	@WrapMethod(method = "place")
	private boolean kingdoms$allowVillageTrees(StructureTemplateManager templates, WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
			BlockPos position, BlockPos referencePos, Rotation rotation, BoundingBox chunkBB, RandomSource random, LiquidSettings liquids, boolean keepJigsaws,
			Operation<Boolean> original) {
		return TreeClearing.without(() -> original.call(templates, level, structures, generator, position, referencePos, rotation, chunkBB, random, liquids, keepJigsaws));
	}
}
