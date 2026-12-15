package net.kingdomsmod.entity;

import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** A villager in the service of a settlement: wears its colours and lives by its allegiance. */
public abstract class Subject extends PathfinderMob {
	private static final EntityDataAccessor<Integer> FIELD_COLOR = SynchedEntityData.defineId(Subject.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> CHARGE_COLOR = SynchedEntityData.defineId(Subject.class, EntityDataSerializers.INT);

	private int settlementId;

	protected Subject(EntityType<? extends Subject> type, Level level) {
		super(type, level);
		getNavigation().setCanOpenDoors(true);
		setPersistenceRequired();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(FIELD_COLOR, DyeColor.RED.getId());
		builder.define(CHARGE_COLOR, DyeColor.YELLOW.getId());
	}

	public DyeColor fieldColor() {
		return DyeColor.byId(entityData.get(FIELD_COLOR));
	}

	public DyeColor chargeColor() {
		return DyeColor.byId(entityData.get(CHARGE_COLOR));
	}

	public void wear(Heraldry heraldry) {
		entityData.set(FIELD_COLOR, heraldry.field().getId());
		entityData.set(CHARGE_COLOR, heraldry.charge().getId());
	}

	public int settlementId() {
		return settlementId;
	}

	public void serve(Settlement settlement) {
		this.settlementId = settlement.id;
		wear(settlement.heraldry);
	}

	public @Nullable Settlement settlement() {
		return level() instanceof ServerLevel level ? KingdomsState.get(level.getServer()).settlement(settlementId) : null;
	}

	public @Nullable Realm realm() {
		Settlement settlement = settlement();
		return settlement == null || !(level() instanceof ServerLevel level) ? null : KingdomsState.get(level.getServer()).realmOf(settlement);
	}

	/** Whether the settlement still counts this very entity among its people. */
	protected abstract boolean isEnlisted(Settlement settlement);

	/** Called when the entity vanishes without dying, so that the settlement can replace it. */
	protected abstract void strikeOff(Settlement settlement);

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);

		if (tickCount % 20 == 10) {
			Settlement settlement = settlement();

			if (settlement == null) {
				return;
			}

			if (isEnlisted(settlement)) {
				// Not those of an enemy who may have taken his town.
				wear(KingdomsState.get(level.getServer()).realmOf(settlement).heraldry);
			} else {
				// A duplicate, or someone who lost his office while the area was unloaded.
				discard();
			}
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		if (reason == RemovalReason.DISCARDED && !isRemoved()) {
			Settlement settlement = settlement();

			if (settlement != null && isEnlisted(settlement)) {
				strikeOff(settlement);
			}
		}

		super.remove(reason);
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("settlement", settlementId);
		output.putInt("field_color", entityData.get(FIELD_COLOR));
		output.putInt("charge_color", entityData.get(CHARGE_COLOR));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		settlementId = input.getIntOr("settlement", 0);
		entityData.set(FIELD_COLOR, input.getIntOr("field_color", DyeColor.RED.getId()));
		entityData.set(CHARGE_COLOR, input.getIntOr("charge_color", DyeColor.YELLOW.getId()));
	}
}
