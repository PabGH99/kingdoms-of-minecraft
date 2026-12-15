package net.kingdomsmod.block;

import net.kingdomsmod.net.KingdomsNetwork;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Settlement;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The storekeeper's desk: opens the books of the warehouse. */
public class WarehouseBlock extends Block {
	public WarehouseBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		return open(level, pos, player);
	}

	static InteractionResult open(Level level, BlockPos pos, Player player) {
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.SUCCESS;
		}

		Settlement settlement = level.dimension() == Level.OVERWORLD ? KingdomsState.get(serverLevel.getServer()).settlementAt(pos) : null;

		if (settlement != null && settlement.storehouse != null && settlement.storehouse.holds(pos)) {
			KingdomsNetwork.openWarehouse(serverPlayer, settlement);
		} else {
			player.sendOverlayMessage(Component.translatable("message.kingdoms.warehouse.unused"));
		}

		return InteractionResult.SUCCESS_SERVER;
	}
}
