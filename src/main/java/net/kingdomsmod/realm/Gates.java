package net.kingdomsmod.realm;

import net.kingdomsmod.work.Campaign;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

/** Lowers the portcullises at dusk, or when enemies come, and raises them at dawn, one row of bars at a time. */
public final class Gates {
	private Gates() {
	}

	public static void tick(ServerLevel level) {
		KingdomsState state = KingdomsState.get(level.getServer());

		for (Settlement settlement : state.settlements()) {
			if (settlement.site.gates().isEmpty() || !Garrison.isActive(level, settlement)) {
				continue;
			}

			// Somebody has to work the winch: an undefended town cannot shut its gates.
			boolean shut = (level.isDarkOutside() || Campaign.isThreatened(settlement.id)) && Campaign.isShut(state, settlement);

			for (BoundingBox gate : settlement.site.gates()) {
				if (level.isPositionEntityTicking(new BlockPos(gate.minX(), gate.minY(), gate.minZ())) && level.hasChunk(gate.maxX() >> 4, gate.maxZ() >> 4)) {
					move(level, gate, shut);
				}
			}
		}
	}

	private static void move(ServerLevel level, BoundingBox gate, boolean shut) {
		if (shut) {
			for (int y = gate.maxY(); y >= gate.minY(); y--) {
				if (!rowIsBars(level, gate, y)) {
					if (isFree(level, gate, y)) {
						setRow(level, gate, y, true);
					}

					return;
				}
			}
		} else {
			for (int y = gate.minY(); y <= gate.maxY(); y++) {
				if (rowIsBars(level, gate, y)) {
					setRow(level, gate, y, false);
					return;
				}
			}
		}
	}

	private static boolean isFree(ServerLevel level, BoundingBox gate, int y) {
		return level.getEntitiesOfClass(LivingEntity.class, new AABB(gate.minX(), y, gate.minZ(), gate.maxX() + 1, y + 1, gate.maxZ() + 1)).isEmpty();
	}

	private static boolean rowIsBars(ServerLevel level, BoundingBox gate, int y) {
		for (BlockPos pos : BlockPos.betweenClosed(gate.minX(), y, gate.minZ(), gate.maxX(), y, gate.maxZ())) {
			if (level.getBlockState(pos).is(Blocks.IRON_BARS)) {
				return true;
			}
		}

		return false;
	}

	private static void setRow(ServerLevel level, BoundingBox gate, int y, boolean bars) {
		boolean alongX = gate.getXSpan() > gate.getZSpan();
		BlockState grille = Blocks.IRON_BARS.defaultBlockState()
				.setValue(IronBarsBlock.EAST, alongX).setValue(IronBarsBlock.WEST, alongX)
				.setValue(IronBarsBlock.NORTH, !alongX).setValue(IronBarsBlock.SOUTH, !alongX);

		for (BlockPos pos : BlockPos.betweenClosed(gate.minX(), y, gate.minZ(), gate.maxX(), y, gate.maxZ())) {
			BlockState state = level.getBlockState(pos);

			if (bars && state.isAir()) {
				level.setBlock(pos, grille, 2);
			} else if (!bars && state.is(Blocks.IRON_BARS)) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
			}
		}

		level.playSound(null, gate.getCenter(), SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1.0F, 0.6F);
	}
}
