package net.kingdomsmod.realm;

import java.util.List;

import net.kingdomsmod.heraldry.Heraldry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Hauls down the old colours of a conquered settlement and raises the new ones. */
final class Banners {
	private Banners() {
	}

	/** Returns false, having changed nothing, if part of the settlement is not loaded. */
	static boolean replace(ServerLevel level, Settlement settlement) {
		return replace(level, settlement.site.area(), settlement.heraldry);
	}

	static boolean replace(ServerLevel level, BoundingBox area, Heraldry heraldry) {
		for (int x = area.minX() >> 4; x <= area.maxX() >> 4; x++) {
			for (int z = area.minZ() >> 4; z <= area.maxZ() >> 4; z++) {
				if (!level.hasChunk(x, z)) {
					return false;
				}
			}
		}

		ItemStack banner = heraldry.toBanner(level.registryAccess());

		for (int x = area.minX() >> 4; x <= area.maxX() >> 4; x++) {
			for (int z = area.minZ() >> 4; z <= area.maxZ() >> 4; z++) {
				LevelChunk chunk = level.getChunk(x, z);

				for (BlockEntity entity : List.copyOf(chunk.getBlockEntities().values())) {
					if (entity instanceof BannerBlockEntity && area.isInside(entity.getBlockPos())) {
						replace(level, entity.getBlockPos(), heraldry, banner);
					}
				}
			}
		}

		return true;
	}

	private static void replace(ServerLevel level, BlockPos pos, Heraldry heraldry, ItemStack banner) {
		BlockState old = level.getBlockState(pos);
		BlockState fresh;

		if (old.getBlock() instanceof WallBannerBlock) {
			fresh = Blocks.WALL_BANNER.pick(heraldry.field()).defaultBlockState().setValue(WallBannerBlock.FACING, old.getValue(WallBannerBlock.FACING));
		} else if (old.getBlock() instanceof AbstractBannerBlock) {
			fresh = Blocks.BANNER.pick(heraldry.field()).defaultBlockState().setValue(BannerBlock.ROTATION, old.getValue(BannerBlock.ROTATION));
		} else {
			return;
		}

		level.setBlock(pos, fresh, 2);

		if (level.getBlockEntity(pos) instanceof BannerBlockEntity entity) {
			entity.applyComponentsFromItemStack(banner);
			entity.setChanged();
			level.sendBlockUpdated(pos, fresh, fresh, 2);
		}
	}
}
