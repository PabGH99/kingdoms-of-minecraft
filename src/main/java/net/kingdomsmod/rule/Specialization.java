package net.kingdomsmod.rule;

import java.util.Locale;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

/** What a settlement devotes itself to by order of its ruler (GDD 9.2). It favours, it never forbids. */
public enum Specialization {
	NONE,
	AGRICULTURAL,
	MINING,
	COMMERCIAL,
	MILITARY;

	public static final Codec<Specialization> CODEC = Codec.STRING.comapFlatMap(Specialization::parse, Specialization::id);

	private final String id = name().toLowerCase(Locale.ROOT);

	public String id() {
		return id;
	}

	public String translationKey() {
		return "specialization.kingdoms." + id;
	}

	private static DataResult<Specialization> parse(String id) {
		for (Specialization specialization : values()) {
			if (specialization.id.equals(id)) {
				return DataResult.success(specialization);
			}
		}

		return DataResult.error(() -> "Unknown specialization " + id);
	}

	/** Where a villager ruler of this temperament would like to lead his towns. */
	public static Specialization preferredBy(Personality personality, Culture culture) {
		return switch (personality) {
			case MILITARIST, EXPANSIONIST, AMBITIOUS, DEFENSIVE -> MILITARY;
			case MERCANTILE, OPPORTUNIST -> COMMERCIAL;
			case PEACEFUL, ISOLATIONIST -> culture.type().miners() ? MINING : AGRICULTURAL;
		};
	}
}
