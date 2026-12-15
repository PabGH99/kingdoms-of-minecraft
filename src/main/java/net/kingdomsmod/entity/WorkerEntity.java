package net.kingdomsmod.entity;

import java.util.EnumSet;

import net.kingdomsmod.labour.Party;
import net.kingdomsmod.labour.Worker;
import net.kingdomsmod.realm.Crews;
import net.kingdomsmod.realm.Garrison;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.work.Diplomacy;
import net.kingdomsmod.work.Labour;
import net.kingdomsmod.work.Profession;
import net.kingdomsmod.work.Profession.Activity;
import net.kingdomsmod.work.Workplaces;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * One of the settlement's workers, seen at work (GDD 7.1). What he does is a faithful picture of the
 * books, which are kept in {@link net.kingdomsmod.labour.Workforce}: he never produces goods himself.
 */
public class WorkerEntity extends Subject {
	private static final EntityDataAccessor<String> TRADE = SynchedEntityData.defineId(WorkerEntity.class, EntityDataSerializers.STRING);
	private static final double WALK = 0.75;

	private int workerId;
	private @Nullable Profession profession;
	/** Seconds since he should have left. */
	private int overdue;

	public WorkerEntity(EntityType<? extends WorkerEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 20)
				.add(Attributes.MOVEMENT_SPEED, 0.33)
				.add(Attributes.ATTACK_DAMAGE, 2)
				.add(Attributes.FOLLOW_RANGE, 40);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(TRADE, Worker.IDLE);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.1, false));
		goalSelector.addGoal(1, new PanicGoal(this, 1.3) {
			@Override
			public boolean canUse() {
				return !isGuard() && super.canUse();
			}
		});
		goalSelector.addGoal(2, new OpenDoorGoal(this, true));
		goalSelector.addGoal(3, new LeaveGoal());
		goalSelector.addGoal(4, new WorkGoal(this));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 6));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this, Subject.class) {
			@Override
			public boolean canUse() {
				return isGuard() && super.canUse();
			}
		});
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
				(target, level) -> isGuard() && target instanceof Enemy && !(target instanceof Creeper)));
	}

	// --- identity -------------------------------------------------------------------------------

	public String trade() {
		return entityData.get(TRADE);
	}

	public int workerId() {
		return workerId;
	}

	@Nullable Profession profession() {
		return profession;
	}

	private @Nullable Worker worker() {
		Settlement settlement = settlement();
		return settlement == null ? null : settlement.workforce.worker(workerId);
	}

	public void embody(ServerLevel level, Settlement settlement, Worker worker) {
		serve(settlement);
		workerId = worker.id;
		take(level, worker.trade());
	}

	protected final void take(ServerLevel level, String trade) {
		profession = Labour.profession(level.getServer(), trade);
		entityData.set(TRADE, trade);
		hold(profession == null ? ItemStack.EMPTY : new ItemStack(profession.tool()));

		if (!isGuard()) {
			// Whoever lays down the sword also drops the fight he was in.
			setTarget(null);
		}
	}

	/** Whether his place is now somewhere players cannot see: in bed, or on the road with an expedition. */
	private boolean shouldLeave(Worker worker) {
		return worker.isAway() || !isGuard() && !Crews.isWorkTime((ServerLevel) level());
	}

	void hold(ItemStack stack) {
		setItemSlot(EquipmentSlot.MAINHAND, stack);
		setDropChance(EquipmentSlot.MAINHAND, 0);
	}

	private boolean isGuard() {
		return profession != null && profession.work().activity() == Activity.PATROL;
	}

	@Override
	protected boolean isEnlisted(Settlement settlement) {
		Worker worker = settlement.workforce.worker(workerId);
		return worker != null && getUUID().equals(worker.body);
	}

	@Override
	protected void strikeOff(Settlement settlement) {
		Worker worker = settlement.workforce.worker(workerId);

		if (worker != null) {
			worker.body = null;
			KingdomsState.get(((ServerLevel) level()).getServer()).setDirty();
		}
	}

	@Override
	protected Component getTypeName() {
		return Profession.name(trade());
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);

		if (tickCount % 20 == 5 && !isRemoved()) {
			Worker worker = worker();

			// New orders from the ruler, or just loaded from disk.
			if (worker != null && (!worker.trade().equals(trade()) || profession == null && !worker.trade().isEmpty())) {
				take(level, worker.trade());
			}

			overdue = worker != null && shouldLeave(worker) ? overdue + 1 : 0;

			// Fights, cliffs and locked doors must not keep anybody up all night.
			if (overdue > 60) {
				discard();
			}
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("worker", workerId);
		output.putString("trade", trade());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		workerId = input.getIntOr("worker", 0);
		entityData.set(TRADE, input.getStringOr("trade", Worker.IDLE));
	}

	// --- dealing with others --------------------------------------------------------------------

	@Override
	public boolean canAttack(LivingEntity target) {
		return !(target instanceof Player) && !(target instanceof Subject) && !(target instanceof AbstractVillager) && super.canAttack(target);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		boolean hurt = super.hurtServer(level, source, damage);
		Settlement settlement = settlement();
		Realm realm = realm();

		if (hurt && source.getEntity() instanceof ServerPlayer culprit && settlement != null && realm != null && !realm.isRuledBy(culprit.getUUID())) {
			Garrison.alarm(settlement, culprit);
		}

		return hurt;
	}

	@Override
	public void die(DamageSource source) {
		boolean first = !dead && !isRemoved();
		super.die(source);

		if (first && level() instanceof ServerLevel level) {
			Settlement settlement = settlement();

			if (settlement != null && isEnlisted(settlement)) {
				reportDeath(level, settlement, source);
			}
		}
	}

	protected void reportDeath(ServerLevel level, Settlement settlement, DamageSource source) {
		Crews.workerDied(level, settlement, settlement.workforce.worker(workerId));
		Diplomacy.murder(level.getServer(), settlement, source);
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		Worker worker = worker();

		if (player instanceof ServerPlayer && hand == InteractionHand.MAIN_HAND && worker != null) {
			Component trade = Profession.name(worker.trade());
			Component grade = Component.translatable(worker.grade().translationKey());
			player.sendOverlayMessage(worker.specialty().isEmpty() ? Component.translatable("message.kingdoms.worker", worker.name, trade, grade)
					: Component.translatable("message.kingdoms.worker.special", worker.name, trade, grade, Profession.specialty(worker.trade(), worker.specialty())));
			return InteractionResult.SUCCESS_SERVER;
		}

		return super.mobInteract(player, hand);
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.VILLAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.VILLAGER_DEATH;
	}

	boolean isNear(BlockPos pos, double distance) {
		double dx = getX() - pos.getX() - 0.5;
		double dz = getZ() - pos.getZ() - 0.5;
		return dx * dx + dz * dz <= distance * distance && Math.abs(pos.getY() - getY()) < 2.5;
	}

	void walkTo(BlockPos pos) {
		getNavigation().moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, WALK);
	}

	// --- going away -----------------------------------------------------------------------------

	/** Walks off and leaves the stage: to bed at night, out of town with an expedition. */
	private final class LeaveGoal extends Goal {
		private static final int PATIENCE = 20 * 40;
		private static final int EDGE = 72;

		private @Nullable BlockPos exit;
		private int left;

		private LeaveGoal() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			Worker worker = worker();
			return worker != null && shouldLeave(worker);
		}

		@Override
		public void start() {
			ServerLevel level = (ServerLevel) level();
			Settlement settlement = settlement();
			Worker worker = worker();
			left = PATIENCE;

			if (!worker.isAway()) {
				exit = Workplaces.bedside(level, settlement);
				return;
			}

			Party party = settlement.workforce.parties().stream().filter(each -> each.members.contains(workerId)).findFirst().orElse(null);
			BlockPos center = settlement.site.center();
			double angle = party == null ? 0 : Math.atan2(party.z - center.getZ(), party.x - center.getX());
			int x = center.getX() + (int) (Math.cos(angle) * EDGE);
			int z = center.getZ() + (int) (Math.sin(angle) * EDGE);
			exit = level.hasChunk(x >> 4, z >> 4) ? level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)) : null;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			if (--left <= 0 || exit == null && left < PATIENCE - 100 || exit != null && isNear(exit, 2)) {
				discard();
			} else if (exit != null && left % 10 == 0 && getNavigation().isDone()) {
				walkTo(exit);
			}
		}
	}
}
