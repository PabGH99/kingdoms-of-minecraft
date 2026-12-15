package net.kingdomsmod.realm;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.kingdomsmod.army.Squad;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.land.Outpost;
import net.kingdomsmod.war.War;
import net.kingdomsmod.work.BuildingType.Look;
import net.kingdomsmod.work.BuildingType.Shape;
import net.kingdomsmod.work.Campaign;
import net.kingdomsmod.work.Wars;
import net.kingdomsmod.world.BuildingPiece;
import net.kingdomsmod.world.BuildingSite;
import net.kingdomsmod.world.KingdomPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/** Outposts in the world: their palisade grows while somebody is around, and enemies take them by staying there. */
public final class Posts {
	private static final Look LOOK = new Look(Shape.OUTPOST, 13, 13, 1, true, List.of());
	/** How close enemies have to be to make themselves at home. */
	private static final double GRASP = 28;
	private static final double PLAYER_GRASP = 14;
	/** How close friends have to be to prevent it. */
	private static final double GUARD = 44;
	/** Seconds it takes. */
	private static final double ENOUGH = 40;
	private static final int SEARCH_PAUSE = 12;
	private static final int SEARCHES = 5;

	/** Enemy companies whose coming has been reported, by outpost. */
	private static final Map<Integer, Set<Squad>> SPOTTED = new HashMap<>();
	/** Searches for level ground, by outpost. */
	private static final Map<Integer, Integer> SEARCHED = new HashMap<>();

	private Posts() {
	}

	static void reset() {
		SPOTTED.clear();
		SEARCHED.clear();
	}

	/** Once a second. */
	public static void tick(ServerLevel level) {
		KingdomsState state = KingdomsState.get(level.getServer());

		for (Outpost post : List.copyOf(state.lands().outposts())) {
			Settlement town = state.settlement(post.town);

			if (town == null) {
				continue;
			}

			raise(level, state, post, town);

			if (state.wars().isAtWar(town.realmId)) {
				watch(level, state, post, town);
			} else {
				SPOTTED.remove(post.id);
			}
		}
	}

	// --- blocks ---------------------------------------------------------------------------------

	private static KingdomPiece piece(Outpost post, Settlement town) {
		return BuildingPiece.of(post.plot, LOOK, 1, town.culture, town.heraldry);
	}

	private static void raise(ServerLevel level, KingdomsState state, Outpost post, Settlement town) {
		BlockPos place = new BlockPos(post.x, 64, post.z);

		if (post.raised && !post.bannersOutdated || !level.isPositionEntityTicking(place)) {
			return;
		}

		if (post.plot == null) {
			int searched = SEARCHED.merge(post.id, 1, Integer::sum);

			if (searched % SEARCH_PAUSE == 1 && searched < SEARCH_PAUSE * SEARCHES) {
				post.plot = BuildingSite.findNear(level, place, BuildingPiece.width(LOOK), BuildingPiece.depth(LOOK));
				state.setDirty();
			}

			return;
		}

		if (!post.raised) {
			// People do not wait for the evening to put up what they have cut.
			int day = KingdomsConfig.get().ticksPerDay;
			double hours = (double) (level.getOverworldClockTime() % day) / day;
			double progress = post.isReady() ? 1 : Math.min(0.98, post.progress() + hours * 0.4 + 0.02);

			if (Sites.lay(level, town.heraldry, () -> piece(post, town), 1, post.plot, progress) && post.isReady()) {
				post.raised = true;
				post.bannersOutdated = false;
				Sites.forget(post.plot);
				state.setDirty();
			}
		} else if (Banners.replace(level, piece(post, town).getBoundingBox(), town.heraldry)) {
			post.bannersOutdated = false;
			state.setDirty();
		}
	}

	/** Level with the gate, for whoever wants to go and have a look. */
	public static BlockPos entrance(ServerLevel level, Outpost post) {
		return post.plot == null ? new BlockPos(post.x, level.getSeaLevel(), post.z) : new BlockPos(post.plot.x() + 6, post.plot.y() + 1, post.plot.z() + 6);
	}

	// --- war ------------------------------------------------------------------------------------

	/** A player on the throne of an enemy of the owner, who has come himself. */
	private static @Nullable Realm intruder(ServerLevel level, KingdomsState state, Outpost post, Realm owner) {
		for (ServerPlayer player : level.players()) {
			Realm own = state.realmRuledBy(player.getUUID());

			if (own != null && Wars.areAtWar(state, own, owner) && player.isAlive() && !player.isCreative() && !player.isSpectator() && post.distanceTo(player.getX(), player.getZ()) < PLAYER_GRASP) {
				return own;
			}
		}

		return null;
	}

	private static void watch(ServerLevel level, KingdomsState state, Outpost post, Settlement town) {
		Realm owner = state.realmOf(town);
		Realm enemy = intruder(level, state, post, owner);
		boolean guarded = false;
		Set<Squad> before = SPOTTED.getOrDefault(post.id, Set.of());
		Set<Squad> seen = new HashSet<>();

		for (Settlement home : state.settlements()) {
			Realm realm = state.realmOf(home);

			for (Squad squad : home.army.squads()) {
				if (!squad.isAway() || Campaign.isFleeing(squad) || home.army.members(squad).isEmpty()) {
					continue;
				}

				double distance = post.distanceTo(squad.x, squad.z);

				if (Wars.areAtWar(state, realm, owner)) {
					enemy = distance < GRASP ? realm : enemy;

					if (post.isReady() && distance < Outpost.SIGHT * (before.contains(squad) ? 1.4 : 1)) {
						seen.add(squad);

						if (!before.contains(squad)) {
							Chronicle.tell(level.getServer(), owner, Component.translatable("message.kingdoms.outpost.sighted", post.name, realm.name, home.army.members(squad).size()));
						}
					}
				} else if (distance < GUARD && Wars.isFriend(state, realm, owner)) {
					guarded = true;
				}
			}
		}

		SPOTTED.put(post.id, seen);

		if (post.hold(enemy != null && !guarded, 1, ENOUGH) && enemy != null) {
			take(level, state, post, owner, enemy);
		}
	}

	private static void take(ServerLevel level, KingdomsState state, Outpost post, Realm owner, Realm enemy) {
		War war = state.wars().between(owner.id, enemy.id);

		if (war != null) {
			war.turn(war.side(enemy.id), 4);
		}

		Settlement heir = state.settlementsOf(enemy).stream().filter(town -> !state.isOccupied(town)).min(java.util.Comparator.comparingDouble(town -> post.distanceTo(town.site.center().getX(), town.site.center().getZ())))
				.orElse(null);

		if (!post.isReady() || heir == null) {
			Chronicle.proclaim(level.getServer(), List.of(owner, enemy), "outpost_burnt", post.name, enemy.name, owner.name);
			state.lands().abandon(post);
		} else {
			Chronicle.proclaim(level.getServer(), List.of(owner, enemy), "outpost_taken", post.name, enemy.name, owner.name);
			post.fall(heir.id, war == null ? 0 : war.id);
		}

		SPOTTED.remove(post.id);
		state.setDirty();
	}

	/** Whether enemies of its owner stand at an outpost. */
	public static boolean isThreatened(KingdomsState state, Outpost post) {
		return SPOTTED.getOrDefault(post.id, Set.of()).stream().anyMatch(squad -> squad.isAway() && post.distanceTo(squad.x, squad.z) < Outpost.SIGHT);
	}

	/** Enemy companies an owner knows about thanks to his outposts. */
	public static Set<Squad> spotted(KingdomsState state, Realm realm) {
		Set<Squad> all = new HashSet<>();
		state.lands().outposts().stream().filter(post -> state.settlement(post.town) != null && state.settlement(post.town).realmId == realm.id).forEach(post -> all.addAll(SPOTTED.getOrDefault(post.id, Set.of())));
		return all;
	}
}
