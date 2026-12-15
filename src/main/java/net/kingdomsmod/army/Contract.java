package net.kingdomsmod.army;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** An agreement with a band of mercenaries (GDD ch. 11). Their loyalty lasts as long as the coins do. */
public final class Contract {
	private static final double TRUST = 65;
	private static final double PAID = 4;
	private static final double UNPAID = -34;

	static final Codec<Contract> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(contract -> contract.id),
			Codec.STRING.fieldOf("name").forGetter(contract -> contract.name),
			Codec.STRING.fieldOf("unit").forGetter(contract -> contract.unit),
			Codec.DOUBLE.fieldOf("pay").forGetter(contract -> contract.pay),
			Codec.INT.fieldOf("term").forGetter(contract -> contract.term),
			Codec.INT.fieldOf("days_left").forGetter(contract -> contract.daysLeft),
			Codec.DOUBLE.fieldOf("loyalty").forGetter(contract -> contract.loyalty)
	).apply(i, Contract::new));

	public final int id;
	/** Name of the band. */
	public final String name;
	public final String unit;
	/** Coins a day for each of them. */
	public final double pay;
	/** Days agreed upon, also what a renewal adds. */
	public final int term;
	int daysLeft;
	/** From 0, when they help themselves to the stores and leave, to 100. */
	double loyalty;

	Contract(int id, Offer offer) {
		this(id, offer.name(), offer.unit(), offer.pay(), offer.days(), offer.days(), TRUST);
	}

	private Contract(int id, String name, String unit, double pay, int term, int daysLeft, double loyalty) {
		this.id = id;
		this.name = name;
		this.unit = unit;
		this.pay = pay;
		this.term = term;
		this.daysLeft = daysLeft;
		this.loyalty = loyalty;
	}

	public int daysLeft() {
		return daysLeft;
	}

	public double loyalty() {
		return loyalty;
	}

	/** A day of service, paid or not. */
	void serve(boolean paid) {
		daysLeft--;
		loyalty = Math.clamp(loyalty + (paid ? PAID : UNPAID), 0, 100);
	}

	void renew() {
		daysLeft += term;
		loyalty = Math.min(100, loyalty + 10);
	}

	public boolean isBroken() {
		return loyalty <= 0;
	}
}
