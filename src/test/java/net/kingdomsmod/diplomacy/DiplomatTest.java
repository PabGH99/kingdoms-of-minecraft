package net.kingdomsmod.diplomacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;

import net.kingdomsmod.diplomacy.Broker.Verdict;
import net.kingdomsmod.diplomacy.Diplomat.Bond;
import net.kingdomsmod.diplomacy.Diplomat.Side;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.rule.Resource;
import org.junit.jupiter.api.Test;

class DiplomatTest {
	private static final double[] PRICES = {0.1, 0.06, 0.04, 0.35, 0.9};

	private static Side side(Personality personality, double strength) {
		return new Side(personality, Culture.ROYAL, strength, 0, 60, 6, 50, false);
	}

	private static double weigh(Treaty treaty, boolean first, double fee, Side me, Side other, double trust) {
		return Diplomat.weigh(treaty, first, fee, 0, me, other, new Bond(trust, 1200, 0));
	}

	@Test
	void strangersTradeButDoNotMarry() {
		Side me = side(Personality.PEACEFUL, 10);
		Side other = side(Personality.DEFENSIVE, 10);
		assertTrue(weigh(Treaty.TRADE, true, 0, me, other, 0) > 0);
		assertTrue(weigh(Treaty.NON_AGGRESSION, true, 0, me, other, 0) > 0);
		assertTrue(weigh(Treaty.ALLIANCE, true, 0, me, other, 0) < 0);
		assertTrue(weigh(Treaty.UNION, true, 0, me, other, 30) < 0);
		assertTrue(weigh(Treaty.ALLIANCE, true, 0, me, other, 50) > 0);
		assertTrue(weigh(Treaty.UNION, true, 0, me, other, 75) > 0);
	}

	@Test
	void characterTipsTheScale() {
		Side other = side(Personality.DEFENSIVE, 10);
		assertTrue(weigh(Treaty.TRADE, true, 0, side(Personality.MERCANTILE, 10), other, -15) > 0);
		assertTrue(weigh(Treaty.TRADE, true, 0, side(Personality.ISOLATIONIST, 10), other, 5) < 0);
		// But even he can be won over.
		assertTrue(weigh(Treaty.TRADE, true, 0, side(Personality.ISOLATIONIST, 10), other, 45) > 0);
	}

	@Test
	void nobodySignsWithATraitor() {
		Side me = side(Personality.DEFENSIVE, 10);
		Side traitor = new Side(Personality.OPPORTUNIST, Culture.ROYAL, 10, 0, 60, 6, 10, true);
		assertTrue(weigh(Treaty.TRADE, true, 0, me, traitor, 5) < 0);
	}

	@Test
	void onlyTheWeakPayTribute() {
		Side bully = side(Personality.MILITARIST, 40);
		Side weak = side(Personality.PEACEFUL, 6);
		Side proud = side(Personality.MILITARIST, 30);
		double fee = Diplomat.fee(Treaty.TRIBUTE, weak);
		assertTrue(weigh(Treaty.TRIBUTE, false, fee, weak, bully, -10) > 0);
		assertTrue(weigh(Treaty.TRIBUTE, false, fee, proud, bully, -10) < 0);
		// Friends to count on make people brave.
		Side sheltered = new Side(Personality.PEACEFUL, Culture.ROYAL, 6, 60, 60, 6, 50, false);
		assertTrue(weigh(Treaty.TRIBUTE, false, fee, sheltered, bully, -10) < 0);
		// Not for any price.
		assertTrue(weigh(Treaty.TRIBUTE, false, 40, weak, bully, -10) < 0);
		double bargain = Diplomat.bargain(Treaty.TRIBUTE, false, 5, weak, bully, new Bond(-10, 1200, 0));
		assertTrue(bargain > 0 && bargain < 5, "bargain " + bargain);
	}

	@Test
	void theWeakLookForShelter() {
		Side strong = side(Personality.DEFENSIVE, 30);
		Side weak = side(Personality.DEFENSIVE, 8);
		assertTrue(weigh(Treaty.PROTECTION, false, 0.5, weak, strong, 10) > 0);
		assertTrue(weigh(Treaty.PROTECTION, false, 0.5, strong, weak, 10) < 0);
		assertTrue(weigh(Treaty.PROTECTION, true, 1.5, strong, weak, 10) > 0);
	}

	@Test
	void moneyHelps() {
		Side me = side(Personality.AMBITIOUS, 10);
		Side other = side(Personality.DEFENSIVE, 10);
		Bond bond = new Bond(-14, 1500, 0);
		assertEquals(Diplomat.Answer.HAGGLE, Diplomat.answer(Diplomat.weigh(Treaty.TRADE, true, 0, 0, me, other, bond)));
		double price = Diplomat.price(Treaty.TRADE, me, other, bond);
		assertTrue(price > 0 && Diplomat.weigh(Treaty.TRADE, true, 0, price, me, other, bond) >= 0);
	}

	private static Broker.Town town(double food, double iron, double coins) {
		Map<Resource, Double> stock = Map.of(Resource.FOOD, food, Resource.IRON, iron);
		return new Broker.Town(stock, resource -> resource == Resource.FOOD ? 100 : resource == Resource.IRON ? 40 : 0, resource -> 800, resource -> 0, coins, Personality.DEFENSIVE);
	}

	private static double price(Resource resource) {
		return PRICES[resource.ordinal()];
	}

	@Test
	void fairDealsAreSigned() {
		Broker.Town rich = town(600, 5, 50);
		Broker.Town hungry = town(20, 45, 50);
		Deal deal = Broker.match(1, rich, 2, hungry, 2, DiplomatTest::price).orElseThrow();
		assertEquals(Resource.FOOD, deal.good());
		assertTrue(deal.isSound());
		assertEquals(Verdict.YES, Broker.judge(deal, true, rich, 0, 1000, false, DiplomatTest::price));
		assertEquals(Verdict.YES, Broker.judge(deal, false, hungry, 0, 1000, false, DiplomatTest::price));
		assertEquals(Verdict.GOODS, Broker.judge(deal, true, hungry, 0, 1000, false, DiplomatTest::price));
		assertEquals(Optional.empty(), Broker.match(1, rich, 2, rich, 2, DiplomatTest::price));
	}

	@Test
	void hagglingEndsInADeal() {
		Broker.Town rich = town(600, 5, 50);
		Deal cheap = new Deal(1, 2, Resource.FOOD, 50, 2, 4, 1, Optional.empty(), 0, 2);
		assertEquals(Verdict.PRICE, Broker.judge(cheap, true, rich, 0, 1000, false, DiplomatTest::price));
		Deal wish = Broker.haggle(cheap, true, rich, 0, 1000, false, DiplomatTest::price).orElseThrow();
		assertTrue(wish.coins() > 4 && wish.coins() < 7, "asks " + wish.coins());
		assertEquals(Verdict.YES, Broker.judge(wish, true, rich, 0, 1000, false, DiplomatTest::price));
		// Customs come on top.
		assertTrue(Broker.haggle(cheap, true, rich, 0, 1000, true, DiplomatTest::price).orElseThrow().coins() > wish.coins());
		// Too much to ask for: less of it, then.
		Deal huge = new Deal(1, 2, Resource.FOOD, 200, 1, 20, 20, Optional.empty(), 0, 2);
		assertTrue(Broker.haggle(huge, true, rich, 0, 1000, false, DiplomatTest::price).orElseThrow().amount() < 100);
	}
}
