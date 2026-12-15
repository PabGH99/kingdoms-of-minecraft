package net.kingdomsmod.realm;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.court.Court;
import net.kingdomsmod.court.Kin;
import net.kingdomsmod.court.Noble;
import net.kingdomsmod.entity.CourtierEntity;
import net.kingdomsmod.work.Courts;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;

/** Gives the people of a court bodies while players are around: the ruling house in the palace, nobles where they have their seat. */
public final class Courtiers {
	private static final int ROOM = 8;

	/** Number of the person to whoever plays him at the moment. */
	private static final Map<Integer, CourtierEntity> BODIES = new HashMap<>();

	private Courtiers() {
	}

	static void reset() {
		BODIES.clear();
	}

	/** Whether this very body still stands for somebody who should be here. */
	public static boolean isThere(CourtierEntity body) {
		if (BODIES.get(body.person()) != body || !(body.level() instanceof ServerLevel level)) {
			return false;
		}

		Settlement home = body.settlement();
		return home != null && guests(KingdomsState.get(level.getServer()), home).contains(body.person());
	}

	/** Who can be met in a town: not those in a cell, and nobody at all under foreign soldiers. */
	private static List<Integer> guests(KingdomsState state, Settlement town) {
		Realm realm = state.realmOf(town);
		List<Integer> people = new ArrayList<>();

		if (realm == null || state.isOccupied(town)) {
			return people;
		}

		Court court = Courts.of(state, realm);

		if (realm.capitalId == town.id) {
			court.family().stream().filter(kin -> !Courts.isAbsent(state, kin.id)).forEach(kin -> people.add(kin.id));
		}

		court.nobles().stream().filter(noble -> noble.town == town.id && !Courts.isAbsent(state, noble.id)).forEach(noble -> people.add(noble.id));
		return people.size() > ROOM ? people.subList(0, ROOM) : people;
	}

	static void tend(ServerLevel level, KingdomsState state, Settlement town) {
		BODIES.values().removeIf(CourtierEntity::isRemoved);

		for (int person : guests(state, town)) {
			if (BODIES.containsKey(person)) {
				continue;
			}

			Court court = Courts.of(state, state.realmOf(town));
			Kin kin = court.kin(person);
			Noble noble = court.noble(person);
			BlockPos place = town.site.palace().map(Site.Palace::hall).orElse(town.site.center());
			BlockPos spot = town.site.palace().isPresent() ? Garrison.indoors(level, place, 4) : Garrison.outdoors(level, place, 10);

			if (spot == null || !level.isPositionEntityTicking(spot)) {
				return;
			}

			CourtierEntity body = ModContent.COURTIER.create(level, EntitySpawnReason.EVENT);

			if (noble != null) {
				body.embody(town, noble);
			} else {
				body.embody(town, kin);
			}

			body.setHomeTo(place, town.site.palace().isPresent() ? 7 : 14);
			Garrison.settle(body, spot);

			if (level.addFreshEntity(body)) {
				BODIES.put(person, body);
			}

			// One a time: they walk in, they do not pop up all together.
			return;
		}
	}
}
