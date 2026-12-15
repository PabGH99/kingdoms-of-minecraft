package net.kingdomsmod.diplomacy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** A treaty in force between two realms. In those with unequal duties the second pays the first. */
public final class Pact {
	static final Codec<Pact> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(pact -> pact.id),
			Treaty.CODEC.fieldOf("treaty").forGetter(pact -> pact.treaty),
			Codec.INT.fieldOf("first").forGetter(pact -> pact.first),
			Codec.INT.fieldOf("second").forGetter(pact -> pact.second),
			Codec.DOUBLE.optionalFieldOf("fee", 0.0).forGetter(pact -> pact.fee),
			Codec.INT.fieldOf("signed").forGetter(pact -> pact.signed),
			Codec.INT.optionalFieldOf("notice", 0).forGetter(pact -> pact.notice),
			Codec.INT.optionalFieldOf("missed", 0).forGetter(pact -> pact.missed),
			Codec.INT.optionalFieldOf("strength", 0).forGetter(pact -> pact.strength)
	).apply(i, Pact::new));

	public final int id;
	public final Treaty treaty;
	public final int first;
	public final int second;
	/** Coins a day. */
	public final double fee;
	public final int signed;
	/** Days left after somebody has given notice, 0 while nobody has. */
	int notice;
	/** Payments missed in a row. */
	int missed;
	/** Soldiers the protector had when he signed; with half of them he is no protector any more. */
	public final int strength;

	Pact(int id, Treaty treaty, int first, int second, double fee, int signed, int notice, int missed, int strength) {
		this.id = id;
		this.treaty = treaty;
		this.first = first;
		this.second = second;
		this.fee = fee;
		this.signed = signed;
		this.notice = notice;
		this.missed = missed;
		this.strength = strength;
	}

	public boolean binds(int realm) {
		return first == realm || second == realm;
	}

	public boolean binds(int one, int other) {
		return first == one && second == other || first == other && second == one;
	}

	public int other(int realm) {
		return first == realm ? second : first;
	}

	public int notice() {
		return notice;
	}

	public int missed() {
		return missed;
	}
}
