package net.kingdomsmod.work;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.court.Captive;
import net.kingdomsmod.court.Court;
import net.kingdomsmod.court.Noble;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.war.Cause;
import net.kingdomsmod.war.Terms;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

/** People who matter, behind bars (GDD ch. 18): how they get there, and how they get out. */
public final class Prisons {
	/** A villager king does not feed a prisoner for longer. */
	private static final int LONG = 25;
	private static final double MOST = 1000;

	private Prisons() {
	}

	/** A town has fallen: whoever commanded there, or had his seat there, has not got away. */
	static void sack(MinecraftServer server, KingdomsState state, Settlement town, Realm owner, Realm victor, List<Soldier> beaten) {
		Soldier general = town.army.general();
		beaten.stream().filter(soldier -> !soldier.isHired() && (soldier == general || town.army.isCaptain(soldier))).limit(2).forEach(soldier -> take(server, state, Captive.Kind.CAPTAIN, soldier.name, owner, victor, 0));
		Court court = Courts.of(state, owner);
		Courts.seated(state, court).stream().filter(noble -> noble.town == town.id).limit(1).forEach(noble -> {
			if (ThreadLocalRandom.current().nextDouble() < 0.6) {
				take(server, state, Captive.Kind.NOBLE, noble.fullName(), owner, victor, noble.id);
			}
		});

		if (town.id == owner.capitalId) {
			court.family().stream().filter(kin -> kin.isAdult() && !Courts.isAbsent(state, kin.id)).findFirst().ifPresent(kin -> {
				if (ThreadLocalRandom.current().nextDouble() < 0.6) {
					take(server, state, Captive.Kind.ROYAL, kin.fullName(), owner, victor, kin.id);
				}
			});
		}
	}

	static void take(MinecraftServer server, KingdomsState state, Captive.Kind kind, String name, Realm from, Realm holder, int person) {
		state.court().capture(kind, name, from.id, holder.id, person);
		Chronicle.proclaim(server, List.of(from, holder), "captured", name, from.name, holder.name);
		state.setDirty();
	}

	/** Back home. Officers take up arms again. */
	private static void home(KingdomsState state, Captive captive) {
		state.court().release(captive);
		Realm realm = state.realm(captive.from());
		Settlement capital = realm == null ? null : state.settlement(realm.capitalId);

		if (captive.kind() == Captive.Kind.CAPTAIN && capital != null && !state.isOccupied(capital)) {
			Military.enlist(capital);
		}

		state.setDirty();
	}

	/** The holder opens the door and asks for nothing. */
	public static void free(MinecraftServer server, KingdomsState state, Captive captive) {
		Realm holder = state.realm(captive.holder());
		Realm from = state.realm(captive.from());
		home(state, captive);

		if (holder == null || from == null) {
			return;
		}

		if (captive.kind() == Captive.Kind.TRAITOR) {
			Court court = Courts.of(state, holder);
			Noble noble = court.noble(captive.person());

			if (noble != null) {
				noble.sway(45 - noble.loyalty());
			}

			Courts.seated(state, court).forEach(other -> other.sway(3));
			Chronicle.report(server, holder, "pardoned", captive.name(), holder.name);
		} else {
			state.diplomacy().sway(holder.id, from.id, captive.kind() == Captive.Kind.ROYAL ? 16 : 8);
			state.diplomacy().honour(holder.id, 1);
			Chronicle.proclaim(server, List.of(from, holder), "freed", captive.name(), from.name, holder.name);
		}
	}

	/** The holder names a price. */
	public static void ask(MinecraftServer server, KingdomsState state, Captive captive, double coins) {
		double price = Math.clamp(Math.floor(coins), 0, MOST);
		Realm holder = state.realm(captive.holder());
		Realm from = state.realm(captive.from());

		if (captive.kind() == Captive.Kind.TRAITOR || holder == null || from == null) {
			return;
		}

		state.court().ask(captive, price);

		if (price > 0) {
			Chronicle.tell(server, from, Component.translatable("message.kingdoms.ransom.asked", holder.name, Math.round(price), captive.name()));
		}

		state.setDirty();
	}

	/** The price is paid. */
	public static boolean pay(MinecraftServer server, KingdomsState state, Captive captive) {
		Realm holder = state.realm(captive.holder());
		Realm from = state.realm(captive.from());

		if (captive.asked() <= 0 || holder == null || from == null || from.treasury < captive.asked()) {
			return false;
		}

		from.treasury -= captive.asked();
		holder.treasury += captive.asked();
		home(state, captive);
		state.diplomacy().sway(holder.id, from.id, 3);
		Chronicle.proclaim(server, List.of(from, holder), "ransomed", captive.name(), from.name, holder.name, Diplomacy.number(captive.asked()));
		return true;
	}

	/** There is no way back from this. */
	public static void execute(MinecraftServer server, KingdomsState state, Captive captive) {
		Realm holder = state.realm(captive.holder());
		Realm from = state.realm(captive.from());
		state.court().release(captive);
		state.setDirty();

		if (holder == null || from == null) {
			return;
		}

		if (captive.person() != 0) {
			Courts.mourn(server, state, from, captive.person());
			Courts.remove(state, from, captive.person());
		}

		if (captive.kind() == Captive.Kind.TRAITOR) {
			// Some are afraid now, and some will remember.
			Courts.seated(state, Courts.of(state, holder)).forEach(other -> other.sway(-7));
			holder.legitimacy = Math.max(0, holder.legitimacy - 2);
		} else {
			boolean spy = captive.kind() == Captive.Kind.SPY;
			state.diplomacy().sway(holder.id, from.id, spy ? -8 : captive.kind() == Captive.Kind.ROYAL ? -45 : -22);
			state.diplomacy().honour(holder.id, spy ? -1 : captive.kind() == Captive.Kind.ROYAL ? -12 : -6);

			if (captive.kind() == Captive.Kind.ROYAL) {
				state.wars().resent(from.id, holder.id, Cause.REGICIDE, state.lastDay() + LONG);
			}
		}

		Chronicle.proclaim(server, List.of(from, holder), "executed", captive.name(), holder.name);
	}

	/** Peace opens the cells: those of both sides, or only those of the one who has won. */
	static void peace(MinecraftServer server, KingdomsState state, Realm first, Realm second, Terms terms) {
		List<Captive> free = state.court().captives().stream().filter(captive -> captive.kind() != Captive.Kind.TRAITOR)
				.filter(captive -> captive.from() == first.id && captive.holder() == second.id || captive.from() == second.id && captive.holder() == first.id)
				.filter(captive -> terms.isWhite() || captive.from() == terms.winner()).toList();

		if (!free.isEmpty()) {
			free.forEach(captive -> home(state, captive));
			Chronicle.proclaim(server, List.of(first, second), "prisoners_home", first.name, second.name, Integer.toString(free.size()));
		}
	}

	static void passDay(MinecraftServer server, KingdomsState state) {
		for (Captive captive : List.copyOf(state.court().captives())) {
			Realm holder = state.realm(captive.holder());
			Realm from = state.realm(captive.from());

			if (holder == null || from == null || state.court().captive(captive.id()) == null) {
				continue;
			}

			double fair = captive.kind().ransom();

			if (captive.asked() > 0 && from.hasVillagerRuler() && captive.asked() <= fair * 1.5 && from.treasury >= captive.asked() * 1.4 && pay(server, state, captive)) {
				continue;
			}

			if (!holder.hasVillagerRuler()) {
				continue;
			}

			if (captive.kind() == Captive.Kind.TRAITOR) {
				if (captive.days() >= 6) {
					if (ThreadLocalRandom.current().nextBoolean()) {
						free(server, state, captive);
					} else {
						execute(server, state, captive);
					}
				}
			} else if (captive.days() >= LONG) {
				free(server, state, captive);
			} else if (captive.asked() <= 0 && captive.days() >= 2) {
				ask(server, state, captive, fair * ThreadLocalRandom.current().nextDouble(0.9, 1.3));
			}
		}
	}
}
