package net.kingdomsmod.entity;

import net.kingdomsmod.realm.Field;
import net.kingdomsmod.travel.Route;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.ChestBoat;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A merchant's boat. It steers for where the books say it is, and goes when its caravan goes. */
public final class TradeShip extends ChestBoat {
	private @Nullable Vec3 heading;

	public TradeShip(Level level) {
		super(EntityTypes.SPRUCE_CHEST_BOAT, level, () -> Items.SPRUCE_CHEST_BOAT);
	}

	/** Makes for a place, to be there by the next step of the caravans. */
	public void sail(Route.Place place) {
		heading = new Vec3((place.x() - getX()) / Field.PACE, 0, (place.z() - getZ()) / Field.PACE);
	}

	@Override
	public void tick() {
		if (heading != null && !level().isClientSide()) {
			setDeltaMovement(Math.clamp(heading.x, -0.6, 0.6), getDeltaMovement().y, Math.clamp(heading.z, -0.6, 0.6));

			if (heading.horizontalDistanceSqr() > 0.002) {
				setYRot(Mth.rotLerp(0.15F, getYRot(), (float) Math.toDegrees(Math.atan2(-heading.x, heading.z))));
			}

			setPaddleState(true, true);
		}

		super.tick();
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 at) {
		return InteractionResult.PASS;
	}
}
