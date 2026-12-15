package net.kingdomsmod.work;

import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.army.Unit;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;

/**
 * A kind of soldier, read from {@code data/<namespace>/kingdoms/unit/<name>.json}. Like professions
 * and buildings, the mod's own units are such files, so add-ons work on equal terms.
 *
 * <p>Names come from the language file: {@code unit.<namespace>.<name>}, the same plus
 * {@code .plural} and {@code .description}.
 *
 * @param sort    place in the register, lowest first
 * @param texture the whole skin, without the colours of the realm
 * @param livery  whether the colours of the realm are worn over it
 * @param gear    what he carries; {@code body} is the armour of his horse
 * @param technology what the realm has to know to train him, or nothing
 */
public record UnitType(int sort, Item icon, Identifier texture, boolean livery, Map<EquipmentSlot, Item> gear, String technology, Unit stats) {
	public static final ResourceKey<Registry<UnitType>> REGISTRY = ResourceKey.createRegistryKey(Kingdoms.id("unit"));

	public static final Codec<UnitType> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("sort", 1000).forGetter(UnitType::sort),
			BuiltInRegistries.ITEM.byNameCodec().fieldOf("icon").forGetter(UnitType::icon),
			Identifier.CODEC.fieldOf("texture").forGetter(UnitType::texture),
			Codec.BOOL.optionalFieldOf("livery", true).forGetter(UnitType::livery),
			Codec.unboundedMap(EquipmentSlot.CODEC, BuiltInRegistries.ITEM.byNameCodec()).optionalFieldOf("gear", Map.of()).forGetter(UnitType::gear),
			Codec.STRING.optionalFieldOf("technology", "").forGetter(UnitType::technology),
			Unit.CODEC.forGetter(UnitType::stats)
	).apply(i, UnitType::new));

	public static void register() {
		DynamicRegistries.registerSynced(REGISTRY, CODEC);
	}

	private static String key(String id) {
		return Optional.ofNullable(Identifier.tryParse(id)).map(name -> name.toLanguageKey("unit")).orElse("unit.kingdoms.unknown");
	}

	public static Component name(String id) {
		return Component.translatable(id.isEmpty() ? "entity.kingdoms.soldier" : key(id));
	}

	public static Component plural(String id) {
		return Component.translatable(key(id) + ".plural");
	}

	public static Component description(String id) {
		return Component.translatable(key(id) + ".description");
	}
}
