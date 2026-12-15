package net.kingdomsmod.work;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.progress.Technology;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

/**
 * Something a realm can learn, read from {@code data/<namespace>/kingdoms/technology/<name>.json}.
 *
 * <p>Names come from the language file: {@code technology.<namespace>.<name>} and the same plus
 * {@code .description}.
 *
 * @param sort place in the register, lowest first
 */
public record TechnologyType(int sort, Item icon, Technology stats) {
	public static final ResourceKey<Registry<TechnologyType>> REGISTRY = ResourceKey.createRegistryKey(Kingdoms.id("technology"));

	public static final Codec<TechnologyType> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("sort", 1000).forGetter(TechnologyType::sort),
			BuiltInRegistries.ITEM.byNameCodec().fieldOf("icon").forGetter(TechnologyType::icon),
			Technology.CODEC.forGetter(TechnologyType::stats)
	).apply(i, TechnologyType::new));

	public static void register() {
		DynamicRegistries.registerSynced(REGISTRY, CODEC);
	}

	private static String key(String id) {
		Identifier name = Identifier.tryParse(id);
		return name == null ? "technology.kingdoms.unknown" : name.toLanguageKey("technology");
	}

	public static Component name(String id) {
		return Component.translatable(key(id));
	}

	/** The name as a word of the chronicle, which keeps keys and not texts. */
	static String word(String id) {
		return "@" + key(id);
	}

	public static Component description(String id) {
		return Component.translatable(key(id) + ".description");
	}
}
