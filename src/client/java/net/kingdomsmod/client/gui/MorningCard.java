package net.kingdomsmod.client.gui;

import java.util.List;
import java.util.Locale;

import net.kingdomsmod.client.ClientOptions;
import net.kingdomsmod.client.KingdomsClient;
import net.kingdomsmod.net.Payloads;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** A slip of parchment in the corner with the news of the morning. */
public final class MorningCard {
	private static final long DURATION = 11_000;
	private static final long SLIDE = 350;
	private static final int WIDTH = 168;

	private static Payloads.@Nullable DayNews news;
	private static long since;

	private MorningCard() {
	}

	public static void show(Payloads.DayNews payload) {
		if (ClientOptions.get().morningCard) {
			news = payload;
			since = 0;
		}
	}

	public static void clear() {
		news = null;
	}

	public static boolean isShown() {
		return news != null;
	}

	public static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
		Payloads.DayNews shown = news;
		Minecraft minecraft = Minecraft.getInstance();

		// It waits for the player to be done with whatever he is reading.
		if (shown == null || minecraft.gui.screen() != null) {
			return;
		}

		long now = Util.getMillis();
		since = since == 0 ? now : since;
		long age = now - since;

		if (age > DURATION) {
			news = null;
			return;
		}

		float part = Math.min(1, Math.min(age, DURATION - age) / (float) SLIDE);
		Font font = minecraft.font;
		Component waiting = shown.waiting() == 0 ? Component.translatable("gui.kingdoms.morning.quiet")
				: Component.translatable(shown.waiting() == 1 ? "gui.kingdoms.morning.waiting.one" : "gui.kingdoms.morning.waiting", shown.waiting(), KingdomsClient.registerKey());
		List<FormattedCharSequence> first = shown.first().map(text -> font.split(text, WIDTH - 18)).orElse(List.of());
		int height = 44 + first.size() * 9;
		int x = Math.round(-WIDTH - 4 + (WIDTH + 8) * (1 - (1 - part) * (1 - part)));
		int y = 4;
		Style.sprite(g, "card", x, y, WIDTH, height);
		Style.icon(g, "crown", x + 6, y + 5);
		Style.fitted(g, font, Component.translatable(shown.returning() ? "gui.kingdoms.morning.back" : "gui.kingdoms.day", shown.day() + 1), x + 17, y + 5, WIDTH - 24, Style.INK);
		int at = figure(g, font, "coin", Long.toString((long) Math.floor(shown.treasury())), x + 6, y + 17, Style.INK);

		if (shown.change().isPresent()) {
			long change = Math.round(shown.change().get());
			g.text(font, String.format(Locale.ROOT, "%+d", change), at - 4, y + 18, change < 0 ? Style.BAD : Style.GOOD, false);
			at += font.width(String.format(Locale.ROOT, "%+d", change)) + 4;
		}

		at = figure(g, font, "people", Integer.toString(shown.population()), at, y + 17, Style.INK);
		figure(g, font, "sword", Integer.toString(shown.soldiers()), at, y + 17, Style.INK);
		int line = y + 30;

		for (FormattedCharSequence each : first) {
			g.text(font, each, x + 7, line, shown.urgent() ? Style.BAD : Style.INK, false);
			line += 9;
		}

		Style.fitted(g, font, waiting, x + 7, line + (first.isEmpty() ? 0 : 1), WIDTH - 14, Style.INK_SOFT);
	}

	private static int figure(GuiGraphicsExtractor g, Font font, String icon, String text, int x, int y, int color) {
		Style.icon(g, icon, x, y);
		g.text(font, text, x + 10, y + 1, color, false);
		return x + 18 + font.width(text);
	}
}
