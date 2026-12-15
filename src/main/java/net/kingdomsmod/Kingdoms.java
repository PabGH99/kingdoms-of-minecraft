package net.kingdomsmod;

import net.fabricmc.api.ModInitializer;
import net.kingdomsmod.config.KingdomsConfig;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Kingdoms implements ModInitializer {
	public static final String MOD_ID = "kingdoms";
	public static final Logger LOGGER = LoggerFactory.getLogger("Kingdoms");

	@Override
	public void onInitialize() {
		KingdomsConfig.load();
		ModContent.register();
		ModEvents.register();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
