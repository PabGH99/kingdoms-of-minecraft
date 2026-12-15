package net.kingdomsmod.war;

import java.util.Locale;

import com.mojang.serialization.Codec;

/** Why a war is declared (GDD 13.1). What the world thinks of it depends on how good the reason is. */
public enum Cause {
	/** The other holds a town that used to be ours. */
	RECONQUEST(0.85),
	/** He has broken his word. */
	BROKEN_WORD(0.9),
	/** One of his people, or he himself, has killed our king. */
	REGICIDE(1),
	/** His throne should have gone to a relative of ours. */
	INHERITANCE(0.65),
	/** He has laughed at a demand for tribute. */
	REFUSED_TRIBUTE(0.5),
	/** Nobody has anything good to say about him. */
	OUTCAST(0.7),
	/** His towns are too close to ours. */
	BORDER(0.35),
	/** Part of the realm has risen up. Never declared: it breaks out. */
	REBELLION(0.8),
	/** No reason but hunger for land. */
	AMBITION(0);

	public static final Codec<Cause> CODEC = Codec.STRING.xmap(Cause::byId, Cause::id);

	private final double right;

	Cause(double right) {
		this.right = right;
	}

	/** From 0, plain robbery, to 1. */
	public double right() {
		return right;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static Cause byId(String id) {
		for (Cause cause : values()) {
			if (cause.id().equals(id)) {
				return cause;
			}
		}

		return AMBITION;
	}

	public String translationKey() {
		return "cause.kingdoms." + id();
	}
}
