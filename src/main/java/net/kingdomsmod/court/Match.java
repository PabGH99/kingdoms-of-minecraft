package net.kingdomsmod.court;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A royal marriage (GDD 5.5). On either side there is a realm and somebody of its court: {@link #RULER},
 * the number of a relative of his or, where both realms are the same, of a noble.
 */
public record Match(int id, int realm, int kin, String name, int otherRealm, int otherKin, String otherName, int day) {
	/** Stands for whoever wears the crown. */
	public static final int RULER = 0;

	static final Codec<Match> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(Match::id),
			Codec.INT.fieldOf("realm").forGetter(Match::realm),
			Codec.INT.fieldOf("kin").forGetter(Match::kin),
			Codec.STRING.fieldOf("name").forGetter(Match::name),
			Codec.INT.fieldOf("other_realm").forGetter(Match::otherRealm),
			Codec.INT.fieldOf("other_kin").forGetter(Match::otherKin),
			Codec.STRING.fieldOf("other_name").forGetter(Match::otherName),
			Codec.INT.fieldOf("day").forGetter(Match::day)
	).apply(i, Match::new));

	/** Between two realms, and not with a subject. */
	public boolean isForeign() {
		return realm != otherRealm;
	}

	public boolean binds(int a, int b) {
		return realm == a && otherRealm == b || realm == b && otherRealm == a;
	}

	/** Whether somebody of a ruling house is one of the two. */
	public boolean has(int court, int person) {
		return realm == court && kin == person || isForeign() && otherRealm == court && otherKin == person;
	}

	public String partner(int court, int person) {
		return realm == court && kin == person ? otherName : name;
	}

	/** The same couple once the house of one of them has fallen: a matter of the other realm alone. */
	Match without(int fallen) {
		return !isForeign() || realm != fallen && otherRealm != fallen ? this
				: realm == fallen ? new Match(id, otherRealm, otherKin, otherName, otherRealm, -1, name, day) : new Match(id, realm, kin, name, realm, -1, otherName, day);
	}

	/** Somebody of a house now has another number, or a realm another name on the books. */
	Match renumber(int court, int from, int to) {
		return new Match(id, realm, realm == court && kin == from ? to : kin, name, otherRealm, isForeign() && otherRealm == court && otherKin == from ? to : otherKin, otherName, day);
	}
}
