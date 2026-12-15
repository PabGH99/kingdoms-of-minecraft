package net.kingdomsmod.land;

import java.util.Locale;

import com.mojang.serialization.Codec;
import net.kingdomsmod.rule.Resource;
import org.jspecify.annotations.Nullable;

/** What makes a stretch of country worth having (GDD ch. 16). */
public enum Riches {
	FERTILE(Resource.FOOD, 14),
	TIMBER(Resource.WOOD, 10),
	QUARRY(Resource.STONE, 10),
	IRON(Resource.IRON, 4),
	/** Goes straight to the treasury. */
	GOLD(null, 5);

	public static final Codec<Riches> CODEC = Codec.STRING.xmap(Riches::byId, Riches::id);

	private final @Nullable Resource resource;
	private final double yield;

	Riches(@Nullable Resource resource, double yield) {
		this.resource = resource;
		this.yield = yield;
	}

	/** What is got there, or null for coins. */
	public @Nullable Resource resource() {
		return resource;
	}

	/** How much of it an outpost sends home every day. */
	public double yield() {
		return yield;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String translationKey() {
		return "riches.kingdoms." + id();
	}

	public static Riches byId(String id) {
		for (Riches riches : values()) {
			if (riches.id().equals(id)) {
				return riches;
			}
		}

		return FERTILE;
	}
}
