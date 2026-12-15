package net.kingdomsmod.client.gui;

import java.util.function.BooleanSupplier;

import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

final class RoyalButton extends AbstractButton {
	private final Runnable action;
	private final BooleanSupplier selected;
	private @Nullable String icon;
	private int badge;
	private boolean line;
	private boolean urgent;

	RoyalButton(int x, int y, int width, int height, Component label, BooleanSupplier selected, Runnable action) {
		super(x, y, width, height, label);
		this.action = action;
		this.selected = selected;
	}

	RoyalButton(int x, int y, int width, int height, Component label, Runnable action) {
		this(x, y, width, height, label, () -> false, action);
	}

	/** A picture before the words, or instead of them where there is no room for both. */
	RoyalButton icon(String name) {
		icon = name;
		return this;
	}

	/** A red seal with the number of things that wait behind the button. */
	RoyalButton badge(int count) {
		badge = count;
		return this;
	}

	/** Looks like a line on the parchment instead of a plank. */
	RoyalButton line(boolean isUrgent) {
		line = true;
		urgent = isUrgent;
		return this;
	}

	RoyalButton hint(Component text) {
		setTooltip(Tooltip.create(text));
		return this;
	}

	@Override
	public void onPress(InputWithModifiers input) {
		action.run();
	}

	private void extractLine(GuiGraphicsExtractor g) {
		Font font = Minecraft.getInstance().font;
		Style.sprite(g, isHoveredOrFocused() ? "card_selected" : "card", getX(), getY(), getWidth(), getHeight());
		int y = getY() + (getHeight() - 8) / 2;

		if (icon != null) {
			Style.icon(g, icon, getX() + 4, y);
		}

		Style.fitted(g, font, getMessage(), getX() + 16, y, getWidth() - 28, urgent ? Style.BAD : Style.INK);
		g.text(font, ">", getX() + getWidth() - 9, y, Style.INK_SOFT, false);
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (line) {
			extractLine(g);
			return;
		}

		boolean chosen = selected.getAsBoolean();
		String look = !active ? "button_disabled" : chosen ? "button_selected" : isHoveredOrFocused() ? "button_hover" : "button";
		Style.sprite(g, look, getX(), getY(), getWidth(), getHeight());
		Font font = Minecraft.getInstance().font;
		int color = !active ? 0xFF5C4C3A : chosen || isHoveredOrFocused() ? Style.GOLD : Style.CREAM;

		if (icon != null) {
			boolean words = getWidth() >= 34;
			int middle = getY() + (getHeight() - 8) / 2;
			Style.icon(g, icon, words ? getX() + 4 : getX() + (getWidth() - 8) / 2, middle);

			if (words) {
				int space = getWidth() - 17 - (badge > 0 ? 9 : 0);
				float size = Math.min(1, (float) space / Math.max(1, font.width(getMessage())));
				g.pose().pushMatrix();
				g.pose().translate(getX() + 14, getY() + getHeight() / 2F);
				g.pose().scale(size);
				g.text(font, getMessage(), 0, -4, color, active);
				g.pose().popMatrix();
			}

			if (badge > 0) {
				String count = badge > 9 ? "9+" : Integer.toString(badge);
				int wide = Math.max(9, font.width(count) + 4);
				int x = getX() + getWidth() - wide - 1;
				g.fill(x, middle, x + wide, middle + 9, 0xFF3C0A0E);
				g.fill(x + 1, middle - 1, x + wide - 1, middle + 8, Style.BAD);
				g.text(font, count, x + (wide - font.width(count)) / 2 + 1, middle, Style.CREAM, false);
			}

			return;
		}

		int room = getWidth() - 6;
		float scale = Math.min(1, (float) room / Math.max(1, font.width(getMessage())));
		g.pose().pushMatrix();
		g.pose().translate(getX() + getWidth() / 2F, getY() + getHeight() / 2F);
		g.pose().scale(scale);
		g.text(font, getMessage(), -font.width(getMessage()) / 2, -4, color, active);
		g.pose().popMatrix();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
