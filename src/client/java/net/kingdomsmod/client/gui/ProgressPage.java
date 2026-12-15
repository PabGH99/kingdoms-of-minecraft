package net.kingdomsmod.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.build.Blueprint;
import net.kingdomsmod.build.Effects;
import net.kingdomsmod.build.Obstacle;
import net.kingdomsmod.net.Payloads.ProgressOrder;
import net.kingdomsmod.net.ProgressView;
import net.kingdomsmod.net.ProgressView.HappeningView;
import net.kingdomsmod.net.ProgressView.TechnologyView;
import net.kingdomsmod.net.ProgressView.WonderView;
import net.kingdomsmod.net.Views.BuildView;
import net.kingdomsmod.net.Views.SettlementView;
import net.kingdomsmod.progress.Event;
import net.kingdomsmod.progress.Research;
import net.kingdomsmod.progress.Technology;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.Specialization;
import net.kingdomsmod.rule.Trait;
import net.kingdomsmod.work.BuildingType;
import net.kingdomsmod.work.EventType;
import net.kingdomsmod.work.TechnologyType;
import net.kingdomsmod.work.UnitType;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** What the realm knows and is finding out, the wonders of the world, and what is going on in the ruler's towns. */
final class ProgressPage {
	enum Part {
		RESEARCH,
		WONDERS,
		EVENTS;

		Component label() {
			return Component.translatable("gui.kingdoms.progress." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** What the player is looking at. */
	static final class Selection {
		Part part = Part.RESEARCH;
		String technology = "";
		String wonder = "";
		/** Place of the town a wonder would be built in, or -1 for the one that suits it best. */
		int town = -1;
	}

	private static final int SIDE = 140;
	private static final int TOP = 18;
	private static final int ROW = 20;
	private static final int ROWS = 6;
	/** Events get a whole card each. */
	private static final int CARD = 38;
	private static final int CARDS = 3;

	private final ProgressView view;
	private final List<SettlementView> towns;
	private final double treasury;
	private final Selection selection;
	private final RegistryAccess registries;
	private final Font font;
	private final int x;
	private final int y;
	private final int width;
	private final int first;
	private final Runnable refresh;

	ProgressPage(ProgressView view, List<SettlementView> towns, double treasury, Selection selection, RegistryAccess registries, Font font, int x, int y, int width, int scroll, Runnable refresh) {
		this.view = view;
		this.towns = towns;
		this.treasury = treasury;
		this.selection = selection;
		this.registries = registries;
		this.font = font;
		this.x = x;
		this.y = y;
		this.width = width;
		this.refresh = refresh;

		if (technology() == null) {
			selection.technology = !view.current().isEmpty() ? view.current()
					: view.technologies().stream().filter(each -> hurdle(each) != Research.Hurdle.KNOWN).findFirst().or(() -> view.technologies().stream().findFirst()).map(TechnologyView::id).orElse("");
		}

		if (wonder() == null) {
			selection.wonder = view.wonders().isEmpty() ? "" : view.wonders().getFirst().id();
		}

		selection.town = towns.isEmpty() ? 0 : selection.town < 0 ? suited() : Math.floorMod(selection.town, towns.size());
		this.first = Math.clamp(scroll, 0, Math.max(0, size() - rows()));
	}

	/** The first town where the wonder could be built, or at least one that is large enough. */
	private int suited() {
		WonderView wonder = wonder();
		int large = -1;

		for (int i = 0; wonder != null && i < Math.min(towns.size(), wonder.obstacles().size()); i++) {
			Obstacle obstacle = Obstacle.values()[wonder.obstacles().get(i)];

			if (obstacle == Obstacle.NONE) {
				return i;
			}

			if (large < 0 && obstacle != Obstacle.LEVEL) {
				large = i;
			}
		}

		return Math.max(0, large);
	}

	int first() {
		return first;
	}

	/** What the ruler could do something about. */
	static int waiting(ProgressView view, Part part) {
		return part == Part.RESEARCH ? view.current().isEmpty() && view.technologies().stream().anyMatch(each -> hurdle(each) == Research.Hurdle.NONE) ? 1 : 0
				: part == Part.EVENTS ? (int) view.happenings().stream().filter(each -> each.coins() >= 0).count() : 0;
	}

	// --- finding things -------------------------------------------------------------------------

	private int left() {
		return x + SIDE + 8;
	}

	private int room() {
		return width - SIDE - 8;
	}

	private int bottom() {
		return y + TOP + ROWS * ROW - 15;
	}

	private int size() {
		return switch (selection.part) {
			case RESEARCH -> view.technologies().size();
			case WONDERS -> view.wonders().size();
			case EVENTS -> view.happenings().size();
		};
	}

	/** Under the list of technologies it says how fast they come. */
	private int rows() {
		return selection.part == Part.EVENTS ? CARDS : selection.part == Part.RESEARCH ? ROWS - 1 : ROWS;
	}

	private static Research.Hurdle hurdle(TechnologyView technology) {
		return Research.Hurdle.values()[technology.hurdle()];
	}

	private @Nullable TechnologyView technology() {
		return view.technologies().stream().filter(each -> each.id().equals(selection.technology)).findFirst().orElse(null);
	}

	private @Nullable WonderView wonder() {
		return view.wonders().stream().filter(each -> each.id().equals(selection.wonder)).findFirst().orElse(null);
	}

	private @Nullable TechnologyType technology(String id) {
		Identifier key = Identifier.tryParse(id);
		return key == null ? null : registries.lookupOrThrow(TechnologyType.REGISTRY).getValue(key);
	}

	private @Nullable BuildingType building(String id) {
		Identifier key = Identifier.tryParse(id);
		return key == null ? null : registries.lookupOrThrow(BuildingType.REGISTRY).getValue(key);
	}

	private @Nullable EventType event(String id) {
		Identifier key = Identifier.tryParse(id);
		return key == null ? null : registries.lookupOrThrow(EventType.REGISTRY).getValue(key);
	}

	/** The price of a wonder in the town looked at. */
	private Blueprint.@Nullable Stage bill(WonderView wonder) {
		BuildingType type = building(wonder.id());

		if (type == null || towns.isEmpty()) {
			return null;
		}

		SettlementView town = towns.get(selection.town);
		return type.blueprint().with(Trait.of(Culture.byId(town.culture()))).bill(1, town.build().map(BuildView::focus).orElse(Specialization.NONE));
	}

	private Obstacle obstacle(WonderView wonder) {
		return selection.town < wonder.obstacles().size() ? Obstacle.values()[wonder.obstacles().get(selection.town)] : Obstacle.LEVEL;
	}

	private static void send(ProgressOrder.Kind kind, String target, int value) {
		ClientPlayNetworking.send(new ProgressOrder(kind, target, value));
	}

	// --- buttons --------------------------------------------------------------------------------

	private RoyalButton button(Consumer<RoyalButton> buttons, int left, int top, int wide, Component label, Runnable action) {
		RoyalButton button = new RoyalButton(left, top, wide, 15, label, action);
		buttons.accept(button);
		return button;
	}

	void init(Consumer<RoyalButton> buttons) {
		switch (selection.part) {
			case RESEARCH -> {
				TechnologyView technology = technology();
				TechnologyType type = technology == null ? null : technology(technology.id());

				if (type == null || hurdle(technology) == Research.Hurdle.KNOWN || hurdle(technology) == Research.Hurdle.CURRENT) {
					return;
				}

				Component label = technology.begun() ? Component.translatable("gui.kingdoms.progress.resume") : Component.translatable("gui.kingdoms.progress.begin", Math.round(type.stats().coins()));
				RoyalButton button = button(buttons, left(), bottom(), room(), label, () -> send(ProgressOrder.Kind.RESEARCH, technology.id(), 0));
				button.active = hurdle(technology) == Research.Hurdle.NONE;

				if (!button.active) {
					button.setTooltip(Tooltip.create(Component.translatable(hurdle(technology).translationKey())));
				}
			}
			case WONDERS -> {
				WonderView wonder = wonder();

				if (wonder == null || towns.isEmpty() || !wonder.town().isEmpty() || wonder.progress() >= 0) {
					return;
				}

				if (towns.size() > 1) {
					button(buttons, left(), bottom() - 17, 14, Component.literal("<"), () -> turn(-1));
					button(buttons, left() + room() - 14, bottom() - 17, 14, Component.literal(">"), () -> turn(1));
				}

				RoyalButton button = button(buttons, left(), bottom(), room(), Component.translatable("gui.kingdoms.progress.build"), () -> send(ProgressOrder.Kind.WONDER, wonder.id(), towns.get(selection.town).id()));
				Obstacle obstacle = obstacle(wonder);
				button.active = obstacle == Obstacle.NONE;

				if (!button.active) {
					button.setTooltip(Tooltip.create(Component.translatable(obstacle.translationKey())));
				}
			}
			case EVENTS -> {
				for (int i = first; i < Math.min(size(), first + CARDS); i++) {
					HappeningView happening = view.happenings().get(i);

					if (happening.coins() >= 0) {
						button(buttons, x + width - 69, y + TOP + (i - first) * CARD + 18, 64, Component.translatable("gui.kingdoms.progress.relieve"), () -> send(ProgressOrder.Kind.RELIEVE, "", happening.id())).active = happening
								.affordable();
					}
				}
			}
		}
	}

	private void turn(int step) {
		selection.town = Math.floorMod(selection.town + step, towns.size());
		refresh.run();
	}

	boolean click(double mouseX, double mouseY) {
		int row = first + (int) Math.floor((mouseY - y - TOP) / ROW);

		if (selection.part == Part.EVENTS || mouseX < x || mouseX >= x + SIDE || mouseY < y + TOP || row >= Math.min(size(), first + rows())) {
			return false;
		}

		if (selection.part == Part.RESEARCH) {
			selection.technology = view.technologies().get(row).id();
		} else {
			selection.wonder = view.wonders().get(row).id();
			selection.town = -1;
		}

		refresh.run();
		return true;
	}

	// --- drawing --------------------------------------------------------------------------------

	private void item(GuiGraphicsExtractor g, @Nullable Item item, int left, int top) {
		if (item != null) {
			g.item(new ItemStack(item), left, top);
		}
	}

	private void row(GuiGraphicsExtractor g, int top, boolean chosen, @Nullable Item icon, Component name, Component detail, int color) {
		Style.sprite(g, chosen ? "card_selected" : "card", x, top, SIDE, ROW - 1);
		item(g, icon, x + 3, top + 1);
		Style.fitted(g, font, name, x + 22, top + 1, SIDE - 26, Style.INK);
		Style.fitted(g, font, detail, x + 22, top + 10, SIDE - 26, color);
	}

	/** Writes as many lines as there is room for and returns where the next one goes. */
	private int paragraph(GuiGraphicsExtractor g, Component text, int top, int limit, int color) {
		int line = top;

		for (FormattedCharSequence part : font.split(text, room())) {
			if (line + 9 > limit) {
				return line;
			}

			g.text(font, part, left(), line, color, false);
			line += 9;
		}

		return line;
	}

	private static Component joined(List<Component> parts) {
		MutableComponent all = Component.empty();
		parts.forEach(part -> all.append(all.getSiblings().isEmpty() ? "" : ", ").append(part));
		return all;
	}

	void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int height = selection.part == Part.EVENTS ? CARD : ROW;

		for (int i = first; i < Math.min(size(), first + rows()); i++) {
			int top = y + TOP + (i - first) * height;

			switch (selection.part) {
				case RESEARCH -> technology(g, view.technologies().get(i), top);
				case WONDERS -> wonder(g, view.wonders().get(i), top);
				case EVENTS -> happening(g, view.happenings().get(i), top, mouseX, mouseY);
			}
		}

		if (size() > rows()) {
			int wide = selection.part == Part.EVENTS ? width : SIDE;
			int track = rows() * height - 1;
			int length = track * rows() / size();
			int offset = (track - length) * first / (size() - rows());
			g.fill(x + wide + 2, y + TOP, x + wide + 4, y + TOP + track, 0x40000000);
			g.fill(x + wide + 2, y + TOP + offset, x + wide + 4, y + TOP + offset + length, Style.INK_SOFT);
		}

		switch (selection.part) {
			case RESEARCH -> research(g);
			case WONDERS -> wonders(g, mouseX, mouseY);
			case EVENTS -> {
				if (view.happenings().isEmpty()) {
					g.textWithWordWrap(font, Component.translatable("gui.kingdoms.progress.quiet"), x, y + TOP + 4, width, Style.INK_SOFT, false);
				}
			}
		}
	}

	private void technology(GuiGraphicsExtractor g, TechnologyView technology, int top) {
		TechnologyType type = technology(technology.id());
		Research.Hurdle hurdle = hurdle(technology);
		Component state = hurdle == Research.Hurdle.CURRENT || technology.begun() && hurdle != Research.Hurdle.KNOWN ? Component.translatable("gui.kingdoms.progress.state", percent(technology))
				: Component.translatable(hurdle == Research.Hurdle.KNOWN ? "gui.kingdoms.progress.known" : hurdle == Research.Hurdle.REQUIRES ? "gui.kingdoms.progress.far" : "gui.kingdoms.progress.open");
		row(g, top, technology.id().equals(selection.technology), type == null ? null : type.icon(), TechnologyType.name(technology.id()), state,
				hurdle == Research.Hurdle.KNOWN || hurdle == Research.Hurdle.CURRENT ? Style.GOOD : hurdle == Research.Hurdle.REQUIRES ? Style.BAD : Style.INK_SOFT);
	}

	private static long percent(TechnologyView technology) {
		return Math.round(Math.min(1, technology.progress() / technology.cost()) * 100);
	}

	private void research(GuiGraphicsExtractor g) {
		Style.fitted(g, font, Component.translatable("gui.kingdoms.progress.insight", EffectLines.decimal(Math.round(view.insight() * 10) / 10.0)), x, bottom() + 4, SIDE, Style.INK);
		TechnologyView technology = technology();
		TechnologyType type = technology == null ? null : technology(technology.id());

		if (type == null) {
			return;
		}

		Technology stats = type.stats();
		Research.Hurdle hurdle = hurdle(technology);
		int top = y + TOP + 1;
		int limit = hurdle == Research.Hurdle.KNOWN ? bottom() + 15 : bottom() - 13;
		Style.fitted(g, font, Component.translatable("gui.kingdoms.progress.title", TechnologyType.name(technology.id()), Component.translatable(stats.branch().translationKey())), left(), top, room(), Style.INK);
		int line = paragraph(g, TechnologyType.description(technology.id()), top + 11, limit, Style.INK_SOFT) + 2;
		List<Component> effects = new ArrayList<>();
		EffectLines.add(effects, stats.effects());

		if (stats.siege() > 0) {
			effects.add(Component.translatable("gui.kingdoms.progress.siege", "+" + Math.round(stats.siege() * 100) + "%"));
		}

		for (Component effect : effects) {
			if (line + 9 <= limit) {
				Style.fitted(g, font, effect, left(), line, room(), Style.GOOD);
				line += 9;
			}
		}

		List<Component> unlocks = unlocks(technology.id());

		if (!unlocks.isEmpty()) {
			line = paragraph(g, Component.translatable("gui.kingdoms.progress.unlocks", joined(unlocks)), line, limit, Style.INK);
		}

		List<Component> missing = stats.requires().stream().filter(id -> view.technologies().stream().noneMatch(each -> each.id().equals(id) && hurdle(each) == Research.Hurdle.KNOWN)).map(TechnologyType::name).toList();

		if (hurdle != Research.Hurdle.KNOWN && !missing.isEmpty()) {
			paragraph(g, Component.translatable("gui.kingdoms.progress.requires", joined(missing)), line, limit, Style.BAD);
		}

		if (hurdle == Research.Hurdle.KNOWN) {
			return;
		}

		long days = (long) Math.ceil((technology.cost() - technology.progress()) / Math.max(0.1, view.insight()));
		Component time = Component.translatable(technology.teachers() > 0 ? "gui.kingdoms.progress.time.friends" : "gui.kingdoms.progress.time", days, technology.teachers());

		if (hurdle == Research.Hurdle.CURRENT) {
			Style.fitted(g, font, time, left(), bottom() - 8, room(), Style.INK_SOFT);
			Style.bar(g, left(), bottom() + 4, room(), technology.progress() / technology.cost(), Style.GOOD);
		} else {
			Style.fitted(g, font, time, left(), bottom() - 11, room(), Style.INK_SOFT);
		}
	}

	/** What can be built and trained by those who know it. */
	private List<Component> unlocks(String technology) {
		List<Component> names = new ArrayList<>();
		registries.lookupOrThrow(BuildingType.REGISTRY).entrySet().forEach(entry -> {
			if (entry.getValue().blueprint().technology().equals(technology)) {
				names.add(BuildingType.name(entry.getKey().identifier().toString()));
			}
		});
		registries.lookupOrThrow(UnitType.REGISTRY).entrySet().forEach(entry -> {
			if (entry.getValue().technology().equals(technology)) {
				names.add(UnitType.plural(entry.getKey().identifier().toString()));
			}
		});
		return names;
	}

	private void wonder(GuiGraphicsExtractor g, WonderView wonder, int top) {
		BuildingType type = building(wonder.id());
		boolean own = towns.stream().anyMatch(town -> town.name().equals(wonder.town()));
		Component state = !wonder.town().isEmpty() ? Component.translatable("gui.kingdoms.progress.wonder.stands", wonder.town())
				: wonder.progress() >= 0 ? Component.translatable("gui.kingdoms.progress.wonder.working", Math.round(wonder.progress() * 100))
				: wonder.rivals().isEmpty() ? Component.translatable("gui.kingdoms.progress.wonder.free") : Component.translatable("gui.kingdoms.progress.wonder.rival", wonder.rivals().getFirst());
		row(g, top, wonder.id().equals(selection.wonder), type == null ? null : type.icon(), BuildingType.name(wonder.id()), state,
				own || wonder.progress() >= 0 ? Style.GOOD : !wonder.town().isEmpty() || !wonder.rivals().isEmpty() ? Style.BAD : Style.INK_SOFT);
	}

	private void wonders(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		WonderView wonder = wonder();
		Blueprint.Stage bill = wonder == null ? null : bill(wonder);

		if (wonder == null || bill == null) {
			return;
		}

		boolean open = wonder.town().isEmpty() && wonder.progress() < 0;
		int top = y + TOP + 1;
		int limit = open ? bottom() - 41 : bottom() + 2;
		Style.fitted(g, font, BuildingType.name(wonder.id()), left(), top, room(), Style.INK);
		int line = paragraph(g, BuildingType.description(wonder.id()), top + 11, limit, Style.INK_SOFT) + 2;
		List<Component> effects = new ArrayList<>();
		EffectLines.add(effects, bill.effects());

		for (Component effect : effects) {
			if (line + 9 <= limit) {
				Style.fitted(g, font, effect, left(), line, room(), Style.GOOD);
				line += 9;
			}
		}

		if (mouseX >= left() && mouseX < left() + room() && mouseY >= top && mouseY < limit) {
			List<Component> all = new ArrayList<>(List.of(Component.translatable("gui.kingdoms.progress.wonder.effects")));
			all.addAll(effects);
			g.setComponentTooltipForNextFrame(font, all, mouseX, mouseY);
		}

		if (!wonder.town().isEmpty()) {
			Style.fitted(g, font, Component.translatable("gui.kingdoms.progress.wonder.home", wonder.town(), wonder.realm()), left(), bottom() + 5, room(), Style.INK);
			return;
		}

		if (wonder.progress() >= 0) {
			Style.bar(g, left(), bottom() + 4, room(), wonder.progress(), Style.GOOD);
			return;
		}

		SettlementView town = towns.get(selection.town);
		cost(g, bill, town, bottom() - 38);
		Obstacle obstacle = obstacle(wonder);

		if (obstacle != Obstacle.NONE) {
			BuildingType type = building(wonder.id());
			Component reason = obstacle == Obstacle.TECHNOLOGY && type != null ? Component.translatable("gui.kingdoms.progress.requires", TechnologyType.name(type.blueprint().technology())) : Component.translatable(obstacle.translationKey());
			Style.fitted(g, font, reason, left(), bottom() - 27, room(), Style.BAD);
		}

		Component name = Component.translatable("gui.kingdoms.progress.wonder.where", town.name());
		Style.fitted(g, font, name, left() + Math.max(17, (room() - font.width(name)) / 2), bottom() - 13, room() - 34, Style.INK);
	}

	private void cost(GuiGraphicsExtractor g, Blueprint.Stage bill, SettlementView town, int top) {
		int at = amount(g, "coin", bill.coins(), left(), top, treasury >= bill.coins());

		for (Resource resource : Resource.values()) {
			double needed = bill.materials().getOrDefault(resource, 0.0);

			if (needed > 0) {
				at = amount(g, resource.id(), needed, at, top, town.stock().get(resource.ordinal()) >= needed);
			}
		}
	}

	private int amount(GuiGraphicsExtractor g, String icon, double value, int at, int top, boolean enough) {
		String text = Long.toString(Math.round(value));
		Style.icon(g, icon, at, top - 1);
		g.text(font, text, at + 9, top, enough ? Style.INK_SOFT : Style.BAD, false);
		return at + 14 + font.width(text);
	}

	private void happening(GuiGraphicsExtractor g, HappeningView happening, int top, int mouseX, int mouseY) {
		EventType type = event(happening.event());
		Event stats = type == null ? null : type.stats();
		boolean good = stats != null && stats.good();
		Style.sprite(g, "card", x, top, width, CARD - 2);
		item(g, type == null ? null : type.icon(), x + 4, top + 3);
		Component days = Component.translatable("gui.kingdoms.progress.days", happening.days());
		Style.right(g, font, days, x + width - 6, top + 4, Style.INK_SOFT);
		Style.fitted(g, font, Component.translatable("gui.kingdoms.progress.event", EventType.name(happening.event()), happening.town()), x + 25, top + 4, width - 36 - font.width(days), good ? Style.GOOD : Style.BAD);
		int wide = width - 30 - (happening.coins() >= 0 ? 70 : 0);

		if (happening.size() > 0) {
			Style.fitted(g, font, Component.translatable("gui.kingdoms.progress.robbers", happening.size()), x + 25, top + 14, wide, Style.INK_SOFT);
		} else {
			Style.fitted(g, font, EventType.description(happening.event()), x + 25, top + 14, wide, Style.INK_SOFT);
		}

		if (happening.coins() >= 0) {
			int at = x + 25;

			if (happening.coins() > 0) {
				at = amount(g, "coin", happening.coins(), at, top + 25, treasury >= happening.coins());
			}

			for (Resource resource : Resource.values()) {
				double needed = happening.materials().get(resource.ordinal());

				if (needed > 0) {
					at = amount(g, resource.id(), needed, at, top + 25, towns.stream().anyMatch(town -> town.name().equals(happening.town()) && town.stock().get(resource.ordinal()) >= needed));
				}
			}
		}

		if (stats != null && mouseX >= x && mouseX < x + width - 72 && mouseY >= top && mouseY < top + CARD - 2) {
			List<Component> lines = new ArrayList<>(List.of(EventType.name(happening.event()), EventType.description(happening.event())));
			Effects effects = stats.effects().scaled(happening.severity());
			EffectLines.add(lines, effects);

			if (happening.severity() < 0.99) {
				lines.add(Component.translatable("gui.kingdoms.progress.prepared", Math.round((1 - happening.severity()) * 100)));
			}

			g.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
		}
	}
}
