package net.kingdomsmod.block;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.work.Goods;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Part of a pile in a warehouse. It only shows what the settlement owns; taking it apart is stealing. */
public class GoodsBlock extends Block {
	public enum Kind implements StringRepresentable {
		FOOD,
		WOOD,
		STONE,
		IRON,
		TOOLS;

		@Override
		public String getSerializedName() {
			return Resource.values()[ordinal()].id();
		}
	}

	private static final EnumProperty<Kind> KIND = EnumProperty.create("kind", Kind.class);

	public GoodsBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(KIND, Kind.FOOD));
	}

	public static BlockState of(Resource resource) {
		return ModContent.GOODS.defaultBlockState().setValue(KIND, Kind.values()[resource.ordinal()]);
	}

	public static Resource resource(BlockState state) {
		return Resource.values()[state.getValue(KIND).ordinal()];
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(KIND);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		return WarehouseBlock.open(level, pos, player);
	}

	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer culprit) {
			Goods.plunder(serverLevel, pos, culprit, resource(state));
		}

		return super.playerWillDestroy(level, pos, state, player);
	}
}
