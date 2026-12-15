package net.kingdomsmod.client.gui;

import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.net.Payloads;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** A ribbon in the colours of the realm, shown for a few seconds on entering a settlement. */
public final class ArrivalBanner {
	private static final long DURATION = 5200;
	private static final long SLIDE = 450;

	private static Payloads.@Nullable Arrival arrival;
	private static ItemStack banner = ItemStack.EMPTY;
	private static long since;

	private ArrivalBanner() {
	}

	public static void show(Payloads.Arrival payload) {
		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft.level != null) {
			arrival = payload;
			banner = payload.heraldry().toBanner(minecraft.level.registryAccess());
			since = Util.getMillis();
		}
	}

	public static void clear() {
		arrival = null;
	}

	public static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
		Payloads.Arrival shown = arrival;
		Minecraft minecraft = Minecraft.getInstance();

		if (shown == null || minecraft.gui.screen() != null) {
			return;
		}

		long age = Util.getMillis() - since;

		if (age > DURATION) {
			arrival = null;
			return;
		}

		float shownPart = Math.min(1, Math.min(age, DURATION - age) / (float) SLIDE);
		float eased = 1 - (1 - shownPart) * (1 - shownPart);
		Font font = minecraft.font;
		Component title = Component.literal(shown.settlement());
		Component subtitle = Component.translatable(shown.own() ? "gui.kingdoms.arrival.own" : "gui.kingdoms.arrival", shown.realm(),
				shown.ruler().isEmpty() ? Component.translatable("gui.kingdoms.no_ruler") : Component.literal(shown.ruler()));
		Component detail = Component.translatable("gui.kingdoms.arrival.detail", Component.translatable("level.kingdoms." + shown.level()),
				Component.translatable(Culture.byId(shown.culture()).translationKey()));
		int width = Math.max(150, Math.max((int) (font.width(title) * 1.6F), Math.max(font.width(subtitle), font.width(detail))) + 84);
		int x = (g.guiWidth() - width) / 2;
		int y = Math.round(-70 + 76 * eased);
		Style.sprite(g, "ribbon", x, y, width, 62, ARGB.opaque(shown.heraldry().field().getTextureDiffuseColor()));
		// The realm's colours can be anything from white to black, so the writing sits on a dark strip.
		g.fill(x + 34, y + 8, x + width - 34, y + 54, 0x77000000);
		g.pose().pushMatrix();
		g.pose().translate(g.guiWidth() / 2F, y + 12);
		g.pose().scale(1.6F);
		g.text(font, title, -font.width(title) / 2, 0, Style.GOLD, true);
		g.pose().popMatrix();
		g.centeredText(font, subtitle, g.guiWidth() / 2, y + 29, Style.CREAM);
		g.centeredText(font, detail, g.guiWidth() / 2, y + 41, 0xFFE8D7AE);
		g.item(banner, x + 15, y + 23);
		g.item(banner, x + width - 31, y + 23);
	}
}
