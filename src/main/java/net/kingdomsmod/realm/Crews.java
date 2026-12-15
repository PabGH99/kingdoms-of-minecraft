package net.kingdomsmod.realm;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.entity.WorkerEntity;
import net.kingdomsmod.labour.Grade;
import net.kingdomsmod.labour.Worker;
import net.kingdomsmod.work.Labour;
import net.kingdomsmod.work.Workplaces;
import net.kingdomsmod.world.BuildingSite;
import net.kingdomsmod.world.StorehousePiece;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;

/** Shows the workforce of a settlement while players are around: bodies for the workers, piles for the goods. */
public final class Crews {
	private static final int PLACED_PER_PASS = 2;
	/** Passes between two attempts at finding room for a warehouse; the search is not free, and a full town stays full. */
	private static final int SEARCH_PAUSE = 12;
	private static final int LONG_PAUSE = 240;

	private static final Map<Integer, Integer> SEARCHES = new HashMap<>();

	private Crews() {
	}

	static void reset() {
		SEARCHES.clear();
	}

	public static boolean isWorkTime(ServerLevel level) {
		long hour = level.getOverworldClockTime() % 24000;
		return hour < 11800 && !level.isDarkOutside();
	}

	static void tend(ServerLevel level, KingdomsState state, Settlement settlement) {
		Labour.ensure(level.getServer(), settlement);

		if (settlement.storehouse != null) {
			settlement.storehouse.refresh(level, settlement);
		} else if (isTimeToSearch(SEARCHES.merge(settlement.id, 1, Integer::sum))) {
			StorehousePiece built = BuildingSite.raiseStorehouse(level, settlement);

			if (built != null) {
				settlement.storehouse = built.storehouse();
				settlement.storehouse.refresh(level, settlement);
				state.setDirty();
			}
		}

		if (isWorkTime(level)) {
			placeWorkers(level, state, settlement);
		}

		sendHomeTheFrozen(level, settlement);
	}

	/** People who strayed to where nothing moves would stand there for ever. */
	private static void sendHomeTheFrozen(ServerLevel level, Settlement settlement) {
		for (Worker worker : settlement.workforce.workers()) {
			Entity body = worker.body == null ? null : level.getEntity(worker.body);

			if (body != null && !level.isPositionEntityTicking(body.blockPosition())) {
				body.discard();
			}
		}
	}

	private static boolean isTimeToSearch(int pass) {
		return pass % (pass < SEARCH_PAUSE * 4 ? SEARCH_PAUSE : LONG_PAUSE) == 2;
	}

	private static void placeWorkers(ServerLevel level, KingdomsState state, Settlement settlement) {
		List<Worker> workers = settlement.workforce.workers();
		int bodies = (int) workers.stream().filter(worker -> worker.body != null).count();
		int limit = KingdomsConfig.get().visibleWorkers;

		if (bodies >= limit) {
			return;
		}

		// One of each trade first, then a second, and so on: the street shows everything the town does.
		Map<String, Integer> seen = new HashMap<>();
		Map<Worker, Integer> rank = new HashMap<>();
		workers.stream().filter(worker -> !worker.isAway()).forEach(worker -> rank.put(worker, seen.merge(worker.trade(), 1, Integer::sum)));
		List<Worker> waiting = new ArrayList<>(workers.stream().filter(worker -> worker.body == null && !worker.isAway() && !worker.trade().isEmpty()).toList());
		waiting.sort(Comparator.comparing(rank::get));

		for (Worker worker : waiting.subList(0, Math.min(waiting.size(), Math.min(PLACED_PER_PASS, limit - bodies)))) {
			BlockPos spot = Workplaces.bedside(level, settlement);

			if (spot == null) {
				spot = Garrison.outdoors(level, settlement.site.center(), 24);
			}

			if (spot == null) {
				return;
			}

			WorkerEntity body = ModContent.WORKER.create(level, EntitySpawnReason.EVENT);
			body.embody(level, settlement, worker);
			Garrison.settle(body, spot);

			if (level.addFreshEntity(body)) {
				worker.body = body.getUUID();
				state.setDirty();
			}
		}
	}

	/** A worker's death is a loss for the whole town (GDD 6.2). */
	public static void workerDied(ServerLevel level, Settlement settlement, Worker worker) {
		KingdomsState state = KingdomsState.get(level.getServer());
		settlement.workforce.bury(worker);
		settlement.population = Math.max(1, settlement.population - 1);
		state.setDirty();

		if (worker.grade().compareTo(Grade.EXPERT) >= 0) {
			Chronicle.report(level.getServer(), state.realmOf(settlement), "expert_lost", worker.name, settlement.name);
		}
	}
}
