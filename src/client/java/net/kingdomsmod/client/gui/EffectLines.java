package net.kingdomsmod.client.gui;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.kingdomsmod.build.Effects;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.work.Profession;
import net.minecraft.network.chat.Component;

/** Puts what buildings, knowledge, wonders and events do into words. */
final class EffectLines {
	private EffectLines() {
	}

	static String decimal(double value) {
		return value == Math.rint(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%.1f", value);
	}

	private static String signed(double value, String text) {
		return value > 0 ? "+" + text : text;
	}

	private static String percent(double value) {
		return signed(value, Math.round(value * 100) + "%");
	}

	static void add(List<Component> lines, Effects effects) {
		add(lines, "housing", effects.housing(), Integer.toString(effects.housing()));

		for (Resource resource : Resource.values()) {
			double room = effects.storage().getOrDefault(resource, 0.0);

			if (room > 0) {
				lines.add(Component.translatable("gui.kingdoms.build.effect.storage", Component.translatable(resource.translationKey()), Math.round(room)));
			}
		}

		effects.places().entrySet().stream().sorted(Map.Entry.comparingByKey())
				.forEach(entry -> lines.add(Component.translatable("gui.kingdoms.build.effect.places", Profession.plural(entry.getKey()), entry.getValue())));

		// What is the same for every trade is said once.
		if (effects.output().size() > 5 && effects.output().values().stream().distinct().count() == 1) {
			lines.add(Component.translatable("gui.kingdoms.build.effect.output.all", percent(effects.output().values().iterator().next())));
		} else {
			effects.output().entrySet().stream().sorted(Map.Entry.comparingByKey())
					.forEach(entry -> lines.add(Component.translatable("gui.kingdoms.build.effect.output", Profession.plural(entry.getKey()), percent(entry.getValue()))));
		}

		add(lines, "garrison", effects.garrison(), Integer.toString(effects.garrison()));
		add(lines, "comfort", effects.comfort(), signed(effects.comfort(), decimal(effects.comfort())));
		add(lines, "growth", effects.growth(), percent(effects.growth()));
		add(lines, "learning", effects.learning(), percent(effects.learning()));
		add(lines, "taxes", effects.taxes(), percent(effects.taxes()));
		add(lines, "training", effects.training(), percent(effects.training()));
		add(lines, "stables", effects.stables(), Integer.toString(effects.stables()));
		add(lines, "rations", effects.rations(), decimal(effects.rations()));
		add(lines, "sites", effects.sites(), Integer.toString(effects.sites()));
		add(lines, "harbour", effects.harbour(), Integer.toString(effects.harbour()));
		add(lines, "trade", effects.trade(), percent(effects.trade()));
		add(lines, "defence", effects.defence(), percent(effects.defence()));
	}

	private static void add(List<Component> lines, String name, double value, String text) {
		if (value != 0) {
			lines.add(Component.translatable("gui.kingdoms.build.effect." + name, text));
		}
	}
}
