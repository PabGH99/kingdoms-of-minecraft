package net.kingdomsmod.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.net.Payloads.WarOrder;
import net.kingdomsmod.net.WarView;
import net.kingdomsmod.net.WarView.Fight;
import net.kingdomsmod.net.WarView.Front;
import net.kingdomsmod.net.WarView.Purse;
import net.kingdomsmod.net.WarView.Rival;
import net.kingdomsmod.net.WarView.Stake;
import net.kingdomsmod.war.Cause;
import net.kingdomsmod.war.Terms;
import net.kingdomsmod.war.Warlord;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** The right half of the war part of the {@link DiplomacyPage}: what there is between the player and one other realm. */
final class WarPanel {
	/** What the player is about to declare or to propose. */
	static final class Draft {
		int realm;
		int cause;
		/** Whether the player is the one who asks for something. */
		boolean winning = true;
		int town;
		final List<Integer> ceded = new ArrayList<>();
		double coins;
		double tribute;
		/** Something that cannot be taken back waits for a second click. */
		boolean sure;

		private void clear() {
			cause = 0;
			town = 0;
			ceded.clear();
			coins = 0;
			tribute = 0;
			sure = false;
		}
	}

	private final DiplomacyPage page;
	private final WarView view;
	private final Draft draft;
	private final int me;
	private final int other;
	private final Font font;
	private final int x;
	private final int y;
	private final int width;

	/** @param other realm picked from the list */
	WarPanel(DiplomacyPage page, WarView view, Draft draft, int me, int other, Font font, int x, int y, int width) {
		this.page = page;
		this.view = view;
		this.draft = draft;
		this.me = me;
		this.other = other;
		this.font = font;
		this.x = x;
		this.y = y;
		this.width = width;

		if (draft.realm != other) {
			draft.realm = other;
			draft.clear();
			Fight fight = fight();
			draft.winning = fight == null || fight.score() >= 0;
		}
	}

	/** The war to talk about: one he is asked to join, or one with this realm on either side. */
	private @Nullable Fight fight() {
		return view.fights().stream().filter(fight -> fight.friends().contains(other) || fight.foes().contains(other))
				.min(Comparator.comparingInt(fight -> fight.called() ? 0 : fight.foes().contains(other) ? 1 : 2)).orElse(null);
	}

	private @Nullable Rival rival() {
		return view.rivals().stream().filter(rival -> rival.id() == other).findFirst().orElse(null);
	}

	private static void send(WarOrder.Kind kind, int target) {
		ClientPlayNetworking.send(new WarOrder(kind, target, "", Terms.WHITE));
	}

	// --- terms ----------------------------------------------------------------------------------

	private Terms terms(Fight fight) {
		return draft.ceded.isEmpty() && draft.coins <= 0 && draft.tribute <= 0 ? Terms.WHITE : new Terms(draft.winning ? me : fight.enemy(), List.copyOf(draft.ceded), draft.coins, draft.tribute);
	}

	private List<Stake> stakes(Fight fight) {
		int loser = draft.winning ? fight.enemy() : me;
		return fight.stakes().stream().filter(stake -> stake.realm() == loser).toList();
	}

	/** Whether the enemy would sign what is written, as far as one can tell. */
	private boolean wouldSign(Fight fight) {
		Purse purse = fight.purses().get(draft.winning ? 1 : 0);
		double price = Warlord.priceOfCoins(draft.coins, purse.treasury(), purse.income()) + Warlord.priceOfTribute(draft.tribute, purse.income())
				+ stakes(fight).stream().filter(stake -> draft.ceded.contains(stake.town())).mapToDouble(Stake::price).sum();
		return draft.winning ? fight.pressure() >= price : fight.pressure() + price >= 0;
	}

	private Component describe(Terms terms) {
		if (terms.isWhite()) {
			return Component.translatable("gui.kingdoms.war.terms.white");
		}

		List<Component> parts = new ArrayList<>();

		if (!terms.ceded().isEmpty()) {
			List<String> names = view.fights().stream().flatMap(fight -> fight.stakes().stream()).filter(stake -> terms.ceded().contains(stake.town())).map(Stake::name).distinct().toList();
			parts.add(Component.translatable("gui.kingdoms.war.terms.towns", String.join(", ", names)));
		}

		if (terms.coins() > 0) {
			parts.add(Component.translatable("gui.kingdoms.coins", DiplomacyPage.decimal(terms.coins())));
		}

		if (terms.tribute() > 0) {
			parts.add(Component.translatable("gui.kingdoms.war.terms.tribute", DiplomacyPage.decimal(terms.tribute())));
		}

		Component all = parts.stream().reduce((a, b) -> Component.empty().append(a).append(", ").append(b)).orElseThrow();
		return Component.translatable(terms.winner() == me ? "gui.kingdoms.war.terms.get" : "gui.kingdoms.war.terms.give", all);
	}

	// --- buttons --------------------------------------------------------------------------------

	void init(Consumer<RoyalButton> buttons) {
		Fight fight = fight();

		if (fight == null) {
			initPeace(buttons);
		} else if (fight.called()) {
			int half = width / 2;
			DiplomacyPage.explain(DiplomacyPage.add(buttons, x, y + 108, half - 2, 15, Component.translatable("gui.kingdoms.war.join"), () -> send(WarOrder.Kind.JOIN, fight.id())),
					Component.translatable("gui.kingdoms.war.join.hint"));
			DiplomacyPage.explain(DiplomacyPage.add(buttons, x + half, y + 108, half - 2, 15, Component.translatable("gui.kingdoms.war.refuse"), () -> send(WarOrder.Kind.REFUSE, fight.id())),
					Component.translatable("gui.kingdoms.war.refuse.hint"));
		} else if (fight.leader() == me && fight.enemy() == other && fight.purses().size() == 2) {
			initTerms(buttons, fight);
		}
	}

	private void initPeace(Consumer<RoyalButton> buttons) {
		Rival rival = rival();

		if (rival == null || rival.causes().isEmpty()) {
			return;
		}

		Cause cause = cause(rival);
		DiplomacyPage.explain(DiplomacyPage.add(buttons, x, y + 36, width - 2, 15, Component.translatable("gui.kingdoms.war.cause", Component.translatable(cause.translationKey())), page.change(() -> {
			draft.cause++;
			draft.sure = false;
		})), Component.translatable(cause.translationKey() + ".description")).active = rival.causes().size() > 1;
		DiplomacyPage.explain(DiplomacyPage.add(buttons, x, y + 108, width - 2, 15, Component.translatable(draft.sure ? "gui.kingdoms.war.declare.confirm" : "gui.kingdoms.war.declare"), () -> {
			if (draft.sure) {
				ClientPlayNetworking.send(new WarOrder(WarOrder.Kind.DECLARE, other, cause.id(), Terms.WHITE));
			}

			page.change(() -> draft.sure = !draft.sure).run();
		}), Component.translatable("gui.kingdoms.war.declare.hint")).active = rival.possible();
	}

	private Cause cause(Rival rival) {
		return Cause.byId(rival.causes().get(Math.floorMod(draft.cause, rival.causes().size())));
	}

	private void initTerms(Consumer<RoyalButton> buttons, Fight fight) {
		int third = width / 3;

		if (fight.offer().filter(offer -> offer.by() != me).isPresent()) {
			DiplomacyPage.add(buttons, x, y + 108, third - 2, 15, Component.translatable("gui.kingdoms.diplomacy.accept"), () -> send(WarOrder.Kind.ACCEPT, fight.id()));
			DiplomacyPage.add(buttons, x + third, y + 108, third - 2, 15, Component.translatable("gui.kingdoms.diplomacy.decline"), () -> send(WarOrder.Kind.DECLINE, fight.id()));
			surrender(buttons, fight, x + 2 * third, third - 2);
			return;
		}

		List<Stake> stakes = stakes(fight);
		Stake stake = stakes.isEmpty() ? null : stakes.get(Math.floorMod(draft.town, stakes.size()));
		DiplomacyPage.explain(DiplomacyPage.add(buttons, x, y + 47, 62, 13, Component.translatable(draft.winning ? "gui.kingdoms.war.want" : "gui.kingdoms.war.give"), page.change(() -> {
			boolean winning = !draft.winning;
			draft.clear();
			draft.winning = winning;
		})), Component.translatable("gui.kingdoms.war.side.hint"));

		if (stake != null) {
			boolean chosen = draft.ceded.contains(stake.town());
			Component label = Component.literal(chosen ? "✔ " : "+ ").append(stake.name());
			DiplomacyPage.explain(DiplomacyPage.add(buttons, x + 64, y + 47, width - 64 - (stakes.size() > 1 ? 17 : 2), 13, label, page.change(() -> {
				if (!draft.ceded.remove((Integer) stake.town())) {
					draft.ceded.add(stake.town());
				}
			})), Component.translatable("gui.kingdoms.war.town.hint"));

			if (stakes.size() > 1) {
				DiplomacyPage.add(buttons, x + width - 16, y + 47, 14, 13, Component.literal(">"), page.change(() -> draft.town++));
			}
		}

		Purse purse = fight.purses().get(draft.winning ? 1 : 0);
		int half = width / 2;
		page.stepper(buttons, x, y + 62, half - 2, Component.translatable("gui.kingdoms.coins", DiplomacyPage.decimal(draft.coins)), draft.coins, 10, 0, Math.floor(purse.treasury() / 10) * 10,
				value -> draft.coins = value);
		page.stepper(buttons, x + half, y + 62, half - 2, Component.translatable("gui.kingdoms.war.terms.tribute", DiplomacyPage.decimal(draft.tribute)), draft.tribute, 0.5, 0, 50, value -> draft.tribute = value);
		DiplomacyPage.explain(DiplomacyPage.add(buttons, x, y + 108, 2 * third - 2, 15, Component.translatable("gui.kingdoms.war.propose"),
				() -> ClientPlayNetworking.send(new WarOrder(WarOrder.Kind.PROPOSE, fight.id(), "", terms(fight)))), Component.translatable("gui.kingdoms.war.propose.hint"));
		surrender(buttons, fight, x + 2 * third, third - 2);
	}

	private void surrender(Consumer<RoyalButton> buttons, Fight fight, int left, int wide) {
		DiplomacyPage.explain(DiplomacyPage.add(buttons, left, y + 108, wide, 15, Component.translatable(draft.sure ? "gui.kingdoms.war.surrender.confirm" : "gui.kingdoms.war.surrender"), () -> {
			if (draft.sure) {
				send(WarOrder.Kind.SURRENDER, fight.id());
			}

			page.change(() -> draft.sure = !draft.sure).run();
		}), Component.translatable("gui.kingdoms.war.surrender.hint"));
	}

	// --- drawing --------------------------------------------------------------------------------

	void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Fight fight = fight();

		if (fight == null) {
			peace(g);
		} else {
			war(g, fight, mouseX, mouseY);
		}
	}

	private void line(GuiGraphicsExtractor g, Component text, int top, int color) {
		Style.fitted(g, font, text, x, y + top, width, color);
	}

	private Component names(List<Integer> realms) {
		return Component.literal(String.join(", ", realms.stream().map(page::name).toList()));
	}

	private void peace(GuiGraphicsExtractor g) {
		Rival rival = rival();

		if (rival == null) {
			return;
		}

		line(g, Component.translatable("gui.kingdoms.war.peace", page.name(other)), 1, Style.INK);
		line(g, Component.translatable("gui.kingdoms.war.strength", view.strength(), rival.strength()), 12, view.strength() >= rival.strength() ? Style.INK : Style.BAD);
		line(g, rival.friends().isEmpty() ? Component.translatable("gui.kingdoms.war.friends.none") : Component.translatable("gui.kingdoms.war.friends", names(rival.friends())), 23,
				rival.friends().isEmpty() ? Style.INK_SOFT : Style.BAD);

		if (rival.causes().isEmpty()) {
			return;
		}

		Cause cause = cause(rival);
		Component shame = Component.translatable(cause.right() >= 0.8 ? "gui.kingdoms.war.right.good" : cause.right() >= 0.4 ? "gui.kingdoms.war.right.fair" : "gui.kingdoms.war.right.bad");
		g.textWithWordWrap(font, shame, x, y + 55, width, cause.right() >= 0.4 ? Style.INK_SOFT : Style.BAD, false);
		line(g, Component.translatable("gui.kingdoms.war.cost", view.cost(), view.weariness()), 78, Style.INK_SOFT);
		line(g, Component.translatable(rival.truce() > 0 ? "gui.kingdoms.war.truce" : "gui.kingdoms.war.treaties", rival.truce()), 90, rival.truce() > 0 ? Style.BAD : Style.INK_SOFT);
	}

	private void war(GuiGraphicsExtractor g, Fight fight, int mouseX, int mouseY) {
		Component reason = Component.translatable("cause.kingdoms." + fight.cause());
		line(g, Component.translatable(fight.called() ? "gui.kingdoms.war.called" : "gui.kingdoms.war.title", page.name(fight.called() ? fight.leader() : fight.enemy()), fight.called() ? page.name(fight.enemy()) : reason), 1,
				fight.called() ? Style.BAD : Style.INK);
		double part = (fight.score() + 100) / 200.0;
		Style.bar(g, x, y + 12, 90, part, fight.score() >= 15 ? Style.GOOD : fight.score() >= -15 ? Style.FAIR : Style.BAD);
		Style.fitted(g, font, Component.translatable("gui.kingdoms.war.state", (fight.score() > 0 ? "+" : "") + fight.score(), fight.days() + 1, fight.lost(), fight.killed()), x + 94, y + 12, width - 94, Style.INK);
		Component sides = Component.translatable("gui.kingdoms.war.sides", names(fight.friends()), names(fight.foes()));
		line(g, sides, 23, Style.INK_SOFT);
		List<Front> fronts = view.fronts();
		Component front = fronts.isEmpty() ? Component.translatable("gui.kingdoms.war.fronts.none") : fronts.stream().map(this::describe).reduce((a, b) -> Component.empty().append(a).append("; ").append(b)).orElseThrow();
		line(g, front, 34, fronts.stream().anyMatch(each -> each.realm() == me && (each.threatened() || each.holder() != me)) ? Style.BAD : Style.INK_SOFT);

		if (mouseX >= x && mouseX < x + width && mouseY >= y + 10 && mouseY < y + 44) {
			Component all = Component.empty().append(sides).append("\n").append(front).append("\n").append(Component.translatable("gui.kingdoms.war.score.hint"));
			g.setTooltipForNextFrame(font, font.split(all, 220), mouseX, mouseY);
		}

		if (fight.called()) {
			g.textWithWordWrap(font, Component.translatable("gui.kingdoms.war.called.hint", page.name(fight.leader())), x, y + 54, width, Style.INK_SOFT, false);
		} else if (fight.leader() != me || fight.enemy() != other || fight.purses().size() < 2) {
			g.textWithWordWrap(font, fight.leader() == me ? Component.translatable("gui.kingdoms.war.talk", page.name(fight.enemy())) : Component.translatable("gui.kingdoms.war.helper", page.name(fight.leader())), x, y + 54,
					width, Style.INK_SOFT, false);
		} else if (fight.offer().filter(offer -> offer.by() != me).isPresent()) {
			g.textWithWordWrap(font, Component.translatable("gui.kingdoms.war.offer", page.name(fight.enemy()), describe(fight.offer().get().terms()), fight.offer().get().days()), x, y + 54, width, Style.INK, false);
		} else {
			line(g, describe(terms(fight)), 79, Style.INK);
			boolean player = page.isPlayer(fight.enemy());
			boolean yes = wouldSign(fight);
			line(g, Component.translatable(player ? "gui.kingdoms.diplomacy.prospect.player" : yes ? "gui.kingdoms.war.prospect.yes" : "gui.kingdoms.war.prospect.no"), 92,
					player ? Style.INK_SOFT : yes ? Style.GOOD : Style.BAD);
		}
	}

	private Component describe(Front front) {
		if (front.holder() != front.realm()) {
			return Component.translatable("gui.kingdoms.war.front.held", front.name(), page.name(front.holder()));
		}

		return front.gate() < 0 ? Component.translatable("gui.kingdoms.war.front.open", front.name()) : Component.translatable("gui.kingdoms.war.front.gate", front.name(), front.gate());
	}
}
