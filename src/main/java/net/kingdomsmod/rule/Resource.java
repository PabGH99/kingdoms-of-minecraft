package net.kingdomsmod.rule;

import java.util.Locale;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

/** Goods a settlement keeps in its warehouse. New ones go at the end: their order is sent to clients. */
public enum Resource {
	FOOD,
	WOOD,
	STONE,
	IRON,
	TOOLS;

	public static final Codec<Resource> CODEC = Codec.STRING.comapFlatMap(Resource::parse, Resource::id);

	private final String id = name().toLowerCase(Locale.ROOT);

	public String id() {
		return id;
	}

	public String translationKey() {
		return "resource.kingdoms." + id;
	}

	private static DataResult<Resource> parse(String id) {
		for (Resource resource : values()) {
			if (resource.id.equals(id)) {
				return DataResult.success(resource);
			}
		}

		return DataResult.error(() -> "Unknown resource: " + id);
	}
}
