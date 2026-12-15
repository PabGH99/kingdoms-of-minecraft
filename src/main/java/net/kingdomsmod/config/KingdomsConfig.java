package net.kingdomsmod.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.rule.Economy;

/**
 * Provisional balance values (the design document leaves them open). Edited by hand in
 * {@code config/kingdoms.json} and read once at startup.
 */
public final class KingdomsConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static KingdomsConfig instance = new KingdomsConfig();

	/** Relative chance of each village level, 0 to 4. */
	public int[] levelWeights = {34, 26, 20, 13, 7};
	/** Game ticks in one economic day. 24000 matches the sun. */
	public int ticksPerDay = 24000;
	/** Days a throne stays empty before a successor is crowned. */
	public int interregnumDays = 3;
	/** Daily chance that an AI ruler dies of natural causes. */
	public double naturalDeathChance = 0.006;
	/** Days of consecutive revolt-level anger before the people depose their ruler. */
	public int daysOfAngerBeforeRevolt = 3;
	/** Workers with a body in each settlement near a player. The others work all the same, unseen. */
	public int visibleWorkers = 14;
	/** Whether visible workers really harvest crops and fell trees, replanting both. */
	public boolean workersChangeBlocks = true;
	/** Whether villager rulers start wars. Civil wars break out all the same. */
	public boolean aiWars = true;
	/** How often they do, compared to usual. */
	public double warFrequency = 1;
	/** Whether nobles and officers may plot against their ruler. */
	public boolean coups = true;
	/** Whether villager rulers send spies to realms they dislike. */
	public boolean aiSpies = true;
	/** Days a player who has just taken a throne is left in peace. */
	public int peacefulDays = 10;
	/** Whether good and bad things happen to towns by themselves. */
	public boolean events = true;
	/** How often they do, compared to usual. */
	public double eventFrequency = 1;
	/** How fast realms learn, compared to usual. */
	public double researchSpeed = 1;
	public Economy.Tuning economy = new Economy.Tuning();

	private KingdomsConfig() {
	}

	public static KingdomsConfig get() {
		return instance;
	}

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve("kingdoms.json");

		try {
			if (Files.exists(path)) {
				KingdomsConfig loaded = GSON.fromJson(Files.readString(path), KingdomsConfig.class);

				if (loaded != null && loaded.isUsable()) {
					instance = loaded;
				} else {
					Kingdoms.LOGGER.warn("{} is incomplete, using default values", path);
					return;
				}
			}

			// Written back so that options added by an update show up in the file.
			Files.writeString(path, GSON.toJson(instance));
		} catch (IOException | JsonParseException e) {
			Kingdoms.LOGGER.error("Could not read {}, using default values", path, e);
		}
	}

	/** Writes down what was changed while playing. */
	public static void save() {
		try {
			Files.writeString(FabricLoader.getInstance().getConfigDir().resolve("kingdoms.json"), GSON.toJson(instance));
		} catch (IOException e) {
			Kingdoms.LOGGER.error("Could not write the options", e);
		}
	}

	private boolean isUsable() {
		return levelWeights != null && levelWeights.length == 5 && ticksPerDay >= 20 && economy != null
				&& economy.taxPerPerson != null && economy.taxPerPerson.length == 5
				&& economy.taxMood != null && economy.taxMood.length == 5
				&& economy.prices != null && economy.prices.length == 5;
	}
}
