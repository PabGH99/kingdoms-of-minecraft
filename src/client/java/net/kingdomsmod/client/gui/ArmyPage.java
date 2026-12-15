package net.kingdomsmod.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.army.Army;
import net.kingdomsmod.army.Experience;
import net.kingdomsmod.army.Formation;
import net.kingdomsmod.army.Hurdle;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.army.Unit;
import net.kingdomsmod.net.Payloads.ArmyOrder;
import net.kingdomsmod.net.Views.ArmyView;
import net.kingdomsmod.net.Views.BandView;
import net.kingdomsmod.net.Views.HireView;
import net.kingdomsmod.net.Views.PartView;
import net.kingdomsmod.net.Views.SettlementView;
import net.kingdomsmod.net.Views.SquadView;
import net.kingdomsmod.net.Views.UnitView;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.Trait;
import net.kingdomsmod.work.UnitType;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The "Army" page of the register: soldiers and their training, companies and their orders, bands for hire. */
final class ArmyPage {
	private static final int ROW = 28;
	private static final int ROWS = 4;
	private static final int LIST_TOP = 27;
	private static final int BUTTON = 54;

	/** The list of companies, left of the one being looked at. */
	private static final int SIDE = 106;
	private static final int SIDE_ROW = 15;
	private static final int SIDE_TOP = 16;
	private static final int CELL = 46;

	enum Part {
		SOLDIERS,
		COMPANIES,
		BANDS;

		Component label() {
			return Component.translatable("gui.kingdoms.army.part." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** A town companies can be sent to. */
	record Goal(int id, String name, boolean hostile) {
	}

	/** What the player is looking at, kept while the numbers are refreshed. */
	static final class Selection {
		Part part = Part.SOLDIERS;
		/** Company shown, 0 for all of them together. */
		int squad;
		/** Which of the other settlements "march" points to. */
		int target;
		/** Companies there were when another one was asked for, so that the new one can be shown. */
		@Nullable List<Integer> before;
	}

	private final ArmyView army;
	private final SettlementView settlement;
	private final List<Goal> towns;
	private final Selection selection;
	private final Registry<UnitType> types;
	private final Font font;
	private final int x;
	private final int y;
	private final int width;
	private final int first;
	private final Runnable refresh;

	/**
	 * @param towns   where companies can be sent
	 * @param scroll  first row shown, cut to what there is
	 * @param refresh called when something else has been selected
	 */
	ArmyPage(ArmyView army, SettlementView settlement, List<Goal> towns, Selection selection, RegistryAccess registries, Font font, int x, int y, int width, int scroll, Runnable refresh) {
		this.army = army;
		this.settlement = settlement;
		this.towns = towns.stream().filter(town -> town.id() != settlement.id()).toList();
		this.selection = selection;
		this.types = registries.lookupOrThrow(UnitType.REGISTRY);
		this.font = font;
		this.x = x;
		this.y = y;
		this.width = width;
		this.refresh = refresh;

		if (selection.before != null) {
			List<Integer> before = selection.before;
			army.squads().stream().map(SquadView::id).filter(id -> !before.contains(id)).findFirst().ifPresent(id -> {
				selection.squad = id;
				selection.before = null;
			});
		}

		if (army.squads().stream().noneMatch(squad -> squad.id() == selection.squad) && !(selection.squad == 0 && army.commandAll() && army.squads().size() > 1)) {
			selection.squad = army.squads().isEmpty() ? 0 : army.squads().getFirst().id();
		}

		this.first = Math.min(scroll, Math.max(0, size() - visible()));
	}

	int first() {
		return first;
	}

	private int visible() {
		return selection.part == Part.COMPANIES ? (width - SIDE - 6) / CELL : ROWS;
	}

	private int size() {
		return switch (selection.part) {
			case SOLDIERS -> army.units().size();
			case COMPANIES -> army.units().size();
			case BANDS -> bands().size() + (army.offer().isPresent() ? 1 : 0);
		};
	}

	private List<SquadView> bands() {
		return army.squads().stream().filter(squad -> squad.band().isPresent()).toList();
	}

	private @Nullable SquadView squad() {
		return army.squads().stream().filter(squad -> squad.id() == selection.squad).findFirst().orElse(null);
	}

	private void send(ArmyOrder.Kind kind, String target, int value, int extra) {
		ClientPlayNetworking.send(new ArmyOrder(settlement.id(), kind, target, value, extra));
	}

	private @Nullable UnitType type(String id) {
		Identifier key = id.isEmpty() ? null : Identifier.tryParse(id);
		return key == null ? null : types.getValue(key);
	}

	private static RoyalButton explain(RoyalButton button, Component text) {
		button.setTooltip(Tooltip.create(text));
		return button;
	}

	private static void allow(RoyalButton button, int hurdle, Component hint) {
		Hurdle reason = Hurdle.values()[hurdle];
		button.active = reason == Hurdle.NONE;
		explain(button, reason == Hurdle.NONE ? hint : Component.translatable(reason.translationKey()));
	}

	private static String decimal(double value) {
		return Math.abs(value - Math.rint(value)) < 0.05 ? Long.toString(Math.round(value)) : String.format(Locale.ROOT, "%.1f", value);
	}

	// --- buttons --------------------------------------------------------------------------------

	void init(WorkPage.Buttons buttons) {
		switch (selection.part) {
			case SOLDIERS -> initSoldiers(buttons);
			case COMPANIES -> initCompanies(buttons);
			case BANDS -> initBands(buttons);
		}
	}

	private void initSoldiers(WorkPage.Buttons buttons) {
		int right = x + width;
		int base = army.quota() < 0 ? army.regulars() : army.quota();
		int top = y + LIST_TOP - 13;
		buttons.add(right - 52, top, 12, 12, Component.literal("-"), () -> send(ArmyOrder.Kind.QUOTA, "", Math.max(0, base - 1), 0));
		explain(buttons.add(right - 39, top, 26, 12, army.quota() < 0 ? Component.translatable("gui.kingdoms.work.auto") : Component.literal(Integer.toString(army.quota())),
				() -> send(ArmyOrder.Kind.QUOTA, "", Army.AS_MANY, 0)), Component.translatable("gui.kingdoms.army.quota.hint"));
		buttons.add(right - 12, top, 12, 12, Component.literal("+"), () -> send(ArmyOrder.Kind.QUOTA, "", base + 1, 0));

		for (int i = first; i < Math.min(size(), first + ROWS); i++) {
			UnitView unit = army.units().get(i);
			UnitType type = type(unit.id());

			if (type != null && !type.stats().isEntry()) {
				allow(buttons.add(right - 5 - BUTTON, y + LIST_TOP + (i - first) * ROW + 5, BUTTON, 15, Component.translatable("gui.kingdoms.army.train"), () -> send(ArmyOrder.Kind.TRAIN, unit.id(), 0, 0)),
						unit.hurdle(), Component.translatable("gui.kingdoms.army.train.hint"));
			}
		}
	}

	private int right() {
		return x + SIDE + 6;
	}

	private int room() {
		return width - SIDE - 6;
	}

	private void initCompanies(WorkPage.Buttons buttons) {
		RoyalButton form = buttons.add(x, y + SIDE_TOP + 107, SIDE, 15, Component.translatable("gui.kingdoms.army.form"), () -> {
			selection.before = army.squads().stream().map(SquadView::id).toList();
			send(ArmyOrder.Kind.FORM, "", 0, 0);
		});
		form.active = army.canForm();
		explain(form, Component.translatable("gui.kingdoms.army.form.hint", army.squadLimit()));
		SquadView squad = squad();

		if (squad == null && selection.squad != 0 || army.squads().isEmpty()) {
			return;
		}

		int left = right();
		int top = y + SIDE_TOP + 23;
		Squad.Order[] orders = {Squad.Order.GARRISON, Squad.Order.PATROL, Squad.Order.FOLLOW, Squad.Order.HOLD};
		int each = room() / orders.length;

		for (int i = 0; i < orders.length; i++) {
			Squad.Order order = orders[i];
			explain(buttons.add(left + i * each, top, each - 2, 15, Component.translatable(order.translationKey() + ".command"), () -> send(ArmyOrder.Kind.COMMAND, order.id(), selection.squad, 0)),
					Component.translatable(order.translationKey() + ".hint"));
		}

		top += 17;

		if (!towns.isEmpty()) {
			Goal goal = towns.get(Math.floorMod(selection.target, towns.size()));
			int wide = squad == null ? room() : room() - 92;
			int start = squad == null ? left : left + 92;
			explain(buttons.add(start, top, wide - (towns.size() > 1 ? 17 : 2), 15, Component.translatable(goal.hostile() ? "gui.kingdoms.army.attack" : "gui.kingdoms.army.march", goal.name()),
					() -> send(ArmyOrder.Kind.COMMAND, Squad.Order.MARCH.id(), selection.squad, goal.id())), Component.translatable(goal.hostile() ? "gui.kingdoms.army.attack.hint" : "order.kingdoms.march.hint"));

			if (towns.size() > 1) {
				explain(buttons.add(start + wide - 16, top, 14, 15, Component.literal(">"), () -> {
					selection.target++;
					refresh.run();
				}), Component.translatable("gui.kingdoms.army.march.next"));
			}
		}

		if (squad == null) {
			return;
		}

		Formation formation = Formation.byIndex(squad.formation());
		explain(buttons.add(left, top, 90, 15, Component.translatable("gui.kingdoms.army.formation", Component.translatable(formation.translationKey())),
				() -> send(ArmyOrder.Kind.FORMATION, "", squad.id(), (squad.formation() + 1) % Formation.values().length)), Component.translatable(formation.translationKey() + ".description"));
		top += 20;

		if (squad.band().isEmpty()) {
			for (int i = first; i < Math.min(size(), first + visible()); i++) {
				UnitView unit = army.units().get(i);
				int cell = left + (i - first) * CELL;
				int inside = count(squad, unit.id());
				buttons.add(cell + 2, top + 21, 19, 12, Component.literal("-"), () -> send(ArmyOrder.Kind.LEAVE, unit.id(), squad.id(), 0)).active = !squad.away() && inside > 0;
				buttons.add(cell + 23, top + 21, 19, 12, Component.literal("+"), () -> send(ArmyOrder.Kind.JOIN, unit.id(), squad.id(), 0)).active =
						!squad.away() && unit.spare() > 0 && squad.people() < Army.SQUAD_SIZE;
			}
		}

		int third = room() / 3;
		int bottom = y + SIDE_TOP + 107;
		explain(buttons.add(left, bottom, third - 2, 15, Component.translatable("gui.kingdoms.army.captain"), () -> send(ArmyOrder.Kind.CAPTAIN, "", squad.id(), 0)),
				Component.translatable("gui.kingdoms.army.captain.hint")).active = squad.people() > 1;
		RoyalButton general = explain(buttons.add(left + third, bottom, third - 2, 15, Component.translatable("gui.kingdoms.army.general"), () -> send(ArmyOrder.Kind.GENERAL, "", 0, 0)),
				Component.translatable("gui.kingdoms.army.general.hint"));
		general.active = army.canAppoint();

		if (squad.band().isEmpty()) {
			explain(buttons.add(left + 2 * third, bottom, third - 2, 15, Component.translatable("gui.kingdoms.army.disband"), () -> send(ArmyOrder.Kind.DISBAND, "", squad.id(), 0)),
					Component.translatable(squad.away() ? "gui.kingdoms.army.away.hint" : "gui.kingdoms.army.disband.hint")).active = !squad.away();
		}
	}

	private static int count(SquadView squad, String unit) {
		return squad.parts().stream().filter(part -> part.unit().equals(unit)).mapToInt(PartView::count).sum();
	}

	private void initBands(WorkPage.Buttons buttons) {
		int right = x + width - 5;
		int offers = army.offer().isPresent() ? 1 : 0;

		for (int i = first; i < Math.min(size(), first + ROWS); i++) {
			int top = y + LIST_TOP + (i - first) * ROW + 5;

			if (i < offers) {
				HireView offer = army.offer().get();
				allow(buttons.add(right - BUTTON, top, BUTTON, 15, Component.translatable("gui.kingdoms.army.hire"), () -> send(ArmyOrder.Kind.HIRE, "", 0, 0)), offer.hurdle(),
						Component.translatable("gui.kingdoms.army.hire.hint"));
			} else {
				BandView band = bands().get(i - offers).band().get();
				explain(buttons.add(right - 2 * BUTTON - 2, top, BUTTON, 15, Component.translatable("gui.kingdoms.army.renew"), () -> send(ArmyOrder.Kind.RENEW, "", band.id(), 0)),
						Component.translatable("gui.kingdoms.army.renew.hint", band.term(), decimal(band.daily())));
				explain(buttons.add(right - BUTTON, top, BUTTON, 15, Component.translatable("gui.kingdoms.army.dismiss"), () -> send(ArmyOrder.Kind.DISMISS, "", band.id(), 0)),
						Component.translatable("gui.kingdoms.army.dismiss.hint"));
			}
		}
	}

	/** Picks a company from the list on the left. */
	boolean click(double mouseX, double mouseY) {
		if (selection.part != Part.COMPANIES || mouseX < x || mouseX >= x + SIDE) {
			return false;
		}

		List<Integer> entries = entries();
		int row = (int) Math.floor((mouseY - y - SIDE_TOP) / SIDE_ROW);

		if (row < 0 || row >= entries.size()) {
			return false;
		}

		selection.squad = entries.get(row);
		refresh.run();
		return true;
	}

	/** Companies by id, with 0 for "all of them" where somebody can give such an order. */
	private List<Integer> entries() {
		List<Integer> entries = new ArrayList<>();

		if (army.commandAll() && army.squads().size() > 1) {
			entries.add(0);
		}

		army.squads().forEach(squad -> entries.add(squad.id()));
		return entries.subList(0, Math.min(7, entries.size()));
	}

	// --- drawing --------------------------------------------------------------------------------

	void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		switch (selection.part) {
			case SOLDIERS -> {
				Style.fitted(g, font, Component.translatable("gui.kingdoms.army.status", settlement.name(), army.regulars(), army.places(), army.horses(), army.stables()), x, y + LIST_TOP - 10, width - 56,
						Style.INK_SOFT);
				rows(g, mouseX, mouseY, BUTTON + 6);
			}
			case COMPANIES -> companies(g, mouseX, mouseY);
			case BANDS -> {
				Style.fitted(g, font, Component.translatable(army.offer().isPresent() ? "gui.kingdoms.army.bands.offer" : "gui.kingdoms.army.bands.none", settlement.name()), x, y + LIST_TOP - 10, width,
						Style.INK_SOFT);
				rows(g, mouseX, mouseY, 2 * BUTTON + 8);

				if (size() == 0) {
					g.textWithWordWrap(font, Component.translatable("gui.kingdoms.army.bands.empty"), x, y + LIST_TOP + 12, width, Style.INK_SOFT, false);
				}
			}
		}
	}

	private void rows(GuiGraphicsExtractor g, int mouseX, int mouseY, int buttons) {
		for (int i = first; i < Math.min(size(), first + ROWS); i++) {
			int top = y + LIST_TOP + (i - first) * ROW;
			Style.sprite(g, "card", x, top, width, ROW - 2);
			List<Component> details = selection.part == Part.SOLDIERS ? unit(g, army.units().get(i), top)
					: i < (army.offer().isPresent() ? 1 : 0) ? offer(g, army.offer().get(), top) : band(g, bands().get(i - (army.offer().isPresent() ? 1 : 0)), top);

			if (mouseX >= x && mouseX < x + width - buttons && mouseY >= top && mouseY < top + ROW - 2) {
				g.setComponentTooltipForNextFrame(font, details, mouseX, mouseY);
			}
		}

		if (size() > ROWS) {
			int track = ROWS * ROW - 2;
			int length = track * ROWS / size();
			int offset = (track - length) * first / (size() - ROWS);
			g.fill(x + width + 2, y + LIST_TOP, x + width + 4, y + LIST_TOP + track, 0x40000000);
			g.fill(x + width + 2, y + LIST_TOP + offset, x + width + 4, y + LIST_TOP + offset + length, Style.INK_SOFT);
		}
	}

	private void icon(GuiGraphicsExtractor g, String unit, int left, int top) {
		UnitType type = type(unit);

		if (type != null) {
			g.item(new ItemStack(type.icon()), left, top);
		}
	}

	private int amount(GuiGraphicsExtractor g, String icon, String text, int at, int top, int color) {
		Style.icon(g, icon, at, top - 1);
		g.text(font, text, at + 10, top, color, false);
		return at + 18 + font.width(text);
	}

	private List<Component> unit(GuiGraphicsExtractor g, UnitView unit, int top) {
		icon(g, unit.id(), x + 4, top + 5);
		int room = width - BUTTON - 36;
		Component name = UnitType.plural(unit.id());
		Component count = Component.translatable(unit.learning() > 0 ? "gui.kingdoms.army.count.learning" : "gui.kingdoms.army.count", unit.count(), unit.learning());
		Style.fitted(g, font, name, x + 25, top + 4, room, Style.INK);
		Style.fitted(g, font, count, x + 31 + font.width(name), top + 4, room - 6 - font.width(name), unit.count() > 0 ? Style.INK : Style.INK_SOFT);
		UnitType type = type(unit.id());
		List<Component> lines = new ArrayList<>(List.of(name, UnitType.description(unit.id())));

		if (type == null) {
			return lines;
		}

		Unit stats = type.stats().with(Trait.of(Culture.byId(settlement.culture())));

		if (stats.isEntry()) {
			Style.fitted(g, font, Component.translatable("gui.kingdoms.army.entry"), x + 25, top + 15, width - 30, Style.INK_SOFT);
		} else {
			int at = amount(g, "coin", Long.toString(Math.round(stats.coins())), x + 25, top + 15, Style.INK_SOFT);

			for (Resource resource : Resource.values()) {
				double needed = stats.kit().getOrDefault(resource, 0.0);

				if (needed > 0) {
					at = amount(g, resource.id(), Long.toString(Math.round(needed)), at, top + 15, settlement.stock().get(resource.ordinal()) < needed ? Style.BAD : Style.INK_SOFT);
				}
			}

			g.text(font, Component.translatable("gui.kingdoms.army.days", stats.days()), at, top + 15, Style.INK_SOFT, false);
		}

		lines.add(Component.translatable("gui.kingdoms.army.stats", decimal(stats.health()), decimal(stats.damage()), Math.round(stats.pace() * 100) + "%"));
		lines.add(Component.translatable("gui.kingdoms.army.wage", decimal(stats.wage())));

		for (Experience grade : Experience.values()) {
			int people = unit.grades().get(grade.ordinal());

			if (people > 0) {
				lines.add(Component.translatable("gui.kingdoms.work.detail.grade", Component.translatable(grade.translationKey()), people));
			}
		}

		if (!stats.isEntry()) {
			lines.add(CommonComponents.EMPTY);
			lines.add(Component.translatable("gui.kingdoms.army.from", stats.from().stream().map(UnitType::plural).<Component>map(each -> each).reduce((a, b) -> a.copy().append(", ").append(b)).orElse(Component.empty())));

			if (stats.drill() > 0) {
				lines.add(Component.translatable("gui.kingdoms.army.drill", decimal(stats.drill()), decimal(army.training())));
			}

			if (stats.mounted()) {
				lines.add(Component.translatable("gui.kingdoms.army.horses", army.horses(), army.stables()));
			}

			if (stats.limit() > 0) {
				lines.add(Component.translatable("gui.kingdoms.army.limit", stats.limit()));
			}
		}

		return lines;
	}

	private List<Component> offer(GuiGraphicsExtractor g, HireView offer, int top) {
		icon(g, offer.unit(), x + 4, top + 5);
		int room = width - BUTTON - 36;
		Style.fitted(g, font, Component.translatable("gui.kingdoms.army.offer", offer.name(), offer.people(), UnitType.plural(offer.unit())), x + 25, top + 4, room, Style.INK);
		Style.fitted(g, font, Component.translatable("gui.kingdoms.army.offer.price", decimal(offer.daily()), offer.days(), decimal(offer.advance())), x + 25, top + 15, room, Style.INK_SOFT);
		return List.of(Component.literal(offer.name()), UnitType.description(offer.unit()), Component.translatable("gui.kingdoms.army.offer.hint"));
	}

	private List<Component> band(GuiGraphicsExtractor g, SquadView squad, int top) {
		BandView band = squad.band().get();
		String unit = squad.parts().isEmpty() ? "" : squad.parts().getFirst().unit();
		icon(g, unit, x + 4, top + 5);
		int room = width - 2 * BUTTON - 38;
		Style.fitted(g, font, Component.translatable("gui.kingdoms.army.band", band.name(), squad.people()), x + 25, top + 4, room, Style.INK);
		Component days = Component.translatable("gui.kingdoms.army.band.days", band.daysLeft(), decimal(band.daily()));
		Style.bar(g, x + 25, top + 15, 44, band.loyalty() / 100, Style.moodColor(band.loyalty()));
		Style.fitted(g, font, days, x + 73, top + 15, room - 48, band.daysLeft() <= 2 ? Style.BAD : Style.INK_SOFT);
		return List.of(Component.literal(band.name()), UnitType.description(unit), Component.translatable("gui.kingdoms.army.band.loyalty", Math.round(band.loyalty()) + "%"),
				Component.translatable("gui.kingdoms.army.band.hint"));
	}

	private void companies(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int row = y + SIDE_TOP;

		for (int id : entries()) {
			SquadView squad = army.squads().stream().filter(each -> each.id() == id).findFirst().orElse(null);
			Style.sprite(g, id == selection.squad ? "card_selected" : "card", x, row, SIDE, SIDE_ROW - 1);

			if (squad == null) {
				Style.fitted(g, font, Component.translatable("gui.kingdoms.army.all"), x + 5, row + 3, SIDE - 10, Style.INK);
			} else {
				String people = Integer.toString(squad.people());
				Style.icon(g, squad.general() ? "crown" : squad.band().isPresent() ? "coin" : "sword", x + 4, row + 3);
				Style.fitted(g, font, Component.literal(squad.captain()), x + 15, row + 3, SIDE - 24 - font.width(people), squad.hungry() > 0 ? Style.BAD : Style.INK);
				Style.right(g, font, Component.literal(people), x + SIDE - 5, row + 3, Style.INK_SOFT);
			}

			row += SIDE_ROW;
		}

		int left = right();

		if (army.squads().isEmpty()) {
			g.textWithWordWrap(font, Component.translatable("gui.kingdoms.army.empty"), left, y + SIDE_TOP + 6, room(), Style.INK_SOFT, false);
			return;
		}

		SquadView squad = squad();

		if (squad == null) {
			Style.fitted(g, font, Component.translatable("gui.kingdoms.army.all"), left, y + SIDE_TOP + 1, room(), Style.INK);
			Style.fitted(g, font, Component.translatable("gui.kingdoms.army.all.hint", army.general().isEmpty() ? "-" : army.general()), left, y + SIDE_TOP + 12, room(), Style.INK_SOFT);
			return;
		}

		Component title = Component.translatable(squad.general() ? "entity.kingdoms.general" : "entity.kingdoms.captain", squad.captain());
		Component nature = Component.translatable("gui.kingdoms.army.nature", Component.translatable("temper.kingdoms." + squad.temper()), Component.translatable(Experience.values()[squad.skill()].translationKey()));
		g.text(font, title, left, y + SIDE_TOP + 1, Style.INK, false);
		Style.fitted(g, font, nature, left + font.width(title) + 6, y + SIDE_TOP + 1, room() - font.width(title) - 6, Style.INK_SOFT);

		if (mouseX >= left && mouseX < left + room() && mouseY >= y + SIDE_TOP && mouseY < y + SIDE_TOP + 10) {
			g.setComponentTooltipForNextFrame(font, List.of(title, Component.translatable("temper.kingdoms." + squad.temper() + ".description")), mouseX, mouseY);
		}

		Style.fitted(g, font, state(squad), left, y + SIDE_TOP + 12, room(), squad.hungry() > 0 ? Style.BAD : Style.INK_SOFT);
		int top = y + SIDE_TOP + 60;

		if (squad.band().isPresent()) {
			int cell = left;

			for (PartView part : squad.parts()) {
				icon(g, part.unit(), cell + 2, top + 2);
				Style.fitted(g, font, Component.translatable("gui.kingdoms.army.band", squad.band().get().name(), part.count()), cell + 22, top + 6, room() - 26, Style.INK);
			}

			return;
		}

		for (int i = first; i < Math.min(size(), first + visible()); i++) {
			UnitView unit = army.units().get(i);
			int cell = left + (i - first) * CELL;
			Style.sprite(g, "card", cell, top, CELL - 2, 36);
			icon(g, unit.id(), cell + 3, top + 2);
			g.text(font, Integer.toString(count(squad, unit.id())), cell + 24, top + 7, Style.INK, false);

			if (mouseX >= cell && mouseX < cell + CELL - 2 && mouseY >= top && mouseY < top + 20) {
				g.setComponentTooltipForNextFrame(font, List.of(UnitType.plural(unit.id()), Component.translatable("gui.kingdoms.army.spare", unit.spare())), mouseX, mouseY);
			}
		}
	}

	private Component state(SquadView squad) {
		Component order = Component.translatable("order.kingdoms." + squad.order());

		if (!squad.away()) {
			return Component.translatable("gui.kingdoms.army.state.home", order);
		}

		if (squad.order().equals(Squad.Order.PATROL.id())) {
			return Component.translatable("gui.kingdoms.army.state.patrol", order, squad.x(), squad.z());
		}

		Component what = squad.target().isEmpty() ? order : Component.translatable("gui.kingdoms.army.march", squad.target());
		return Component.translatable(squad.hungry() > 0 ? "gui.kingdoms.army.state.hungry" : "gui.kingdoms.army.state.away", what, squad.x(), squad.z(), squad.hungry() > 0 ? squad.hungry() : decimal(squad.provisions()));
	}
}
