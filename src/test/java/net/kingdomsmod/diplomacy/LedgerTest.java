package net.kingdomsmod.diplomacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.mojang.serialization.JsonOps;

import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.travel.Route;
import org.junit.jupiter.api.Test;

class LedgerTest {
	private final Ledger ledger = new Ledger();

	@Test
	void shieldsDoNotGoRoundInCircles() {
		ledger.sign(Treaty.PROTECTION, 1, 2, 1, 10, 0);
		assertFalse(ledger.canBind(2, 3, Treaty.PROTECTION) || ledger.canBind(3, 2, Treaty.PROTECTION) || ledger.canBind(3, 1, Treaty.PROTECTION));
		assertTrue(ledger.canBind(1, 3, Treaty.PROTECTION) && ledger.canSign(3, 1, Treaty.PROTECTION) && ledger.canBind(2, 3, Treaty.TRADE));
	}

	@Test
	void widerTreatiesReplaceLesserOnes() {
		ledger.sign(Treaty.TRADE, 1, 2, 0, 0, 0);
		ledger.sign(Treaty.NON_AGGRESSION, 1, 2, 0, 0, 0);
		ledger.sign(Treaty.ALLIANCE, 1, 2, 0, 0, 0);
		assertEquals(2, ledger.pacts().size());
		assertTrue(ledger.has(2, 1, Treaty.ACCESS) && ledger.has(1, 2, Treaty.NON_AGGRESSION) && ledger.has(1, 2, Treaty.TRADE));
		assertFalse(ledger.has(1, 2, Treaty.UNION) || ledger.has(1, 3, Treaty.ACCESS));
		assertFalse(ledger.canSign(1, 2, Treaty.TRIBUTE) || ledger.canSign(1, 2, Treaty.PROTECTION) || ledger.canSign(1, 2, Treaty.ACCESS));
		ledger.sign(Treaty.UNION, 2, 1, 0, 0, 0);
		assertEquals(1, ledger.pacts().size());
	}

	@Test
	void treatiesMakeFriendsOverTime() {
		for (int day = 0; day < 60; day++) {
			ledger.settle(1, 2, 0);
		}

		assertEquals(0, ledger.trust(1, 2), 0.01);
		ledger.sign(Treaty.TRADE, 1, 2, 0, 0, 0);
		ledger.sign(Treaty.NON_AGGRESSION, 1, 2, 0, 0, 0);

		for (int day = 0; day < 60; day++) {
			ledger.settle(1, 2, 0);
		}

		assertEquals(20, ledger.trust(1, 2), 0.5);
	}

	@Test
	void traitorsAreRemembered() {
		ledger.sign(Treaty.ALLIANCE, 1, 2, 0, 0, 0);
		Pact pact = ledger.sign(Treaty.ALLIANCE, 2, 3, 0, 0, 0);
		assertEquals(Set.of(1, 2, 3), ledger.bloc(1));
		ledger.betray(pact, 3);
		assertTrue(ledger.trust(2, 3) < -30, "victim " + ledger.trust(2, 3));
		assertTrue(ledger.trust(1, 3) < -15, "friend of the victim " + ledger.trust(1, 3));
		assertTrue(ledger.reputation(3) < 30 && ledger.reputation(2) == Ledger.START);
		assertEquals(Set.of(3), ledger.bloc(3));
		ledger.honour(3, -10);
		assertTrue(ledger.reviewOutcast(3, List.of(1, 2, 3)) && ledger.isOutcast(3));
		assertFalse(ledger.reviewOutcast(3, List.of(1, 2, 3)));
	}

	@Test
	void givingNoticeIsFair() {
		Pact pact = ledger.sign(Treaty.TRADE, 1, 2, 0, 0, 0);
		ledger.renounce(pact);
		assertTrue(ledger.has(1, 2, Treaty.TRADE));
		assertTrue(ledger.expire().isEmpty() && ledger.expire().isEmpty());
		assertEquals(List.of(pact), ledger.expire());
		assertFalse(ledger.has(1, 2, Treaty.TRADE));
		assertEquals(Ledger.START, ledger.reputation(1));
	}

	@Test
	void debtsRunOut() {
		Pact pact = ledger.sign(Treaty.TRIBUTE, 1, 2, 3, 0, 0);
		assertEquals(3, ledger.balance(1));
		assertEquals(-3, ledger.balance(2));
		assertFalse(ledger.pay(pact, false) || ledger.pay(pact, false) || ledger.pay(pact, true) || ledger.pay(pact, false) || ledger.pay(pact, false));
		assertTrue(ledger.pay(pact, false));
	}

	@Test
	void giftsWearOff() {
		double first = ledger.gift(1, 2, 40, 60, 10);
		double second = ledger.gift(1, 2, 40, 60, 10);
		assertTrue(first > 8 && first < 20 && second < first / 4, first + " then " + second);
	}

	@Test
	void newRulersStartAgain() {
		ledger.sway(1, 2, 80);
		ledger.honour(1, -30);
		ledger.newRuler(1);
		assertEquals(48, ledger.trust(1, 2), 1e-9);
		assertEquals(32, ledger.reputation(1), 1e-9);
		ledger.sign(Treaty.TRADE, 1, 2, 0, 0, 0);
		ledger.forget(1);
		assertTrue(ledger.pacts().isEmpty() && ledger.trust(1, 2) == 0);
	}

	@Test
	void survivesSaving() {
		ledger.sign(Treaty.PROTECTION, 1, 2, 2.5, 12, 4);
		ledger.sway(1, 2, 33);
		ledger.honour(7, 12);
		Deal deal = new Deal(10, 20, Resource.FOOD, 20, 2, 5, 1.5, Optional.of(Resource.IRON), 3, 1);
		ledger.sign(deal, 9).schedule();
		ledger.propose(1, 2, Treaty.TRADE, true, 0, -10, false, true, 5.25, 8);
		ledger.propose(2, 1, deal, false, 5.25, 8);
		Route route = new Route(List.of(new Route.Point(0, 0), new Route.Point(900, 0)), false);
		Shipment shipment = new Shipment(ledger.takeId(), 1, 10, 20, java.util.Map.of(Resource.FOOD, 20.0), 0, route);
		shipment.advance(50);
		ledger.shipments().add(shipment);
		ledger.build(10, 20, route).laid.add(77L);
		ledger.buildRoads();

		var saved = Ledger.CODEC.encodeStart(JsonOps.INSTANCE, ledger).getOrThrow();
		Ledger loaded = Ledger.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
		assertEquals(saved, Ledger.CODEC.encodeStart(JsonOps.INSTANCE, loaded).getOrThrow());
		assertEquals(deal, loaded.contracts().getFirst().deal);
		assertEquals(11, loaded.contracts().getFirst().next);
		assertEquals(50, loaded.shipments().getFirst().travelled);
		assertEquals(Road.PACE, loaded.road(20, 10).built());
		assertTrue(loaded.takeId() > loaded.shipments().getFirst().id);
	}
}
