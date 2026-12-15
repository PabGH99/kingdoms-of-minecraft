package net.kingdomsmod.entity;

import net.kingdomsmod.court.Court;
import net.kingdomsmod.court.Kin;
import net.kingdomsmod.court.Noble;
import net.kingdomsmod.net.KingdomsNetwork;
import net.kingdomsmod.realm.Courtiers;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.work.Courts;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Somebody of the court: a relative of the ruler or a noble. Never saved: the books know who he is, and he is made again. */
public class CourtierEntity extends Subject {
	/** Whether he is a noble, and not of the ruling house. */
	private static final EntityDataAccessor<Boolean> NOBLE = SynchedEntityData.defineId(CourtierEntity.class, EntityDataSerializers.BOOLEAN);
	private static final double CHILD = 0.62;

	private int person;

	public CourtierEntity(EntityType<? extends CourtierEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 24).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 16);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(NOBLE, false);
	}

	public boolean isNoble() {
		return entityData.get(NOBLE);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new PanicGoal(this, 1.2));
		goalSelector.addGoal(3, new OpenDoorGoal(this, true));
		goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.8));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.6));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
	}

	public int person() {
		return person;
	}

	public void embody(Settlement home, Kin kin) {
		serve(home);
		person = kin.id;
		setCustomName(Component.literal(kin.fullName()));
		getAttribute(Attributes.SCALE).setBaseValue(kin.isAdult() ? 1 : CHILD);
	}

	public void embody(Settlement home, Noble noble) {
		serve(home);
		person = noble.id;
		entityData.set(NOBLE, true);
		setCustomName(Component.translatable("entity.kingdoms.courtier.titled", Component.translatable(noble.title().translationKey()), noble.fullName()));
	}

	@Override
	protected boolean isEnlisted(Settlement settlement) {
		return Courtiers.isThere(this);
	}

	@Override
	protected void strikeOff(Settlement settlement) {
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer serverPlayer) || hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.SUCCESS;
		}

		Realm realm = realm();

		if (realm == null) {
			return InteractionResult.PASS;
		}

		KingdomsState state = KingdomsState.get(serverPlayer.level().getServer());
		Court court = Courts.of(state, realm);
		Noble noble = court.noble(person);
		Kin kin = court.kin(person);
		boolean own = realm.isRuledBy(player.getUUID());
		String words = noble != null ? own ? noble.loyalty() >= 60 ? "loyal" : noble.loyalty() >= 35 ? "cool" : "cold" : "stranger" : kin != null && !kin.isAdult() ? "child" : "kin";
		getLookControl().setLookAt(player);
		player.sendSystemMessage(Component.translatable("message.kingdoms.king.speech", getDisplayName(), Component.translatable("message.kingdoms.courtier." + words)));
		playSound(SoundEvents.VILLAGER_TRADE, getSoundVolume(), getVoicePitch());

		if (own) {
			KingdomsNetwork.openCourt(serverPlayer, realm, person);
		}

		return InteractionResult.SUCCESS_SERVER;
	}

	@Override
	public void die(DamageSource source) {
		boolean first = !dead && !isRemoved();
		super.die(source);

		if (first && level() instanceof ServerLevel level && realm() != null) {
			KingdomsState state = KingdomsState.get(level.getServer());
			Player killer = getKillCredit() instanceof Player player ? player : null;
			Courts.killed(level.getServer(), state, realm(), person, killer == null ? null : state.realmRuledBy(killer.getUUID()), killer == null ? "" : killer.getGameProfile().name());
		}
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
}
