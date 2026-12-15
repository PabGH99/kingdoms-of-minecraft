package net.kingdomsmod.entity;

import java.util.Locale;
import java.util.EnumSet;
import java.util.Optional;

import net.kingdomsmod.block.ThroneBlock;
import net.kingdomsmod.item.CrownItem;
import net.kingdomsmod.diplomacy.Relation;
import net.kingdomsmod.net.KingdomsNetwork;
import net.kingdomsmod.realm.Garrison;
import net.kingdomsmod.realm.Government;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The villager who wears the crown (GDD ch. 5). Holds court by day, and bleeds like anyone. */
public class KingEntity extends Subject {
	/** Stays on his feet for this long after being attacked. */
	private static final int ALERT_TICKS = 200;

	private int alertUntil;

	public KingEntity(EntityType<? extends KingEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 50)
				.add(Attributes.ARMOR, 8)
				.add(Attributes.MOVEMENT_SPEED, 0.32)
				.add(Attributes.ATTACK_DAMAGE, 3)
				.add(Attributes.FOLLOW_RANGE, 24);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.1, true));
		goalSelector.addGoal(2, new HoldCourtGoal());
		goalSelector.addGoal(3, new OpenDoorGoal(this, true));
		goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.9));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this, Subject.class));
	}

	/** Dresses a freshly crowned villager. The crown itself only falls to a player who kills him. */
	public void enthrone(Realm realm) {
		setItemSlot(EquipmentSlot.HEAD, CrownItem.of(realm));
		setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SWORD));
		setDropChance(EquipmentSlot.HEAD, 0);
		setDropChance(EquipmentSlot.MAINHAND, 0);
		setCustomName(Component.translatable("entity.kingdoms.king.titled", realm.ruler.fullName()));
	}

	@Override
	protected boolean isEnlisted(Settlement settlement) {
		Realm realm = realm();
		return realm != null && realm.ruler != null && realm.ruler.entity().filter(getUUID()::equals).isPresent();
	}

	@Override
	protected void strikeOff(Settlement settlement) {
		Realm realm = realm();
		realm.ruler = new net.kingdomsmod.realm.Ruler(realm.ruler.name(), realm.ruler.dynasty(), realm.ruler.player(), Optional.empty(), realm.ruler.crownedOnDay());
		KingdomsState.get(((ServerLevel) level()).getServer()).setDirty();
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer serverPlayer) || hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.SUCCESS;
		}

		Realm realm = realm();

		if (realm == null || getTarget() != null) {
			return InteractionResult.PASS;
		}

		getLookControl().setLookAt(player);
		KingdomsState state = KingdomsState.get(serverPlayer.level().getServer());
		Realm own = state.realmRuledBy(player.getUUID());
		Relation.Mood mood = own == null ? Relation.Mood.NEUTRAL : Relation.Mood.of(state.diplomacy().trust(own.id, realm.id));
		// Between equals what has happened so far counts more than character.
		player.sendSystemMessage(Component.translatable("message.kingdoms.king.speech", getDisplayName(),
				Component.translatable(mood == Relation.Mood.NEUTRAL ? "message.kingdoms.king.greeting." + realm.personality.id() : "message.kingdoms.king.mood." + mood.name().toLowerCase(Locale.ROOT))));
		playSound(SoundEvents.VILLAGER_TRADE, getSoundVolume(), getVoicePitch());

		if (own == null || own == realm) {
			KingdomsNetwork.openRegister(serverPlayer, realm);
		} else {
			KingdomsNetwork.openDiplomacy(serverPlayer, own, realm);
		}

		return InteractionResult.SUCCESS_SERVER;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		boolean hurt = super.hurtServer(level, source, damage);

		if (hurt) {
			alertUntil = tickCount + ALERT_TICKS;
			stopRiding();

			if (source.getEntity() instanceof ServerPlayer culprit && settlement() != null) {
				Garrison.alarm(settlement(), culprit);
			}
		}

		return hurt;
	}

	@Override
	public void die(DamageSource source) {
		boolean first = !dead && !isRemoved();
		super.die(source);

		if (first && level() instanceof ServerLevel level) {
			LivingEntity killer = getKillCredit();
			Government.kingDied(level, this, killer instanceof Player player ? player : null);
		}
	}

	private boolean isCourtInSession() {
		return level().isBrightOutside() && tickCount >= alertUntil && getTarget() == null;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.VILLAGER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.VILLAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.VILLAGER_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.75F;
	}

	/** Walks to the throne in the morning and sits there until nightfall or trouble. */
	private final class HoldCourtGoal extends Goal {
		private int recheck;

		private HoldCourtGoal() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		private BlockPos throne() {
			Settlement settlement = settlement();
			return settlement == null ? null : settlement.site.palace().map(palace -> palace.throne()).orElse(null);
		}

		private boolean isThroneThere(BlockPos throne) {
			return throne != null && level().isLoaded(throne) && level().getBlockState(throne).getBlock() instanceof ThroneBlock;
		}

		@Override
		public boolean canUse() {
			if (isPassenger()) {
				return true;
			}

			if (!isCourtInSession() || --recheck > 0) {
				return false;
			}

			recheck = reducedTickDelay(60);
			BlockPos throne = throne();
			return isThroneThere(throne) && !ThroneBlock.isOccupied((ServerLevel) level(), throne);
		}

		@Override
		public boolean canContinueToUse() {
			return isCourtInSession() && (isPassenger() || isThroneThere(throne()));
		}

		@Override
		public void tick() {
			BlockPos throne = throne();

			if (isPassenger() || throne == null) {
				return;
			}

			BlockState state = level().getBlockState(throne);

			if (!(state.getBlock() instanceof ThroneBlock)) {
				return;
			}

			Vec3 front = Vec3.atBottomCenterOf(throne.relative(state.getValue(ThroneBlock.FACING)));

			if (position().distanceToSqr(front) < 2.5 || throne.closerToCenterThan(position(), 1.8)) {
				getNavigation().stop();
				ThroneBlock.sit((ServerLevel) level(), throne, state, KingEntity.this);
			} else if (getNavigation().isDone()) {
				getNavigation().moveTo(front.x, front.y, front.z, 0.8);
			}
		}

		@Override
		public void stop() {
			stopRiding();
			getNavigation().stop();
		}
	}
}
