package net.kingdomsmod.client.gui;

import net.kingdomsmod.Kingdoms;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;

/** Colours and drawing shared by the mod's screens. */
final class Style {
	static final int INK = 0xFF3A2414;
	static final int INK_SOFT = 0xFF7D5F3C;
	static final int CREAM = 0xFFF6E7C4;
	static final int GOLD = 0xFFFFD86B;
	static final int GOOD = 0xFF5E9A3C;
	static final int FAIR = 0xFFD9A032;
	static final int BAD = 0xFFB3262F;

	private Style() {
	}

	static void sprite(GuiGraphicsExtractor g, String name, int x, int y, int width, int height) {
		sprite(g, name, x, y, width, height, -1);
	}

	static void sprite(GuiGraphicsExtractor g, String name, int x, int y, int width, int height, int color) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, Kingdoms.id(name), x, y, width, height, color);
	}

	static void icon(GuiGraphicsExtractor g, String name, int x, int y) {
		sprite(g, "icon/" + name, x, y, 8, 8);
	}

	static int moodColor(double percent) {
		return percent >= 55 ? GOOD : percent >= 30 ? FAIR : BAD;
	}

	static void bar(GuiGraphicsExtractor g, int x, int y, int width, double fraction, int color) {
		sprite(g, "bar_back", x, y, width, 8);
		int fill = (int) Math.round((width - 2) * Math.clamp(fraction, 0, 1));

		if (fill > 0) {
			sprite(g, "bar_fill", x + 1, y + 1, fill, 6, color);
		}
	}

	/** Cuts text that does not fit, with an ellipsis. */
	static void fitted(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int width, int color) {
		if (font.width(text) <= width) {
			g.text(font, text, x, y, color, false);
		} else {
			g.text(font, font.plainSubstrByWidth(text.getString(), width - font.width("...")) + "...", x, y, color, false);
		}
	}

	static void right(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
		g.text(font, text, x - font.width(text), y, color, false);
	}
}
