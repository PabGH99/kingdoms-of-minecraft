package net.kingdomsmod.diplomacy;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.kingdomsmod.rule.Resource;

/**
 * Terms of a trade contract (GDD 12.2): so much of this, every so many days, for that.
 *
 * @param seller   settlement that sends the goods
 * @param buyer    settlement that gets them
 * @param amount   goods in each delivery
 * @param every    days between two deliveries
 * @param times    how many deliveries there are
 * @param coins    paid for each delivery
 * @param barter   goods given in exchange for each delivery, if any
 * @param returned how much of them
 * @param penalty  coins owed by whoever does not keep his side of a delivery
 */
public record Deal(int seller, int buyer, Resource good, int amount, int every, int times, double coins, Optional<Resource> barter, int returned, double penalty) {
	public static final int MAX_AMOUNT = 200;
	public static final int MAX_EVERY = 10;
	public static final int MAX_TIMES = 30;

	public static final Codec<Deal> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("seller").forGetter(Deal::seller),
			Codec.INT.fieldOf("buyer").forGetter(Deal::buyer),
			Resource.CODEC.fieldOf("good").forGetter(Deal::good),
			Codec.INT.fieldOf("amount").forGetter(Deal::amount),
			Codec.INT.fieldOf("every").forGetter(Deal::every),
			Codec.INT.fieldOf("times").forGetter(Deal::times),
			Codec.DOUBLE.optionalFieldOf("coins", 0.0).forGetter(Deal::coins),
			Resource.CODEC.optionalFieldOf("barter").forGetter(Deal::barter),
			Codec.INT.optionalFieldOf("returned", 0).forGetter(Deal::returned),
			Codec.DOUBLE.optionalFieldOf("penalty", 0.0).forGetter(Deal::penalty)
	).apply(i, Deal::new));

	/** Whether it makes sense at all, whoever wrote it. */
	public boolean isSound() {
		return seller != buyer && amount > 0 && amount <= MAX_AMOUNT && every > 0 && every <= MAX_EVERY && times > 0 && times <= MAX_TIMES && coins >= 0 && coins <= 1e5 && returned >= 0
				&& returned <= MAX_AMOUNT && penalty >= 0 && penalty <= 1e5 && (barter.isEmpty() ? returned == 0 : returned > 0 && barter.get() != good);
	}

	public Deal paying(double coins, int returned) {
		return new Deal(seller, buyer, good, amount, every, times, coins, barter, returned, penalty);
	}

	/** The same terms for less of everything. */
	public Deal smaller(int amount) {
		double part = (double) amount / this.amount;
		return new Deal(seller, buyer, good, amount, every, times, Math.round(coins * part * 10) / 10.0, barter, barter.isEmpty() ? 0 : Math.max(1, (int) Math.round(returned * part)), penalty);
	}
}
