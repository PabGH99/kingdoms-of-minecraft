package net.kingdomsmod.diplomacy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** A deal that has been signed, and how it is going. */
public final class TradeContract {
	/** Broken promises after which nobody wants to hear any more. */
	public static final int PATIENCE = 3;

	static final Codec<TradeContract> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(contract -> contract.id),
			Deal.CODEC.fieldOf("deal").forGetter(contract -> contract.deal),
			Codec.INT.fieldOf("next").forGetter(contract -> contract.next),
			Codec.INT.optionalFieldOf("sent", 0).forGetter(contract -> contract.sent),
			Codec.INT.optionalFieldOf("delivered", 0).forGetter(contract -> contract.delivered),
			Codec.INT.optionalFieldOf("missed_by_seller", 0).forGetter(contract -> contract.missedBySeller),
			Codec.INT.optionalFieldOf("missed_by_buyer", 0).forGetter(contract -> contract.missedByBuyer)
	).apply(i, TradeContract::new));

	public final int id;
	public final Deal deal;
	/** Day of the next delivery. */
	public int next;
	/** Deliveries whose day has come, kept or not. */
	public int sent;
	public int delivered;
	public int missedBySeller;
	public int missedByBuyer;

	private TradeContract(int id, Deal deal, int next, int sent, int delivered, int missedBySeller, int missedByBuyer) {
		this.id = id;
		this.deal = deal;
		this.next = next;
		this.sent = sent;
		this.delivered = delivered;
		this.missedBySeller = missedBySeller;
		this.missedByBuyer = missedByBuyer;
	}

	TradeContract(int id, Deal deal, int next) {
		this(id, deal, next, 0, 0, 0, 0);
	}

	public int left() {
		return deal.times() - sent;
	}

	/** Takes note of a day of delivery. */
	public void schedule() {
		sent++;
		next += deal.every();
	}
}
