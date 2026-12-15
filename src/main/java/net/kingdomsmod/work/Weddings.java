package net.kingdomsmod.work;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import net.kingdomsmod.court.Court;
import net.kingdomsmod.court.Intrigue;
import net.kingdomsmod.court.Kin;
import net.kingdomsmod.court.Match;
import net.kingdomsmod.court.Noble;
import net.kingdomsmod.court.Suit;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

/** Royal marriages (GDD 5.5): between ruling houses, or with a noble house at home. */
public final class Weddings {
	/** Days a proposal is waited for. */
	private static final int PATIENCE = 6;
	/** Trust two realms gain at the altar. */
	private static final double JOY = 16;
	private static final double MOST_DOWRY = 1000;

	private Weddings() {
	}

	/** Whether somebody is free to marry: {@link Match#RULER}, a relative who has grown up or a noble. */
	public static boolean isFree(KingdomsState state, Realm realm, int person) {
		if (state.court().match(realm.id, person) != null || person != Match.RULER && (Courts.isAbsent(state, person) || state.court().isRelated(realm.id, person))) {
			return false;
		}

		Kin kin = Courts.of(state, realm).kin(person);
		return person == Match.RULER ? realm.ruler != null : kin != null ? kin.isAdult() : Courts.of(state, realm).noble(person) != null;
	}

	/** Those of a ruling house somebody abroad could marry. */
	public static List<Integer> singles(KingdomsState state, Realm realm) {
		List<Integer> singles = new ArrayList<>();

		if (isFree(state, realm, Match.RULER)) {
			singles.add(Match.RULER);
		}

		Courts.of(state, realm).family().stream().filter(kin -> isFree(state, realm, kin.id)).forEach(kin -> singles.add(kin.id));
		return singles;
	}

	private static boolean isHeir(KingdomsState state, Realm realm, int person) {
		return person == Match.RULER || Courts.heir(state, realm).filter(heir -> heir.id() == person).isPresent();
	}

	/** What a ruler thinks of a proposal: yes from 0 on. */
	public static double consent(KingdomsState state, Realm judge, int own, Realm suitor, int person, double dowry) {
		double worth = dowry / Math.max(4, Wars.income(state, judge));
		double power = Wars.strength(state, suitor) / Math.max(1, Wars.strength(state, judge));
		return Intrigue.consent(state.diplomacy().trust(judge.id, suitor.id), state.diplomacy().reputation(suitor.id), power, Courts.of(state, judge).faith == Courts.of(state, suitor).faith,
				isHeir(state, suitor, person), isHeir(state, judge, own), worth, judge.personality);
	}

	/** Asks for somebody's hand. @return what the ruler is told */
	public static Component propose(MinecraftServer server, KingdomsState state, Realm from, int kin, Realm to, int other, double dowry) {
		double coins = Math.clamp(dowry, 0, MOST_DOWRY);

		if (!isFree(state, from, kin) || !isFree(state, to, other) || from == to && (kin == other || Courts.of(state, from).noble(other) == null || Courts.of(state, from).noble(kin) != null)) {
			return Component.translatable("message.kingdoms.wedding.impossible");
		}

		if (from.treasury < coins) {
			return Component.translatable("message.kingdoms.wedding.poor");
		}

		if (from == to) {
			Noble noble = Courts.of(state, from).noble(other);

			if (noble.loyalty() < 12) {
				return Component.translatable("message.kingdoms.wedding.refused", noble.fullName());
			}

			wed(server, state, from, kin, from, other, coins);
			noble.sway(20);
			return Component.translatable("message.kingdoms.wedding.done");
		}

		if (Wars.areAtWar(state, from, to) || to.ruler == null) {
			return Component.translatable("message.kingdoms.wedding.impossible");
		}

		Suit suit = state.court().court(from.id, kin, to.id, other, coins, PATIENCE);
		Chronicle.tell(server, to, Component.translatable("message.kingdoms.wedding.proposal", Courts.name(state, from, kin), from.name, Courts.name(state, to, other), Math.round(suit.dowry())));
		state.setDirty();
		return Component.translatable("message.kingdoms.wedding.sent", to.name);
	}

	private static void wed(MinecraftServer server, KingdomsState state, Realm from, int kin, Realm to, int other, double dowry) {
		String first = Courts.name(state, from, kin);
		String second = Courts.name(state, to, other);
		double coins = Math.min(dowry, Math.max(0, from.treasury));

		if (from != to) {
			from.treasury -= coins;
			to.treasury += coins;
			state.diplomacy().sway(from.id, to.id, JOY);
		} else {
			// Spent on the feast.
			from.treasury -= coins;
		}

		state.court().wed(from.id, kin, first, to.id, other, second, state.lastDay());
		Chronicle.proclaim(server, List.of(from, to), from == to ? "wedding_noble" : "wedding", first, from.name, second, to.name);
		state.setDirty();
	}

	/** The one who was asked answers. */
	public static boolean answer(MinecraftServer server, KingdomsState state, Suit suit, boolean yes) {
		Realm from = state.realm(suit.from());
		Realm to = state.realm(suit.to());
		state.court().suits().removeIf(each -> each.id() == suit.id());
		state.setDirty();

		if (from == null || to == null) {
			return false;
		}

		if (!yes || Wars.areAtWar(state, from, to) || !isFree(state, from, suit.kin()) || !isFree(state, to, suit.otherKin()) || from.treasury < suit.dowry()) {
			Chronicle.tell(server, from, Component.translatable("message.kingdoms.wedding.refused", to.name));
			return false;
		}

		wed(server, state, from, suit.kin(), to, suit.otherKin(), suit.dowry());
		return true;
	}

	static void passDay(MinecraftServer server, KingdomsState state) {
		for (Suit suit : List.copyOf(state.court().suits())) {
			Realm to = state.realm(suit.to());
			Realm from = state.realm(suit.from());

			// Villager kings sleep on it.
			if (to != null && from != null && to.hasVillagerRuler() && suit.days() < PATIENCE && state.court().suit(suit.id()) != null) {
				answer(server, state, suit, consent(state, to, suit.otherKin(), from, suit.kin(), suit.dowry()) >= 0);
			}
		}

		for (Realm realm : List.copyOf(state.realms())) {
			if (realm.hasVillagerRuler() && ThreadLocalRandom.current().nextDouble() < 0.04) {
				court(server, state, realm);
			}
		}
	}

	/** A villager king looks for a husband or a wife for somebody of his house. */
	private static void court(MinecraftServer server, KingdomsState state, Realm realm) {
		List<Integer> own = singles(state, realm);

		if (own.isEmpty()) {
			return;
		}

		int person = own.getFirst();

		for (Realm other : Diplomacy.neighbours(state, realm)) {
			List<Integer> theirs = other.ruler == null ? List.of() : singles(state, other);

			if (theirs.isEmpty() || state.court().areRelated(realm.id, other.id) || Wars.areAtWar(state, realm, other) || state.court().suits().stream().anyMatch(suit -> suit.from() == realm.id && suit.to() == other.id)) {
				continue;
			}

			// Not the ruler himself if he has somebody else to offer: people would talk.
			int match = theirs.getLast();
			double dowry = Math.floor(Math.clamp(realm.treasury * 0.15, 0, 40));

			if (consent(state, realm, person, other, match, 0) >= 0 && (Wars.isPlayer(other) || consent(state, other, match, realm, person, dowry) >= 0)) {
				propose(server, state, realm, person, other, match, dowry);
				return;
			}
		}
	}

	/** War between relatives is a scandal. */
	static void scandal(MinecraftServer server, KingdomsState state, Realm attacker, Realm victim) {
		if (state.court().areRelated(attacker.id, victim.id)) {
			state.diplomacy().honour(attacker.id, -6);
			attacker.legitimacy = Math.max(0, attacker.legitimacy - 5);
			Court court = Courts.of(state, attacker);
			court.nobles().forEach(noble -> noble.sway(-4));
			Chronicle.proclaim(server, List.of(attacker, victim), "war_of_relatives", attacker.name, victim.name);
		}
	}
}
