package net.kingdomsmod.realm;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.army.Role;
import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.army.Unit;
import net.kingdomsmod.army.Walls;
import net.kingdomsmod.entity.KingEntity;
import net.kingdomsmod.entity.SoldierEntity;
import net.kingdomsmod.work.Campaign;
import net.kingdomsmod.work.Military;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** Gives a settlement's king and soldiers bodies while players are around to meet them. */
public final class Garrison {
	private static final double NEARBY = 160;
	private static final int GRUDGE_TICKS = 20 * 60 * 5;
	private static final int SPAWNS_PER_PASS = 4;

	/** Settlement id to the players its soldiers are after, with the game time they give up. */
	private static final Map<Integer, Map<UUID, Long>> WANTED = new HashMap<>();

	/** Musters a soldier has missed while his town was awake. */
	private static final Map<Soldier, Integer> MISSING = new HashMap<>();
	private static final int MISSING_PATIENCE = 15;

	private enum Duty {
		THRONE,
		GATE,
		LOOKOUT,
		/** Walking the streets. There is always room for one more. */
		STREETS;

		boolean suits(Role role) {
			return switch (this) {
				case THRONE, GATE -> role == Role.GUARD || role == Role.INFANTRY;
				case LOOKOUT -> role == Role.ARCHER;
				case STREETS -> true;
			};
		}
	}

	private record Post(BlockPos pos, int radius, Duty duty) {
	}

	private Garrison() {
	}

	public static void reset() {
		WANTED.clear();
		MISSING.clear();
		Crews.reset();
		Sites.reset();
		Field.reset();
		Caravans.reset();
		Campaign.reset();
		Posts.reset();
		Raids.reset();
		Borders.reset();
		Courtiers.reset();
	}

	// --- grudges --------------------------------------------------------------------------------

	public static void alarm(Settlement settlement, ServerPlayer culprit) {
		if (!culprit.isCreative() && !culprit.isSpectator()) {
			WANTED.computeIfAbsent(settlement.id, id -> new HashMap<>()).put(culprit.getUUID(), culprit.level().getGameTime() + GRUDGE_TICKS);
		}
	}

	public static boolean isWanted(int settlementId, Entity entity) {
		Map<UUID, Long> wanted = WANTED.get(settlementId);

		if (wanted == null) {
			return false;
		}

		Long until = wanted.get(entity.getUUID());
		return until != null && until > entity.level().getGameTime();
	}

	static void pardon(UUID player) {
		WANTED.values().forEach(wanted -> wanted.remove(player));
	}

	// --- bodies ---------------------------------------------------------------------------------

	public static boolean isActive(ServerLevel level, Settlement settlement) {
		BlockPos center = settlement.site.center();
		return level.isPositionEntityTicking(center) && level.players().stream()
				.anyMatch(player -> player.blockPosition().distToCenterSqr(center.getX(), player.getY(), center.getZ()) < NEARBY * NEARBY);
	}

	public static void tick(ServerLevel level) {
		KingdomsState state = KingdomsState.get(level.getServer());

		for (Settlement settlement : state.settlements()) {
			if (isActive(level, settlement)) {
				Sites.tend(level, state, settlement);
				muster(level, state, settlement);
				Crews.tend(level, state, settlement);
				Courtiers.tend(level, state, settlement);
			}
		}

		Raids.tick(level);
	}

	private static void muster(ServerLevel level, KingdomsState state, Settlement settlement) {
		Realm realm = state.realmOf(settlement);

		if (realm.capitalId == settlement.id && realm.hasVillagerRuler() && realm.ruler.entity().isEmpty()) {
			placeKing(level, state, settlement, realm);
		}

		Military.ensure(settlement);
		placeSoldiers(level, state, settlement);

		if (!settlement.settled) {
			placeGolems(level, settlement);
			state.setDirty();
		}

		if (settlement.bannersOutdated && Banners.replace(level, settlement)) {
			settlement.bannersOutdated = false;
			state.setDirty();
		}
	}

	private static void placeKing(ServerLevel level, KingdomsState state, Settlement settlement, Realm realm) {
		BlockPos spot = settlement.site.palace().map(palace -> indoors(level, palace.hall(), 3)).orElseGet(() -> outdoors(level, settlement.site.center(), 6));

		if (spot == null) {
			return;
		}

		KingEntity king = ModContent.KING.create(level, EntitySpawnReason.EVENT);
		king.serve(settlement);
		king.enthrone(realm);
		king.setHomeTo(settlement.site.seat(), 12);
		settle(king, spot);

		if (level.addFreshEntity(king)) {
			realm.ruler = realm.ruler.withEntity(king.getUUID());
			state.setDirty();
		}
	}

	/** Gives everybody at home a post and, little by little, a body. */
	private static void placeSoldiers(ServerLevel level, KingdomsState state, Settlement settlement) {
		Map<String, Unit> units = Military.units();
		List<Soldier> home = new ArrayList<>(settlement.army.soldiers().stream().filter(settlement.army::isHome).toList());
		// Royal guards choose first, then whoever knows most.
		home.sort(Comparator.comparingInt((Soldier soldier) -> role(units, soldier) == Role.GUARD ? 0 : 1).thenComparingDouble(soldier -> -soldier.points()));
		List<Post> free = posts(level, settlement);
		Post streets = free.removeLast();
		Map<Soldier, Post> taken = new HashMap<>();

		for (Soldier soldier : home) {
			Post post = soldier.post == null ? null : free.stream().filter(each -> each.pos.asLong() == soldier.post && each.duty.suits(role(units, soldier))).findFirst().orElse(null);

			if (post != null) {
				free.remove(post);
				taken.put(soldier, post);
			}
		}

		for (Soldier soldier : home) {
			if (!taken.containsKey(soldier)) {
				Post post = free.stream().filter(each -> each.duty.suits(role(units, soldier))).findFirst().orElse(streets);
				free.remove(post);
				taken.put(soldier, post);
			}
		}

		int placed = 0;

		for (Soldier soldier : home) {
			Post post = taken.get(soldier);

			if (soldier.post == null || soldier.post != post.pos.asLong()) {
				soldier.post = post.pos.asLong();
				state.setDirty();
			}

			// Somebody who does not turn up for long is somewhere out of sight: that body is no longer his, and goes when it is next loaded.
			if (soldier.body == null || Field.body(level, soldier) != null) {
				MISSING.remove(soldier);
			} else if (MISSING.merge(soldier, 1, Integer::sum) > MISSING_PATIENCE) {
				MISSING.remove(soldier);
				soldier.body = null;
				state.setDirty();
			}

			if (Field.body(level, soldier) instanceof SoldierEntity entity) {
				entity.station(post.pos, post.radius);
			} else if (soldier.body == null && placed < SPAWNS_PER_PASS && level.isPositionEntityTicking(post.pos)) {
				BlockPos spot = switch (post.duty) {
					case GATE, LOOKOUT -> fits(level, post.pos) ? post.pos : indoors(level, post.pos, 1);
					case THRONE -> indoors(level, post.pos, post.radius);
					case STREETS -> outdoors(level, post.pos, Math.min(post.radius, 24));
				};
				SoldierEntity entity = spot == null ? null : embody(level, settlement, soldier, spot);

				if (entity != null) {
					entity.station(post.pos, post.radius);
					state.setDirty();
					placed++;
				}
			}
		}
	}

	private static Role role(Map<String, Unit> units, Soldier soldier) {
		Unit unit = units.get(soldier.unit());
		return unit == null ? Role.INFANTRY : unit.role();
	}

	static @Nullable SoldierEntity embody(ServerLevel level, Settlement settlement, Soldier soldier, BlockPos spot) {
		SoldierEntity entity = ModContent.SOLDIER.create(level, EntitySpawnReason.EVENT);
		entity.embody(level, settlement, soldier);
		settle(entity, spot);

		if (!level.addFreshEntity(entity)) {
			return null;
		}

		soldier.body = entity.getUUID();
		entity.mountUp(level);
		return entity;
	}

	/** Where soldiers stand, most important first. The last are the streets, for everybody else. */
	private static List<Post> posts(ServerLevel level, Settlement settlement) {
		List<Post> posts = new ArrayList<>();
		Site site = settlement.site;
		site.palace().ifPresent(palace -> {
			for (int i = 0; i < settlement.level.throneGuards(); i++) {
				posts.add(new Post(palace.hall(), 5, Duty.THRONE));
			}
		});
		site.guardPosts().forEach(pos -> posts.add(new Post(pos, 2, Duty.GATE)));
		site.lookouts().forEach(pos -> posts.add(new Post(pos, 1, Duty.LOOKOUT)));
		Sites.lookouts(level, settlement).forEach(pos -> posts.add(new Post(pos, 1, Duty.LOOKOUT)));
		Walls.Point threat = Campaign.threat(settlement);

		if (threat != null && !site.gates().isEmpty()) {
			// Whoever has no post goes where the enemy wants to come in.
			Walls.Point inside = site.walls().nearest(threat.x(), threat.z()).orElseThrow().along(-9);
			BlockPos spot = BlockPos.containing(inside.x(), site.center().getY(), inside.z());
			posts.add(new Post(spot.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spot.getX(), spot.getZ())), 8, Duty.STREETS));
			return posts;
		}

		posts.add(new Post(site.center(), Math.clamp(Math.min(site.area().getXSpan(), site.area().getZSpan()) / 2 - 4, 16, 48), Duty.STREETS));
		return posts;
	}

	private static void placeGolems(ServerLevel level, Settlement settlement) {
		BoundingBox area = settlement.site.area();
		int present = level.getEntitiesOfClass(IronGolem.class, AABB.of(area)).size();

		for (int i = present; i < settlement.level.golems(); i++) {
			BlockPos spot = outdoors(level, settlement.site.center(), 20);

			if (spot != null) {
				IronGolem golem = EntityTypes.IRON_GOLEM.create(level, EntitySpawnReason.EVENT);
				settle(golem, spot);
				level.addFreshEntity(golem);
			}
		}

		settlement.settled = true;
	}

	static void settle(Mob mob, BlockPos spot) {
		float yaw = mob.getRandom().nextFloat() * 360;
		mob.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, yaw, 0);
		mob.setYHeadRot(yaw);
		mob.setYBodyRot(yaw);
	}

	/** Whether a person fits at {@code pos} with solid ground underfoot. */
	public static boolean canStand(ServerLevel level, BlockPos pos) {
		return fits(level, pos);
	}

	static boolean fits(ServerLevel level, BlockPos pos) {
		return level.noCollision(ModContent.SOLDIER.getDimensions().makeBoundingBox(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5))
				&& !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty() && level.getFluidState(pos).isEmpty();
	}

	static BlockPos indoors(ServerLevel level, BlockPos center, int radius) {
		RandomSource random = level.getRandom();

		for (int i = 0; i < 24; i++) {
			BlockPos pos = center.offset(random.nextIntBetweenInclusive(-radius, radius), 0, random.nextIntBetweenInclusive(-radius, radius));

			if (fits(level, pos)) {
				return pos;
			}
		}

		return fits(level, center) ? center : null;
	}

	static BlockPos outdoors(ServerLevel level, BlockPos center, int radius) {
		RandomSource random = level.getRandom();

		for (int i = 0; i < 16; i++) {
			int x = center.getX() + random.nextIntBetweenInclusive(-radius, radius);
			int z = center.getZ() + random.nextIntBetweenInclusive(-radius, radius);

			if (!level.hasChunk(x >> 4, z >> 4)) {
				continue;
			}

			BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);

			// Roofs and tower tops are well above the street.
			if (Math.abs(pos.getY() - center.getY()) <= 8 && fits(level, pos)) {
				return pos;
			}
		}

		return null;
	}

	// --- news from the bodies -------------------------------------------------------------------

	public static void soldierDied(ServerLevel level, Settlement settlement, Soldier soldier) {
		KingdomsState state = KingdomsState.get(level.getServer());

		if (settlement.army.general() == soldier) {
			Chronicle.report(level.getServer(), state.realmOf(settlement), "general_fallen", soldier.name, settlement.name);
		} else if (settlement.army.isCaptain(soldier) && !soldier.isHired()) {
			Chronicle.tell(level.getServer(), state.realmOf(settlement), Component.translatable("message.kingdoms.army.captain_fallen", soldier.name, settlement.name));
		}

		settlement.army.remove(soldier.id);
		state.setDirty();
	}
}
