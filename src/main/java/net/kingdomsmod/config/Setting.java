package net.kingdomsmod.config;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.ObjDoubleConsumer;
import java.util.function.ToDoubleFunction;

/** A rule of the world that can be changed while playing. Switches are 0 and 1. */
public enum Setting {
	AI_WARS(config -> config.aiWars ? 1 : 0, (config, value) -> config.aiWars = value > 0, 0, 1),
	WAR_FREQUENCY(config -> config.warFrequency, (config, value) -> config.warFrequency = value, 0.25, 0.5, 1, 1.5, 2),
	COUPS(config -> config.coups ? 1 : 0, (config, value) -> config.coups = value > 0, 0, 1),
	AI_SPIES(config -> config.aiSpies ? 1 : 0, (config, value) -> config.aiSpies = value > 0, 0, 1),
	EVENTS(config -> config.events ? 1 : 0, (config, value) -> config.events = value > 0, 0, 1),
	EVENT_FREQUENCY(config -> config.eventFrequency, (config, value) -> config.eventFrequency = value, 0.25, 0.5, 1, 1.5, 2),
	RESEARCH_SPEED(config -> config.researchSpeed, (config, value) -> config.researchSpeed = value, 0.5, 1, 1.5, 2, 3),
	PEACEFUL_DAYS(config -> config.peacefulDays, (config, value) -> config.peacefulDays = (int) value, 0, 5, 10, 20, 40),
	INTERREGNUM_DAYS(config -> config.interregnumDays, (config, value) -> config.interregnumDays = (int) value, 1, 3, 5, 10),
	VISIBLE_WORKERS(config -> config.visibleWorkers, (config, value) -> config.visibleWorkers = (int) value, 0, 6, 10, 14, 20, 30),
	WORKERS_CHANGE_BLOCKS(config -> config.workersChangeBlocks ? 1 : 0, (config, value) -> config.workersChangeBlocks = value > 0, 0, 1);

	private final ToDoubleFunction<KingdomsConfig> getter;
	private final ObjDoubleConsumer<KingdomsConfig> setter;
	private final double[] choices;

	Setting(ToDoubleFunction<KingdomsConfig> getter, ObjDoubleConsumer<KingdomsConfig> setter, double... choices) {
		this.getter = getter;
		this.setter = setter;
		this.choices = choices;
	}

	public double get() {
		return getter.applyAsDouble(KingdomsConfig.get());
	}

	/** Takes nothing but one of the values on offer. */
	public boolean set(double value) {
		if (Arrays.stream(choices).noneMatch(choice -> choice == value)) {
			return false;
		}

		setter.accept(KingdomsConfig.get(), value);
		return true;
	}

	public boolean isSwitch() {
		return choices.length == 2;
	}

	/** The value after or before another one, going round. Values written by hand may not be among the choices. */
	public double turn(double from, int step) {
		if (step > 0) {
			return Arrays.stream(choices).filter(choice -> choice > from + 1.0E-6).findFirst().orElse(choices[0]);
		}

		return Arrays.stream(choices).filter(choice -> choice < from - 1.0E-6).reduce((a, b) -> b).orElse(choices[choices.length - 1]);
	}

	public String translationKey() {
		return "gui.kingdoms.options." + name().toLowerCase(Locale.ROOT);
	}

	public static List<Double> all() {
		return Arrays.stream(values()).map(Setting::get).toList();
	}
}
