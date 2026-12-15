package net.kingdomsmod.realm;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.TaxLevel;

/** Codecs for the Minecraft-free rule types. */
final class Codecs {
	static final Codec<Culture> CULTURE = Codec.STRING.xmap(Culture::byId, Culture::id);
	static final Codec<Personality> PERSONALITY = Codec.STRING.xmap(Personality::byId, Personality::id);
	static final Codec<TaxLevel> TAX = Codec.STRING.xmap(TaxLevel::byId, TaxLevel::id);
	static final Codec<Map<Resource, Double>> STOCK = Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).xmap(Codecs::readStock, Codecs::writeStock);

	private Codecs() {
	}

	private static Map<Resource, Double> readStock(Map<String, Double> raw) {
		Map<Resource, Double> stock = new EnumMap<>(Resource.class);

		for (Resource resource : Resource.values()) {
			stock.put(resource, raw.getOrDefault(resource.id(), 0.0));
		}

		return stock;
	}

	private static Map<String, Double> writeStock(Map<Resource, Double> stock) {
		Map<String, Double> raw = new java.util.LinkedHashMap<>();
		List.of(Resource.values()).forEach(resource -> raw.put(resource.id(), stock.getOrDefault(resource, 0.0)));
		return raw;
	}
}
