package net.kingdomsmod.entity;

import java.util.EnumSet;

import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.labour.Trade;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.work.Profession.Activity;
import net.kingdomsmod.work.Workplaces;
import net.kingdomsmod.work.Workplaces.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** Goes to a workplace, works there for a while, and now and then carries something to the warehouse. */
final class WorkGoal extends Goal {
	private static final int PATIENCE = 20 * 30;
	private static final int LABOURS_PER_LOAD = 3;

	private enum Phase {
		WALK,
		WORK,
		HAUL
	}

	private final WorkerEntity worker;
	private Phase phase = Phase.WALK;
	private Activity activity = Activity.STROLL;
	private @Nullable Spot spot;
	private int time;
	private int rest;
	private int labours;
	private boolean finished;

	WorkGoal(WorkerEntity worker) {
		this.worker = worker;
		this.rest = 20 + worker.getRandom().nextInt(60);
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		// Goals are only asked every other tick.
		rest -= 2;

		if (rest > 0 || worker.profession() == null || worker.getTarget() != null) {
			return false;
		}

		rest = 20 + worker.getRandom().nextInt(20);
		Settlement settlement = worker.settlement();

		if (settlement == null) {
			return false;
		}

		ServerLevel level = (ServerLevel) worker.level();
		phase = Phase.WALK;

		if (labours >= LABOURS_PER_LOAD && settlement.storehouse != null && !worker.profession().trade().produces().isEmpty()) {
			spot = Workplaces.beside(level, settlement.storehouse.desk());
			phase = Phase.HAUL;
			labours = 0;

			if (spot != null) {
				return true;
			}

			phase = Phase.WALK;
		}

		activity = worker.profession().work().activity();
		spot = Workplaces.find(level, settlement, worker.profession().work());

		if (spot == null) {
			// Nothing of the kind in sight: be about town and lend a hand at the warehouse.
			activity = Activity.STROLL;
			labours++;
			spot = Workplaces.stroll(level, settlement);
		}

		return spot != null;
	}

	@Override
	public boolean canContinueToUse() {
		return !finished && worker.profession() != null && worker.getTarget() == null;
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void start() {
		finished = false;
		time = PATIENCE;

		if (phase == Phase.HAUL) {
			worker.hold(load());
		}

		worker.walkTo(spot.stand());
	}

	@Override
	public void stop() {
		worker.setAggressive(false);
		worker.getNavigation().stop();

		if (worker.profession() != null) {
			worker.hold(new ItemStack(worker.profession().tool()));
		}

		rest = 20 + worker.getRandom().nextInt(80);
	}

	private ItemStack load() {
		Trade trade = worker.profession().trade();
		Item item = worker.profession().work().activity() == Activity.FISH ? Items.COD
				: trade.yield(Resource.IRON) > 0 ? Items.RAW_IRON
				: trade.yield(Resource.WOOD) > 0 ? Items.OAK_LOG
				: trade.yield(Resource.STONE) > 0 ? Items.COBBLESTONE
				: trade.yield(Resource.TOOLS) > 0 ? Items.IRON_PICKAXE
				: Items.WHEAT;
		return new ItemStack(item);
	}

	@Override
	public void tick() {
		time--;

		if (phase != Phase.WORK) {
			travel();
			return;
		}

		BlockPos target = spot.target();

		if (activity != Activity.PATROL && activity != Activity.STROLL) {
			worker.getLookControl().setLookAt(target.getX() + 0.5, target.getY() + (activity == Activity.FELL ? 1 : 0.4), target.getZ() + 0.5, 30, 60);
			worker.setAggressive(activity != Activity.FISH && activity != Activity.TEND);
			int pace = activity == Activity.FISH ? 60 : activity == Activity.TEND ? 35 : 14;

			if (time % pace == 0) {
				labour((ServerLevel) worker.level(), target);
			}
		}

		if (time <= 0) {
			complete((ServerLevel) worker.level(), target);
			labours++;
			finished = true;
		}
	}

	private void travel() {
		if (worker.isNear(spot.stand(), 1.4)) {
			arrive();
		} else if (time <= 0) {
			finished = true;
		} else if (time % 10 == 0 && worker.getNavigation().isDone()) {
			worker.walkTo(spot.stand());

			// No way there: do not spend half a minute staring at a wall.
			if (worker.getNavigation().isDone()) {
				time -= 80;
			}
		}
	}

	private void arrive() {
		worker.getNavigation().stop();

		if (phase == Phase.HAUL) {
			worker.swing(InteractionHand.MAIN_HAND);
			worker.playSound(SoundEvents.BARREL_CLOSE, 0.5F, 1.1F);
			finished = true;
			return;
		}

		phase = Phase.WORK;
		time = switch (activity) {
			case HARVEST -> 50;
			case FELL -> 160;
			case HEW, CRAFT, BUILD -> 180;
			case FISH -> 400;
			case TEND -> 100;
			case PATROL, STROLL -> 40 + worker.getRandom().nextInt(60);
		};
	}

	private void labour(ServerLevel level, BlockPos target) {
		worker.swing(InteractionHand.MAIN_HAND);
		double x = target.getX() + 0.5;
		double z = target.getZ() + 0.5;

		switch (activity) {
			case FISH -> {
				level.sendParticles(ParticleTypes.FISHING, x, target.getY() + 1, z, 6, 0.2, 0, 0.2, 0.02);
				worker.playSound(SoundEvents.FISHING_BOBBER_SPLASH, 0.2F, 1.2F);
			}
			case TEND -> {
				for (Animal animal : level.getEntitiesOfClass(Animal.class, new AABB(target).inflate(3), each -> each.getMaxHealth() <= 12)) {
					worker.getLookControl().setLookAt(animal);
					level.sendParticles(ParticleTypes.HAPPY_VILLAGER, animal.getX(), animal.getY() + animal.getBbHeight(), animal.getZ(), 3, 0.3, 0.2, 0.3, 0);
					break;
				}
			}
			case BUILD -> {
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_PLANKS.defaultBlockState()), x, worker.getY() + 1, z, 4, 0.3, 0.3, 0.3, 0.05);
				worker.playSound(worker.getRandom().nextInt(3) == 0 ? SoundEvents.STONE_PLACE : SoundEvents.WOOD_HIT, 0.5F, 0.9F + worker.getRandom().nextFloat() * 0.3F);
			}
			default -> {
				BlockState state = level.getBlockState(target);

				if (!state.isAir()) {
					level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), x, target.getY() + 0.6, z, 5, 0.25, 0.25, 0.25, 0.05);
					worker.playSound(state.getSoundType().getHitSound(), 0.35F, 0.9F + worker.getRandom().nextFloat() * 0.2F);
				}
			}
		}
	}

	private void complete(ServerLevel level, BlockPos target) {
		if (!KingdomsConfig.get().workersChangeBlocks) {
			return;
		}

		if (activity == Activity.HARVEST) {
			BlockState state = level.getBlockState(target);

			// Ripe crops are cut and sown again; the harvest itself is already in the books.
			if (state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)) {
				level.levelEvent(2001, target, Block.getId(state));
				level.setBlockAndUpdate(target, crop.getStateForAge(0));
			}
		} else if (activity == Activity.FELL) {
			Workplaces.fell(level, target);
		}
	}
}
