package net.kingdomsmod.client.gui;

import java.util.List;
import java.util.function.BooleanSupplier;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.client.ClientOptions;
import net.kingdomsmod.config.Setting;
import net.kingdomsmod.net.Payloads;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Switches for the player himself, and the rules of the world for whoever may change them. */
public final class OptionsScreen extends Screen {
	private static final int WIDTH = 376;
	private static final int HEIGHT = 222;
	private static final int ROW = 17;
	private static final int BUTTON = 50;
	private static final int OWN_TOP = 44;
	private static final int WORLD_TOP = 94;

	private final @Nullable Screen parent;
	private Payloads.ShowOptions data;

	public OptionsScreen(@Nullable Screen parent, Payloads.ShowOptions data) {
		super(Component.translatable("gui.kingdoms.options"));
		this.parent = parent;
		this.data = data;
	}

	public void update(Payloads.ShowOptions fresh) {
		data = fresh;
		rebuildWidgets();
	}

	private int left() {
		return (width - WIDTH) / 2;
	}

	private int top() {
		return (height - HEIGHT) / 2;
	}

	private int column(int i) {
		return left() + 16 + i % 2 * 176;
	}

	private static Component onOff(boolean on) {
		return Component.translatable(on ? "gui.kingdoms.options.on" : "gui.kingdoms.options.off");
	}

	private static Component value(Setting setting, double value) {
		if (setting.isSwitch()) {
			return onOff(value > 0);
		}

		return switch (setting) {
			case WAR_FREQUENCY, EVENT_FREQUENCY, RESEARCH_SPEED -> Component.literal(Math.round(value * 100) + "%");
			case PEACEFUL_DAYS, INTERREGNUM_DAYS -> Component.translatable("gui.kingdoms.options.days", Math.round(value));
			default -> Component.literal(Long.toString(Math.round(value)));
		};
	}

	private void own(int i, String key, BooleanSupplier state, Runnable turn) {
		addRenderableWidget(new RoyalButton(column(i) + 168 - BUTTON, top() + OWN_TOP + i / 2 * ROW, BUTTON, 15, onOff(state.getAsBoolean()), state, () -> {
			turn.run();
			ClientOptions.save();
			rebuildWidgets();
		})).hint(Component.translatable(key + ".hint"));
	}

	@Override
	protected void init() {
		ClientOptions own = ClientOptions.get();
		own(0, "gui.kingdoms.options.morning_card", () -> own.morningCard, () -> own.morningCard = !own.morningCard);
		own(1, "gui.kingdoms.options.arrival_ribbon", () -> own.arrivalRibbon, () -> own.arrivalRibbon = !own.arrivalRibbon);
		own(2, "gui.kingdoms.options.remember_page", () -> own.rememberPage, () -> own.rememberPage = !own.rememberPage);

		for (Setting setting : Setting.values()) {
			int i = setting.ordinal();

			if (i >= data.values().size()) {
				break;
			}

			double now = data.values().get(i);
			RoyalButton button = addRenderableWidget(new RoyalButton(column(i) + 168 - BUTTON, top() + WORLD_TOP + i / 2 * ROW, BUTTON, 15, value(setting, now), () -> setting.isSwitch() && now > 0,
					() -> ClientPlayNetworking.send(new Payloads.OptionOrder(i, setting.turn(now, minecraft.hasShiftDown() ? -1 : 1)))));
			button.hint(Component.translatable(data.allowed() ? setting.translationKey() + ".hint" : "gui.kingdoms.options.not_allowed"));
			button.active = data.allowed();
		}

		addRenderableWidget(new RoyalButton(left() + WIDTH - 76, top() + 10, 60, 15, Component.translatable("gui.kingdoms.options.back"), this::onClose));
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		Style.sprite(g, "panel", left(), top(), WIDTH, HEIGHT);
		Style.icon(g, "gear", left() + 16, top() + 13);
		g.text(font, title, left() + 28, top() + 14, Style.INK, false);
		g.text(font, Component.translatable("gui.kingdoms.options.own"), left() + 16, top() + OWN_TOP - 12, Style.BAD, false);
		g.text(font, Component.translatable("gui.kingdoms.options.world"), left() + 16, top() + WORLD_TOP - 12, Style.BAD, false);
		List<String> own = List.of("morning_card", "arrival_ribbon", "remember_page");

		for (int i = 0; i < own.size(); i++) {
			Style.fitted(g, font, Component.translatable("gui.kingdoms.options." + own.get(i)), column(i), top() + OWN_TOP + i / 2 * ROW + 4, 164 - BUTTON, Style.INK);
		}

		for (Setting setting : Setting.values()) {
			int i = setting.ordinal();
			Style.fitted(g, font, Component.translatable(setting.translationKey()), column(i), top() + WORLD_TOP + i / 2 * ROW + 4, 164 - BUTTON, Style.INK);
		}

		Style.fitted(g, font, Component.translatable(data.allowed() ? "gui.kingdoms.options.note" : "gui.kingdoms.options.not_allowed"), left() + 16, top() + HEIGHT - 20, WIDTH - 32, Style.INK_SOFT);
	}
}
