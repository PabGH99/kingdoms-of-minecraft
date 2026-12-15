package net.kingdomsmod.block;

import com.mojang.serialization.MapCodec;
import net.kingdomsmod.ModContent;
import net.kingdomsmod.entity.SeatEntity;
import net.kingdomsmod.net.KingdomsNetwork;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A usable throne (GDD 5.2). Sit with a click; sneak-click to open the royal register. */
public class ThroneBlock extends HorizontalDirectionalBlock {
	public static final MapCodec<ThroneBlock> CODEC = simpleCodec(ThroneBlock::new);
	private static final VoxelShape SEAT = Block.box(1, 0, 1, 15, 9, 15);
	private static final VoxelShape BACK_NORTH = Shapes.or(SEAT, Block.box(1, 9, 12, 15, 24, 15));
	private static final VoxelShape BACK_SOUTH = Shapes.or(SEAT, Block.box(1, 9, 1, 15, 24, 4));
	private static final VoxelShape BACK_WEST = Shapes.or(SEAT, Block.box(12, 9, 1, 15, 24, 15));
	private static final VoxelShape BACK_EAST = Shapes.or(SEAT, Block.box(1, 9, 1, 4, 24, 15));

	public ThroneBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return switch (state.getValue(FACING)) {
			case SOUTH -> BACK_SOUTH;
			case WEST -> BACK_WEST;
			case EAST -> BACK_EAST;
			default -> BACK_NORTH;
		};
	}

	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.SUCCESS;
		}

		Realm realm = realmOfThrone(serverLevel, pos);

		if (player.isSecondaryUseActive()) {
			if (realm != null) {
				KingdomsNetwork.openRegister(serverPlayer, realm);
			}

			return InteractionResult.SUCCESS_SERVER;
		}

		// The throne of a settlement belongs to its ruler; one placed elsewhere is a fancy chair.
		if (realm != null && !realm.isRuledBy(player.getUUID())) {
			player.sendOverlayMessage(Component.translatable("message.kingdoms.throne.not_ruler"));
			return InteractionResult.SUCCESS_SERVER;
		}

		sit(serverLevel, pos, state, player);
		return InteractionResult.SUCCESS_SERVER;
	}

	private static Realm realmOfThrone(ServerLevel level, BlockPos pos) {
		if (level.dimension() != Level.OVERWORLD) {
			return null;
		}

		KingdomsState state = KingdomsState.get(level.getServer());
		Settlement settlement = state.settlementAt(pos);
		return settlement != null && settlement.site.seat().equals(pos) ? state.realmOf(settlement) : null;
	}

	public static boolean isOccupied(ServerLevel level, BlockPos pos) {
		return level.getEntitiesOfClass(SeatEntity.class, new AABB(pos)).stream().anyMatch(Entity::isVehicle);
	}

	/** Returns false if somebody is already sitting there. */
	public static boolean sit(ServerLevel level, BlockPos pos, BlockState state, Entity entity) {
		if (isOccupied(level, pos)) {
			return false;
		}

		SeatEntity seat = new SeatEntity(ModContent.SEAT, level);
		float yaw = state.getValue(FACING).toYRot();
		seat.snapTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, yaw, 0);

		if (!level.addFreshEntity(seat)) {
			return false;
		}

		entity.setYRot(yaw);
		entity.setYHeadRot(yaw);

		if (!entity.startRiding(seat)) {
			return false;
		}

		// Whoever clicked the throne was looking at it: turn them around to face the hall.
		if (entity instanceof ServerPlayer player) {
			player.forceSetRotation(yaw, false, 0, false);
		}

		return true;
	}
}
