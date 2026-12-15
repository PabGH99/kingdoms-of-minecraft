package net.kingdomsmod.realm;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.diplomacy.Road;
import net.kingdomsmod.diplomacy.Shipment;
import net.kingdomsmod.entity.GuideEntity;
import net.kingdomsmod.entity.PackLlama;
import net.kingdomsmod.entity.TradeShip;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.Trait;
import net.kingdomsmod.travel.Route;
import net.kingdomsmod.work.Commerce;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.Diplomacy;
import net.kingdomsmod.work.Goods;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Moves caravans and ships along their routes. Like companies they travel on the books, in step with the
 * sun; near players a merchant, his llamas or his ship show where the books say they are.
 */
public final class Caravans {
	/** Blocks a second on foot, without any hurry. */
	public static final double WALK = 3.6;
	public static final double SAIL = 5.8;
	private static final double SEEN = 104;
	/** Goods one animal, or one boat, carries. */
	private static final int LOAD = 30;
	private static final int MAX_ANIMALS = 4;
	/** A caravan waits for a guide this far behind, for so many steps. */
	private static final double LAG = 7;
	private static final int PATIENCE = 14;

	/** Those that can be seen at the moment. None of this is saved: it is made again from the books. */
	private static final Map<Integer, Troupe> TROUPES = new HashMap<>();
	private static long lastTime = -1;

	private static final class Troupe {
		private final GuideEntity guide;
		private final List<Entity> train = new ArrayList<>();
		private int waiting;

		private Troupe(GuideEntity guide) {
			this.guide = guide;
		}

		private void leave() {
			train.forEach(Entity::discard);
			guide.discard();
		}
	}

	private Caravans() {
	}

	static void reset() {
		TROUPES.clear();
		lastTime = -1;
	}

	/** Whether a merchant is really the one who leads a caravan now. */
	public static boolean isGuide(GuideEntity entity) {
		Troupe troupe = TROUPES.get(entity.shipmentId());
		return troupe != null && troupe.guide == entity;
	}

	private static double speed(KingdomsState state, Shipment shipment) {
		Settlement home = state.settlement(shipment.home);
		double speed = (shipment.route.sea() ? SAIL : WALK) * (home == null ? 1 : Trait.of(home.culture).voyage());

		if (shipment.route.sea()) {
			return speed * (1 + 0.15 * (home == null ? 0 : Math.max(0, Construction.effects(home).harbour() - 1)));
		}

		Road road = state.diplomacy().road(shipment.home, shipment.target);
		return road != null && road.isDone() ? speed * Road.SPEED : speed;
	}

	/** Days a trip takes one way. */
	public static double days(KingdomsState state, Shipment shipment) {
		return shipment.route.length() / speed(state, shipment) * 20 / KingdomsConfig.get().ticksPerDay;
	}

	/** Everybody travels for a whole day at once. */
	static void skip(MinecraftServer server, KingdomsState state) {
		for (Shipment shipment : List.copyOf(state.diplomacy().shipments())) {
			double left = speed(state, shipment) * KingdomsConfig.get().ticksPerDay / 20;

			// There and, if the day is long enough, back again.
			while (left > 0 && state.diplomacy().shipments().contains(shipment)) {
				double before = shipment.travelled;
				boolean arrived = shipment.advance(left);
				left -= Math.max(1, shipment.travelled - before);

				if (arrived) {
					dismiss(shipment.id);
					Commerce.arrive(server, state, shipment);
				}
			}
		}
	}

	public static void tick(ServerLevel level) {
		long time = level.getOverworldClockTime();
		// Sleeping through the night, or setting the clock, moves caravans too; a clock that stands still does not stop them.
		double ticks = lastTime < 0 || time <= lastTime ? Field.PACE : Math.min(time - lastTime, KingdomsConfig.get().ticksPerDay);
		lastTime = time;
		KingdomsState state = KingdomsState.get(level.getServer());

		for (Shipment shipment : List.copyOf(state.diplomacy().shipments())) {
			travel(level, state, shipment, speed(state, shipment) * ticks / 20);
			state.setDirty();
		}

		for (int id : List.copyOf(TROUPES.keySet())) {
			if (state.diplomacy().shipment(id) == null) {
				dismiss(id);
			}
		}
	}

	private static void dismiss(int shipment) {
		Troupe troupe = TROUPES.remove(shipment);

		if (troupe != null) {
			troupe.leave();
		}
	}

	private static void travel(ServerLevel level, KingdomsState state, Shipment shipment, double step) {
		Troupe troupe = TROUPES.get(shipment.id);

		if (troupe == null || !isLate(level, shipment, troupe)) {
			if (shipment.advance(step)) {
				dismiss(shipment.id);
				Commerce.arrive(level.getServer(), state, shipment);
				return;
			}
		}

		Route.Place place = shipment.place();
		boolean seen = level.isPositionEntityTicking(BlockPos.containing(place.x(), 64, place.z()))
				&& level.players().stream().anyMatch(player -> Math.hypot(player.getX() - place.x(), player.getZ() - place.z()) < SEEN);

		if (!seen) {
			dismiss(shipment.id);
		} else if (troupe == null) {
			appear(level, state, shipment, place);
		} else {
			lead(level, shipment, troupe);
		}
	}

	/** Whether the people are too far behind the books to go on. Those who cannot keep up are brought along in the end. */
	private static boolean isLate(ServerLevel level, Shipment shipment, Troupe troupe) {
		Route.Place place = shipment.place();

		if (Math.hypot(troupe.guide.getX() - place.x(), troupe.guide.getZ() - place.z()) <= LAG) {
			troupe.waiting = 0;
			return false;
		}

		if (++troupe.waiting < PATIENCE) {
			return true;
		}

		// He starts afresh where he should be.
		dismiss(shipment.id);
		return false;
	}

	// --- bodies ---------------------------------------------------------------------------------

	private static int animals(Shipment shipment) {
		double load = shipment.cargo.values().stream().mapToDouble(Double::doubleValue).sum();
		return Math.clamp((int) Math.ceil(load / LOAD), 1, MAX_ANIMALS);
	}

	private static void appear(ServerLevel level, KingdomsState state, Shipment shipment, Route.Place place) {
		Settlement home = state.settlement(shipment.home);
		Vec3 spot = shipment.route.sea() ? afloat(level, place.x(), place.z()) : Field.ground(level, place.x(), place.z(), Double.NaN);

		if (home == null || spot == null) {
			return;
		}

		float yaw = (float) Math.toDegrees(Math.atan2(-place.dx(), place.dz()));
		GuideEntity guide = ModContent.GUIDE.create(level, EntitySpawnReason.EVENT);
		guide.lead(level, home, shipment.id);
		guide.snapTo(spot.x, spot.y, spot.z, yaw, 0);
		Troupe troupe = new Troupe(guide);
		TROUPES.put(shipment.id, troupe);

		if (!level.addFreshEntity(guide)) {
			TROUPES.remove(shipment.id);
			return;
		}

		for (int i = 0; i < (shipment.route.sea() ? Math.min(2, animals(shipment)) : animals(shipment)); i++) {
			double back = (i + 1) * 2.2;
			Entity follower;

			if (shipment.route.sea()) {
				follower = new TradeShip(level);
				Vec3 water = i == 0 ? spot : afloat(level, place.x() - place.dx() * 4.5, place.z() - place.dz() * 4.5);

				if (water == null) {
					continue;
				}

				follower.snapTo(water.x, water.y, water.z, yaw, 0);
			} else {
				PackLlama llama = new PackLlama(level);
				Vec3 ground = Field.ground(level, place.x() - place.dx() * back, place.z() - place.dz() * back, spot.y);
				Vec3 near = ground == null ? spot : ground;
				llama.snapTo(near.x, near.y, near.z, yaw, 0);
				llama.pack(level);
				follower = llama;
			}

			if (level.addFreshEntity(follower)) {
				troupe.train.add(follower);

				if (follower instanceof PackLlama llama) {
					llama.setLeashedTo(guide, true);
				} else if (i == 0) {
					guide.startRiding(follower, true, false);
				}
			}
		}
	}

	private static void lead(ServerLevel level, Shipment shipment, Troupe troupe) {
		if (!troupe.guide.isAlive()) {
			return;
		}

		if (shipment.route.sea()) {
			for (int i = 0; i < troupe.train.size(); i++) {
				Route.Place next = shipment.route.after(shipment.travelled + 3 - i * 4.5);

				if (troupe.train.get(i) instanceof TradeShip ship) {
					ship.sail(next);
				}
			}

			return;
		}

		Route.Place ahead = shipment.route.after(shipment.travelled + 5);
		Vec3 ground = Field.ground(level, ahead.x(), ahead.z(), troupe.guide.getY());

		if (ground != null) {
			troupe.guide.walkTo(ground);
		}
	}

	/** Open water to float on. */
	private static @Nullable Vec3 afloat(ServerLevel level, double x, double z) {
		BlockPos column = BlockPos.containing(x, 0, z);

		if (!level.hasChunkAt(column)) {
			return null;
		}

		BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).below();
		return level.getFluidState(surface).is(FluidTags.WATER) ? new Vec3(x, surface.getY() + 0.6, z) : null;
	}

	// --- trouble --------------------------------------------------------------------------------

	/** The merchant has died on the road: part of the goods spills out, the rest is gone. */
	public static void guideDied(ServerLevel level, GuideEntity guide, @Nullable ServerPlayer killer) {
		KingdomsState state = KingdomsState.get(level.getServer());
		Shipment shipment = state.diplomacy().shipment(guide.shipmentId());
		Troupe troupe = TROUPES.get(guide.shipmentId());

		if (shipment == null || troupe == null || troupe.guide != guide) {
			return;
		}

		TROUPES.remove(shipment.id);
		// The animals run off; they were only ever seen because he was there.
		troupe.train.forEach(Entity::discard);

		for (Map.Entry<Resource, Double> good : shipment.cargo.entrySet()) {
			Goods.scatter(level, guide.blockPosition(), good.getKey(), good.getValue() * 0.5);
		}

		Settlement home = state.settlement(shipment.home);

		if (killer != null && home != null) {
			Garrison.alarm(home, killer);
			Diplomacy.offend(state, state.realmRuledBy(killer.getUUID()), state.realmOf(home), 15, 4);
		}

		Commerce.lose(level.getServer(), state, shipment);
	}
}
