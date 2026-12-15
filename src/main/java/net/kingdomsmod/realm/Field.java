package net.kingdomsmod.realm;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.kingdomsmod.army.Formation;
import net.kingdomsmod.army.Role;
import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.army.Temper;
import net.kingdomsmod.army.Unit;
import net.kingdomsmod.army.Walls;
import net.kingdomsmod.diplomacy.Road;
import net.kingdomsmod.entity.SoldierEntity;
import net.kingdomsmod.travel.Route;
import net.kingdomsmod.travel.Router;
import net.kingdomsmod.work.Atlas;
import net.kingdomsmod.work.Campaign;
import net.kingdomsmod.work.Diplomacy;
import net.kingdomsmod.work.Lands;
import net.kingdomsmod.work.Military;
import net.kingdomsmod.work.Wars;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Moves the companies that have left their town. They march on the books, so distance costs time
 * even where nobody is looking; near players they are given bodies, which keep formation around the
 * place where the books say the company is.
 */
public final class Field {
	/** Ticks between two steps. */
	public static final int PACE = 10;
	private static final double SEEN = 112;
	private static final int SPAWNS_PER_PASS = 3;
	/** Who is further than this from his place has lost the way. */
	private static final double LOST = 44;
	/** How long the company waits for those who lag behind, and for a fight to end, in steps. */
	private static final int PATIENCE = 12;
	private static final int FIGHT_PATIENCE = 40;
	/** Who is still this far from his place when the others have waited long enough is brought along. */
	private static final double STUCK = 12;
	/** Distance kept from the sovereign. */
	private static final double RESPECT = 5;
	/** Distance between two companies that go the same way. */
	private static final double GAP = 5;
	/** How close to a gate one has to be to hit it. */
	private static final double BATTERING = 7;

	/** Steps each company has been waiting. */
	private static final Map<Squad, Integer> WAITING = new HashMap<>();

	/** The way a company has chosen for a long march, and the next turn on it. */
	private static final class Trek {
		private final Route route;
		private final Goal goal;
		private int next = 1;

		private Trek(Route route, Goal goal) {
			this.route = route;
			this.goal = goal;
		}
	}

	/** Found again when needed, so it is not saved. */
	private static final Map<Squad, Trek> TREKS = new HashMap<>();
	/** Below this distance a company just walks. */
	private static final double TREK = 200;

	private record Goal(double x, double z, double distance) {
	}

	private Field() {
	}

	static void reset() {
		WAITING.clear();
		TREKS.clear();
	}

	public static void tick(ServerLevel level) {
		KingdomsState state = KingdomsState.get(level.getServer());

		for (Settlement settlement : state.settlements()) {
			for (Squad squad : List.copyOf(settlement.army.squads())) {
				if (squad.isAway()) {
					march(level, state, settlement, squad);
					state.setDirty();
				}
			}
		}
	}

	/** The town a company is camped at and welcome in, or the one behind the outpost where it is, if any. */
	public static @Nullable Settlement hostOf(KingdomsState state, Realm realm, Squad squad) {
		for (Settlement settlement : state.settlements()) {
			if (isNear(settlement, squad) && Diplomacy.mayEnter(state, realm, settlement)) {
				return settlement;
			}
		}

		return Lands.campOf(state, realm, squad);
	}

	// --- marching -------------------------------------------------------------------------------

	private static void march(ServerLevel level, KingdomsState state, Settlement home, Squad squad) {
		List<Soldier> people = home.army.members(squad);
		ServerPlayer ruler = squad.order() == Squad.Order.FOLLOW ? Military.sovereign(level.getServer(), state.realmOf(home)) : null;
		BlockPos anchor = BlockPos.containing(squad.x, 64, squad.z);
		boolean seen = isSeen(level, squad);

		if (squad.order() == Squad.Order.GARRISON && home.site.contains(anchor) && !state.isOccupied(home)) {
			arriveHome(level, squad, people);
			return;
		}

		Goal goal = goal(state, home, squad, ruler);

		if (Campaign.isEngaged(squad)) {
			// Nobody walks away from a fight in the open.
		} else if (goal != null && squad.distanceTo(goal.x, goal.z) > goal.distance) {
			if (!seen || !isWaiting(level, squad, people)) {
				Route.Point turn = turn(state, home, squad, goal);
				Walls.Point next = seen ? walls(state, squad).next(squad.x, squad.z, turn.x(), turn.z()) : new Walls.Point(turn.x(), turn.z());
				double left = next.x() == goal.x && next.z() == goal.z ? squad.distanceTo(goal.x, goal.z) - goal.distance : squad.distanceTo(next.x(), next.z());
				double step = Math.min(home.army.pace(squad, Military.units(home)) * PACE / 20 * going(state, home, squad, seen), left + 0.01);
				squad.advance(next.x(), next.z(), step);
			}
		} else if (squad.order() == Squad.Order.PATROL) {
			squad.leg++;
		} else if (squad.order() == Squad.Order.HOLD) {
			squad.yaw = squad.goalYaw();
		}

		storm(level, state, home, squad, people, seen);

		if (seen) {
			arrange(level, home, squad, people, ruler);
		} else {
			people.forEach(soldier -> dissolve(level, soldier));
		}
	}

	/** People in front of a gate that has been shut in their faces try to break it. */
	private static void storm(ServerLevel level, KingdomsState state, Settlement home, Squad squad, List<Soldier> people, boolean seen) {
		Realm realm = state.realmOf(home);

		if (!state.wars().isAtWar(realm.id) || Campaign.isFleeing(squad)) {
			return;
		}

		for (Settlement town : state.settlements()) {
			if (!isNear(town, squad) || !Wars.isHostile(state, realm, town) || town.site.walls().contains(squad.x, squad.z) || !Campaign.isShut(state, town)) {
				continue;
			}

			Walls.Gate gate = town.site.walls().nearest(squad.x, squad.z).orElseThrow();

			if (squad.distanceTo(gate.x(), gate.z()) > BATTERING + queue(state, home, squad)) {
				return;
			}

			Campaign.batter(level, state, town, realm, people.size());

			if (seen) {
				BoundingBox bars = town.site.gates().stream().min(Comparator.comparingDouble(box -> Math.hypot(box.getCenter().getX() - gate.x(), box.getCenter().getZ() - gate.z()))).orElseThrow();
				BlockPos middle = bars.getCenter();
				boolean broken = Campaign.isBreached(state, town);
				level.playSound(null, middle, broken ? SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR : SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, SoundSource.BLOCKS, broken ? 2 : 0.8F, 0.7F + level.getRandom().nextFloat() * 0.3F);
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.IRON_BARS.defaultBlockState()), middle.getX() + 0.5, bars.minY() + 1, middle.getZ() + 0.5, broken ? 60 : 8, 1, 0.8, 1, 0.1);
				people.stream().limit(4).map(soldier -> body(level, soldier)).filter(SoldierEntity.class::isInstance).forEach(entity -> ((SoldierEntity) entity).swing(InteractionHand.MAIN_HAND));
			}

			return;
		}
	}

	/** Whether a company has bodies, because a player is close enough to see them. */
	public static boolean isSeen(ServerLevel level, Squad squad) {
		return level.isPositionEntityTicking(BlockPos.containing(squad.x, 64, squad.z)) && level.players().stream().anyMatch(player -> squad.distanceTo(player.getX(), player.getZ()) < SEEN);
	}

	/** Somebody has died where nobody could see it. */
	public static void vanish(ServerLevel level, Soldier soldier) {
		dissolve(level, soldier);
		soldier.body = null;
	}

	/** Where to turn next: long marches go around the sea and the mountains, and the land of those who would not like it. */
	private static Route.Point turn(KingdomsState state, Settlement home, Squad squad, Goal goal) {
		Trek trek = TREKS.get(squad);

		if (squad.order() == Squad.Order.FOLLOW || squad.order() == Squad.Order.PATROL || trek == null && squad.distanceTo(goal.x, goal.z) < TREK) {
			TREKS.remove(squad);
			return new Route.Point(goal.x, goal.z);
		}

		if (trek == null || Math.hypot(trek.goal.x - goal.x, trek.goal.z - goal.z) > 1) {
			trek = new Trek(Atlas.march(state, state.realmOf(home), new Route.Point(squad.x, squad.z), new Route.Point(goal.x, goal.z)), goal);
			TREKS.put(squad, trek);
		}

		while (trek.next < trek.route.points().size() - 1 && squad.distanceTo(trek.route.points().get(trek.next).x(), trek.route.points().get(trek.next).z()) < 4) {
			trek.next++;
		}

		return trek.route.points().get(Math.min(trek.next, trek.route.points().size() - 1));
	}

	/** How fast a company gets on where it is, compared to open country. */
	private static double going(KingdomsState state, Settlement home, Squad squad, boolean seen) {
		Road road = squad.order() == Squad.Order.MARCH ? state.diplomacy().road(home.id, squad.target()) : null;
		double speed = road != null && road.isDone() ? Road.SPEED : 1;
		// Whoever can be seen is slowed down by the ground itself.
		return seen ? speed : speed / Atlas.terrain(Router.cell(squad.x), Router.cell(squad.z)).effort();
	}

	private static @Nullable Goal goal(KingdomsState state, Settlement home, Squad squad, @Nullable ServerPlayer ruler) {
		return switch (squad.order()) {
			case GARRISON -> approach(state, home, squad, home, 1);
			case HOLD -> new Goal(squad.goalX(), squad.goalZ(), 0.5);
			case FOLLOW -> ruler == null ? null : new Goal(ruler.getX(), ruler.getZ(), RESPECT + queue(state, home, squad));
			case MARCH -> {
				Settlement target = state.settlement(squad.target());

				// Lost to somebody else while the company was on its way.
				if (target == null || !Diplomacy.mayCross(state, state.realmOf(home), target)) {
					squad.obey(Squad.Order.GARRISON, 0, 0, 0, 0);
					yield null;
				}

				yield approach(state, home, squad, target, (Wars.isHostile(state, state.realmOf(home), target) ? 4 : 12) + queue(state, home, squad));
			}
			case PATROL -> {
				Walls.Point stop = home.site.walls().round(squad.leg + squad.id);
				yield new Goal(stop.x(), stop.z(), 2);
			}
		};
	}

	/** The square of a town or, if somebody has shut the gates, as far as they let one. */
	private static Goal approach(KingdomsState state, Settlement home, Squad squad, Settlement town, double distance) {
		Walls walls = town.site.walls();

		if (Wars.isHostile(state, state.realmOf(home), town) && !walls.contains(squad.x, squad.z) && Campaign.isShut(state, town)) {
			Walls.Point place = walls.nearest(squad.x, squad.z).orElseThrow().along(4);
			return new Goal(place.x(), place.z(), 1 + queue(state, home, squad));
		}

		return new Goal(town.site.center().getX(), town.site.center().getZ(), distance);
	}

	/** Room taken by the companies of the realm with the same errand that go first, so that they line up behind each other. */
	private static double queue(KingdomsState state, Settlement home, Squad squad) {
		double room = 0;

		for (Settlement settlement : state.settlementsOf(state.realmOf(home))) {
			for (Squad other : settlement.army.squads()) {
				if (other == squad) {
					return room;
				}

				if (other.order() == squad.order() && other.target() == squad.target()) {
					room += depth(slots(settlement.army.members(other), other)) + GAP;
				}
			}
		}

		return room;
	}

	private static double depth(List<Formation.Slot> slots) {
		return slots.isEmpty() ? 0 : slots.stream().mapToDouble(Formation.Slot::forward).max().getAsDouble() - slots.stream().mapToDouble(Formation.Slot::forward).min().getAsDouble();
	}

	private static List<Formation.Slot> slots(List<Soldier> people, Squad squad) {
		return squad.formation.places(people.stream().map(Field::role).toList());
	}

	private static Role role(Soldier soldier) {
		Unit unit = Military.units().get(soldier.unit());
		return unit == null ? Role.INFANTRY : unit.role();
	}

	/** The walls the company is at, or an open field. */
	private static Walls walls(KingdomsState state, Squad squad) {
		for (Settlement settlement : state.settlements()) {
			if (isNear(settlement, squad)) {
				return settlement.site.walls();
			}
		}

		return new Walls(0, 0, 0, 0, List.of());
	}

	/** Whether a company is in a town or right outside it. */
	public static boolean isNear(Settlement settlement, Squad squad) {
		BoundingBox area = settlement.site.area();
		return squad.x > area.minX() - 24 && squad.x < area.maxX() + 24 && squad.z > area.minZ() - 24 && squad.z < area.maxZ() + 24;
	}

	/** A company stays together: it slows down for stragglers and stops for a fight, but not for ever. */
	private static boolean isWaiting(ServerLevel level, Squad squad, List<Soldier> people) {
		int bodies = 0;
		int late = 0;
		boolean fighting = false;

		for (Soldier soldier : people) {
			if (body(level, soldier) instanceof SoldierEntity entity) {
				bodies++;
				late += entity.distanceToPlace() > 9 ? 1 : 0;
				fighting |= entity.getTarget() != null;
			}
		}

		// Whoever follows the sovereign does not let him walk away alone.
		fighting &= squad.order() != Squad.Order.FOLLOW;

		if (!fighting && late * 3 <= bodies) {
			WAITING.remove(squad);
			return false;
		}

		if (WAITING.merge(squad, 1, Integer::sum) < (fighting ? FIGHT_PATIENCE : PATIENCE)) {
			return true;
		}

		if (!fighting) {
			WAITING.remove(squad);

			for (Soldier soldier : people) {
				if (body(level, soldier) instanceof SoldierEntity entity && entity.distanceToPlace() > STUCK) {
					entity.catchUp();
				}
			}
		}

		return false;
	}

	private static void arriveHome(ServerLevel level, Squad squad, List<Soldier> people) {
		squad.arriveHome();
		WAITING.remove(squad);
		TREKS.remove(squad);

		for (Soldier soldier : people) {
			soldier.post = null;

			if (body(level, soldier) instanceof SoldierEntity entity && squad.distanceTo(entity.getX(), entity.getZ()) < LOST) {
				entity.fallOut();
			} else {
				dissolve(level, soldier);
				soldier.body = null;
			}
		}
	}

	// --- bodies ---------------------------------------------------------------------------------

	static @Nullable Entity body(ServerLevel level, Soldier soldier) {
		return soldier.body == null ? null : level.getEntity(soldier.body);
	}

	private static void dissolve(ServerLevel level, Soldier soldier) {
		Entity body = body(level, soldier);

		if (body != null) {
			body.discard();
		}
	}

	private static void arrange(ServerLevel level, Settlement home, Squad squad, List<Soldier> people, @Nullable ServerPlayer ruler) {
		List<Formation.Slot> slots = slots(people, squad);
		double height = ruler == null ? height(level, squad, people) : ruler.getY();
		double front = slots.stream().mapToDouble(Formation.Slot::forward).max().orElse(0);
		double angle = Math.toRadians(squad.yaw);
		boolean escorting = squad.order() == Squad.Order.FOLLOW;
		int placed = 0;

		for (int i = 0; i < people.size(); i++) {
			Soldier soldier = people.get(i);
			Formation.Slot slot = slots.get(i);
			double ahead = slot.forward() - front;
			double x = squad.x - Math.sin(angle) * ahead - Math.cos(angle) * slot.right();
			double z = squad.z + Math.cos(angle) * ahead - Math.sin(angle) * slot.right();
			Role role = role(soldier);
			double leash = Campaign.isFleeing(squad) ? 0 : (role == Role.CAVALRY ? 26 : role == Role.ARCHER ? 22 : 16) + home.army.influence(soldier, Temper::reach);

			if (body(level, soldier) instanceof SoldierEntity entity) {
				Vec3 spot = ground(level, x, z, ruler == null ? entity.getY() : ruler.getY());
				Vec3 place = spot == null ? new Vec3(x, entity.getY(), z) : spot;
				entity.fallIn(new SoldierEntity.Place(place, squad.yaw, squad.x, squad.z, leash, escorting));

				if (entity.distanceToPlace() > LOST || !level.isPositionEntityTicking(entity.blockPosition())) {
					entity.discard();
				}
			} else if (placed < SPAWNS_PER_PASS) {
				// A body left behind somewhere out of sight is no longer his, and goes when it is next loaded.
				soldier.body = null;
				Vec3 place = ground(level, x, z, height);
				SoldierEntity entity = place == null ? null : Garrison.embody(level, home, soldier, BlockPos.containing(place));

				if (entity != null) {
					entity.fallIn(new SoldierEntity.Place(place, squad.yaw, squad.x, squad.z, leash, escorting));
					placed++;
				}
			}
		}
	}

	/** How high the company stands: where the others are, or the streets of the town it is in, rather than the roofs. */
	private static double height(ServerLevel level, Squad squad, List<Soldier> people) {
		double[] heights = people.stream().map(soldier -> body(level, soldier)).filter(SoldierEntity.class::isInstance).mapToDouble(Entity::getY).sorted().toArray();

		if (heights.length > 0) {
			return heights[heights.length / 2];
		}

		Settlement town = KingdomsState.get(level.getServer()).settlementAt(BlockPos.containing(squad.x, 64, squad.z));
		return town == null ? Double.NaN : town.site.center().getY();
	}

	/** Somewhere to stand near a given height, or on the surface if there is nothing. */
	static @Nullable Vec3 ground(ServerLevel level, double x, double z, double near) {
		int blockX = (int) Math.floor(x);
		int blockZ = (int) Math.floor(z);

		if (!level.hasChunk(blockX >> 4, blockZ >> 4)) {
			return null;
		}

		if (!Double.isNaN(near)) {
			int y = (int) Math.floor(near + 0.01);

			for (int step = 0; step <= 12; step++) {
				BlockPos pos = new BlockPos(blockX, y + (step % 2 == 0 ? step / 2 : -(step + 1) / 2), blockZ);

				if (Garrison.fits(level, pos)) {
					return new Vec3(x, pos.getY(), z);
				}
			}
		}

		BlockPos surface = new BlockPos(blockX, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, blockX, blockZ), blockZ);
		return Garrison.fits(level, surface) ? new Vec3(x, surface.getY(), z) : null;
	}

	/** Mercenaries who were not paid go back to their old ways. */
	public static void turnHostile(ServerLevel level, List<Soldier> people, Map<String, Unit> units) {
		for (Soldier soldier : people) {
			if (body(level, soldier) instanceof SoldierEntity entity) {
				Unit unit = units.get(soldier.unit());
				Mob raider = (unit != null && unit.role() == Role.ARCHER ? EntityTypes.PILLAGER : EntityTypes.VINDICATOR).create(level, EntitySpawnReason.EVENT);
				raider.snapTo(entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), 0);
				raider.finalizeSpawn(level, level.getCurrentDifficultyAt(entity.blockPosition()), EntitySpawnReason.EVENT, null);
				level.addFreshEntity(raider);
				entity.discard();
			}
		}
	}
}
