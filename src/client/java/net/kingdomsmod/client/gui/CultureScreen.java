package net.kingdomsmod.client.gui;

import java.util.List;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.net.Payloads;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Trait;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Choice given once to a ruler whose first conquest is a small village (GDD 4.2). */
public final class CultureScreen extends Screen {
	private static final int WIDTH = 300;
	private static final int HEIGHT = 206;
	private static final int PAGE = 9;

	private final String realm;
	private Culture choice;
	/** Nine fit at a time, as many as the mod has. Add-ons may bring more. */
	private int page;

	public CultureScreen(String realm, Culture current) {
		super(Component.translatable("gui.kingdoms.culture.title"));
		this.realm = realm;
		this.choice = current;
	}

	private int left() {
		return (width - WIDTH) / 2;
	}

	private int top() {
		return (height - HEIGHT) / 2;
	}

	@Override
	protected void init() {
		List<Culture> cultures = Culture.values();
		int pages = (cultures.size() + PAGE - 1) / PAGE;

		for (int i = 0; i < Math.min(PAGE, cultures.size() - page * PAGE); i++) {
			Culture culture = cultures.get(page * PAGE + i);
			addRenderableWidget(new RoyalButton(left() + 18 + i % 3 * 90, top() + 48 + i / 3 * 24, 84, 20, Component.translatable(culture.translationKey()),
					() -> choice == culture, () -> choice = culture));
		}

		if (pages > 1) {
			addRenderableWidget(new RoyalButton(left() + WIDTH - 38, top() + HEIGHT - 34, 20, 20, Component.literal(">"), () -> {
				page = (page + 1) % pages;
				rebuildWidgets();
			}));
		}

		addRenderableWidget(new RoyalButton(left() + WIDTH / 2 - 60, top() + HEIGHT - 34, 120, 20, Component.translatable("gui.kingdoms.culture.confirm"), () -> {
			ClientPlayNetworking.send(new Payloads.Decree(Payloads.Decree.Kind.CULTURE, choice.ordinal()));
			onClose();
		}));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		Style.sprite(g, "panel", left(), top(), WIDTH, HEIGHT);
		g.text(font, title, left() + (WIDTH - font.width(title)) / 2, top() + 16, Style.INK, false);
		Component question = Component.translatable("gui.kingdoms.culture.question", realm);
		g.text(font, question, left() + (WIDTH - font.width(question)) / 2, top() + 30, Style.INK_SOFT, false);
		g.textWithWordWrap(font, Component.translatable(choice.translationKey() + ".description"), left() + 20, top() + 122, WIDTH - 40, Style.INK, false);
		g.textWithWordWrap(font, Component.translatable(Trait.translationKey(choice)), left() + 20, top() + 146, WIDTH - 40, Style.GOOD, false);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
