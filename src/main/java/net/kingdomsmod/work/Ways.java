package net.kingdomsmod.work;

import java.util.HashMap;
import java.util.Map;

import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.court.Faith;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.CultureType;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;

/** Reads the cultures and faiths of the datapacks. Both sides do it, as they do not have to come from the same place. */
public final class Ways {
	public static final ResourceKey<Registry<CultureType>> CULTURES = ResourceKey.createRegistryKey(Kingdoms.id("culture"));
	public static final ResourceKey<Registry<Faith.Type>> FAITHS = ResourceKey.createRegistryKey(Kingdoms.id("faith"));

	private Ways() {
	}

	public static void register() {
		DynamicRegistries.registerSynced(CULTURES, CultureType.CODEC);
		DynamicRegistries.registerSynced(FAITHS, Faith.Type.CODEC);
	}

	/** A server without the mod has neither. */
	private static <D> Map<String, D> read(RegistryAccess access, ResourceKey<Registry<D>> registry) {
		Map<String, D> found = new HashMap<>();
		access.lookup(registry).ifPresent(all -> all.entrySet().forEach(entry -> found.put(entry.getKey().identifier().toString(), entry.getValue())));
		return found;
	}

	public static void load(RegistryAccess access) {
		Culture.load(read(access, CULTURES));
		Faith.load(read(access, FAITHS));
	}
}
