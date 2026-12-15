package net.kingdomsmod.entity;

import net.kingdomsmod.diplomacy.Shipment;
import net.kingdomsmod.realm.Caravans;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.work.Goods;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The merchant at the head of a caravan. He is never saved: the books know where the caravan is, and make him again. */
public class GuideEntity extends WorkerEntity {
	private static final String TRADE = "kingdoms:merchant";

	private int shipmentId;

	public GuideEntity(EntityType<? extends GuideEntity> type, Level level) {
		super(type, level);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new OpenDoorGoal(this, true));
		goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 8));
	}

	public int shipmentId() {
		return shipmentId;
	}

	public void lead(ServerLevel level, Settlement home, int shipment) {
		serve(home);
		shipmentId = shipment;
		take(level, TRADE);
	}

	public void walkTo(Vec3 place) {
		getNavigation().moveTo(place.x, place.y, place.z, 1.0);
	}

	@Override
	protected boolean isEnlisted(Settlement settlement) {
		return Caravans.isGuide(this);
	}

	@Override
	protected void strikeOff(Settlement settlement) {
	}

	@Override
	protected void reportDeath(ServerLevel level, Settlement settlement, DamageSource source) {
		Caravans.guideDied(level, this, source.getEntity() instanceof ServerPlayer player ? player : null);
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer && hand == InteractionHand.MAIN_HAND && level() instanceof ServerLevel level) {
			KingdomsState state = KingdomsState.get(level.getServer());
			Shipment shipment = state.diplomacy().shipment(shipmentId);
			Settlement home = shipment == null ? null : state.settlement(shipment.home);
			Settlement target = shipment == null ? null : state.settlement(shipment.target);

			if (home != null && target != null) {
				Component load = shipment.cargo.isEmpty() ? Component.translatable("message.kingdoms.caravan.empty") : Goods.list(shipment.cargo);
				player.sendOverlayMessage(shipment.back ? Component.translatable("message.kingdoms.caravan.guide.back", target.name, home.name, load)
						: Component.translatable("message.kingdoms.caravan.guide", home.name, target.name, load));
			}

			return InteractionResult.SUCCESS_SERVER;
		}

		return super.mobInteract(player, hand);
	}
}
