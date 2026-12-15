package net.kingdomsmod.realm;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.kingdomsmod.progress.Event;
import net.kingdomsmod.progress.Happening;
import net.kingdomsmod.work.Events;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Gives robbers a body where somebody is there to see them. Anywhere else {@link Events} settles it. */
public final class Raids {
	/** Ticks they stay before they run off with what they have. */
	private static final int PATIENCE = 20 * 150;
	private static final double SQUARE = 7;

	private record Band(List<UUID> people, long since) {
	}

	private static final Map<Integer, Band> BANDS = new HashMap<>();

	private Raids() {
	}

	static void reset() {
		BANDS.clear();
	}

	static void tick(ServerLevel level) {
		KingdomsState state = KingdomsState.get(level.getServer());

		for (Happening raid : List.copyOf(state.progress().happenings())) {
			Event event = Events.catalogue().get(raid.event());
			Settlement town = state.settlement(raid.town());

			if (event == null || event.action() != Event.Action.RAID || town == null || !Garrison.isActive(level, town)) {
				continue;
			}

			Band band = BANDS.get(raid.id());

			if (band == null) {
				if (level.getDifficulty() != Difficulty.PEACEFUL) {
					arrive(level, town, raid);
				}

				continue;
			}

			List<Mob> alive = alive(level, band);

			if (alive.isEmpty() || level.getGameTime() - band.since > PATIENCE) {
				Events.endRaid(level.getServer(), state, raid, dismiss(level, raid));
				continue;
			}

			BlockPos square = town.site.center();

			for (Mob robber : alive) {
				if ((robber.getTarget() == null || !robber.getTarget().isAlive()) && !square.closerToCenterThan(robber.position(), SQUARE)) {
					robber.getNavigation().moveTo(square.getX() + 0.5, square.getY(), square.getZ() + 0.5, 1);
				}
			}
		}
	}

	private static List<Mob> alive(ServerLevel level, Band band) {
		return band.people.stream().map(level::getEntity).filter(entity -> entity instanceof Mob && entity.isAlive()).map(Mob.class::cast).toList();
	}

	/** They come out of the country, all from the same side. */
	private static void arrive(ServerLevel level, Settlement town, Happening raid) {
		BlockPos center = town.site.center();
		double angle = level.getRandom().nextDouble() * Math.PI * 2;
		double distance = Math.max(town.site.area().getXSpan(), town.site.area().getZSpan()) / 2.0 + 14;
		List<UUID> people = new ArrayList<>();

		for (int tries = 0; tries < raid.size() * 16 && people.size() < raid.size(); tries++) {
			// If there is a lake on one side they come from another.
			double side = angle + tries / raid.size() * 0.4;
			double x = center.getX() + Math.cos(side) * distance + level.getRandom().nextInt(11) - 5;
			double z = center.getZ() + Math.sin(side) * distance + level.getRandom().nextInt(11) - 5;
			BlockPos column = BlockPos.containing(x, center.getY(), z);

			if (!level.isPositionEntityTicking(column)) {
				continue;
			}

			Vec3 ground = Field.ground(level, x, z, center.getY());

			if (ground == null || !Garrison.fits(level, BlockPos.containing(ground))) {
				continue;
			}

			Mob robber = (people.size() % 4 == 3 ? EntityTypes.VINDICATOR : EntityTypes.PILLAGER).create(level, EntitySpawnReason.EVENT);
			robber.snapTo(ground.x, ground.y, ground.z, 0, 0);
			robber.finalizeSpawn(level, level.getCurrentDifficultyAt(column), EntitySpawnReason.EVENT, null);
			robber.setPersistenceRequired();

			if (level.addFreshEntity(robber)) {
				people.add(robber.getUUID());
			}
		}

		if (!people.isEmpty()) {
			BANDS.put(raid.id(), new Band(people, level.getGameTime()));
		}
	}

	/**
	 * Takes the robbers out of the world.
	 *
	 * @return part of them still alive, or -1 if nobody has ever seen them
	 */
	public static double dismiss(ServerLevel level, Happening raid) {
		Band band = BANDS.remove(raid.id());

		if (band == null) {
			return -1;
		}

		List<Mob> alive = alive(level, band);
		alive.forEach(Entity::discard);
		return (double) alive.size() / band.people.size();
	}
}
