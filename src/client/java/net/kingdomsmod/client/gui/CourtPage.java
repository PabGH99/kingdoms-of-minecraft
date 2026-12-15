package net.kingdomsmod.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.court.Court;
import net.kingdomsmod.court.Faith;
import net.kingdomsmod.court.Mission;
import net.kingdomsmod.net.CourtView;
import net.kingdomsmod.net.CourtView.Figures;
import net.kingdomsmod.net.CourtView.Motive;
import net.kingdomsmod.net.CourtView.Parish;
import net.kingdomsmod.net.CourtView.Peer;
import net.kingdomsmod.net.CourtView.Person;
import net.kingdomsmod.net.CourtView.Prisoner;
import net.kingdomsmod.net.CourtView.Proposal;
import net.kingdomsmod.net.CourtView.Rival;
import net.kingdomsmod.net.CourtView.Single;
import net.kingdomsmod.net.Payloads.CourtOrder;
import net.kingdomsmod.net.Views.RealmSummary;
import net.kingdomsmod.rule.Resource;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** The ruler's house, his nobles, his spies, his prisoners and what his people believe in. */
final class CourtPage {
	enum Part {
		FAMILY,
		NOBLES,
		SPIES,
		PRISONERS,
		FAITH;

		Component label() {
			return Component.translatable("gui.kingdoms.court." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** What the player is looking at and about to decide. */
	static final class Selection {
		Part part = Part.FAMILY;
		/** Person, realm or prisoner, depending on the part. 0 stands for the ruler himself. */
		int chosen;
		boolean proposal;
		/** Place of the bride or the groom in the list of everybody who could be asked. */
		int match;
		double coins;
		/** Something that cannot be taken back waits for a second click. */
		boolean sure;

		void choose(int id, boolean isProposal) {
			chosen = id;
			proposal = isProposal;
			match = 0;
			coins = 0;
			sure = false;
		}
	}

	/** Somebody who could be married. @param realm the player's own for a noble */
	private record Hand(int realm, int person, String name, int score, double income) {
	}

	private static final int SIDE = 140;
	private static final int TOP = 18;
	private static final int ROW = 20;
	private static final int ROWS = 6;

	private final CourtView view;
	private final int me;
	private final List<RealmSummary> world;
	private final double treasury;
	private final Selection selection;
	private final Font font;
	private final int x;
	private final int y;
	private final int width;
	private final int first;
	private final Runnable refresh;

	CourtPage(CourtView view, int me, List<RealmSummary> world, double treasury, Selection selection, Font font, int x, int y, int width, int scroll, Runnable refresh) {
		this.view = view;
		this.me = me;
		this.world = world;
		this.treasury = treasury;
		this.selection = selection;
		this.font = font;
		this.x = x;
		this.y = y;
		this.width = width;
		this.refresh = refresh;
		this.first = Math.clamp(scroll, 0, Math.max(0, size() - ROWS));

		// People die, and prisoners go home: then look at somebody else.
		if (selection.part == Part.NOBLES && noble() == null && !view.nobles().isEmpty()) {
			selection.choose(view.nobles().getFirst().id(), false);
		} else if (selection.part == Part.SPIES && rival() == null && !view.rivals().isEmpty()) {
			selection.choose(view.rivals().getFirst().id(), false);
		} else if (selection.part == Part.PRISONERS && prisoner() == null && !view.prisoners().isEmpty()) {
			selection.choose(view.prisoners().getFirst().id(), false);
			selection.coins = price(view.prisoners().getFirst());
		} else if (selection.part == Part.FAMILY && selection.proposal && proposal() == null || selection.part == Part.FAMILY && !selection.proposal && selection.chosen != 0 && person() == null) {
			selection.choose(0, false);
		}
	}

	/** What is asked for somebody, or what would be a good start. */
	private static double price(Prisoner prisoner) {
		return prisoner.asked() > 0 ? prisoner.asked() : prisoner.fair();
	}

	int first() {
		return first;
	}

	static int waiting(CourtView view, Part part) {
		return part == Part.FAMILY ? (int) view.proposals().stream().filter(Proposal::incoming).count() : part == Part.NOBLES ? view.plot().isPresent() ? 1 : 0
				: part == Part.PRISONERS ? (int) view.prisoners().stream().filter(prisoner -> !prisoner.held() && prisoner.asked() > 0).count() : 0;
	}

	// --- finding things -------------------------------------------------------------------------

	private int left() {
		return x + SIDE + 8;
	}

	private int room() {
		return width - SIDE - 8;
	}

	private int size() {
		return switch (selection.part) {
			case FAMILY -> view.proposals().size() + 1 + view.family().size();
			case NOBLES -> view.nobles().size();
			case SPIES -> view.rivals().size();
			case PRISONERS -> view.prisoners().size();
			case FAITH -> view.parishes().size();
		};
	}

	private @Nullable Person person() {
		return view.family().stream().filter(each -> each.id() == selection.chosen).findFirst().orElse(null);
	}

	private @Nullable Proposal proposal() {
		return view.proposals().stream().filter(each -> each.id() == selection.chosen).findFirst().orElse(null);
	}

	private @Nullable Peer noble() {
		return view.nobles().stream().filter(each -> each.id() == selection.chosen).findFirst().orElse(null);
	}

	private @Nullable Rival rival() {
		return view.rivals().stream().filter(each -> each.id() == selection.chosen).findFirst().orElse(null);
	}

	private @Nullable Prisoner prisoner() {
		return view.prisoners().stream().filter(each -> each.id() == selection.chosen).findFirst().orElse(null);
	}

	private String realm(int id) {
		return world.stream().filter(each -> each.id() == id).findFirst().map(RealmSummary::name).orElse("?");
	}

	private String ruler() {
		return world.stream().filter(each -> each.id() == me).findFirst().map(RealmSummary::ruler).orElse("?");
	}

	/** Whether the one chosen in the family can marry at all. */
	private boolean isFree() {
		Person person = person();
		return selection.chosen == 0 ? view.spouse().isEmpty() : person != null && person.free();
	}

	/** Everybody who could be asked for the one chosen, the most willing first. */
	private List<Hand> hands() {
		List<Hand> hands = new ArrayList<>();

		if (!isFree()) {
			return hands;
		}

		// Their opinions come in the same order as those who are free on this side.
		int place = 0;

		if (selection.chosen != 0) {
			place = view.spouse().isEmpty() ? 1 : 0;

			for (Person each : view.family()) {
				if (each.id() == selection.chosen) {
					break;
				}

				place += each.free() ? 1 : 0;
			}
		}

		for (Rival rival : view.rivals()) {
			for (Single single : rival.singles()) {
				hands.add(new Hand(rival.id(), single.id(), single.name(), place < single.scores().size() ? single.scores().get(place) : -99, rival.income()));
			}
		}

		hands.sort(java.util.Comparator.comparingInt((Hand hand) -> -hand.score));
		view.nobles().stream().filter(Peer::free).forEach(noble -> hands.add(new Hand(me, noble.id(), noble.name(), noble.loyalty() - 12, 1)));
		return hands;
	}

	private @Nullable Hand hand() {
		List<Hand> hands = hands();
		return hands.isEmpty() ? null : hands.get(Math.floorMod(selection.match, hands.size()));
	}

	/** How a proposal would be taken with the dowry on the table. */
	private double feeling(Hand hand) {
		return hand.realm == me ? hand.score : hand.score + Math.min(18, selection.coins / hand.income * 2.5);
	}

	private static void send(CourtOrder.Kind kind, int target, int person, int value, double coins) {
		ClientPlayNetworking.send(new CourtOrder(kind, target, person, value, coins));
	}

	private static void send(CourtOrder.Kind kind, int target) {
		send(kind, target, 0, 0, 0);
	}

	// --- buttons --------------------------------------------------------------------------------

	private RoyalButton button(Consumer<RoyalButton> buttons, int left, int top, int wide, Component label, Runnable action) {
		RoyalButton button = new RoyalButton(left, top, wide, 15, label, action);
		buttons.accept(button);
		return button;
	}

	/** Asks twice. */
	private RoyalButton grave(Consumer<RoyalButton> buttons, int left, int top, int wide, Component label, Runnable action) {
		return button(buttons, left, top, wide, selection.sure ? Component.translatable("gui.kingdoms.court.sure") : label, () -> {
			if (selection.sure) {
				selection.sure = false;
				action.run();
			} else {
				selection.sure = true;
				refresh.run();
			}
		});
	}

	private void purse(Consumer<RoyalButton> buttons, int left, int top, int step) {
		button(buttons, left, top, 16, Component.literal("-"), () -> {
			selection.coins = Math.max(0, selection.coins - step);
			refresh.run();
		}).active = selection.coins > 0;
		button(buttons, left + 62, top, 16, Component.literal("+"), () -> {
			selection.coins = Math.min(1000, selection.coins + step);
			refresh.run();
		});
	}

	void init(Consumer<RoyalButton> buttons) {
		int left = left();
		int half = room() / 2;
		int bottom = y + TOP + ROWS * ROW - 15;

		switch (selection.part) {
			case FAMILY -> {
				Proposal proposal = selection.proposal ? proposal() : null;

				if (proposal != null) {
					if (proposal.incoming()) {
						button(buttons, left, bottom, half - 2, Component.translatable("gui.kingdoms.court.accept"), () -> send(CourtOrder.Kind.ACCEPT, proposal.id()));
						button(buttons, left + half, bottom, half, Component.translatable("gui.kingdoms.court.refuse"), () -> send(CourtOrder.Kind.REFUSE, proposal.id()));
					}

					return;
				}

				Person person = person();

				if (person != null) {
					button(buttons, left, y + TOP + 36, room(), Component.translatable(view.named() == person.id() ? "gui.kingdoms.court.heir.undo" : "gui.kingdoms.court.heir.name"),
							() -> send(CourtOrder.Kind.HEIR, person.id())).active = person.adult() && !person.absent();
				}

				Hand hand = hand();

				if (hand != null) {
					button(buttons, left, bottom - 46, 14, Component.literal("<"), () -> turn(-1));
					button(buttons, left + room() - 14, bottom - 46, 14, Component.literal(">"), () -> turn(1));
					purse(buttons, left, bottom, 10);
					button(buttons, left + 84, bottom, room() - 84, Component.translatable("gui.kingdoms.court.propose"),
							() -> send(CourtOrder.Kind.MARRY, hand.realm, hand.person, selection.chosen, selection.coins)).active = treasury >= selection.coins;
				}
			}
			case NOBLES -> {
				if (view.plot().filter(plot -> !plot.name().isEmpty()).isPresent()) {
					button(buttons, left + room() - 62, y + TOP - 1, 62, Component.translatable("gui.kingdoms.court.arrest.plotter"), () -> send(CourtOrder.Kind.ARREST_PLOTTER, 0));
				}

				Peer noble = noble();

				if (noble == null) {
					return;
				}

				boolean here = !noble.absent();
				button(buttons, left, bottom - 17, half - 2, Component.translatable("gui.kingdoms.court.gift", 15), () -> send(CourtOrder.Kind.GIFT, noble.id(), 0, 0, 15)).active = here && treasury >= 15;
				button(buttons, left + half, bottom - 17, half, noble.title().isHighest() ? Component.translatable("gui.kingdoms.court.promote.highest")
						: Component.translatable("gui.kingdoms.court.promote", Component.translatable(noble.title().next().translationKey()), noble.title().next().cost()), () -> send(CourtOrder.Kind.PROMOTE, noble.id())).active =
								here && !noble.title().isHighest() && treasury >= noble.title().next().cost();
				button(buttons, left, bottom, half - 2, Component.translatable(view.named() == noble.id() ? "gui.kingdoms.court.heir.undo" : "gui.kingdoms.court.heir.name"),
						() -> send(CourtOrder.Kind.HEIR, noble.id())).active = here;
				grave(buttons, left + half, bottom, half, Component.translatable("gui.kingdoms.court.arrest"), () -> send(CourtOrder.Kind.ARREST, noble.id())).active = here;
			}
			case SPIES -> {
				for (int i = 0; i <= Court.MOST_WATCH; i++) {
					int level = i;
					buttons.accept(new RoyalButton(x + SIDE - 80 + i * 20, bottom, 19, 15, Component.literal(Integer.toString(i)), () -> view.watch() == level, () -> send(CourtOrder.Kind.WATCH, level)));
				}

				Rival rival = rival();

				if (rival == null) {
					return;
				}

				boolean held = view.prisoners().stream().anyMatch(prisoner -> !prisoner.held() && prisoner.realm() == rival.id());

				for (Mission mission : Mission.values()) {
					button(buttons, left, y + TOP + 35 + mission.ordinal() * 17, room(),
							Component.translatable("gui.kingdoms.court.mission", Component.translatable(mission.translationKey()), mission.cost(), rival.chances().get(mission.ordinal())),
							() -> send(CourtOrder.Kind.SPY, rival.id(), 0, mission.ordinal(), 0)).active = treasury >= mission.cost() && (mission != Mission.FREE || held);
				}
			}
			case PRISONERS -> {
				Prisoner prisoner = prisoner();

				if (prisoner == null) {
					return;
				}

				if (!prisoner.held()) {
					if (prisoner.asked() > 0) {
						button(buttons, left, bottom, room(), Component.translatable("gui.kingdoms.court.pay", prisoner.asked()), () -> send(CourtOrder.Kind.PAY, prisoner.id())).active = treasury >= prisoner.asked();
					}

					return;
				}

				if (!CourtView.isTraitor(prisoner)) {
					purse(buttons, left, bottom - 34, 10);
					button(buttons, left + 84, bottom - 34, room() - 84, Component.translatable("gui.kingdoms.court.ransom"), () -> send(CourtOrder.Kind.RANSOM, prisoner.id(), 0, 0, selection.coins)).active =
							selection.coins > 0;
				}

				button(buttons, left, bottom, half - 2, Component.translatable(CourtView.isTraitor(prisoner) ? "gui.kingdoms.court.pardon" : "gui.kingdoms.court.free"), () -> send(CourtOrder.Kind.FREE, prisoner.id()));
				grave(buttons, left + half, bottom, half, Component.translatable("gui.kingdoms.court.execute"), () -> send(CourtOrder.Kind.EXECUTE, prisoner.id()));
			}
			case FAITH -> {
				for (Faith faith : Faith.values()) {
					buttons.accept(new RoyalButton(left, y + TOP + 12 + faith.ordinal() * 15, room(), 14, Component.translatable(faith.translationKey()), () -> view.faith() == faith,
							() -> send(CourtOrder.Kind.FAITH, faith.ordinal())));
				}

				button(buttons, left, bottom, room(), Component.translatable(view.tolerant() ? "gui.kingdoms.court.faith.impose" : "gui.kingdoms.court.faith.allow"), () -> send(CourtOrder.Kind.TOLERANCE, 0));
			}
		}
	}

	private void turn(int step) {
		selection.match = Math.floorMod(selection.match + step, Math.max(1, hands().size()));
		selection.coins = 0;
		refresh.run();
	}

	boolean click(double mouseX, double mouseY) {
		int row = first + (int) Math.floor((mouseY - y - TOP) / ROW);

		if (mouseX < x || mouseX >= x + SIDE || mouseY < y + TOP || row >= Math.min(size(), first + rows())) {
			return false;
		}

		switch (selection.part) {
			case FAMILY -> {
				int person = row - view.proposals().size();
				selection.choose(person < 0 ? view.proposals().get(row).id() : person == 0 ? 0 : view.family().get(person - 1).id(), person < 0);
			}
			case NOBLES -> selection.choose(view.nobles().get(row).id(), false);
			case SPIES -> selection.choose(view.rivals().get(row).id(), false);
			case PRISONERS -> {
				Prisoner prisoner = view.prisoners().get(row);
				selection.choose(prisoner.id(), false);
				selection.coins = price(prisoner);
			}
			case FAITH -> {
				return false;
			}
		}

		refresh.run();
		return true;
	}

	/** Under the list of realms there has to be room for the guards. */
	private int rows() {
		return selection.part == Part.SPIES ? ROWS - 1 : ROWS;
	}

	// --- drawing --------------------------------------------------------------------------------

	private static Component nature(String id) {
		return Component.translatable("personality.kingdoms." + id);
	}

	/** One row of the list. */
	private void row(GuiGraphicsExtractor g, int top, boolean chosen, @Nullable String icon, Component name, Component detail, int color) {
		Style.sprite(g, chosen ? "card_selected" : "card", x, top, SIDE, ROW - 1);
		int indent = icon == null ? 5 : 15;

		if (icon != null) {
			Style.icon(g, icon, x + 5, top + 1);
		}

		Style.fitted(g, font, name, x + indent, top + 1, SIDE - indent - 4, Style.INK);
		Style.fitted(g, font, detail, x + 5, top + 10, SIDE - 10, color);
	}

	private void text(GuiGraphicsExtractor g, Component text, int top, int color) {
		Style.fitted(g, font, text, left(), top, room(), color);
	}

	private void paragraph(GuiGraphicsExtractor g, Component text, int top, int color) {
		g.textWithWordWrap(font, text, left(), top, room(), color, false);
	}

	private void amount(GuiGraphicsExtractor g, int top) {
		Component coins = Component.literal(Long.toString(Math.round(selection.coins)));
		g.text(font, coins, left() + 39 - font.width(coins) / 2, top + 4, Style.INK, false);
	}

	void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int last = Math.min(size(), first + rows());

		for (int i = first; i < last; i++) {
			int top = y + TOP + (i - first) * ROW;

			switch (selection.part) {
				case FAMILY -> relative(g, i, top);
				case NOBLES -> peer(g, view.nobles().get(i), top);
				case SPIES -> {
					Rival rival = view.rivals().get(i);
					row(g, top, rival.id() == selection.chosen, rival.related() ? "ring" : null, Component.literal(realm(rival.id())),
							rival.figures().isPresent() ? Component.translatable("gui.kingdoms.court.known") : Component.translatable(rival.faith().translationKey()), rival.figures().isPresent() ? Style.GOOD : Style.INK_SOFT);
				}
				case PRISONERS -> {
					Prisoner prisoner = view.prisoners().get(i);
					row(g, top, prisoner.id() == selection.chosen, "bars", Component.literal(prisoner.name()),
							CourtView.isTraitor(prisoner) ? Component.translatable("captive.kingdoms.traitor") : Component.translatable(prisoner.held() ? "gui.kingdoms.court.held" : "gui.kingdoms.court.lost", realm(prisoner.realm())),
							prisoner.held() ? Style.INK_SOFT : Style.BAD);
				}
				case FAITH -> {
					Parish parish = view.parishes().get(i);
					boolean same = parish.faith() == view.faith();
					row(g, top, false, null, Component.literal(parish.town()),
							parish.conversion() > 0.005 && !same ? Component.translatable("gui.kingdoms.court.converting", Component.translatable(parish.faith().translationKey()), Math.round(parish.conversion() * 100))
									: Component.translatable(parish.faith().translationKey()), same ? Style.GOOD : Style.FAIR);
				}
			}
		}

		switch (selection.part) {
			case FAMILY -> family(g);
			case NOBLES -> nobles(g, mouseX, mouseY);
			case SPIES -> spies(g, mouseX, mouseY);
			case PRISONERS -> prisoners(g);
			case FAITH -> {
				text(g, Component.translatable("gui.kingdoms.court.faith.yours"), y + TOP + 1, Style.INK);
				paragraph(g, Component.translatable(view.tolerant() ? "gui.kingdoms.court.faith.tolerant" : "gui.kingdoms.court.faith.strict"), y + TOP + 94, Style.INK_SOFT);
			}
		}
	}

	private void relative(GuiGraphicsExtractor g, int index, int top) {
		int person = index - view.proposals().size();

		if (person < 0) {
			Proposal proposal = view.proposals().get(index);
			row(g, top, selection.proposal && selection.chosen == proposal.id(), "ring", Component.literal(proposal.other()), Component.translatable(proposal.incoming() ? "gui.kingdoms.court.asks" : "gui.kingdoms.court.asked",
					realm(proposal.realm())), proposal.incoming() ? Style.GOOD : Style.INK_SOFT);
			return;
		}

		if (person == 0) {
			row(g, top, !selection.proposal && selection.chosen == 0, "crown", Component.literal(ruler()), Component.translatable("gui.kingdoms.court.you"), Style.INK_SOFT);
			return;
		}

		Person relative = view.family().get(person - 1);
		Component tie = Component.translatable(relative.absent() ? "gui.kingdoms.court.captive" : !relative.adult() ? "gui.kingdoms.court.minor" : relative.child() ? "gui.kingdoms.court.child" : "gui.kingdoms.court.relative",
				relative.age());
		row(g, top, !selection.proposal && relative.id() == selection.chosen, relative.id() == view.heir() ? "heir" : "people", Component.literal(relative.name()), tie, relative.absent() ? Style.BAD : Style.INK_SOFT);
	}

	private void family(GuiGraphicsExtractor g) {
		int top = y + TOP + 1;
		int bottom = y + TOP + ROWS * ROW - 15;

		if (selection.proposal) {
			Proposal proposal = proposal();

			if (proposal != null) {
				paragraph(g, Component.translatable(proposal.incoming() ? "gui.kingdoms.court.proposal.in" : "gui.kingdoms.court.proposal.out", proposal.other(), realm(proposal.realm()), proposal.own()), top, Style.INK);
				text(g, Component.translatable("gui.kingdoms.court.dowry", proposal.dowry()), top + 48, Style.INK);
				text(g, Component.translatable("gui.kingdoms.court.waits", proposal.days()), top + 60, Style.INK_SOFT);
			}

			return;
		}

		Person person = person();
		String spouse = person == null ? view.spouse() : person.spouse();

		if (person == null) {
			text(g, Component.literal(ruler()), top, Style.INK);
			String heir = view.family().stream().filter(each -> each.id() == view.heir()).findFirst().map(Person::name)
					.orElseGet(() -> view.nobles().stream().filter(each -> each.id() == view.heir()).findFirst().map(Peer::name).orElse(""));
			text(g, heir.isEmpty() ? Component.translatable("gui.kingdoms.court.heir.none") : Component.translatable("gui.kingdoms.court.heir", heir), top + 12, heir.isEmpty() ? Style.BAD : Style.INK_SOFT);

			if (view.family().isEmpty() && spouse.isEmpty()) {
				paragraph(g, Component.translatable("gui.kingdoms.court.alone"), top + 24, Style.INK_SOFT);
			}
		} else {
			text(g, Component.literal(person.name()), top, Style.INK);
			text(g, Component.translatable("gui.kingdoms.court.nature", nature(person.nature())), top + 12, Style.INK_SOFT);
		}

		if (!spouse.isEmpty()) {
			text(g, Component.translatable("gui.kingdoms.court.married", spouse), top + 24, Style.GOOD);
			return;
		}

		Hand hand = hand();

		if (hand == null) {
			text(g, Component.translatable(person != null && !person.adult() ? "gui.kingdoms.court.too_young" : "gui.kingdoms.court.nobody"), bottom - 42, Style.INK_SOFT);
			return;
		}

		double feeling = feeling(hand);
		Component name = Component.literal(hand.name);
		Style.fitted(g, font, name, left() + 18, bottom - 46, room() - 36, Style.INK);
		Style.fitted(g, font, hand.realm == me ? Component.translatable("gui.kingdoms.court.of_realm") : Component.literal(realm(hand.realm)), left() + 18, bottom - 37, room() - 36, Style.INK_SOFT);
		text(g, Component.translatable(feeling >= 6 ? "gui.kingdoms.court.gladly" : feeling >= 0 ? "gui.kingdoms.court.perhaps" : feeling > -12 ? "gui.kingdoms.court.hardly" : "gui.kingdoms.court.never"), bottom - 24,
				feeling >= 0 ? Style.GOOD : feeling > -12 ? Style.FAIR : Style.BAD);
		text(g, Component.translatable("gui.kingdoms.court.dowry.label"), bottom - 11, Style.INK_SOFT);
		amount(g, bottom);
	}

	private void peer(GuiGraphicsExtractor g, Peer noble, int top) {
		Style.sprite(g, noble.id() == selection.chosen ? "card_selected" : "card", x, top, SIDE, ROW - 1);
		boolean heir = noble.id() == view.heir();

		if (heir) {
			Style.icon(g, "heir", x + 5, top + 1);
		}

		Style.fitted(g, font, Component.literal(noble.name()), x + (heir ? 15 : 5), top + 1, SIDE - (heir ? 19 : 9), Style.INK);

		if (noble.absent()) {
			Style.fitted(g, font, Component.translatable("gui.kingdoms.court.captive"), x + 5, top + 10, SIDE - 10, Style.BAD);
		} else {
			Style.fitted(g, font, Component.translatable(noble.title().translationKey()), x + 5, top + 10, 60, Style.INK_SOFT);
			Style.bar(g, x + 68, top + 10, SIDE - 73, noble.loyalty() / 100.0, Style.moodColor(noble.loyalty() + 12));
		}
	}

	private void nobles(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int top = y + TOP + 1;
		view.plot().ifPresent(plot -> {
			Component news = plot.name().isEmpty() ? Component.translatable(plot.soldiers() ? "gui.kingdoms.court.rumour.army" : "gui.kingdoms.court.rumour") : Component.translatable("gui.kingdoms.court.plot", plot.name());
			Style.fitted(g, font, news, left(), top + 2, room() - (plot.name().isEmpty() ? 0 : 66), Style.BAD);
		});
		int next = view.plot().isPresent() ? top + 16 : top;
		Peer noble = noble();

		if (noble == null) {
			paragraph(g, Component.translatable("gui.kingdoms.court.nobles.none"), next, Style.INK_SOFT);
			return;
		}

		text(g, Component.translatable("gui.kingdoms.court.noble", Component.translatable(noble.title().translationKey()), noble.town()), next, Style.INK);
		text(g, Component.translatable("gui.kingdoms.court.loyalty", noble.loyalty(), nature(noble.nature())), next + 10, Style.moodColor(noble.loyalty() + 12));
		int line = next + 21;

		// The weightiest first, two in a row.
		List<Motive> motives = noble.motives().stream().sorted(java.util.Comparator.comparingInt((Motive motive) -> -Math.abs(motive.weight()))).limit(6).toList();

		for (int i = 0; i < motives.size(); i++) {
			Motive motive = motives.get(i);
			int column = left() + i % 2 * (room() / 2);
			Component weight = Component.literal((motive.weight() > 0 ? "+" : "") + motive.weight());
			Style.fitted(g, font, Component.translatable(motive.key()), column, line + i / 2 * 10, room() / 2 - 8 - font.width(weight), Style.INK_SOFT);
			Style.right(g, font, weight, column + room() / 2 - 5, line + i / 2 * 10, motive.weight() > 0 ? Style.GOOD : Style.BAD);
		}

		int low = view.army().stream().mapToInt(CourtView.Post::fidelity).min().orElse(0);
		int army = y + TOP + ROWS * ROW - 46;
		g.text(font, Component.translatable("gui.kingdoms.court.army"), left(), army, Style.INK, false);
		int start = left() + font.width(Component.translatable("gui.kingdoms.court.army")) + 6;
		Style.bar(g, start, army, left() + room() - start, low / 100.0, Style.moodColor(low + 8));

		if (mouseX >= left() && mouseX < left() + room() && mouseY >= army && mouseY < army + 9) {
			List<Component> lines = new ArrayList<>(view.army().stream().<Component>map(post -> Component.translatable("gui.kingdoms.court.army.town", post.town(), post.fidelity())).toList());
			lines.add(Component.translatable("gui.kingdoms.court.army.hint"));
			g.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
		}
	}

	private void spies(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int bottom = y + TOP + ROWS * ROW - 15;
		Style.fitted(g, font, Component.translatable("gui.kingdoms.court.watch", Math.round(Court.price(view.watch()))), x, bottom + 4, SIDE - 84, Style.INK);

		if (mouseX >= x && mouseX < x + SIDE && mouseY >= bottom && mouseY < bottom + 15) {
			g.setComponentTooltipForNextFrame(font, List.of(Component.translatable("gui.kingdoms.court.watch.hint"), Component.translatable("gui.kingdoms.court.watch.price", Math.round(Court.price(1)))), mouseX, mouseY);
		}

		Rival rival = rival();

		if (rival == null) {
			paragraph(g, Component.translatable("gui.kingdoms.court.spies.none"), y + TOP + 1, Style.INK_SOFT);
			return;
		}

		int top = y + TOP + 1;
		Figures figures = rival.figures().orElse(null);
		Component trip = view.trips().stream().filter(each -> each.realm() == rival.id()).findFirst().<Component>map(each -> Component.translatable("gui.kingdoms.court.trip", each.days())).orElse(Component.empty());
		Style.right(g, font, trip, left() + room(), top, Style.GOOD);
		// Once something is known, what their king has in mind matters more than a name that stands in the list anyway.
		Style.fitted(g, font, figures == null ? Component.literal(realm(rival.id())) : Component.translatable("gui.kingdoms.court.aim", Component.translatable(figures.aim())), left(), top, room() - font.width(trip) - 4, Style.INK);

		if (figures == null) {
			paragraph(g, Component.translatable("gui.kingdoms.court.unknown"), top + 11, Style.INK_SOFT);
			return;
		}

		text(g, Component.translatable("gui.kingdoms.court.figures", figures.soldiers(), figures.treasury()), top + 11, Style.INK);
		Resource[] resources = Resource.values();
		int cell = room() / resources.length;

		for (Resource resource : resources) {
			Style.icon(g, resource.id(), left() + resource.ordinal() * cell, top + 22);
			Style.fitted(g, font, Component.literal(Integer.toString(figures.stock().get(resource.ordinal()))), left() + resource.ordinal() * cell + 10, top + 22, cell - 11, Style.INK_SOFT);
		}
	}

	private void prisoners(GuiGraphicsExtractor g) {
		Prisoner prisoner = prisoner();
		int top = y + TOP + 1;

		if (prisoner == null) {
			g.textWithWordWrap(font, Component.translatable("gui.kingdoms.court.prisoners.none"), x, top, width, Style.INK_SOFT, false);
			return;
		}

		text(g, Component.literal(prisoner.name()), top, Style.INK);
		text(g, Component.translatable("gui.kingdoms.court.prisoner", Component.translatable("captive.kingdoms." + prisoner.kind()), prisoner.days()), top + 11, Style.INK_SOFT);

		if (CourtView.isTraitor(prisoner)) {
			paragraph(g, Component.translatable("gui.kingdoms.court.traitor"), top + 24, Style.INK_SOFT);
		} else if (prisoner.held()) {
			text(g, prisoner.asked() > 0 ? Component.translatable("gui.kingdoms.court.asked_coins", prisoner.asked()) : Component.translatable("gui.kingdoms.court.fair", prisoner.fair()), top + 24, Style.INK);
			amount(g, y + TOP + ROWS * ROW - 49);
		} else {
			paragraph(g, prisoner.asked() > 0 ? Component.translatable("gui.kingdoms.court.they_ask", realm(prisoner.realm()), prisoner.asked()) : Component.translatable("gui.kingdoms.court.they_wait", realm(prisoner.realm())), top + 24,
					Style.INK);
		}
	}
}
