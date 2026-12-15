package net.kingdomsmod.work;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.court.Captive;
import net.kingdomsmod.court.Court;
import net.kingdomsmod.court.Errand;
import net.kingdomsmod.court.Intrigue;
import net.kingdomsmod.court.Mission;
import net.kingdomsmod.court.Noble;
import net.kingdomsmod.naming.NameGenerator;
import net.kingdomsmod.realm.Chronicle;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Aim;
import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.rule.Resource;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

/** What realms do to each other in the dark (GDD ch. 18). */
public final class Spies {
	/** Spies a crown can keep on the road at once. */
	public static final int MOST = 2;
	private static final double PURSE = 0.12;
	private static final double FULL_PURSE = 80;
	private static final double ASHES = 0.3;

	private Spies() {
	}

	public static double chance(KingdomsState state, Realm target, Mission mission) {
		Settlement capital = state.settlement(target.capitalId);
		return Intrigue.success(mission, Courts.of(state, target).watch(), capital == null ? 0 : capital.soldiers());
	}

	/** @return what the ruler is told */
	public static Component send(KingdomsState state, Realm from, Realm to, Mission mission) {
		if (from == to || state.court().errands().stream().filter(errand -> errand.from() == from.id).count() >= MOST) {
			return Component.translatable("message.kingdoms.spy.busy", MOST);
		}

		if (from.treasury < mission.cost()) {
			return Component.translatable("message.kingdoms.spy.poor", mission.cost());
		}

		if (mission == Mission.FREE && state.court().cells(to.id).stream().noneMatch(captive -> captive.from() == from.id)) {
			return Component.translatable("message.kingdoms.spy.nobody", to.name);
		}

		from.treasury -= mission.cost();
		Errand errand = state.court().send(from.id, to.id, mission, NameGenerator.person(from.culture, ThreadLocalRandom.current()), Diplomacy.distance(state, from, to));
		state.setDirty();
		return Component.translatable("message.kingdoms.spy.left", errand.name(), to.name, Math.max(1, (int) Math.ceil(errand.days())));
	}

	static void arrive(MinecraftServer server, KingdomsState state, Errand errand) {
		Realm from = state.realm(errand.from());
		Realm to = state.realm(errand.to());

		if (from != null && to != null) {
			ThreadLocalRandom random = ThreadLocalRandom.current();
			carryOut(server, state, errand, from, to, random.nextDouble() < chance(state, to, errand.mission()), random.nextDouble() < Intrigue.caught(Courts.of(state, to).watch()));
		}
	}

	/** @param caught whether he is, if it goes wrong */
	public static void carryOut(MinecraftServer server, KingdomsState state, Errand errand, Realm from, Realm to, boolean works, boolean caught) {
		Settlement capital = state.settlement(to.capitalId);
		state.setDirty();

		if (!works || capital == null) {
			if (caught) {
				state.court().capture(Captive.Kind.SPY, errand.name(), from.id, to.id, 0);
				Diplomacy.offend(state, from, to, errand.mission().offence(), 2);
				Chronicle.proclaim(server, List.of(from, to), "spy_caught", errand.name(), from.name, to.name);
			} else {
				Chronicle.tell(server, from, Component.translatable("message.kingdoms.spy.failed", errand.name(), to.name));
			}

			return;
		}

		switch (errand.mission()) {
			case WATCH -> {
				state.court().learn(from.id, to.id);
				int soldiers = state.settlementsOf(to).stream().mapToInt(Settlement::soldiers).sum();
				Chronicle.tell(server, from, Component.translatable("message.kingdoms.spy.watch", errand.name(), to.name, soldiers, Math.round(to.treasury), Component.translatable(Statesman.aim(state, to).translationKey())));
			}
			case STEAL -> {
				double purse = Math.floor(Math.min(FULL_PURSE, Math.max(0, to.treasury) * PURSE));
				to.treasury -= purse;
				from.treasury += purse;
				Chronicle.tell(server, from, Component.translatable("message.kingdoms.spy.steal", errand.name(), Math.round(purse), to.name));
				Chronicle.tell(server, to, Component.translatable("message.kingdoms.spy.robbed", Math.round(purse)));
			}
			case BURN -> {
				Map.Entry<Resource, Double> most = capital.stock.entrySet().stream().max(Map.Entry.comparingByValue()).orElse(null);

				if (most != null) {
					Resource resource = most.getKey();
					double lost = Math.floor(most.getValue() * ASHES);
					capital.stock.merge(resource, -lost, Double::sum);
					Component name = Component.translatable(resource.translationKey());
					Chronicle.tell(server, from, Component.translatable("message.kingdoms.spy.burn", errand.name(), capital.name, Math.round(lost), name));
					Chronicle.tell(server, to, Component.translatable("message.kingdoms.spy.burnt", capital.name, Math.round(lost), name));
				}
			}
			case BRIBE -> {
				Court court = Courts.of(state, to);
				Noble noble = Courts.seated(state, court).stream().min(Comparator.comparingDouble(Noble::loyalty)).orElse(null);

				if (noble == null) {
					Chronicle.tell(server, from, Component.translatable("message.kingdoms.spy.failed", errand.name(), to.name));
				} else {
					noble.sway(-25);
					Chronicle.tell(server, from, Component.translatable("message.kingdoms.spy.bribe", noble.fullName(), to.name));
				}
			}
			case FREE -> {
				Captive captive = state.court().cells(to.id).stream().filter(each -> each.from() == from.id).max(Comparator.comparingInt(each -> each.kind().ransom())).orElse(null);

				if (captive != null) {
					state.court().release(captive);
					Chronicle.proclaim(server, List.of(from, to), "escaped", captive.name(), from.name, to.name);
				}
			}
		}
	}

	/** Crafty kings spy on those they do not like. Friends and strangers are left alone. */
	static void passDay(MinecraftServer server, KingdomsState state) {
		if (!KingdomsConfig.get().aiSpies) {
			return;
		}

		ThreadLocalRandom random = ThreadLocalRandom.current();

		for (Realm realm : List.copyOf(state.realms())) {
			boolean crafty = realm.personality == Personality.OPPORTUNIST || realm.personality == Personality.AMBITIOUS || realm.personality == Personality.EXPANSIONIST;

			if (!realm.hasVillagerRuler() || realm.treasury < 60 || random.nextDouble() > (crafty ? 0.05 : 0.015)) {
				continue;
			}

			Realm rival = Diplomacy.neighbours(state, realm).stream().filter(other -> !Wars.isFriend(state, realm, other)).min(Comparator.comparingDouble(other -> state.diplomacy().trust(realm.id, other.id))).orElse(null);

			if (rival == null || state.diplomacy().trust(realm.id, rival.id) > -15 && !Wars.areAtWar(state, realm, rival)) {
				continue;
			}

			boolean held = state.court().cells(rival.id).stream().anyMatch(captive -> captive.from() == realm.id);
			Aim aim = Statesman.aim(state, realm);
			send(state, realm, rival, held ? Mission.FREE : aim == Aim.CONQUER || aim == Aim.ARM ? Mission.WATCH : random.nextDouble() < 0.6 ? Mission.STEAL : Mission.BURN);
		}
	}
}
