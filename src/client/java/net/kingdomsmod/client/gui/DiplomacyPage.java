package net.kingdomsmod.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.diplomacy.Deal;
import net.kingdomsmod.diplomacy.Diplomat;
import net.kingdomsmod.diplomacy.Relation;
import net.kingdomsmod.diplomacy.Treaty;
import net.kingdomsmod.net.DiplomacyView;
import net.kingdomsmod.net.DiplomacyView.CaravanView;
import net.kingdomsmod.net.DiplomacyView.ContractView;
import net.kingdomsmod.net.DiplomacyView.Neighbour;
import net.kingdomsmod.net.DiplomacyView.OfferView;
import net.kingdomsmod.net.DiplomacyView.PactView;
import net.kingdomsmod.net.DiplomacyView.RoadView;
import net.kingdomsmod.net.DiplomacyView.Stance;
import net.kingdomsmod.net.DiplomacyView.Town;
import net.kingdomsmod.net.Payloads.DiplomacyOrder;
import net.kingdomsmod.net.Views.RealmSummary;
import net.kingdomsmod.net.WarView;
import net.kingdomsmod.rule.Resource;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

/** The "Diplomacy" page of the register: neighbours and treaties, offers on the table, trade contracts, caravans and roads. */
final class DiplomacyPage {
	private static final int ROW = 28;
	private static final int ROWS = 4;
	private static final int LIST_TOP = 27;
	private static final int BUTTON = 54;

	/** The list of realms, left of the one being looked at. */
	private static final int SIDE = 104;
	private static final int SIDE_ROW = 15;
	private static final int SIDE_ROWS = 8;
	private static final int SIDE_TOP = 16;

	/** Coins for each hundred blocks of road, and stone; must look like what the server asks for. */
	private static final double ROAD_COINS = 3;
	private static final double ROAD_STONE = 8;

	enum Part {
		REALMS,
		WAR,
		OFFERS,
		TRADE,
		TRAVEL;

		Component label() {
			return Component.translatable("gui.kingdoms.diplomacy.part." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** What the player is looking at and writing, kept while the numbers are refreshed. */
	static final class Selection {
		Part part = Part.REALMS;
		int realm;
		Treaty treaty = Treaty.TRADE;
		boolean first = true;
		/** Daily payment to propose, negative as long as the usual one will do. */
		double fee = -1;
		double gift;
		boolean betraying;

		/** Whether a contract is being written. */
		boolean writing;
		int mine;
		int other;
		boolean selling = true;
		Resource good = Resource.FOOD;
		int amount = 20;
		int every = 2;
		int times = 6;
		/** Coins for each delivery, negative as long as the usual price will do. */
		double coins = -1;
		@Nullable Resource barter;
		int returned = 10;

		final WarPanel.Draft war = new WarPanel.Draft();
	}

	private final DiplomacyView view;
	private final WarView wars;
	private final int realm;
	private final List<RealmSummary> world;
	private final Selection selection;
	private final Font font;
	private final int x;
	private final int y;
	private final int width;
	private final int first;
	private final Runnable refresh;

	/**
	 * @param realm   the player's own
	 * @param world   all realms, for their names
	 * @param scroll  first row shown, cut to what there is
	 * @param refresh called when something else has been selected
	 */
	DiplomacyPage(DiplomacyView view, WarView wars, int realm, List<RealmSummary> world, Selection selection, Font font, int x, int y, int width, int scroll, Runnable refresh) {
		this.view = view;
		this.wars = wars;
		this.realm = realm;
		this.world = world;
		this.selection = selection;
		this.font = font;
		this.x = x;
		this.y = y;
		this.width = width;
		this.refresh = refresh;

		if (view.neighbours().stream().noneMatch(each -> each.id() == selection.realm)) {
			selection.realm = view.neighbours().isEmpty() ? 0 : view.neighbours().getFirst().id();
		}

		List<Town> own = own();

		if (own.stream().noneMatch(town -> town.id() == selection.mine)) {
			selection.mine = own.isEmpty() ? 0 : own.getFirst().id();
		}

		List<Town> others = others();

		if (others.stream().noneMatch(town -> town.id() == selection.other)) {
			selection.other = others.isEmpty() ? 0 : others.getFirst().id();
		}

		this.first = Math.min(scroll, Math.max(0, size() - visible()));
	}

	int first() {
		return first;
	}

	private int visible() {
		return switch (selection.part) {
			case REALMS, WAR -> SIDE_ROWS;
			case TRAVEL -> ROWS - 1;
			default -> ROWS;
		};
	}

	private int size() {
		return switch (selection.part) {
			case REALMS, WAR -> view.neighbours().size();
			case OFFERS -> view.offers().size();
			case TRADE -> selection.writing ? 0 : view.contracts().size();
			case TRAVEL -> view.caravans().size() + view.roads().size();
		};
	}

	// --- looking things up ----------------------------------------------------------------------

	private @Nullable RealmSummary realm(int id) {
		return world.stream().filter(each -> each.id() == id).findFirst().orElse(null);
	}

	boolean isPlayer(int id) {
		RealmSummary found = realm(id);
		return found != null && found.playerRuled();
	}

	String name(int id) {
		RealmSummary found = realm(id);
		return found == null ? "?" : found.name();
	}

	private @Nullable Neighbour neighbour() {
		return view.neighbours().stream().filter(each -> each.id() == selection.realm).findFirst().orElse(null);
	}

	/** The treaty in force between two realms, if they have one of this kind. */
	private Optional<PactView> pact(int one, int other, Treaty treaty) {
		return view.pacts().stream().filter(pact -> pact.treaty() == treaty && (pact.first() == one && pact.second() == other || pact.first() == other && pact.second() == one)).findFirst();
	}

	private List<Town> own() {
		return view.towns().stream().filter(town -> town.realm() == realm).toList();
	}

	private @Nullable Town town(int id) {
		return view.towns().stream().filter(town -> town.id() == id).findFirst().orElse(null);
	}

	private static double distance(Town a, Town b) {
		return Math.hypot(a.x() - b.x(), a.z() - b.z());
	}

	/** Everywhere else, the nearest first. */
	private List<Town> others() {
		Town mine = town(selection.mine);
		return mine == null ? List.of() : view.towns().stream().filter(town -> town != mine).sorted(Comparator.comparingDouble(town -> distance(town, mine))).toList();
	}

	static String decimal(double value) {
		return Math.abs(value - Math.rint(value)) < 0.05 ? Long.toString(Math.round(value)) : String.format(Locale.ROOT, "%.1f", value);
	}

	private static Component names(List<Resource> goods) {
		return goods.stream().<Component>map(good -> Component.translatable(good.translationKey())).reduce((a, b) -> Component.empty().append(a).append(", ").append(b)).orElse(Component.literal("-"));
	}

	// --- buttons --------------------------------------------------------------------------------

	static RoyalButton explain(RoyalButton button, Component text) {
		button.setTooltip(Tooltip.create(text));
		return button;
	}

	static RoyalButton add(Consumer<RoyalButton> buttons, int x, int y, int width, int height, Component label, Runnable action) {
		RoyalButton button = new RoyalButton(x, y, width, height, label, action);
		buttons.accept(button);
		return button;
	}

	private static void send(DiplomacyOrder order) {
		ClientPlayNetworking.send(order);
	}

	/** Changes something in what is being written. */
	Runnable change(Runnable action) {
		return () -> {
			action.run();
			refresh.run();
		};
	}

	void init(Consumer<RoyalButton> buttons) {
		switch (selection.part) {
			case REALMS -> initRealm(buttons);
			case WAR -> {
				if (neighbour() != null) {
					panel().init(buttons);
				}
			}
			case OFFERS -> initOffers(buttons);
			case TRADE -> {
				if (selection.writing) {
					initContract(buttons);
				} else {
					initContracts(buttons);
				}
			}
			case TRAVEL -> initTravel(buttons);
		}
	}

	private WarPanel panel() {
		return new WarPanel(this, wars, selection.war, realm, selection.realm, font, right(), y + SIDE_TOP, room());
	}

	private int right() {
		return x + SIDE + 8;
	}

	private int room() {
		return width - SIDE - 8;
	}

	private double fee(Stance stance) {
		return !selection.treaty.isPaid() ? 0 : selection.fee >= 0 ? selection.fee : selection.first ? stance.fee() : stance.due();
	}

	private void initRealm(Consumer<RoyalButton> buttons) {
		Neighbour other = neighbour();

		if (other == null) {
			return;
		}

		int half = room() / 2;

		for (Treaty treaty : Treaty.values()) {
			int top = y + SIDE_TOP + 36 + treaty.ordinal() / 2 * 14;
			boolean signed = pact(realm, other.id(), treaty).isPresent();
			Component label = signed ? Component.literal("✔ ").append(Component.translatable(treaty.translationKey())) : Component.translatable(treaty.translationKey());
			RoyalButton button = new RoyalButton(right() + treaty.ordinal() % 2 * half, top, half - 2, 13, label, () -> selection.treaty == treaty, change(() -> {
				selection.treaty = treaty;
				selection.fee = -1;
				selection.gift = 0;
				// Others usually pay for protection, not the player.
				selection.first = true;
				selection.betraying = false;
			}));
			buttons.accept(explain(button, Component.translatable(treaty.translationKey() + ".description")));
		}

		Stance stance = other.stances().get(selection.treaty.ordinal());
		Optional<PactView> pact = pact(realm, other.id(), selection.treaty);
		int bottom = y + SIDE_TOP + 108;
		int third = room() / 3;

		if (pact.isPresent()) {
			explain(add(buttons, right(), bottom, third - 2, 15, Component.translatable("gui.kingdoms.diplomacy.renounce"),
					() -> send(new DiplomacyOrder(DiplomacyOrder.Kind.RENOUNCE, other.id(), 0, selection.treaty.ordinal(), true, 0, 0, Optional.empty()))), Component.translatable("gui.kingdoms.diplomacy.renounce.hint")).active =
							pact.get().notice() <= 0;
			explain(add(buttons, right() + third, bottom, third - 2, 15, Component.translatable(selection.betraying ? "gui.kingdoms.diplomacy.betray.confirm" : "gui.kingdoms.diplomacy.betray"), () -> {
				if (selection.betraying) {
					send(new DiplomacyOrder(DiplomacyOrder.Kind.BETRAY, other.id(), 0, selection.treaty.ordinal(), true, 0, 0, Optional.empty()));
				}

				selection.betraying = !selection.betraying;
				refresh.run();
			}), Component.translatable("gui.kingdoms.diplomacy.betray.hint"));
		} else {
			int top = y + SIDE_TOP + 93;

			if (selection.treaty.isPaid()) {
				String side = selection.first ? ".first" : ".second";
				explain(add(buttons, right(), top, half - 2, 13, Component.translatable("gui.kingdoms.diplomacy.side." + selection.treaty.id() + side), change(() -> {
					selection.first = !selection.first;
					selection.fee = -1;
				})), Component.translatable("gui.kingdoms.diplomacy.side.hint"));
				double fee = fee(stance);
				stepper(buttons, right() + half, top, half - 2, Component.translatable("gui.kingdoms.diplomacy.fee", decimal(fee)), fee, 0.5, 0.5, 100, value -> selection.fee = value);
			} else {
				Component label = selection.gift == 0 ? Component.translatable("gui.kingdoms.diplomacy.signature.none")
						: Component.translatable(selection.gift > 0 ? "gui.kingdoms.diplomacy.signature.give" : "gui.kingdoms.diplomacy.signature.ask", decimal(Math.abs(selection.gift)));
				stepper(buttons, right(), top, room() - 2, label, selection.gift, 5, -200, 200, value -> selection.gift = value);
			}

			explain(add(buttons, right(), bottom, 2 * third - 2, 15, Component.translatable("gui.kingdoms.diplomacy.propose"),
					() -> send(new DiplomacyOrder(DiplomacyOrder.Kind.PROPOSE, other.id(), 0, selection.treaty.ordinal(), selection.first, fee(stance), selection.treaty.isPaid() ? 0 : selection.gift, Optional.empty()))),
					stance.possible(selection.first) ? Component.translatable("gui.kingdoms.diplomacy.propose.hint") : hurdle(other.id(), realm(other.id()) == null ? "" : realm(other.id()).ruler())).active = stance.possible(selection.first);
		}

		explain(add(buttons, right() + 2 * third, bottom, third - 2, 15, Component.translatable("gui.kingdoms.diplomacy.gift", 10),
				() -> send(new DiplomacyOrder(DiplomacyOrder.Kind.GIFT, other.id(), 0, 0, true, 0, 10, Optional.empty()))), Component.translatable("gui.kingdoms.diplomacy.gift.hint"));
	}

	/** A number between two buttons. The text in the middle is drawn as a button that does nothing. */
	void stepper(Consumer<RoyalButton> buttons, int left, int top, int wide, Component label, double value, double step, double low, double high, DoubleConsumer set) {
		// Whole steps, wherever it started from.
		add(buttons, left, top, 13, 13, Component.literal("-"), change(() -> set.accept(Math.max(low, Math.ceil(value / step - 1.001) * step)))).active = value > low;
		add(buttons, left + wide - 13, top, 13, 13, Component.literal("+"), change(() -> set.accept(Math.min(high, Math.floor(value / step + 1.001) * step)))).active = value < high;
		add(buttons, left + 14, top, wide - 28, 13, label, () -> {
		});
	}

	private void initOffers(Consumer<RoyalButton> buttons) {
		int right = x + width - 5;

		for (int i = first; i < Math.min(size(), first + ROWS); i++) {
			OfferView offer = view.offers().get(i);
			int top = y + LIST_TOP + (i - first) * ROW + 5;

			if (offer.incoming()) {
				add(buttons, right - 2 * BUTTON - 2, top, BUTTON, 15, Component.translatable("gui.kingdoms.diplomacy.accept"), () -> send(new DiplomacyOrder(DiplomacyOrder.Kind.ACCEPT, offer.id())));
				add(buttons, right - BUTTON, top, BUTTON, 15, Component.translatable("gui.kingdoms.diplomacy.decline"), () -> send(new DiplomacyOrder(DiplomacyOrder.Kind.DECLINE, offer.id())));
			}
		}
	}

	private void initContracts(Consumer<RoyalButton> buttons) {
		add(buttons, x + width - 96, y + LIST_TOP - 13, 96, 12, Component.translatable("gui.kingdoms.trade.new"), change(() -> selection.writing = true)).active = !others().isEmpty();

		for (int i = first; i < Math.min(size(), first + ROWS); i++) {
			ContractView contract = view.contracts().get(i);
			explain(add(buttons, x + width - 5 - BUTTON, y + LIST_TOP + (i - first) * ROW + 5, BUTTON, 15, Component.translatable("gui.kingdoms.trade.cancel"),
					() -> send(new DiplomacyOrder(DiplomacyOrder.Kind.CANCEL, contract.id()))),
					contract.internal() ? Component.translatable("gui.kingdoms.trade.cancel.hint.own") : Component.translatable("gui.kingdoms.trade.cancel.hint", decimal(contract.penalty())));
		}
	}

	private double usual(Resource good, double amount) {
		return good.ordinal() < view.prices().size() ? view.prices().get(good.ordinal()) * amount : 0;
	}

	private double coins() {
		return isInternal() ? 0 : selection.coins >= 0 ? selection.coins : selection.barter != null ? 0 : Math.ceil(usual(selection.good, selection.amount) * 11.2) / 10;
	}

	private boolean isInternal() {
		Town other = town(selection.other);
		return other != null && other.realm() == realm;
	}

	/** Left and right through a list of towns. */
	private int next(List<Town> towns, int id, int step) {
		int at = towns.stream().map(Town::id).toList().indexOf(id);
		return towns.isEmpty() ? 0 : towns.get(Math.floorMod(at + step, towns.size())).id();
	}

	private Component title(@Nullable Town town) {
		return town == null ? Component.literal("-") : town.realm() == realm ? Component.literal(town.name()) : Component.translatable("gui.kingdoms.trade.town", town.name(), name(town.realm()));
	}

	/** A town with arrows to pick another. */
	private void picker(Consumer<RoyalButton> buttons, int left, int top, int wide, List<Town> towns, int current, java.util.function.IntConsumer set) {
		boolean several = towns.size() > 1;
		add(buttons, left, top, 13, 15, Component.literal("<"), change(() -> set.accept(next(towns, current, -1)))).active = several;
		add(buttons, left + wide - 13, top, 13, 15, Component.literal(">"), change(() -> set.accept(next(towns, current, 1)))).active = several;
		add(buttons, left + 14, top, wide - 28, 15, title(town(current)), change(() -> set.accept(next(towns, current, 1))));
	}

	private void initContract(Consumer<RoyalButton> buttons) {
		int top = y + SIDE_TOP;
		picker(buttons, x, top, 116, own(), selection.mine, id -> selection.mine = id);
		explain(add(buttons, x + 118, top, 62, 15, Component.translatable(selection.selling ? "gui.kingdoms.trade.sell" : "gui.kingdoms.trade.buy"), change(() -> selection.selling = !selection.selling)),
				Component.translatable("gui.kingdoms.trade.side.hint"));
		picker(buttons, x + 182, top, width - 182, others(), selection.other, id -> {
			selection.other = id;
			selection.coins = -1;
		});

		top += 42;
		int half = width / 2;
		Resource[] goods = Resource.values();
		explain(add(buttons, x, top, half - 4, 13, Component.translatable("gui.kingdoms.trade.good", Component.translatable(selection.good.translationKey())), change(() -> {
			selection.good = goods[(selection.good.ordinal() + 1) % goods.length];
			selection.coins = -1;

			if (selection.barter == selection.good) {
				selection.barter = null;
			}
		})), Component.translatable("gui.kingdoms.trade.good.hint"));
		stepper(buttons, x + half, top, half, Component.translatable("gui.kingdoms.trade.amount", selection.amount), selection.amount, selection.amount >= 60 ? 20 : 5, 5, Deal.MAX_AMOUNT, value -> {
			selection.amount = (int) value;
			selection.coins = -1;
		});
		top += 16;
		stepper(buttons, x, top, half - 4, Component.translatable("gui.kingdoms.trade.every", selection.every), selection.every, 1, 1, Deal.MAX_EVERY, value -> selection.every = (int) value);
		stepper(buttons, x + half, top, half, Component.translatable("gui.kingdoms.trade.times", selection.times), selection.times, 1, 1, Deal.MAX_TIMES, value -> selection.times = (int) value);
		top += 16;

		if (!isInternal()) {
			double coins = coins();
			stepper(buttons, x, top, selection.barter == null ? half - 4 : width / 3 - 4, Component.translatable("gui.kingdoms.trade.price", decimal(coins)), coins, coins > 30 ? 5 : coins > 8 ? 1 : 0.5, 0, 1000,
					value -> selection.coins = value);
			int left = selection.barter == null ? x + half : x + width / 3;
			explain(add(buttons, left, top, selection.barter == null ? half : width / 3 - 4, 13,
					selection.barter == null ? Component.translatable("gui.kingdoms.trade.barter.none") : Component.translatable("gui.kingdoms.trade.barter", Component.translatable(selection.barter.translationKey())),
					change(() -> {
						int at = selection.barter == null ? 0 : selection.barter.ordinal() + 1;

						if (at < goods.length && goods[at] == selection.good) {
							at++;
						}

						selection.barter = at < goods.length ? goods[at] : null;
						selection.coins = -1;

						if (selection.barter != null) {
							double value = Math.max(0.01, usual(selection.barter, 1));
							selection.returned = (int) Math.clamp(Math.round(usual(selection.good, selection.amount) * 1.12 / value), 1, Deal.MAX_AMOUNT);
						}
					})), Component.translatable("gui.kingdoms.trade.barter.hint"));

			if (selection.barter != null) {
				stepper(buttons, x + 2 * (width / 3), top, width - 2 * (width / 3), Component.literal(Integer.toString(selection.returned)), selection.returned, selection.returned > 20 ? 5 : 1, 1, Deal.MAX_AMOUNT,
						value -> selection.returned = (int) value);
			}
		}

		int bottom = y + SIDE_TOP + 107;
		add(buttons, x, bottom, 80, 15, Component.translatable("gui.kingdoms.trade.back"), change(() -> selection.writing = false));
		add(buttons, x + width - 150, bottom, 150, 15, Component.translatable(isInternal() ? "gui.kingdoms.trade.order" : "gui.kingdoms.trade.send"), () -> {
			boolean barter = !isInternal() && selection.barter != null;
			Deal deal = new Deal(selection.selling ? selection.mine : selection.other, selection.selling ? selection.other : selection.mine, selection.good, selection.amount, selection.every, selection.times, coins(),
					barter ? Optional.of(selection.barter) : Optional.empty(), barter ? selection.returned : 0, 0);
			selection.writing = false;
			send(new DiplomacyOrder(DiplomacyOrder.Kind.TRADE, 0, 0, 0, true, 0, 0, Optional.of(deal)));
		}).active = town(selection.mine) != null && town(selection.other) != null;
	}

	private void initTravel(Consumer<RoyalButton> buttons) {
		int top = y + SIDE_TOP;
		picker(buttons, x, top, 116, own(), selection.mine, id -> selection.mine = id);
		picker(buttons, x + 120, top, 146, others(), selection.other, id -> selection.other = id);
		explain(add(buttons, x + 270, top, width - 270, 15, Component.translatable("gui.kingdoms.road.build"),
				() -> send(new DiplomacyOrder(DiplomacyOrder.Kind.ROAD, selection.mine, selection.other, 0, true, 0, 0, Optional.empty()))), Component.translatable("gui.kingdoms.road.hint")).active = !others().isEmpty();
	}

	/** Picks a realm from the list on the left. */
	boolean click(double mouseX, double mouseY) {
		if (selection.part != Part.REALMS && selection.part != Part.WAR || mouseX < x || mouseX >= x + SIDE) {
			return false;
		}

		int row = first + (int) Math.floor((mouseY - y - SIDE_TOP) / SIDE_ROW);

		if (mouseY < y + SIDE_TOP || row >= Math.min(size(), first + SIDE_ROWS)) {
			return false;
		}

		selection.realm = view.neighbours().get(row).id();
		selection.fee = -1;
		selection.gift = 0;
		selection.betraying = false;
		refresh.run();
		return true;
	}

	// --- drawing --------------------------------------------------------------------------------

	void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		switch (selection.part) {
			case REALMS -> realms(g, mouseX, mouseY);
			case WAR -> {
				list(g);

				if (neighbour() != null) {
					panel().draw(g, mouseX, mouseY);
				}
			}
			case OFFERS -> {
				Style.fitted(g, font, Component.translatable(view.offers().isEmpty() ? "gui.kingdoms.diplomacy.offers.none" : "gui.kingdoms.diplomacy.offers", view.offers().size()), x, y + LIST_TOP - 10, width, Style.INK_SOFT);
				rows(g, LIST_TOP, (i, top) -> offer(g, view.offers().get(i), top, mouseX, mouseY));
			}
			case TRADE -> {
				if (selection.writing) {
					contract(g);
					return;
				}

				Style.fitted(g, font, Component.translatable(view.contracts().isEmpty() ? "gui.kingdoms.trade.none" : "gui.kingdoms.trade.contracts", view.contracts().size()), x, y + LIST_TOP - 10, width - 100,
						Style.INK_SOFT);
				rows(g, LIST_TOP, (i, top) -> contract(g, view.contracts().get(i), top, mouseX, mouseY));

				if (view.contracts().isEmpty()) {
					g.textWithWordWrap(font, Component.translatable("gui.kingdoms.trade.empty.hint"), x, y + LIST_TOP + 12, width, Style.INK_SOFT, false);
				}
			}
			case TRAVEL -> travel(g, mouseX, mouseY);
		}
	}

	private interface Row {
		void draw(int index, int top);
	}

	private void rows(GuiGraphicsExtractor g, int from, Row row) {
		for (int i = first; i < Math.min(size(), first + visible()); i++) {
			int top = y + from + (i - first) * ROW;
			Style.sprite(g, "card", x, top, width, ROW - 2);
			row.draw(i, top);
		}

		track(g, x + width + 2, y + from, visible() * ROW - 2);
	}

	/** A scroll bar, if there is more than fits. */
	private void track(GuiGraphicsExtractor g, int left, int top, int track) {
		if (size() > visible()) {
			int length = track * visible() / size();
			int offset = (track - length) * first / (size() - visible());
			g.fill(left, top, left + 2, top + track, 0x40000000);
			g.fill(left, top + offset, left + 2, top + offset + length, Style.INK_SOFT);
		}
	}

	private boolean isOver(int mouseX, int mouseY, int left, int top, int wide, int high) {
		return mouseX >= left && mouseX < left + wide && mouseY >= top && mouseY < top + high;
	}

	private static double percent(int trust) {
		return (trust + 100) / 2.0;
	}

	private static int color(int trust) {
		return trust >= 15 ? Style.GOOD : trust >= -20 ? Style.FAIR : Style.BAD;
	}

	private void list(GuiGraphicsExtractor g) {
		if (view.neighbours().isEmpty()) {
			g.textWithWordWrap(font, Component.translatable("gui.kingdoms.diplomacy.alone"), x, y + SIDE_TOP + 6, width, Style.INK_SOFT, false);
			return;
		}

		for (int i = first; i < Math.min(size(), first + SIDE_ROWS); i++) {
			Neighbour each = view.neighbours().get(i);
			int row = y + SIDE_TOP + (i - first) * SIDE_ROW;
			String trust = (each.trust() > 0 ? "+" : "") + each.trust();
			Style.sprite(g, each.id() == selection.realm ? "card_selected" : "card", x, row, SIDE, SIDE_ROW - 1);
			g.fill(x + 4, row + 3, x + 7, row + SIDE_ROW - 4, color(each.trust()));
			boolean enemy = wars.isEnemy(each.id());

			if (enemy) {
				Style.icon(g, "sword", x + SIDE - 14 - font.width(trust), row + 3);
			}

			Style.fitted(g, font, Component.literal(name(each.id())), x + 10, row + 3, SIDE - 18 - font.width(trust) - (enemy ? 10 : 0), enemy || each.outcast() ? Style.BAD : Style.INK);
			Style.right(g, font, Component.literal(trust), x + SIDE - 4, row + 3, Style.INK_SOFT);
		}

		track(g, x + SIDE + 2, y + SIDE_TOP, SIDE_ROWS * SIDE_ROW - 1);
	}

	private void realms(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		list(g);
		Neighbour other = neighbour();
		RealmSummary about = other == null ? null : realm(other.id());

		if (other == null || about == null) {
			return;
		}

		int left = right();
		int top = y + SIDE_TOP;
		Component name = Component.literal(about.name());
		g.text(font, name, left, top + 1, Style.INK, false);
		Component ruler = about.ruler().isEmpty() ? Component.translatable("gui.kingdoms.no_ruler")
				: about.playerRuled() ? Component.literal(about.ruler()) : Component.translatable("gui.kingdoms.diplomacy.ruler", about.ruler(), Component.translatable("personality.kingdoms." + about.personality()));
		Style.fitted(g, font, ruler, left + font.width(name) + 6, top + 1, room() - font.width(name) - 6, Style.INK_SOFT);
		Style.bar(g, left, top + 12, 56, percent(other.trust()) / 100, color(other.trust()));
		Component mood = Component.translatable(Relation.Mood.of(other.trust()).translationKey());
		g.text(font, mood, left + 60, top + 12, Style.INK, false);
		Component reputation = Component.translatable(other.outcast() ? "gui.kingdoms.diplomacy.reputation.outcast" : "gui.kingdoms.diplomacy.reputation", other.reputation());
		Style.right(g, font, reputation, x + width, top + 12, other.outcast() ? Style.BAD : Style.INK_SOFT);

		if (isOver(mouseX, mouseY, left, top + 11, room(), 10)) {
			g.setTooltipForNextFrame(font, font.split(Component.translatable("gui.kingdoms.diplomacy.trust.hint", view.reputation()), 200), mouseX, mouseY);
		}

		List<Component> ties = ties(other.id());
		Component friends = ties.isEmpty() ? Component.translatable("gui.kingdoms.diplomacy.distance", other.distance())
				: Component.translatable("gui.kingdoms.diplomacy.distance.ties", other.distance(), ties.stream().reduce((a, b) -> Component.empty().append(a).append(", ").append(b)).orElseThrow());
		Style.fitted(g, font, friends, left, top + 23, room(), Style.INK_SOFT);

		if (!ties.isEmpty() && isOver(mouseX, mouseY, left, top + 22, room(), 10)) {
			g.setComponentTooltipForNextFrame(font, ties, mouseX, mouseY);
		}

		prospect(g, other, about, left + room() / 2 + 2, top + 36 + 3 * 14 + 3);
		Optional<PactView> pact = pact(realm, other.id(), selection.treaty);

		if (pact.isPresent()) {
			Style.fitted(g, font, status(pact.get()), left, top + 96, room(), pact.get().notice() > 0 ? Style.BAD : Style.INK);
		}
	}

	/** What the neighbour has signed with others. */
	private List<Component> ties(int id) {
		List<Component> ties = new ArrayList<>();

		for (PactView pact : view.pacts()) {
			int partner = pact.first() == id ? pact.second() : pact.second() == id ? pact.first() : realm;

			if (partner != realm && pact.treaty() != Treaty.ACCESS) {
				ties.add(Component.translatable("gui.kingdoms.diplomacy.tie", name(partner), Component.translatable(pact.treaty().translationKey())));
			}
		}

		return ties;
	}

	private Component status(PactView pact) {
		Component state = pact.fee() <= 0 ? Component.translatable("gui.kingdoms.diplomacy.signed")
				: Component.translatable(pact.first() == realm ? "gui.kingdoms.diplomacy.signed.get" : "gui.kingdoms.diplomacy.signed.pay", decimal(pact.fee()));
		return pact.notice() > 0 ? Component.empty().append(state).append(" ").append(Component.translatable("gui.kingdoms.diplomacy.signed.notice", pact.notice())) : state;
	}

	/** Why a treaty cannot be offered: a treaty in force that clashes with it, or a protection one of the two has already. */
	private Component hurdle(int other, String ruler) {
		if (ruler.isEmpty()) {
			return Component.translatable("gui.kingdoms.diplomacy.prospect.nobody");
		}

		Optional<PactView> clash = view.pacts().stream()
				.filter(pact -> (pact.first() == realm && pact.second() == other || pact.first() == other && pact.second() == realm) && pact.treaty().excludes(selection.treaty)).findFirst();

		if (clash.isPresent()) {
			return Component.translatable("gui.kingdoms.diplomacy.prospect.clash", Component.translatable(clash.get().treaty().translationKey()));
		}

		return Component.translatable(selection.treaty == Treaty.PROTECTION ? "gui.kingdoms.diplomacy.prospect.shielded" : "gui.kingdoms.diplomacy.prospect.pointless");
	}

	/** How likely he is to sign, next to the last treaty in the list. */
	private void prospect(GuiGraphicsExtractor g, Neighbour other, RealmSummary about, int left, int top) {
		if (pact(realm, other.id(), selection.treaty).isPresent()) {
			return;
		}

		Stance stance = other.stances().get(selection.treaty.ordinal());
		String key;
		int color = Style.INK_SOFT;

		if (!stance.possible(selection.first)) {
			Style.fitted(g, font, hurdle(other.id(), about.ruler()), left, top, room() / 2 - 4, Style.BAD);
			return;
		} else if (about.playerRuled()) {
			key = "player";
		} else {
			Diplomat.Answer answer = Diplomat.answer(selection.first ? stance.asked() : stance.given());
			key = answer.name().toLowerCase(Locale.ROOT);
			color = answer == Diplomat.Answer.YES ? Style.GOOD : answer == Diplomat.Answer.HAGGLE ? Style.FAIR : Style.BAD;
		}

		Style.fitted(g, font, Component.translatable("gui.kingdoms.diplomacy.prospect." + key), left, top, room() / 2 - 4, color);
	}

	private void offer(GuiGraphicsExtractor g, OfferView offer, int top, int mouseX, int mouseY) {
		Style.icon(g, offer.trade() ? "coin" : "scales", x + 7, top + 9);
		int room = width - (offer.incoming() ? 2 * BUTTON + 10 : 0) - 26;
		MutableComponent title = Component.translatable(offer.incoming() ? "gui.kingdoms.diplomacy.offer.from" : "gui.kingdoms.diplomacy.offer.to", name(offer.realm()), offer.title());
		Style.fitted(g, font, title, x + 22, top + 4, room, Style.INK);
		Style.fitted(g, font, offer.terms(), x + 22, top + 15, room, Style.INK_SOFT);

		if (isOver(mouseX, mouseY, x, top, room + 22, ROW - 2)) {
			Component all = Component.empty().append(title).append("\n").append(offer.terms()).append("\n").append(Component.translatable("gui.kingdoms.diplomacy.offer.days", offer.days()));
			g.setTooltipForNextFrame(font, font.split(all, 220), mouseX, mouseY);
		}
	}

	private void contract(GuiGraphicsExtractor g, ContractView contract, int top, int mouseX, int mouseY) {
		Style.icon(g, contract.good().id(), x + 7, top + 9);
		int room = width - BUTTON - 36;
		Style.fitted(g, font, contract.summary(), x + 22, top + 4, room, Style.INK);
		Component state = contract.left() > 0 ? Component.translatable("gui.kingdoms.trade.state", contract.left(), contract.next()) : Component.translatable("gui.kingdoms.trade.state.last");
		Component whole = contract.missed() > 0 ? Component.empty().append(state).append(" ").append(Component.translatable("gui.kingdoms.trade.state.missed", contract.missed())) : state;
		Style.fitted(g, font, whole, x + 22, top + 15, room, contract.missed() > 0 ? Style.BAD : Style.INK_SOFT);

		if (isOver(mouseX, mouseY, x, top, room + 22, ROW - 2)) {
			g.setTooltipForNextFrame(font, font.split(Component.empty().append(contract.summary()).append("\n").append(whole), 220), mouseX, mouseY);
		}
	}

	private void contract(GuiGraphicsExtractor g) {
		Town mine = town(selection.mine);
		Town other = town(selection.other);

		if (mine == null || other == null) {
			return;
		}

		int top = y + SIDE_TOP;
		Style.fitted(g, font, Component.translatable("gui.kingdoms.trade.market", other.name(), names(other.offers()), names(other.wants())), x, top + 19, width, Style.INK);
		boolean treaty = isInternal() || pact(realm, other.realm(), Treaty.TRADE).isPresent() || pact(realm, other.realm(), Treaty.UNION).isPresent();
		Component way = Component.translatable(mine.harbour() && other.harbour() ? "gui.kingdoms.trade.way.sea" : "gui.kingdoms.trade.way.land", (int) distance(mine, other));
		Component duty = Component.translatable(isInternal() ? "gui.kingdoms.trade.duty.own" : treaty ? "gui.kingdoms.trade.duty.none" : "gui.kingdoms.trade.duty");
		Style.fitted(g, font, Component.empty().append(way).append(" ").append(duty), x, top + 30, width, treaty ? Style.INK_SOFT : Style.BAD);

		if (isInternal()) {
			Style.fitted(g, font, Component.translatable("gui.kingdoms.trade.internal"), x, top + 77, width, Style.INK_SOFT);
		} else {
			Style.fitted(g, font, Component.translatable("gui.kingdoms.trade.usual", decimal(usual(selection.good, selection.amount))), x, top + 92, width, Style.INK_SOFT);
		}
	}

	private void travel(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Town mine = town(selection.mine);
		Town other = town(selection.other);
		int top = y + SIDE_TOP + 19;

		if (mine != null && other != null) {
			double length = distance(mine, other) * 1.15;
			Style.fitted(g, font, Component.translatable("gui.kingdoms.road.cost", (int) distance(mine, other), (int) Math.ceil(length / 100 * ROAD_COINS), (int) Math.ceil(length / 100 * ROAD_STONE)), x, top, width,
					Style.INK_SOFT);
		}

		if (size() == 0) {
			g.textWithWordWrap(font, Component.translatable("gui.kingdoms.travel.empty"), x, top + 18, width, Style.INK_SOFT, false);
		}

		rows(g, SIDE_TOP + 31, (i, row) -> {
			if (i < view.caravans().size()) {
				caravan(g, view.caravans().get(i), row, mouseX, mouseY);
			} else {
				road(g, view.roads().get(i - view.caravans().size()), row);
			}
		});
	}

	private void caravan(GuiGraphicsExtractor g, CaravanView caravan, int top, int mouseX, int mouseY) {
		Style.icon(g, caravan.sea() ? "ship" : "caravan", x + 7, top + 9);
		Component title = Component.translatable("gui.kingdoms.travel.caravan", caravan.from(), caravan.to(), caravan.load());
		Style.fitted(g, font, title, x + 22, top + 4, width - 28, Style.INK);
		Style.bar(g, x + 22, top + 15, 80, caravan.part(), Style.GOOD);
		Style.fitted(g, font, Component.translatable("gui.kingdoms.travel.progress", decimal(Math.max(0.1, caravan.days())), caravan.x(), caravan.z()), x + 108, top + 15, width - 114, Style.INK_SOFT);

		if (isOver(mouseX, mouseY, x, top, width, ROW - 2)) {
			g.setTooltipForNextFrame(font, font.split(title, 220), mouseX, mouseY);
		}
	}

	private void road(GuiGraphicsExtractor g, RoadView road, int top) {
		Style.icon(g, "road", x + 7, top + 9);
		Style.fitted(g, font, Component.translatable("gui.kingdoms.travel.road", road.from(), road.to()), x + 22, top + 4, width - 28, Style.INK);
		Style.bar(g, x + 22, top + 15, 80, road.part(), Style.GOOD);
		Style.fitted(g, font, Component.translatable(road.part() >= 1 ? "gui.kingdoms.travel.road.done" : "gui.kingdoms.travel.road.building", road.length()), x + 108, top + 15, width - 114, Style.INK_SOFT);
	}
}
