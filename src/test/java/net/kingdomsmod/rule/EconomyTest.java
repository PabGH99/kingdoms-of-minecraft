package net.kingdomsmod.rule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.kingdomsmod.labour.Production;
import org.junit.jupiter.api.Test;

class EconomyTest {
	private final Economy.Tuning tuning = new Economy.Tuning();

	private static Production.Day harvest(double food, double coins) {
		return new Production.Day(Map.of(Resource.FOOD, food), Map.of(), coins, 0, Map.of(), Map.of());
	}

	private Economy.Result day(TaxLevel tax, double treasury, double food, int soldiers, Production.Day work) {
		return Economy.day(new Economy.Input(20, soldiers, 60, tax, treasury, Map.of(Resource.FOOD, food), work, 1, 0, resource -> 1000, 0, 0, 0), tuning);
	}

	@Test
	void heavierTaxesEarnMoreAndAngerMore() {
		Economy.Result low = day(TaxLevel.LOW, 0, 100, 0, harvest(0, 0));
		Economy.Result crushing = day(TaxLevel.CRUSHING, 0, 100, 0, harvest(0, 0));
		assertTrue(crushing.taxIncome() > low.taxIncome());
		assertTrue(crushing.satisfaction() < low.satisfaction());
	}

	@Test
	void famineHurtsMoodAndUnpaidSoldiersToo() {
		Economy.Result result = day(TaxLevel.NONE, 0, 0, 10, harvest(0, 0));
		assertTrue(result.hungry());
		assertTrue(result.unpaid());
		assertTrue(result.moodFromHunger() < 0);
		assertTrue(result.moodFromWages() < 0);
		assertTrue(result.satisfaction() < 60);
	}

	@Test
	void buildingsAreLookedAfterOnlyWithWhatIsLeft() {
		Economy.Input poor = new Economy.Input(20, 4, 60, TaxLevel.NONE, 2, Map.of(Resource.FOOD, 100.0), harvest(0, 0), 1, 0, resource -> 1000, 0, 0, 5);
		Economy.Result result = Economy.day(poor, tuning);
		assertEquals(0, result.upkeepPaid());
		assertEquals(Economy.day(new Economy.Input(20, 4, 60, TaxLevel.NONE, 2, Map.of(Resource.FOOD, 100.0), harvest(0, 0), 1, 0, resource -> 1000, 0, 0, 0), tuning).satisfaction(),
				result.satisfaction(), 1e-9, "nobody complains about missing maintenance");
		assertEquals(5, Economy.day(new Economy.Input(20, 4, 60, TaxLevel.NONE, 200, Map.of(Resource.FOOD, 100.0), harvest(0, 0), 1, 0, resource -> 1000, 0, 0, 5), tuning).upkeepPaid());
	}

	@Test
	void goodsAndCoinsAreConserved() {
		Economy.Result result = day(TaxLevel.NORMAL, 10, 100, 4, harvest(30, 2));
		assertEquals(100 + 30 - result.foodEaten(), result.stock().get(Resource.FOOD), 1e-9);
		assertEquals(10 + result.taxIncome() + 2 - result.wagesPaid(), result.treasury(), 1e-9);
		assertTrue(result.treasury() >= 0);
	}
}
