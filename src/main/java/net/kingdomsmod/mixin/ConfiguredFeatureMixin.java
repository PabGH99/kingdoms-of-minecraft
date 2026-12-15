package net.kingdomsmod.mixin;

import net.kingdomsmod.world.TreeClearing;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ConfiguredFeature.class)
public class ConfiguredFeatureMixin {
	@Inject(method = "place", at = @At("HEAD"), cancellable = true)
	private void kingdoms$noTreesInSettlements(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin, CallbackInfoReturnable<Boolean> info) {
		if (TreeClearing.blocks(((ConfiguredFeature<?, ?>) (Object) this).feature(), origin)) {
			info.setReturnValue(false);
		}
	}
}
