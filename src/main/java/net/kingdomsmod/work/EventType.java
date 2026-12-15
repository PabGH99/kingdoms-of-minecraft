package net.kingdomsmod.work;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.progress.Event;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

/**
 * Something that can happen to a town, read from {@code data/<namespace>/kingdoms/event/<name>.json}.
 *
 * <p>Names come from the language file: {@code event.<namespace>.<name>} and the same plus
 * {@code .description}.
 *
 * @param sort place in the register, lowest first
 */
public record EventType(int sort, Item icon, Event stats) {
	public static final ResourceKey<Registry<EventType>> REGISTRY = ResourceKey.createRegistryKey(Kingdoms.id("event"));

	public static final Codec<EventType> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("sort", 1000).forGetter(EventType::sort),
			BuiltInRegistries.ITEM.byNameCodec().fieldOf("icon").forGetter(EventType::icon),
			Event.CODEC.forGetter(EventType::stats)
	).apply(i, EventType::new));

	public static void register() {
		DynamicRegistries.registerSynced(REGISTRY, CODEC);
	}

	private static String key(String id) {
		Identifier name = Identifier.tryParse(id);
		return name == null ? "event.kingdoms.unknown" : name.toLanguageKey("event");
	}

	public static Component name(String id) {
		return Component.translatable(key(id));
	}

	public static Component description(String id) {
		return Component.translatable(key(id) + ".description");
	}

	/** The name as a word of the chronicle, which keeps keys and not texts. */
	static String word(String id) {
		return "@" + key(id);
	}
}
