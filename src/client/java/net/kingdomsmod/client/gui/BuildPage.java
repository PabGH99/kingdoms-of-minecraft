package net.kingdomsmod.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.build.Blueprint;
import net.kingdomsmod.build.Obstacle;
import net.kingdomsmod.build.Plot;
import net.kingdomsmod.build.Works;
import net.kingdomsmod.net.Payloads.BuildOrder;
import net.kingdomsmod.net.Views.BuildView;
import net.kingdomsmod.net.Views.BuildingView;
import net.kingdomsmod.net.Views.OfferView;
import net.kingdomsmod.net.Views.ProjectView;
import net.kingdomsmod.net.Views.ProposalView;
import net.kingdomsmod.net.Views.SettlementView;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Trait;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.Specialization;
import net.kingdomsmod.work.BuildingType;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The "Building" page of the register: proposals to answer, sites, standing buildings and the town's specialization. */
final class BuildPage {
	private static final int ROW = 28;
	private static final int ROWS = 4;
	private static final int LIST_TOP = 27;
	private static final int BUTTON = 54;

	enum Part {
		SITES,
		BUILDINGS,
		OFFERS,
		PATHS;

		Component label() {
			return Component.translatable("gui.kingdoms.build.part." + name().toLowerCase(Locale.ROOT));
		}
	}

	private final SettlementView settlement;
	private final BuildView build;
	private final Part part;
	private final Registry<BuildingType> types;
	private final Font font;
	private final int x;
	private final int y;
	private final int width;
	private final int first;

	/** @param scroll first row shown, cut to what there is */
	BuildPage(SettlementView settlement, BuildView build, Part part, RegistryAccess registries, Font font, int x, int y, int width, int scroll) {
		this.settlement = settlement;
		this.build = build;
		this.part = part;
		this.types = registries.lookupOrThrow(BuildingType.REGISTRY);
		this.font = font;
		this.x = x;
		this.y = y;
		this.width = width;
		this.first = Math.min(scroll, Math.max(0, size() - rows()));
	}

	int first() {
		return first;
	}

	private int rows() {
		return part == Part.PATHS ? 5 : ROWS;
	}

	private int rowHeight() {
		return part == Part.PATHS ? 22 : ROW;
	}

	private int size() {
		return switch (part) {
			case SITES -> build.proposals().size() + build.projects().size();
			case BUILDINGS -> build.buildings().size();
			case OFFERS -> build.offers().size();
			case PATHS -> Specialization.values().length;
		};
	}

	private void send(BuildOrder.Kind kind, String target, int value) {
		ClientPlayNetworking.send(new BuildOrder(settlement.id(), kind, target, value));
	}

	private @Nullable BuildingType type(String id) {
		Identifier key = Identifier.tryParse(id);
		return key == null ? null : types.getValue(key);
	}

	private Blueprint.@Nullable Stage bill(String id, int level) {
		BuildingType type = type(id);
		return type == null || level > type.blueprint().topLevel() ? null : type.blueprint().with(Trait.of(Culture.byId(settlement.culture()))).bill(level, build.focus());
	}

	private static Component leveled(String type, int level) {
		return level > 1 ? Component.translatable("gui.kingdoms.build.leveled", BuildingType.name(type), level) : BuildingType.name(type);
	}

	// --- buttons --------------------------------------------------------------------------------

	void init(WorkPage.Buttons buttons) {
		int right = x + width - 5;
		List<ProposalView> possible = build.proposals().stream().filter(proposal -> proposal.obstacle() == Obstacle.NONE.ordinal()).toList();

		// One by one: the server stops by itself when the goods run out.
		if (part == Part.SITES && possible.size() > 1) {
			explain(buttons.add(right - 2 * BUTTON - 2, y + LIST_TOP - 13, 2 * BUTTON + 2, 12, Component.translatable("gui.kingdoms.build.approve_all"),
					() -> possible.forEach(proposal -> send(BuildOrder.Kind.APPROVE, "", proposal.id()))), "gui.kingdoms.build.approve_all.hint");
		}

		for (int i = first; i < Math.min(size(), first + rows()); i++) {
			int top = y + LIST_TOP + (i - first) * rowHeight() + (rowHeight() - 2 - 15) / 2;

			switch (part) {
				case SITES -> {
					if (i < build.proposals().size()) {
						ProposalView proposal = build.proposals().get(i);
						allow(buttons.add(right - 2 * BUTTON - 2, top, BUTTON, 15, Component.translatable("gui.kingdoms.build.approve"), () -> send(BuildOrder.Kind.APPROVE, "", proposal.id())),
								proposal.obstacle(), "gui.kingdoms.build.approve.hint");
						explain(buttons.add(right - BUTTON, top, BUTTON, 15, Component.translatable("gui.kingdoms.build.refuse"), () -> send(BuildOrder.Kind.REFUSE, "", proposal.id())),
								"gui.kingdoms.build.refuse.hint");
					} else {
						ProjectView project = build.projects().get(i - build.proposals().size());
						explain(buttons.add(right - BUTTON, top, BUTTON, 15, Component.translatable("gui.kingdoms.build.cancel"), () -> send(BuildOrder.Kind.CANCEL, "", project.id())),
								"gui.kingdoms.build.cancel.hint");
					}
				}
				case BUILDINGS -> {
					BuildingView building = build.buildings().get(i);
					allow(buttons.add(right - BUTTON, top, BUTTON, 15, Component.translatable("gui.kingdoms.build.improve"), () -> send(BuildOrder.Kind.IMPROVE, "", building.id())),
							building.obstacle(), "gui.kingdoms.build.approve.hint");
				}
				case OFFERS -> {
					OfferView offer = build.offers().get(i);
					allow(buttons.add(right - BUTTON, top, BUTTON, 15, Component.translatable("gui.kingdoms.build.order"), () -> send(BuildOrder.Kind.BUILD, offer.type(), 0)),
							offer.obstacle(), "gui.kingdoms.build.approve.hint");
				}
				case PATHS -> {
					Specialization path = Specialization.values()[i];
					boolean current = path == build.focus() && build.shiftDays() == 0;
					RoyalButton button = buttons.add(right - BUTTON, top, BUTTON, 15, Component.translatable(current ? "gui.kingdoms.build.current" : "gui.kingdoms.build.adopt"),
							() -> send(BuildOrder.Kind.SPECIALIZE, path.id(), 0));
					Obstacle obstacle = Obstacle.values()[build.paths().get(i)];
					button.active = !current && obstacle == Obstacle.NONE;

					if (!current && obstacle != Obstacle.NONE) {
						explain(button, obstacle.translationKey());
					}
				}
			}
		}
	}

	private static void explain(RoyalButton button, String key) {
		button.setTooltip(Tooltip.create(Component.translatable(key)));
	}

	private static void allow(RoyalButton button, int obstacle, String hint) {
		Obstacle reason = Obstacle.values()[obstacle];
		button.active = reason == Obstacle.NONE;
		explain(button, reason == Obstacle.NONE ? hint : reason.translationKey());
	}

	// --- drawing --------------------------------------------------------------------------------

	void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Style.fitted(g, font, status(), x, y + LIST_TOP - 10, part == Part.SITES && build.proposals().size() > 1 ? width - 2 * BUTTON - 12 : width, build.shiftDays() > 0 && part == Part.PATHS ? Style.BAD : Style.INK_SOFT);

		if (size() == 0) {
			g.textWithWordWrap(font, Component.translatable(part == Part.SITES ? "gui.kingdoms.build.empty.sites" : "gui.kingdoms.build.empty.buildings"), x, y + LIST_TOP + 12, width, Style.INK_SOFT,
					false);
			return;
		}

		for (int i = first; i < Math.min(size(), first + rows()); i++) {
			int top = y + LIST_TOP + (i - first) * rowHeight();
			Style.sprite(g, part == Part.PATHS && Specialization.values()[i] == build.focus() && build.shiftDays() == 0 ? "card_selected" : "card", x, top, width, rowHeight() - 2);
			List<Component> details = row(g, i, top);
			int buttons = part == Part.SITES && i < build.proposals().size() ? 2 * BUTTON + 8 : BUTTON + 6;

			if (mouseX >= x && mouseX < x + width - buttons && mouseY >= top && mouseY < top + rowHeight() - 2) {
				g.setComponentTooltipForNextFrame(font, details, mouseX, mouseY);
			}
		}

		if (size() > rows()) {
			int track = rows() * rowHeight() - 2;
			int length = track * rows() / size();
			int offset = (track - length) * first / (size() - rows());
			g.fill(x + width + 2, y + LIST_TOP, x + width + 4, y + LIST_TOP + track, 0x40000000);
			g.fill(x + width + 2, y + LIST_TOP + offset, x + width + 4, y + LIST_TOP + offset + length, Style.INK_SOFT);
		}
	}

	private Component status() {
		return switch (part) {
			case SITES -> Component.translatable("gui.kingdoms.build.status", settlement.name(), build.builders(), build.projects().size(), build.proposals().size());
			case BUILDINGS -> Component.translatable("gui.kingdoms.build.status.buildings", settlement.name(), build.buildings().size(), decimal(build.upkeep()));
			case OFFERS -> Component.translatable("gui.kingdoms.build.status.offers", settlement.name());
			case PATHS -> build.shiftDays() > 0
					? Component.translatable("gui.kingdoms.build.status.shift", settlement.name(), Component.translatable(build.shift().translationKey()), build.shiftDays(), build.devoted(),
							Works.devotedNeeded(build.shift(), settlement.level()))
					: Component.translatable("gui.kingdoms.build.status.focus", settlement.name(), Component.translatable(build.focus().translationKey()));
		};
	}

	/** Draws a row and returns what there is to say about it. */
	private List<Component> row(GuiGraphicsExtractor g, int i, int top) {
		return switch (part) {
			case SITES -> i < build.proposals().size() ? proposal(g, build.proposals().get(i), top) : project(g, build.projects().get(i - build.proposals().size()), top);
			case BUILDINGS -> building(g, build.buildings().get(i), top);
			case OFFERS -> offer(g, build.offers().get(i), top);
			case PATHS -> path(g, Specialization.values()[i], top);
		};
	}

	private void icon(GuiGraphicsExtractor g, String id, int top) {
		BuildingType type = type(id);

		if (type != null) {
			g.item(new ItemStack(type.icon()), x + 4, top + 5);
		}
	}

	private void title(GuiGraphicsExtractor g, Component name, Component note, int top, int room, int noteColor) {
		Style.fitted(g, font, name, x + 25, top + 4, room, Style.INK);
		int used = Math.min(room, font.width(name)) + 6;

		if (room - used > 20) {
			Style.fitted(g, font, note, x + 25 + used, top + 4, room - used, noteColor);
		}
	}

	private List<Component> proposal(GuiGraphicsExtractor g, ProposalView proposal, int top) {
		icon(g, proposal.type(), top);
		title(g, leveled(proposal.type(), proposal.level()), Component.translatable("gui.kingdoms.build.reason." + proposal.reason()), top, width - 2 * BUTTON - 36, Style.INK_SOFT);
		cost(g, bill(proposal.type(), proposal.level()), top + 15);
		return details(proposal.type(), proposal.level(), Optional.empty(), false);
	}

	private List<Component> project(GuiGraphicsExtractor g, ProjectView project, int top) {
		icon(g, project.type(), top);
		boolean short_ = project.missing().stream().anyMatch(amount -> amount >= 0.05);
		MutableComponent lacking = Component.empty();

		for (Resource resource : Resource.values()) {
			double amount = project.missing().get(resource.ordinal());

			if (amount >= 0.05) {
				lacking.append(lacking.getSiblings().isEmpty() ? "" : ", ").append(Component.translatable(resource.translationKey())).append(" " + (long) Math.ceil(amount));
			}
		}

		Component state = project.queued() ? Component.translatable("gui.kingdoms.build.state.queued")
				: build.builders() == 0 ? Component.translatable("gui.kingdoms.build.state.nobody")
				: short_ ? Component.translatable("gui.kingdoms.build.state.missing", lacking) : Component.translatable("gui.kingdoms.build.state.working");
		int room = width - BUTTON - 36;
		title(g, leveled(project.type(), project.level()), state, top, room, project.stuck() || build.builders() == 0 ? Style.BAD : Style.INK_SOFT);
		Style.bar(g, x + 25, top + 15, room - 34, project.progress(), project.stuck() ? Style.FAIR : Style.GOOD);
		g.text(font, Math.round(project.progress() * 100) + "%", x + 25 + room - 30, top + 15, Style.INK, false);
		return details(project.type(), project.level(), project.plot(), true);
	}

	private List<Component> building(GuiGraphicsExtractor g, BuildingView building, int top) {
		icon(g, building.type(), top);
		Style.fitted(g, font, Component.translatable("gui.kingdoms.build.leveled", BuildingType.name(building.type()), building.level()), x + 25, top + 4, width - BUTTON - 36, Style.INK);
		Blueprint.Stage next = bill(building.type(), building.level() + 1);

		if (next == null) {
			Style.fitted(g, font, Component.translatable(Obstacle.TOP.translationKey()), x + 25, top + 15, width - BUTTON - 36, Style.INK_SOFT);
		} else {
			cost(g, next, top + 15);
		}

		return details(building.type(), building.level(), building.plot(), true);
	}

	private List<Component> offer(GuiGraphicsExtractor g, OfferView offer, int top) {
		icon(g, offer.type(), top);
		BuildingType type = type(offer.type());
		int limit = type == null ? 0 : type.blueprint().limitAt(settlement.level());
		title(g, BuildingType.name(offer.type()), Component.translatable("gui.kingdoms.build.count", offer.count(), limit), top, width - BUTTON - 36, Style.INK_SOFT);
		cost(g, bill(offer.type(), 1), top + 15);
		return details(offer.type(), 1, Optional.empty(), false);
	}

	private List<Component> path(GuiGraphicsExtractor g, Specialization path, int top) {
		Component name = Component.translatable(path.translationKey());
		Component description = Component.translatable(path.translationKey() + ".description");
		g.text(font, name, x + 6, top + 6, Style.INK, false);
		Style.fitted(g, font, description, x + 80, top + 6, width - 80 - BUTTON - 10, Style.INK_SOFT);
		List<Component> lines = new ArrayList<>(List.of(name, description));

		if (path != Specialization.NONE) {
			int level = settlement.level();
			lines.add(Component.translatable("gui.kingdoms.build.focus.bonus"));
			lines.add(CommonComponents.EMPTY);
			lines.add(Component.translatable("gui.kingdoms.build.cost.coins", Math.round(Works.shiftCoins(path, level))));
			materials(lines, Works.shiftMaterials(path, level));
			lines.add(Component.translatable("gui.kingdoms.build.cost.days", Works.shiftDays(path, level), Works.devotedNeeded(path, level)));
			MutableComponent names = Component.empty();
			types.entrySet().stream().filter(entry -> entry.getValue().blueprint().suits().contains(path)).sorted(Comparator.comparingInt(entry -> entry.getValue().sort()))
					.forEach(entry -> names.append(names.getSiblings().isEmpty() ? "" : ", ").append(BuildingType.name(entry.getKey().identifier().toString())));
			lines.add(Component.translatable("gui.kingdoms.build.cost.structure", names));
		}

		Obstacle obstacle = Obstacle.values()[build.paths().get(path.ordinal())];

		if (obstacle != Obstacle.NONE && path != build.focus()) {
			lines.add(Component.translatable(obstacle.translationKey()));
		}

		return lines;
	}

	/** The price on one line: emeralds, then each material, in red if the warehouse is short of it. */
	private void cost(GuiGraphicsExtractor g, Blueprint.@Nullable Stage bill, int top) {
		if (bill == null) {
			return;
		}

		int at = amount(g, "coin", Long.toString(Math.round(bill.coins())), x + 25, top, Style.INK_SOFT);

		for (Resource resource : Resource.values()) {
			double needed = bill.materials().getOrDefault(resource, 0.0);

			if (needed > 0) {
				at = amount(g, resource.id(), Long.toString(Math.round(needed)), at, top, settlement.stock().get(resource.ordinal()) < needed ? Style.BAD : Style.INK_SOFT);
			}
		}

		amount(g, "hammer", decimal(bill.labour()), at, top, Style.INK_SOFT);
	}

	private int amount(GuiGraphicsExtractor g, String icon, String text, int at, int top, int color) {
		Style.icon(g, icon, at, top - 1);
		g.text(font, text, at + 10, top, color, false);
		return at + 18 + font.width(text);
	}

	private static String decimal(double value) {
		return value == Math.rint(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%.1f", value);
	}


	private static void materials(List<Component> lines, Map<Resource, Double> materials) {
		for (Resource resource : Resource.values()) {
			if (materials.getOrDefault(resource, 0.0) > 0) {
				lines.add(Component.translatable(resource.translationKey()).append(": " + Math.round(materials.get(resource))));
			}
		}
	}

	private List<Component> details(String id, int level, Optional<Plot> plot, boolean authorised) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.translatable("gui.kingdoms.build.leveled", BuildingType.name(id), level));
		lines.add(BuildingType.description(id));
		Blueprint.Stage stage = bill(id, level);

		if (stage != null) {
			EffectLines.add(lines, stage.effects());

			if (stage.upkeep() > 0) {
				lines.add(Component.translatable("gui.kingdoms.build.cost.upkeep", decimal(stage.upkeep())));
			}

			if (!authorised) {
				lines.add(CommonComponents.EMPTY);
				lines.add(Component.translatable("gui.kingdoms.build.cost.coins", Math.round(stage.coins())));
				materials(lines, stage.materials());
				lines.add(Component.translatable("gui.kingdoms.build.cost.labour", decimal(stage.labour()), stage.hands()));
			}
		}

		if (authorised) {
			lines.add(plot.<Component>map(place -> Component.translatable("gui.kingdoms.build.position", place.x(), place.z()))
					.orElseGet(() -> Component.translatable("gui.kingdoms.build.position.none", settlement.name())));
		}

		return lines;
	}
}
