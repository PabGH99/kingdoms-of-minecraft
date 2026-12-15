package net.kingdomsmod.entity;

import java.util.EnumSet;

import net.kingdomsmod.army.Army;
import net.kingdomsmod.army.Role;
import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.army.Temper;
import net.kingdomsmod.army.Unit;
import net.kingdomsmod.net.KingdomsNetwork;
import net.kingdomsmod.realm.Garrison;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Trait;
import net.kingdomsmod.work.Campaign;
import net.kingdomsmod.work.Diplomacy;
import net.kingdomsmod.work.Military;
import net.kingdomsmod.work.Wars;
import net.kingdomsmod.work.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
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
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The body of one of the people in the {@link Army} of a settlement. At home his post is his home
 * position; with a company on the move he keeps his place in the ranks, given to him twice a second
 * by {@link net.kingdomsmod.realm.Field}.
 */
public class SoldierEntity extends Subject {
	/**
	 * A place in the ranks.
	 *
	 * @param x         where the company is
	 * @param leash     how far from there he may go after an enemy
	 * @param escorting whether the company goes with the sovereign, and takes part in his quarrels
	 */
	public record Place(Vec3 spot, float yaw, double x, double z, double leash, boolean escorting) {
	}

	/** Ranks, as clients know them. */
	public static final int SOLDIER = 0;
	public static final int CAPTAIN = 1;
	public static final int GENERAL = 2;

	private static final EntityDataAccessor<String> UNIT = SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Integer> RANK = SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.INT);
	private static final float BOW_RANGE = 20;
	private static final double SPEED = 0.33;
	private static final double NEAR_SOVEREIGN = 24;
	private static final String WAR_HORSE = "kingdoms_war_horse";
	/** What is learnt from defeating somebody. */
	private static final double VICTORY = 0.8;

	private int soldierId;
	private @Nullable UnitType type;
	private @Nullable Place place;
	/** Whom he fights for his sovereign's sake. */
	private @Nullable LivingEntity quarrel;
	private double force = 1;
	/** Null until the first look at the books. */
	private @Nullable Unit stats;
	private double poison;

	public SoldierEntity(EntityType<? extends SoldierEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 26)
				.add(Attributes.MOVEMENT_SPEED, SPEED)
				.add(Attributes.ATTACK_DAMAGE, 2)
				.add(Attributes.FOLLOW_RANGE, 28);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(UNIT, "");
		builder.define(RANK, SOLDIER);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new ShootGoal());
		goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1, false) {
			@Override
			public boolean canUse() {
				return !isArcher() && super.canUse();
			}

			@Override
			public boolean canContinueToUse() {
				return !isArcher() && super.canContinueToUse();
			}
		});
		goalSelector.addGoal(3, new OpenDoorGoal(this, true));
		goalSelector.addGoal(3, new RankGoal());
		goalSelector.addGoal(4, new EscortGoal());
		goalSelector.addGoal(5, new MoveTowardsRestrictionGoal(this, 0.9));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.6, 0.002F) {
			@Override
			public boolean canUse() {
				return getHomeRadius() > 2 && super.canUse();
			}
		});
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			protected void alertOther(Mob mob, LivingEntity culprit) {
				// The same class of mob fights on the other side too.
				if (mob instanceof Subject subject && isComrade(subject) && subject.canAttack(culprit)) {
					super.alertOther(mob, culprit);
				}
			}
		}.setAlertOthers());
		targetSelector.addGoal(2, new DefendSovereignGoal());
		targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
				(target, level) -> (Garrison.isWanted(settlementId(), target) || isEnemyRuler(target)) && isInReach(target)));
		targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, SoldierEntity.class, 10, true, false, (target, level) -> isFoe((SoldierEntity) target) && isInReach(target)));
		targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
				(target, level) -> target instanceof Enemy && (isArcher() || !(target instanceof Creeper)) && isInReach(target)));
	}

	// --- identity -------------------------------------------------------------------------------

	public String unit() {
		return entityData.get(UNIT);
	}

	public int rank() {
		return entityData.get(RANK);
	}

	public @Nullable Soldier soldier() {
		Settlement settlement = settlement();
		return settlement == null ? null : settlement.army.soldier(soldierId);
	}

	public void embody(ServerLevel level, Settlement settlement, Soldier soldier) {
		serve(settlement);
		soldierId = soldier.id;
		refresh(level, settlement, soldier);
		setHealth(getMaxHealth());
	}

	/** Brings looks, gear and strength in line with the books. */
	private void refresh(ServerLevel level, Settlement settlement, Soldier soldier) {
		Army army = settlement.army;

		if (type == null || !unit().equals(soldier.unit())) {
			boolean promoted = type != null;
			type = Military.type(level.getServer(), soldier.unit());
			entityData.set(UNIT, soldier.unit());
			takeGear();

			if (promoted) {
				dismount(level);
				mountUp(level);
			}
		}

		entityData.set(RANK, army.general() == soldier ? GENERAL : army.isCaptain(soldier) ? CAPTAIN : SOLDIER);
		setCustomName(rank() == SOLDIER ? null : Component.translatable(rank() == GENERAL ? "entity.kingdoms.general" : "entity.kingdoms.captain", soldier.name));

		if (type != null) {
			stats = type.stats().with(Trait.of(settlement.culture));
			poison = stats.hired() ? 0 : Trait.of(settlement.culture).poison();
			Squad squad = army.squad(soldier.squad());
			double might = soldier.experience().might() * (rank() == GENERAL ? 1.3 : rank() == CAPTAIN ? 1.15 : 1);
			double health = stats.health() * might * (1 + army.influence(soldier, Temper::health));
			force = might * (1 + army.influence(soldier, Temper::damage)) * (squad != null && squad.isHungry() ? 0.75 : 1);

			if (Math.abs(getAttributeValue(Attributes.MAX_HEALTH) - health) > 0.01) {
				float part = getHealth() / getMaxHealth();
				getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
				setHealth(part * getMaxHealth());
			}

			getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(stats.damage() * force);
			// Mobs cover ground with the square of this number.
			getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(SPEED * Math.sqrt((stats.mounted() ? 1 : stats.pace()) * (1 + army.influence(soldier, Temper::pace))));
		}
	}

	private void takeGear() {
		for (EquipmentSlot slot : EquipmentSlot.VALUES) {
			if (slot != EquipmentSlot.BODY && slot != EquipmentSlot.SADDLE) {
				Item item = type == null ? null : type.gear().get(slot);
				setItemSlot(slot, item == null ? ItemStack.EMPTY : new ItemStack(item));
				setDropChance(slot, 0.02F);
			}
		}
	}

	public boolean isArcher() {
		return getMainHandItem().getItem() instanceof ProjectileWeaponItem;
	}

	@Override
	protected boolean isEnlisted(Settlement settlement) {
		Soldier soldier = settlement.army.soldier(soldierId);
		return soldier != null && getUUID().equals(soldier.body);
	}

	@Override
	protected void strikeOff(Settlement settlement) {
		Soldier soldier = settlement.army.soldier(soldierId);

		if (soldier != null) {
			soldier.body = null;
			KingdomsState.get(((ServerLevel) level()).getServer()).setDirty();
		}
	}

	@Override
	protected Component getTypeName() {
		return UnitType.name(unit());
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);

		if (tickCount % 20 == 5 && !isRemoved()) {
			Settlement settlement = settlement();
			Soldier soldier = soldier();

			if (soldier != null) {
				refresh(level, settlement, soldier);
			}

			if (getTarget() != null && !isInReach(getTarget())) {
				setTarget(null);
			}

			if (tickCount % 100 == 5 && getTarget() == null && getHealth() < getMaxHealth()) {
				heal(1);
			}
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("soldier", soldierId);
		output.putString("unit", unit());
		output.putInt("rank", rank());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		soldierId = input.getIntOr("soldier", 0);
		entityData.set(UNIT, input.getStringOr("unit", ""));
		entityData.set(RANK, input.getIntOr("rank", SOLDIER));

		if (level() instanceof ServerLevel level) {
			type = Military.type(level.getServer(), unit());
		}
	}

	// --- where he belongs -----------------------------------------------------------------------

	/** Guard duty at home. */
	public void station(BlockPos post, int radius) {
		if (place != null || !post.equals(getHomePosition()) || getHomeRadius() != radius) {
			place = null;
			setHomeTo(post, radius);
		}
	}

	/** Takes his place in a company on the move. */
	public void fallIn(Place place) {
		this.place = place;
		clearHome();
	}

	public void fallOut() {
		place = null;
	}

	public double distanceToPlace() {
		return place == null ? 0 : place.spot.distanceTo(position());
	}

	/** Somebody who cannot find the way is spared the search. */
	public void catchUp() {
		if (place != null) {
			getNavigation().stop();
			getRootVehicle().teleportTo(place.spot.x, place.spot.y, place.spot.z);
		}
	}

	/** Nobody leaves his company behind to chase a zombie over the hills. */
	private boolean isInReach(Entity target) {
		return place == null || Math.hypot(target.getX() - place.x, target.getZ() - place.z) <= place.leash + (target == getTarget() ? 8 : 0);
	}

	// --- riding ---------------------------------------------------------------------------------

	/** What his kind can do, as his own people train them. */
	private Unit stats() {
		return stats == null ? type.stats() : stats;
	}

	public void mountUp(ServerLevel level) {
		if (type == null || !type.stats().mounted() || isPassenger()) {
			return;
		}

		Horse horse = EntityTypes.HORSE.create(level, EntitySpawnReason.EVENT);
		horse.snapTo(getX(), getY(), getZ(), getYRot(), 0);
		horse.finalizeSpawn(level, level.getCurrentDifficultyAt(blockPosition()), EntitySpawnReason.EVENT, null);
		horse.setAge(0);
		horse.setTamed(true);
		horse.setPersistenceRequired();
		horse.addTag(WAR_HORSE);
		horse.getAttribute(Attributes.MAX_HEALTH).setBaseValue(28);
		horse.setHealth(28);
		horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(SPEED * Math.sqrt(stats().pace()));
		horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
		Item armour = type.gear().get(EquipmentSlot.BODY);

		if (armour != null) {
			horse.setItemSlot(EquipmentSlot.BODY, new ItemStack(armour));
		}

		horse.setDropChance(EquipmentSlot.SADDLE, 0);
		horse.setDropChance(EquipmentSlot.BODY, 0);

		if (level.addFreshEntity(horse)) {
			startRiding(horse, true, false);
		}
	}

	private static boolean isWarHorse(@Nullable Entity vehicle) {
		return vehicle != null && vehicle.entityTags().contains(WAR_HORSE);
	}

	private void dismount(ServerLevel level) {
		if (isWarHorse(getVehicle())) {
			Entity horse = getVehicle();
			stopRiding();
			horse.discard();
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		// The horse comes and goes with its rider.
		if (reason == RemovalReason.DISCARDED && !isRemoved() && level() instanceof ServerLevel level) {
			dismount(level);
		}

		super.remove(reason);
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean charging = getControlledVehicle() != null && getVehicle().getDeltaMovement().horizontalDistanceSqr() > 0.02;

		if (charging) {
			getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(stats().damage() * force * 1.6);
		}

		boolean hurt = super.doHurtTarget(level, target);

		if (charging) {
			getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(stats().damage() * force);
		}

		return hurt;
	}

	// --- friends and enemies --------------------------------------------------------------------

	private boolean isComrade(Subject other) {
		Realm own = realm();
		Realm their = other.realm();
		return own != null && their != null && (own == their || state().wars().areComrades(own.id, their.id));
	}

	private KingdomsState state() {
		return KingdomsState.get(((ServerLevel) level()).getServer());
	}

	/** A soldier of a realm his own is at war with. */
	private boolean isFoe(SoldierEntity other) {
		return Wars.areAtWar(state(), realm(), other.realm());
	}

	/** A player who rules a realm at war with his own, and has come in person. */
	private boolean isEnemyRuler(Entity other) {
		return Wars.areAtWar(state(), realm(), state().realmRuledBy(other.getUUID()));
	}

	/** The ruler of his realm, if close enough to be looked after. */
	private @Nullable LivingEntity sovereign() {
		Realm realm = realm();

		if (realm == null || realm.ruler == null || !(level() instanceof ServerLevel level)) {
			return null;
		}

		Entity ruler = realm.ruler.isPlayer() ? Military.sovereign(level.getServer(), realm) : realm.ruler.entity().map(level::getEntity).orElse(null);
		return ruler instanceof LivingEntity living && living.isAlive() && living.distanceToSqr(this) < NEAR_SOVEREIGN * NEAR_SOVEREIGN ? living : null;
	}

	@Override
	public boolean canAttack(LivingEntity target) {
		if (target instanceof AbstractVillager || target instanceof IronGolem) {
			return false;
		}

		if (target instanceof Subject subject) {
			return isEnemy(subject) && super.canAttack(target);
		}

		Realm realm = target instanceof Player ? realm() : null;
		return (realm == null || !realm.isRuledBy(target.getUUID())) && super.canAttack(target);
	}

	/** Soldiers of an enemy, and whoever has begun a quarrel. Kings are only fought by those who go for them in person. */
	private boolean isEnemy(Subject other) {
		if (isComrade(other)) {
			return false;
		}

		SoldierEntity soldier = other instanceof SoldierEntity each ? each : null;

		if (other == quarrel || soldier != null && (isFoe(soldier) || soldier.quarrel == this)) {
			return true;
		}

		// Whom he goes for, as it stands: asking whether he still may would make him ask the same about this one, and so on for ever.
		LivingEntity aim = other.getTargetUnchecked();

		if (aim == this) {
			// Two who fight only because the other one does, when their war is over, lower their swords.
			return soldier == null || getTargetUnchecked() != soldier;
		}

		return aim instanceof Subject victim && isComrade(victim);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		// Arrows fly over the heads of friends.
		if (source.getEntity() instanceof SoldierEntity friend && friend != this && isComrade(friend)) {
			return false;
		}

		boolean hurt = super.hurtServer(level, source, damage);

		if (hurt && source.getEntity() instanceof ServerPlayer culprit && canAttack(culprit)) {
			Settlement settlement = settlement();

			if (settlement != null) {
				Garrison.alarm(settlement, culprit);
			}
		}

		return hurt;
	}

	@Override
	public boolean killedEntity(ServerLevel level, LivingEntity victim, DamageSource source) {
		Soldier soldier = soldier();

		if (soldier != null && (victim instanceof Enemy || victim instanceof Subject || victim instanceof Player)) {
			soldier.learn(VICTORY);
		}

		return super.killedEntity(level, victim, source);
	}

	@Override
	public void die(DamageSource source) {
		boolean first = !dead && !isRemoved();
		super.die(source);

		if (first && level() instanceof ServerLevel level) {
			Settlement settlement = settlement();

			// His horse runs off. Whoever catches it may keep it.
			if (isWarHorse(getVehicle()) && getVehicle() instanceof Horse horse) {
				horse.removeTag(WAR_HORSE);
				horse.setTamed(false);
			}

			if (settlement != null && isEnlisted(settlement)) {
				Garrison.soldierDied(level, settlement, settlement.army.soldier(soldierId));
				Diplomacy.murder(level.getServer(), settlement, source);
				Campaign.bury(state(), realm(), source.getEntity() instanceof Subject killer ? killer.realm() : source.getEntity() instanceof Player killer ? state().realmRuledBy(killer.getUUID()) : null);
			}
		}
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		Soldier soldier = soldier();

		if (player instanceof ServerPlayer visitor && hand == InteractionHand.MAIN_HAND && soldier != null && getTarget() == null) {
			Settlement settlement = settlement();
			Realm realm = realm();

			if (realm == null || !realm.isRuledBy(player.getUUID())) {
				player.sendOverlayMessage(Component.translatable("message.kingdoms.soldier.halt", settlement.name));
			} else if (rank() != SOLDIER) {
				KingdomsNetwork.openArmy(visitor, realm, settlement);
			} else {
				player.sendOverlayMessage(Component.translatable("message.kingdoms.soldier.salute", soldier.name, UnitType.name(soldier.unit()), Component.translatable(soldier.experience().translationKey())));
			}

			return InteractionResult.SUCCESS_SERVER;
		}

		return super.mobInteract(player, hand);
	}

	// --- fighting -------------------------------------------------------------------------------

	private void shoot(LivingEntity target) {
		ItemStack bow = getMainHandItem();
		boolean crossbow = bow.is(Items.CROSSBOW);
		ItemStack ammunition = new ItemStack(Items.ARROW);
		ammunition.set(DataComponents.INTANGIBLE_PROJECTILE, net.minecraft.util.Unit.INSTANCE);
		AbstractArrow arrow = ProjectileUtil.getMobArrow(this, ammunition, 1.0F, bow);

		if (type != null) {
			arrow.setBaseDamage(stats().damage() * force);
		}

		if (poison > 0 && arrow instanceof Arrow tipped) {
			tipped.addEffect(new MobEffectInstance(MobEffects.POISON, (int) (poison * 20)));
		}

		double dx = target.getX() - getX();
		double dy = target.getY(0.3333333333333333) - arrow.getY();
		double dz = target.getZ() - getZ();
		double distance = Math.sqrt(dx * dx + dz * dz);

		if (level() instanceof ServerLevel level) {
			Projectile.spawnProjectileUsingShoot(arrow, level, ammunition, dx, dy + distance * 0.2, dz, 1.6F, 6);
		}

		playSound(crossbow ? SoundEvents.CROSSBOW_SHOOT : SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (getRandom().nextFloat() * 0.4F + 0.8F));
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return type != null && type.stats().hired() ? SoundEvents.PILLAGER_HURT : SoundEvents.VILLAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return type != null && type.stats().hired() ? SoundEvents.PILLAGER_DEATH : SoundEvents.VILLAGER_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.9F;
	}

	/** Goes after whoever raises a hand against the sovereign and, when out with him, whoever he fights. */
	private final class DefendSovereignGoal extends Goal {
		private DefendSovereignGoal() {
			setFlags(EnumSet.of(Flag.TARGET));
		}

		private @Nullable LivingEntity culprit() {
			LivingEntity ruler = sovereign();

			if (ruler == null) {
				return null;
			}

			LivingEntity attacker = ruler.getLastHurtByMob();

			if (isFairGame(attacker, ruler)) {
				return attacker;
			}

			LivingEntity victim = place != null && place.escorting && ruler.tickCount - ruler.getLastHurtMobTimestamp() < 100 ? ruler.getLastHurtMob() : null;
			return isFairGame(victim, ruler) ? victim : null;
		}

		/** Beasts and people of the realm are none of his business. */
		private boolean isFairGame(@Nullable LivingEntity other, LivingEntity ruler) {
			return other != null && other != SoldierEntity.this && other.isAlive() && isInReach(other) && !other.isInvulnerable()
					&& (other instanceof Enemy || other instanceof Player || other instanceof Subject subject && !isComrade(subject) || other instanceof Mob mob && mob.getTarget() == ruler);
		}

		@Override
		public boolean canUse() {
			return tickCount % 5 == 0 && getTarget() == null && culprit() != null;
		}

		@Override
		public boolean canContinueToUse() {
			return getTarget() != null && getTarget() == quarrel && getTarget().isAlive() && isInReach(getTarget());
		}

		@Override
		public void start() {
			quarrel = culprit();

			if (quarrel != null && canAttack(quarrel)) {
				setTarget(quarrel);
			}
		}

		@Override
		public void stop() {
			quarrel = null;
			setTarget(null);
		}
	}

	/** Keeps his place while the company marches, and faces the right way when it stands. */
	private final class RankGoal extends Goal {
		private RankGoal() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return place != null && getTarget() == null;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void stop() {
			getNavigation().stop();
		}

		@Override
		public void tick() {
			if (place == null) {
				return;
			}

			double distance = distanceToPlace();

			if (distance > 1.4) {
				if (tickCount % 5 == 0) {
					// Those who fall behind run.
					getNavigation().moveTo(place.spot.x, place.spot.y, place.spot.z, distance > 10 ? 1.35 : distance > 4 ? 1.15 : 0.95);
				}

				return;
			}

			getNavigation().stop();
			double yaw = Math.toRadians(place.yaw);
			getLookControl().setLookAt(getX() - Math.sin(yaw) * 8, getEyeY(), getZ() + Math.cos(yaw) * 8, 20, 20);
			Entity body = getVehicle() == null ? SoldierEntity.this : getVehicle();
			float turn = net.minecraft.util.Mth.rotLerp(0.2F, body.getYRot(), place.yaw);
			body.setYRot(turn);
			body.setYBodyRot(turn);
		}
	}

	/** A few royal guards never let a player who reigns here walk around town alone. */
	private final class EscortGoal extends Goal {
		private EscortGoal() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		private @Nullable LivingEntity charge() {
			if (place != null || getTarget() != null || type == null || type.stats().role() != Role.GUARD) {
				return null;
			}

			Settlement settlement = settlement();
			Soldier soldier = soldier();
			return soldier != null && sovereign() instanceof Player player && !player.isSpectator() && settlement.covers(player.blockPosition()) && Military.isEscort(settlement, soldier) ? player : null;
		}

		@Override
		public boolean canUse() {
			return tickCount % 10 == 0 && charge() != null && distanceToSqr(charge()) > 25;
		}

		@Override
		public boolean canContinueToUse() {
			LivingEntity charge = charge();
			return charge != null && distanceToSqr(charge) > 9;
		}

		@Override
		public void tick() {
			if (charge() instanceof LivingEntity charge) {
				getNavigation().moveTo(charge, distanceToSqr(charge) > 100 ? 1.2 : 0.95);
			}
		}

		@Override
		public void stop() {
			getNavigation().stop();
		}
	}

	/** Shoots from where he stands, unless he is free to move: then he keeps the enemy at arm's length. */
	private final class ShootGoal extends Goal {
		private int drawn;
		private int seen;

		private ShootGoal() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return isArcher() && getTarget() != null && getTarget().isAlive();
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			setAggressive(true);
		}

		@Override
		public void stop() {
			setAggressive(false);
			stopUsingItem();
			drawn = 0;
			seen = 0;
		}

		@Override
		public void tick() {
			LivingEntity target = getTarget();

			if (target == null) {
				return;
			}

			boolean visible = getSensing().hasLineOfSight(target);
			double distance = distanceTo(target);
			boolean free = place != null || getHomeRadius() > 2;
			seen = visible ? seen + 1 : 0;
			getLookControl().setLookAt(target, 30, 30);

			if (visible && distance < 5 && free) {
				if (getNavigation().isDone()) {
					double dx = (getX() - target.getX()) / Math.max(0.1, distance);
					double dz = (getZ() - target.getZ()) / Math.max(0.1, distance);
					getNavigation().moveTo(getX() + dx * 6, getY(), getZ() + dz * 6, 1.0);
				}
			} else if (visible && distance <= BOW_RANGE) {
				getNavigation().stop();
			} else if (free && getNavigation().isDone()) {
				getNavigation().moveTo(target, 1.0);
			}

			if (seen < 5 || distance > BOW_RANGE) {
				drawn = 0;
				stopUsingItem();
				return;
			}

			if (!isUsingItem()) {
				startUsingItem(InteractionHand.MAIN_HAND);
			}

			if (++drawn >= 35) {
				drawn = 0;
				stopUsingItem();
				shoot(target);
			}
		}
	}
}
