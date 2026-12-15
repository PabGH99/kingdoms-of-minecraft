package net.kingdomsmod.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.labour.Grade;
import net.kingdomsmod.labour.Orders;
import net.kingdomsmod.labour.Priority;
import net.kingdomsmod.net.Payloads.WarehouseOrder;
import net.kingdomsmod.net.Payloads.WorkOrder;
import net.kingdomsmod.net.Views.PartyView;
import net.kingdomsmod.net.Views.RequestView;
import net.kingdomsmod.net.Views.SettlementView;
import net.kingdomsmod.net.Views.TradeView;
import net.kingdomsmod.net.Views.WorkView;
import net.kingdomsmod.work.Labour;
import net.kingdomsmod.work.Profession;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The "Work" page of the register: one line for each trade of a settlement, with the ruler's orders for it. */
final class WorkPage {
	static final int ROW = 24;
	static final int ROWS = 4;
	private static final int LIST_TOP = 27;

	/** Columns, from the left edge of the page. */
	private static final int WANTED = 148;
	private static final int PRIORITY = 206;
	private static final int FUNDING = 268;
	private static final int EXPEDITION = 306;

	interface Buttons {
		RoyalButton add(int x, int y, int width, int height, Component label, Runnable action);
	}

	private final SettlementView settlement;
	private final WorkView work;
	private final Font font;
	private final int x;
	private final int y;
	private final int width;
	private final int first;

	/** @param scroll first trade shown */
	WorkPage(SettlementView settlement, WorkView work, Font font, int x, int y, int width, int scroll) {
		this.settlement = settlement;
		this.work = work;
		this.font = font;
		this.x = x;
		this.y = y;
		this.width = width;
		this.first = scroll;
	}

	static int maxScroll(WorkView work) {
		return Math.max(0, work.trades().size() - ROWS);
	}

	private void send(String trade, WorkOrder.Kind kind, int value) {
		ClientPlayNetworking.send(new WorkOrder(settlement.id(), trade, kind, value));
	}

	private List<TradeView> shown() {
		return work.trades().subList(first, Math.min(work.trades().size(), first + ROWS));
	}

	private static @Nullable Profession profession(String id) {
		Minecraft client = Minecraft.getInstance();
		Identifier key = Identifier.tryParse(id);
		return client.level == null || key == null ? null : client.level.registryAccess().lookupOrThrow(Profession.REGISTRY).getValue(key);
	}

	private static RoyalButton explain(RoyalButton button, Component text) {
		button.setTooltip(Tooltip.create(text));
		return button;
	}

	// --- buttons --------------------------------------------------------------------------------

	void init(Buttons buttons) {
		explain(buttons.add(x + width - 72, y - 2, 72, 15, Component.translatable("gui.kingdoms.warehouse"),
				() -> ClientPlayNetworking.send(new WarehouseOrder(settlement.id(), 0, WarehouseOrder.Kind.LOOK, 0))), Component.translatable("gui.kingdoms.work.warehouse.hint"));
		int row = y + LIST_TOP;

		for (TradeView trade : shown()) {
			initRow(buttons, trade, row + 4);
			row += ROW;
		}

		work.request().ifPresent(request -> explain(buttons.add(x + width - 56, y + LIST_TOP + ROWS * ROW + 2, 56, 15, Component.translatable("gui.kingdoms.work.approve"), () -> approve(request)),
				Component.translatable("gui.kingdoms.work.approve.hint")));
	}

	private void initRow(Buttons buttons, TradeView trade, int top) {
		// The first step away from "auto" starts from what the people would do by themselves.
		int base = trade.wanted() < 0 ? trade.target() : trade.wanted();
		buttons.add(x + WANTED, top, 13, 14, Component.literal("-"), () -> send(trade.id(), WorkOrder.Kind.WANTED, Math.max(0, base - 1)));
		explain(buttons.add(x + WANTED + 14, top, 27, 14, trade.wanted() < 0 ? Component.translatable("gui.kingdoms.work.auto") : Component.literal(Integer.toString(trade.wanted())),
				() -> send(trade.id(), WorkOrder.Kind.WANTED, -1)), Component.translatable("gui.kingdoms.work.wanted.hint"));
		buttons.add(x + WANTED + 42, top, 13, 14, Component.literal("+"), () -> send(trade.id(), WorkOrder.Kind.WANTED, Math.min(Orders.MAX_WANTED, base + 1)));

		Priority priority = Priority.byIndex(trade.priority());
		explain(buttons.add(x + PRIORITY, top, 60, 14, Component.translatable(priority.translationKey()),
				() -> send(trade.id(), WorkOrder.Kind.PRIORITY, (trade.priority() + 1) % Priority.values().length)), Component.translatable("gui.kingdoms.work.priority.hint"));
		explain(buttons.add(x + FUNDING, top, 36, 14, Component.literal(trade.funding() == 0 ? "-" : "+" + trade.funding() * 15 + "%"),
				() -> send(trade.id(), WorkOrder.Kind.FUNDING, (trade.funding() + 1) % (Orders.MAX_FUNDING + 1))), Component.translatable("gui.kingdoms.work.funding.hint"));

		if (trade.land() >= 0) {
			explain(buttons.add(x + EXPEDITION, top, 36, 14, Component.translatable("gui.kingdoms.work.send"), () -> send(trade.id(), WorkOrder.Kind.EXPEDITION, 0)),
					Component.translatable("gui.kingdoms.work.send.hint", Profession.plural(trade.id()))).active = trade.count() > trade.away();
		}
	}

	private void approve(RequestView request) {
		if (request.kind() == Labour.Request.Kind.EXPEDITION.ordinal()) {
			send(request.trade(), WorkOrder.Kind.EXPEDITION, 0);
		} else {
			send(request.trade(), WorkOrder.Kind.PRIORITY, Priority.HIGH.ordinal());
		}
	}

	// --- drawing --------------------------------------------------------------------------------

	void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		head(g, "gui.kingdoms.work.trade", 22, 80);
		head(g, "gui.kingdoms.work.wanted", WANTED, 55);
		head(g, "gui.kingdoms.work.priority", PRIORITY, 60);
		head(g, "gui.kingdoms.work.funding", FUNDING, 36);
		head(g, "gui.kingdoms.work.expedition", EXPEDITION, 38);
		int row = y + LIST_TOP;

		for (TradeView trade : shown()) {
			Style.sprite(g, "card", x, row, width, ROW - 2);
			Profession profession = profession(trade.id());

			if (profession != null) {
				g.item(new ItemStack(profession.tool()), x + 3, row + 3);
			}

			Style.fitted(g, font, Profession.plural(trade.id()), x + 22, row + 3, WANTED - 25, Style.INK);
			Component staff = Component.translatable("gui.kingdoms.work.staff", trade.count(), trade.target());
			g.text(font, staff, x + 22, row + 12, trade.count() < trade.target() ? Style.BAD : Style.INK_SOFT, false);

			if (trade.away() > 0) {
				Style.fitted(g, font, Component.translatable("gui.kingdoms.work.away", trade.away()), x + 26 + font.width(staff), row + 12, WANTED - 29 - font.width(staff), Style.INK_SOFT);
			}

			if (mouseX >= x && mouseX < x + WANTED - 2 && mouseY >= row && mouseY < row + ROW - 2) {
				g.setComponentTooltipForNextFrame(font, details(trade), mouseX, mouseY);
			}

			row += ROW;
		}

		if (maxScroll(work) > 0) {
			int track = ROWS * ROW - 2;
			int length = track * ROWS / work.trades().size();
			int offset = (track - length) * first / maxScroll(work);
			g.fill(x + width + 2, y + LIST_TOP, x + width + 4, y + LIST_TOP + track, 0x40000000);
			g.fill(x + width + 2, y + LIST_TOP + offset, x + width + 4, y + LIST_TOP + offset + length, Style.INK_SOFT);
		}

		news(g, y + LIST_TOP + ROWS * ROW + 1, mouseX, mouseY);
	}

	private void head(GuiGraphicsExtractor g, String key, int column, int room) {
		Style.fitted(g, font, Component.translatable(key), x + column, y + LIST_TOP - 10, room, Style.INK_SOFT);
	}

	private List<Component> details(TradeView trade) {
		List<Component> lines = new ArrayList<>();
		lines.add(Profession.plural(trade.id()));

		for (Grade grade : Grade.values()) {
			int people = trade.grades().get(grade.ordinal());

			if (people > 0) {
				lines.add(Component.translatable("gui.kingdoms.work.detail.grade", Component.translatable(grade.translationKey()), people));
			}
		}

		if (trade.made() > 0) {
			lines.add(Component.translatable("gui.kingdoms.work.detail.made", String.format(Locale.ROOT, "%.1f", trade.made())));
		}

		lines.add(Component.translatable("gui.kingdoms.work.detail.places", trade.places()));

		if (trade.land() >= 0) {
			lines.add(Component.translatable("gui.kingdoms.work.detail.land", Math.round(trade.land() * 100) + "%"));
		}

		return lines;
	}

	/** What the people ask for and who is out of town. */
	private void news(GuiGraphicsExtractor g, int top, int mouseX, int mouseY) {
		int room = work.request().isPresent() ? width - 62 : width;
		Component request = work.request().<Component>map(WorkPage::sentence).orElse(null);
		Component parties = work.parties().isEmpty() ? null : Component.translatable("gui.kingdoms.work.parties", work.parties().size(), work.parties().stream().mapToInt(PartyView::people).sum());

		// Orders beyond what a day allows are not forgotten, and the ruler should know.
		boolean waiting = request == null && work.moves() <= 0 && work.trades().stream().anyMatch(trade -> trade.count() < trade.target());

		if (waiting) {
			request = Component.translatable("gui.kingdoms.work.tired");
		}

		if (request == null && parties == null) {
			Style.fitted(g, font, Component.translatable("gui.kingdoms.work.quiet"), x, top + 5, room, Style.INK_SOFT);
			return;
		}

		if (request != null) {
			Style.fitted(g, font, request, x, parties == null ? top + 5 : top, room, waiting ? Style.INK_SOFT : Style.BAD);
		}

		if (parties != null) {
			int line = request == null ? top + 5 : top + 10;
			Style.fitted(g, font, parties, x, line, room, Style.INK_SOFT);

			if (mouseX >= x && mouseX < x + font.width(parties) && mouseY >= line && mouseY < line + 9) {
				g.setComponentTooltipForNextFrame(font, work.parties().stream()
						.<Component>map(party -> Component.translatable("gui.kingdoms.work.party", Profession.plural(party.trade()), party.people(), party.x(), party.z(), party.daysLeft())).toList(),
						mouseX, mouseY);
			}
		}
	}

	private static Component sentence(RequestView request) {
		Component good = Component.translatable("resource.kingdoms." + request.resource());
		Component people = Profession.plural(request.trade());
		return Component.translatable(request.kind() == Labour.Request.Kind.EXPEDITION.ordinal() ? "gui.kingdoms.work.request.expedition" : "gui.kingdoms.work.request.hands", good, people);
	}
}
