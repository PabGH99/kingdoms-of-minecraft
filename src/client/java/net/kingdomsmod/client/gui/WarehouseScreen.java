package net.kingdomsmod.client.gui;

import java.util.List;
import java.util.Locale;

import net.kingdomsmod.client.KingdomsClient;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.net.Payloads.WarehouseOrder;
import net.kingdomsmod.net.Views;
import net.kingdomsmod.rule.Resource;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** The books of a warehouse: what is in it, what it should hold, and a counter to hand goods in and out. */
public final class WarehouseScreen extends Screen {
	private static final int WIDTH = 330;
	private static final int HEIGHT = 212;
	private static final int ROW = 29;
	private static final int LIST_TOP = 38;

	private static final int GOAL = 152;
	private static final int DEPOSIT = 216;
	private static final int WITHDRAW = 258;
	private static final int ALL = 64 * 36;

	private final @Nullable Screen parent;
	private Views.WarehouseView data;

	public WarehouseScreen(@Nullable Screen parent, Views.WarehouseView data) {
		super(Component.translatable("gui.kingdoms.warehouse.of", data.name()));
		this.parent = parent;
		this.data = data;
	}

	public boolean isAbout(Views.WarehouseView other) {
		return data.settlement() == other.settlement();
	}

	public void update(Views.WarehouseView fresh) {
		data = fresh;
		rebuildWidgets();
	}

	private int left() {
		return (width - WIDTH) / 2;
	}

	private int top() {
		return (height - HEIGHT) / 2;
	}

	private int bodyLeft() {
		return left() + 16;
	}

	private int bodyWidth() {
		return WIDTH - 32;
	}

	private RoyalButton add(int x, int y, int width, String label, String hint, boolean active, Resource resource, WarehouseOrder.Kind kind, int value) {
		RoyalButton button = addRenderableWidget(new RoyalButton(x, y, width, 14, label.startsWith("gui.") ? Component.translatable(label) : Component.literal(label),
				() -> ClientPlayNetworking.send(new WarehouseOrder(data.settlement(), resource.ordinal(), kind, value))));
		button.active = active;
		button.setTooltip(Tooltip.create(Component.translatable(hint)));
		return button;
	}

	@Override
	protected void init() {
		if (!data.ruler()) {
			return;
		}

		RoyalButton all = addRenderableWidget(new RoyalButton(bodyLeft() + bodyWidth() - 84, top() + HEIGHT - 22, 84, 14, Component.translatable("gui.kingdoms.warehouse.everything"),
				() -> ClientPlayNetworking.send(new WarehouseOrder(data.settlement(), 0, WarehouseOrder.Kind.DEPOSIT_ALL, 0))));
		all.active = data.near();
		all.hint(Component.translatable(data.near() ? "gui.kingdoms.warehouse.everything.hint" : "gui.kingdoms.warehouse.far"));

		for (Resource resource : Resource.values()) {
			int i = resource.ordinal();
			int y = top() + LIST_TOP + i * ROW + 6;
			int goal = data.goals().get(i);
			// Round steps that suit both a hamlet and a great city.
			int step = data.capacity().get(i) >= 1000 ? 50 : 10;
			int x = bodyLeft();
			add(x + GOAL, y, 13, "-", "gui.kingdoms.warehouse.goal.hint", goal > 0, resource, WarehouseOrder.Kind.GOAL, Math.max(0, (goal - 1) / step * step));
			add(x + GOAL + 14, y, 32, Integer.toString(goal), data.ownGoals().get(i) ? "gui.kingdoms.warehouse.goal.reset" : "gui.kingdoms.warehouse.goal.auto", true, resource,
					WarehouseOrder.Kind.GOAL, -1);
			add(x + GOAL + 47, y, 13, "+", "gui.kingdoms.warehouse.goal.hint", goal < data.capacity().get(i), resource, WarehouseOrder.Kind.GOAL, (goal / step + 1) * step);

			String hint = data.near() ? "gui.kingdoms.warehouse.deposit.hint" : "gui.kingdoms.warehouse.far";
			add(x + DEPOSIT, y, 18, "16", hint, data.near(), resource, WarehouseOrder.Kind.DEPOSIT, 16);
			add(x + DEPOSIT + 19, y, 20, "gui.kingdoms.warehouse.all", hint, data.near(), resource, WarehouseOrder.Kind.DEPOSIT, ALL);
			hint = data.near() ? "gui.kingdoms.warehouse.withdraw.hint" : "gui.kingdoms.warehouse.far";
			boolean some = data.near() && data.stock().get(i) >= 1;
			add(x + WITHDRAW, y, 18, resource == Resource.TOOLS ? "1" : "16", hint, some, resource, WarehouseOrder.Kind.WITHDRAW, resource == Resource.TOOLS ? 1 : 16);
			add(x + WITHDRAW + 19, y, 20, resource == Resource.TOOLS ? "4" : "64", hint, some, resource, WarehouseOrder.Kind.WITHDRAW, resource == Resource.TOOLS ? 4 : 64);
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (super.keyPressed(event)) {
			return true;
		}

		if (minecraft.options.keyInventory.matches(event) || KingdomsClient.isRegisterKey(event)) {
			onClose();
			return true;
		}

		return false;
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
		g.text(font, title, bodyLeft(), top() + 14, Style.INK, false);
		Style.right(g, font, Component.translatable("gui.kingdoms.warehouse.details"), bodyLeft() + bodyWidth(), top() + 14, Style.INK_SOFT);

		if (data.ruler()) {
			heading(g, "gui.kingdoms.warehouse.goal", GOAL, 60);
			heading(g, "gui.kingdoms.warehouse.deposit", DEPOSIT, 40);
			heading(g, "gui.kingdoms.warehouse.withdraw", WITHDRAW, 42);
		}

		int barWidth = (data.ruler() ? GOAL : bodyWidth()) - 14;

		for (Resource resource : Resource.values()) {
			int i = resource.ordinal();
			int x = bodyLeft();
			int y = top() + LIST_TOP + i * ROW;
			Style.sprite(g, "card", x, y, bodyWidth(), ROW - 2);
			Style.icon(g, resource.id(), x + 5, y + 4);
			double stock = data.stock().get(i);
			Component amount = Component.literal(Long.toString((long) Math.floor(stock)));
			Style.fitted(g, font, Component.translatable(resource.translationKey()), x + 16, y + 4, 62, Style.INK);

			if (i < data.change().size()) {
				double change = data.change().get(i);
				String text = (change < 0 ? "-" : "+") + String.format(Locale.ROOT, "%.1f", Math.abs(change));
				Style.right(g, font, Component.literal(text), x + 5 + barWidth - 38, y + 4, change < -0.05 ? Style.BAD : Style.GOOD);
			}

			Style.right(g, font, amount, x + 5 + barWidth, y + 4, Style.INK);
			double goal = Math.max(1, data.goals().get(i));
			double capacity = Math.max(1, data.capacity().get(i));
			Style.bar(g, x + 5, y + 14, barWidth, stock / capacity, Style.moodColor(stock / goal * 60));
			// A notch marks the goal.
			int notch = x + 6 + (int) Math.round((barWidth - 3) * Math.min(1, goal / capacity));
			g.fill(notch, y + 13, notch + 1, y + 23, Style.INK);

			if (data.reserved().get(i) + data.wanted().get(i) >= 0.5) {
				Style.icon(g, "hammer", x + 5 + barWidth - 8 - font.width(amount) - 3, y + 3);
			}

			if (mouseX >= x && mouseX < x + barWidth + 8 && mouseY >= y && mouseY < y + ROW - 2) {
				g.setComponentTooltipForNextFrame(font, List.of(Component.translatable(resource.translationKey()),
						Component.translatable("gui.kingdoms.warehouse.capacity", Math.round(capacity)),
						Component.translatable("gui.kingdoms.warehouse.reserved", Math.round(data.reserved().get(i))),
						Component.translatable("gui.kingdoms.warehouse.wanted", Math.round(data.wanted().get(i)))), mouseX, mouseY);
			}
		}

		if (!data.ruler()) {
			g.text(font, Component.translatable("gui.kingdoms.warehouse.visitor"), bodyLeft(), top() + HEIGHT - 18, Style.INK_SOFT, false);
		}
	}

	private void heading(GuiGraphicsExtractor g, String key, int column, int room) {
		Style.fitted(g, font, Component.translatable(key), bodyLeft() + column, top() + LIST_TOP - 11, room, Style.INK_SOFT);
	}
}
