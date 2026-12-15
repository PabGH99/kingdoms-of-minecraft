package net.kingdomsmod.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import net.kingdomsmod.Kingdoms;

/** What each player likes for himself, kept in {@code config/kingdoms-client.json}. */
public final class ClientOptions {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static ClientOptions instance = new ClientOptions();

	/** A card in the morning with how the realm is doing. */
	public boolean morningCard = true;
	/** A ribbon on entering a settlement. */
	public boolean arrivalRibbon = true;
	/** The register opens where it was closed. */
	public boolean rememberPage = true;

	private ClientOptions() {
	}

	public static ClientOptions get() {
		return instance;
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("kingdoms-client.json");
	}

	public static void load() {
		try {
			if (Files.exists(path())) {
				ClientOptions loaded = GSON.fromJson(Files.readString(path()), ClientOptions.class);
				instance = loaded == null ? instance : loaded;
			}
		} catch (IOException | JsonParseException e) {
			Kingdoms.LOGGER.error("Could not read {}, using default values", path(), e);
		}
	}

	public static void save() {
		try {
			Files.writeString(path(), GSON.toJson(instance));
		} catch (IOException e) {
			Kingdoms.LOGGER.error("Could not write {}", path(), e);
		}
	}
}
