package net.kingdomsmod.client.gui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.client.ClientOptions;
import net.kingdomsmod.client.KingdomsClient;
import net.kingdomsmod.diplomacy.Relation;
import net.kingdomsmod.net.DiplomacyView;
import net.kingdomsmod.net.Notice;
import net.kingdomsmod.net.Payloads.Decree;
import net.kingdomsmod.net.Payloads;
import net.kingdomsmod.net.Views;
import net.kingdomsmod.net.WarView;
import net.kingdomsmod.realm.ChronicleEntry;
import net.kingdomsmod.realm.DayReport;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.TaxLevel;
import net.kingdomsmod.rule.Throne;
import net.kingdomsmod.rule.Trait;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** The royal register: a ruler's books, or what a visitor may learn about a realm. */
public final class RegisterScreen extends Screen {
	private static final int HEIGHT = 222;
	private static final int BODY_WIDTH = 344;
	private static final int BODY_TOP = 46;
	private static final int BODY_HEIGHT = 140;
	/** Buttons along the bottom of a page, from its top. */
	private static final int ACTIONS = 122;
	private static final int FOOTER = BODY_TOP + BODY_HEIGHT + 4;
	/** Room around the index and the page. */
	private static final int EDGES = 24;
	private static final int TAB_ROW = 15;
	private static final int NOTICES_SHOWN = 4;
	private static final int NOTICES_TOP = 53;
	/** A town this close is the one the player is thinking of. */
	private static final int NEAR = 128;
	/** Ticks in which the key that opened the book may still be held down. */
	private static final int KEY_PATIENCE = 8;
	private static final int ALL = 64 * 36;
	/** The end of a realm's line, with a little map on it. */
	private static final int MAP_CORNER = 18;

	private enum Tab {
		REALM("crown"),
		SETTLEMENTS("house"),
		ECONOMY("coin"),
		WORK("tools"),
		BUILD("hammer"),
		ARMY("sword"),
		DIPLOMACY("scales"),
		COURT("ring"),
		PROGRESS("book"),
		WORLD("globe"),
		CHRONICLE("scroll");

		private final String icon;

		Tab(String icon) {
			this.icon = icon;
		}

		boolean rulerOnly() {
			return this == ECONOMY || this == WORK || this == BUILD || this == ARMY || this == DIPLOMACY || this == COURT || this == PROGRESS;
		}

		Component label() {
			return Component.translatable("gui.kingdoms.tab." + name().toLowerCase(Locale.ROOT));
		}

		/** Pages about one town at a time. */
		boolean aboutTown() {
			return this == SETTLEMENTS || this == ECONOMY || this == WORK || this == BUILD || this == ARMY;
		}
	}

	private enum Order {
		DISTANCE,
		POPULATION,
		SOLDIERS,
		NAME;

		Component label() {
			return Component.translatable("gui.kingdoms.world.order." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Where the book was closed. */
	private record Bookmark(int realm, Tab tab, int settlement, BuildPage.Part build, ArmyPage.Part army, DiplomacyPage.Part diplomacy, CourtPage.Part court, ProgressPage.Part progress) {
	}

	private static @Nullable Bookmark bookmark;
	private static Order order = Order.DISTANCE;
	private static boolean ownHistory;

	private Views.Register data;
	private ItemStack banner = ItemStack.EMPTY;
	private Tab tab = Tab.REALM;
	private int scroll;
	private int selected;
	private boolean confirmingAbdication;
	private BuildPage.Part part = BuildPage.Part.SITES;
	private final ArmyPage.Selection army = new ArmyPage.Selection();
	private final DiplomacyPage.Selection diplomacy = new DiplomacyPage.Selection();
	private final CourtPage.Selection court = new CourtPage.Selection();
	private final ProgressPage.Selection progress = new ProgressPage.Selection();
	private List<Notice> notices;
	private String search = "";
	private @Nullable EditBox searchBox;
	private boolean wordRead;
	private int age;

	public RegisterScreen(Views.Register data, String page) {
		super(Component.translatable("gui.kingdoms.register"));
		this.data = data;
		this.notices = Notice.of(data);
		recall();
		focus();
		turnTo(page);
	}

	/** Another world, another book. */
	public static void forget() {
		bookmark = null;
	}

	/** Opens where the book was closed, on the town the player stands in. */
	private void recall() {
		Bookmark mark = bookmark;

		if (mark != null && mark.realm == data.realm().id() && isRuler() && ClientOptions.get().rememberPage) {
			tab = mark.tab;
			part = mark.build;
			army.part = mark.army;
			diplomacy.part = mark.diplomacy;
			court.part = mark.court;
			progress.part = mark.progress;
			select(mark.settlement);
		}

		LocalPlayer player = Minecraft.getInstance().player;

		if (player != null && isRuler() && player.level().dimension() == Level.OVERWORLD) {
			data.settlements().stream().filter(town -> Math.hypot(town.x() - player.getX(), town.z() - player.getZ()) < NEAR)
					.min(Comparator.comparingDouble(town -> Math.hypot(town.x() - player.getX(), town.z() - player.getZ()))).ifPresent(town -> select(town.id()));
		}
	}

	private void select(int settlement) {
		for (int i = 0; i < data.settlements().size(); i++) {
			if (data.settlements().get(i).id() == settlement) {
				selected = i;
			}
		}
	}

	private void turnTo(String page) {
		Arrays.stream(Tab.values()).filter(each -> each.name().equalsIgnoreCase(page) && (isRuler() || !each.rulerOnly())).findFirst().ifPresent(each -> {
			tab = each;
			scroll = 0;
		});
	}

	@Override
	public void removed() {
		super.removed();

		if (isRuler()) {
			bookmark = new Bookmark(data.realm().id(), tab, data.settlements().isEmpty() ? 0 : data.settlements().get(selected).id(), part, army.part, diplomacy.part, court.part, progress.part);
		}
	}

	/** Goes where a notice can be dealt with. */
	private void attend(Notice notice) {
		tab = Tab.valueOf(notice.tab());
		scroll = 0;
		confirmingAbdication = false;

		if (notice.settlement() != 0) {
			select(notice.settlement());
		}

		if (!notice.part().isEmpty()) {
			switch (tab) {
				case BUILD -> part = BuildPage.Part.valueOf(notice.part());
				case ARMY -> army.part = ArmyPage.Part.valueOf(notice.part());
				case DIPLOMACY -> diplomacy.part = DiplomacyPage.Part.valueOf(notice.part());
				case COURT -> {
					court.part = CourtPage.Part.valueOf(notice.part());
					court.choose(0, false);
				}
				case PROGRESS -> progress.part = ProgressPage.Part.valueOf(notice.part());
				default -> {
				}
			}
		}

		rebuildWidgets();
	}

	private void showOnMap(double x, double z) {
		MapScreen.aim(x, z);
		openMap();
	}

	private static void openMap() {
		ClientPlayNetworking.send(new Payloads.RequestMap(false));
	}

	/** Turns to the army, or the other realm, somebody asked about in person. */
	private void focus() {
		data.diplomacy().filter(view -> view.focus() != 0).ifPresent(view -> {
			tab = Tab.DIPLOMACY;
			scroll = 0;
			diplomacy.part = data.war().filter(war -> war.isEnemy(view.focus())).isPresent() ? DiplomacyPage.Part.WAR : DiplomacyPage.Part.REALMS;
			diplomacy.realm = view.focus();
		});

		data.court().filter(view -> view.focus() != 0).ifPresent(view -> {
			tab = Tab.COURT;
			scroll = 0;
			court.part = view.nobles().stream().anyMatch(noble -> noble.id() == view.focus()) ? CourtPage.Part.NOBLES : CourtPage.Part.FAMILY;
			court.choose(view.focus(), false);
		});

		for (int i = 0; i < data.settlements().size(); i++) {
			if (data.focus() != 0 && data.settlements().get(i).id() == data.focus()) {
				tab = Tab.ARMY;
				selected = i;
				scroll = 0;
				army.part = ArmyPage.Part.COMPANIES;
			}
		}
	}

	/** The page being read. */
	/** The town the pages are about, 0 when there is none. */
	public int town() {
		return data.settlements().isEmpty() ? 0 : data.settlements().get(selected).id();
	}

	public String page() {
		return tab.name();
	}

	public boolean isAbout(Views.Register other) {
		return data.realm().id() == other.realm().id();
	}

	/** Fresh numbers for the same realm: stay on the page the player is reading. */
	/** Takes fresh news while another screen is in front of this one. */
	void renew(Views.Register fresh) {
		data = fresh;
		notices = Notice.of(fresh);
		selected = Math.min(selected, Math.max(0, fresh.settlements().size() - 1));
	}

	public void update(Views.Register fresh, String page) {
		data = fresh;
		notices = Notice.of(fresh);
		wordRead = false;
		selected = Math.min(selected, Math.max(0, fresh.settlements().size() - 1));
		confirmingAbdication = false;
		focus();
		turnTo(page);
		rebuildWidgets();
	}

	/** Width of the index: names and pictures, or pictures alone on a small screen. */
	private int side() {
		return Math.clamp(width - BODY_WIDTH - EDGES - 4, 16, 76);
	}

	private int panelWidth() {
		return side() + BODY_WIDTH + EDGES;
	}

	private int left() {
		return (width - panelWidth()) / 2;
	}

	private int top() {
		return (height - HEIGHT) / 2;
	}

	public int bodyLeft() {
		return left() + 8 + side() + 7;
	}

	public int bodyTop() {
		return top() + BODY_TOP;
	}

	private int bodyWidth() {
		return BODY_WIDTH;
	}

	private boolean isRuler() {
		return data.books().isPresent();
	}

	private static void send(Decree.Kind kind, int value) {
		ClientPlayNetworking.send(new Decree(kind, value));
	}

	private void open(Tab next) {
		tab = next;
		scroll = 0;
		confirmingAbdication = false;
		wordRead = true;
		rebuildWidgets();
	}

	private RoyalButton add(int x, int y, int width, int height, Component label, Runnable action) {
		return addRenderableWidget(new RoyalButton(x, y, width, height, label, action));
	}

	@Override
	protected void init() {
		banner = minecraft.level == null ? ItemStack.EMPTY : data.realm().heraldry().toBanner(minecraft.level.registryAccess());
		index();

		if (tab == Tab.WORLD) {
			initWorld();
		} else if (tab == Tab.CHRONICLE) {
			add(bodyLeft() + bodyWidth() - 120, bodyTop() - 2, 120, 15, Component.translatable(ownHistory ? "gui.kingdoms.chronicle.own" : "gui.kingdoms.chronicle.all"), () -> {
				ownHistory = !ownHistory;
				scroll = 0;
				rebuildWidgets();
			}).hint(Component.translatable("gui.kingdoms.chronicle.filter.hint"));
		}

		data.books().ifPresent(books -> {
			switch (tab) {
				case REALM -> initRealm(books);
				case SETTLEMENTS -> initSettlements();
				case ECONOMY -> initEconomy(books);
				case WORK -> {
					WorkPage page = workPage();

					if (page != null) {
						page.init(this::add);
					}

					initTurning();
				}
				case BUILD -> {
					BuildPage page = buildPage();

					if (page != null) {
						page.init(this::add);
						int each = (bodyWidth() - indent()) / BuildPage.Part.values().length;

						for (BuildPage.Part next : BuildPage.Part.values()) {
							addRenderableWidget(new RoyalButton(bodyLeft() + indent() + next.ordinal() * each, bodyTop() - 2, each - 2, 15, next.label(), () -> part == next, () -> {
								part = next;
								scroll = 0;
								rebuildWidgets();
							}));
						}
					}

					initTurning();
				}
				case ARMY -> {
					ArmyPage page = armyPage();

					if (page != null) {
						page.init(this::add);
						int each = (bodyWidth() - indent()) / ArmyPage.Part.values().length;

						for (ArmyPage.Part next : ArmyPage.Part.values()) {
							addRenderableWidget(new RoyalButton(bodyLeft() + indent() + next.ordinal() * each, bodyTop() - 2, each - 2, 15, next.label(), () -> army.part == next, () -> {
								army.part = next;
								scroll = 0;
								rebuildWidgets();
							}));
						}
					}

					initTurning();
				}
				case DIPLOMACY -> {
					DiplomacyPage page = diplomacyPage();

					if (page != null) {
						page.init(this::addRenderableWidget);
						int each = bodyWidth() / DiplomacyPage.Part.values().length;

						for (DiplomacyPage.Part next : DiplomacyPage.Part.values()) {
							addRenderableWidget(new RoyalButton(bodyLeft() + next.ordinal() * each, bodyTop() - 2, each - 2, 15, label(next), () -> diplomacy.part == next, () -> {
								diplomacy.part = next;
								scroll = 0;
								rebuildWidgets();
							}));
						}
					}
				}
				case COURT -> {
					CourtPage page = courtPage();

					if (page != null) {
						page.init(this::addRenderableWidget);
						int each = bodyWidth() / CourtPage.Part.values().length;

						for (CourtPage.Part next : CourtPage.Part.values()) {
							int waiting = CourtPage.waiting(data.court().orElseThrow(), next);
							Component label = waiting == 0 ? next.label() : next.label().copy().append(" (" + waiting + ")");
							addRenderableWidget(new RoyalButton(bodyLeft() + next.ordinal() * each, bodyTop() - 2, each - 2, 15, label, () -> court.part == next, () -> {
								court.part = next;
								court.choose(0, false);
								scroll = 0;
								rebuildWidgets();
							}));
						}
					}
				}
				case PROGRESS -> {
					ProgressPage page = progressPage();

					if (page != null) {
						page.init(this::addRenderableWidget);
						int each = bodyWidth() / ProgressPage.Part.values().length;

						for (ProgressPage.Part next : ProgressPage.Part.values()) {
							int waiting = ProgressPage.waiting(data.progress().orElseThrow(), next);
							Component label = waiting == 0 ? next.label() : next.label().copy().append(" (" + waiting + ")");
							addRenderableWidget(new RoyalButton(bodyLeft() + next.ordinal() * each, bodyTop() - 2, each - 2, 15, label, () -> progress.part == next, () -> {
								progress.part = next;
								scroll = 0;
								rebuildWidgets();
							}));
						}
					}
				}
				default -> {
				}
			}
		});
	}

	private List<Tab> tabs() {
		return Arrays.stream(Tab.values()).filter(each -> isRuler() || !each.rulerOnly()).toList();
	}

	/** The pages down the side, with a seal on those where something waits. */
	private void index() {
		int x = left() + 8;
		int y = top() + 9;
		int number = 1;

		for (Tab each : tabs()) {
			int waiting = (int) notices.stream().filter(notice -> notice.tab().equals(each.name())).count();
			Component hint = number > 10 ? each.label() : Component.translatable("gui.kingdoms.index.hint", each.label(), number % 10);
			addRenderableWidget(new RoyalButton(x, y, side(), TAB_ROW - 1, each.label(), () -> tab == each, () -> open(each))).icon(each.icon).badge(waiting).hint(hint);
			y += TAB_ROW;
			number++;
		}

		y = top() + HEIGHT - 9 - 2 * TAB_ROW;
		addRenderableWidget(new RoyalButton(x, y, side(), TAB_ROW - 1, Component.translatable("gui.kingdoms.map.open"), RegisterScreen::openMap)).icon("map").hint(Component.translatable("key.kingdoms.map"));
		addRenderableWidget(new RoyalButton(x, y + TAB_ROW, side(), TAB_ROW - 1, Component.translatable("gui.kingdoms.options"), () -> ClientPlayNetworking.send(new Payloads.OptionOrder(-1, 0))))
				.icon("gear").hint(Component.translatable("gui.kingdoms.options.hint"));
	}

	private void initWorld() {
		searchBox = new EditBox(font, bodyLeft() + 17, bodyTop() + 2, 160, 10, Component.translatable("gui.kingdoms.world.search"));
		searchBox.setBordered(false);
		searchBox.setTextShadow(false);
		searchBox.setTextColor(Style.INK);
		searchBox.setMaxLength(40);
		searchBox.setValue(search);
		searchBox.setResponder(text -> {
			search = text;
			scroll = 0;
		});
		addRenderableWidget(searchBox);
		add(bodyLeft() + bodyWidth() - 130, bodyTop() - 2, 130, 15, order.label(), () -> {
			order = Order.values()[(order.ordinal() + 1) % Order.values().length];
			scroll = 0;
			rebuildWidgets();
		}).hint(Component.translatable("gui.kingdoms.world.order.hint"));
	}

	/** With the number of offers that wait for an answer. */
	private Component label(DiplomacyPage.Part part) {
		long waiting = part == DiplomacyPage.Part.WAR ? data.war().map(war -> war.waiting(data.realm().id())).orElse(0) : part != DiplomacyPage.Part.OFFERS ? 0 : data.diplomacy().map(view -> view.offers().stream().filter(offer -> offer.incoming()).count()).orElse(0L);
		return waiting == 0 ? part.label() : part.label().copy().append(" (" + waiting + ")");
	}

	private @Nullable DiplomacyPage diplomacyPage() {
		if (data.diplomacy().isEmpty() || data.war().isEmpty()) {
			return null;
		}

		DiplomacyPage page = new DiplomacyPage(data.diplomacy().get(), data.war().get(), data.realm().id(), data.world(), diplomacy, font, bodyLeft(), bodyTop(), bodyWidth(), scroll, this::rebuildWidgets);
		scroll = page.first();
		return page;
	}

	private @Nullable CourtPage courtPage() {
		if (data.court().isEmpty() || data.books().isEmpty()) {
			return null;
		}

		CourtPage page = new CourtPage(data.court().get(), data.realm().id(), data.world(), data.books().get().treasury(), court, font, bodyLeft(), bodyTop(), bodyWidth(), scroll, this::rebuildWidgets);
		scroll = page.first();
		return page;
	}

	private @Nullable ProgressPage progressPage() {
		if (data.progress().isEmpty() || data.books().isEmpty() || minecraft.level == null) {
			return null;
		}

		ProgressPage page = new ProgressPage(data.progress().get(), data.settlements(), data.books().get().treasury(), progress, minecraft.level.registryAccess(), font, bodyLeft(), bodyTop(), bodyWidth(), scroll,
				this::rebuildWidgets);
		scroll = page.first();
		return page;
	}

	/** Arrows to leaf through the settlements, where every page is about one of them. */
	private void initTurning() {
		if (data.settlements().size() > 1) {
			add(bodyLeft(), bodyTop() - 2, 14, 15, Component.literal("<"), () -> turnSettlement(-1)).hint(Component.translatable("gui.kingdoms.town.previous"));
			add(bodyLeft() + 16, bodyTop() - 2, 14, 15, Component.literal(">"), () -> turnSettlement(1)).hint(Component.translatable("gui.kingdoms.town.next"));
		}
	}

	private int indent() {
		return data.settlements().size() > 1 ? 36 : 0;
	}

	private void initRealm(Views.Books books) {
		scroll = Math.clamp(scroll, 0, Math.max(0, notices.size() - NOTICES_SHOWN));

		for (int i = scroll; i < Math.min(notices.size(), scroll + NOTICES_SHOWN); i++) {
			Notice notice = notices.get(i);
			addRenderableWidget(new RoyalButton(bodyLeft(), bodyTop() + NOTICES_TOP + 11 + (i - scroll) * 14, bodyWidth(), 13, notice.text(), () -> attend(notice))).icon(notice.icon()).line(notice.urgent());
		}

		int y = bodyTop() + ACTIONS;
		RoyalButton reforge = add(bodyLeft(), y, 84, 18, Component.translatable("gui.kingdoms.reforge"), () -> send(Decree.Kind.REFORGE, 0));
		reforge.active = books.atTreasury();
		reforge.hint(Component.translatable(books.atTreasury() ? "gui.kingdoms.reforge.hint" : "gui.kingdoms.need_throne"));
		add(bodyLeft() + bodyWidth() - 84, y, 84, 18, Component.translatable(confirmingAbdication ? "gui.kingdoms.abdicate.confirm" : "gui.kingdoms.abdicate"), () -> {
			if (confirmingAbdication) {
				send(Decree.Kind.ABDICATE, 0);
			} else {
				confirmingAbdication = true;
				rebuildWidgets();
			}
		});

		add(bodyLeft() + bodyWidth() - 171, y, 84, 18, Component.translatable("gui.kingdoms.govern"), () -> minecraft.gui.setScreen(new GovernScreen(this, data)))
				.hint(Component.translatable("gui.kingdoms.govern.hint"));

		if (books.awaitingCultureChoice()) {
			add(bodyLeft() + 87, y, 84, 18, Component.translatable("gui.kingdoms.culture.button"),
					() -> minecraft.gui.setScreen(new CultureScreen(data.realm().name(), Culture.byId(data.realm().culture()))));
		}
	}

	private void initSettlements() {
		if (!data.settlements().isEmpty()) {
			RoyalButton capital = add(bodyLeft() + bodyWidth() - 110, bodyTop() + ACTIONS, 110, 18, Component.translatable("gui.kingdoms.make_capital"),
					() -> send(Decree.Kind.CAPITAL, data.settlements().get(selected).id()));
			capital.active = data.settlements().get(selected).id() != data.capital();
			Views.SettlementView town = data.settlements().get(selected);
			add(bodyLeft(), bodyTop() + ACTIONS, 110, 18, Component.translatable("gui.kingdoms.town.map"), () -> showOnMap(town.x(), town.z()));
		}
	}

	private void initEconomy(Views.Books books) {
		TaxLevel[] levels = TaxLevel.values();
		int each = bodyWidth() / levels.length;

		for (TaxLevel level : levels) {
			addRenderableWidget(new RoyalButton(bodyLeft() + level.ordinal() * each, bodyTop() + 12, each - 2, 16, Component.translatable(level.translationKey()),
					() -> books.tax() == level.ordinal(), () -> send(Decree.Kind.TAX, level.ordinal()))).hint(Component.translatable(level.translationKey() + ".hint"));
		}

		int y = bodyTop() + ACTIONS;
		Component far = Component.translatable("gui.kingdoms.need_throne");
		int[] amounts = {16, 64, ALL};

		for (int i = 0; i < amounts.length; i++) {
			int amount = amounts[i];
			RoyalButton deposit = add(bodyLeft() + i * 56, y, 54, 18, amount == ALL ? Component.translatable("gui.kingdoms.deposit.all") : Component.translatable("gui.kingdoms.deposit", amount),
					() -> send(Decree.Kind.DEPOSIT, amount));
			RoyalButton withdraw = add(bodyLeft() + bodyWidth() - 166 + i * 56, y, 54, 18,
					amount == ALL ? Component.translatable("gui.kingdoms.withdraw.all") : Component.translatable("gui.kingdoms.withdraw", amount), () -> send(Decree.Kind.WITHDRAW, amount));
			deposit.active = books.atTreasury();
			withdraw.active = books.atTreasury() && books.treasury() >= 1;

			if (!books.atTreasury()) {
				deposit.hint(far);
				withdraw.hint(far);
			}
		}

		if (data.settlements().size() > 1) {
			add(bodyLeft(), bodyTop() + 33, 14, 14, Component.literal("<"), () -> turnSettlement(-1));
			add(bodyLeft() + bodyWidth() - 14, bodyTop() + 33, 14, 14, Component.literal(">"), () -> turnSettlement(1));
		}
	}

	private void turnSettlement(int step) {
		if (data.settlements().isEmpty()) {
			return;
		}

		selected = Math.floorMod(selected + step, data.settlements().size());

		if (tab.rulerOnly() && tab != Tab.ECONOMY) {
			scroll = 0;
			rebuildWidgets();
		}
	}

	private @Nullable WorkPage workPage() {
		if (data.settlements().isEmpty() || data.settlements().get(selected).work().isEmpty()) {
			return null;
		}

		Views.SettlementView settlement = data.settlements().get(selected);
		Views.WorkView work = settlement.work().get();
		scroll = Math.min(scroll, WorkPage.maxScroll(work));
		return new WorkPage(settlement, work, font, bodyLeft(), bodyTop(), bodyWidth(), scroll);
	}

	private @Nullable BuildPage buildPage() {
		if (data.settlements().isEmpty() || data.settlements().get(selected).build().isEmpty() || minecraft.level == null) {
			return null;
		}

		Views.SettlementView settlement = data.settlements().get(selected);
		BuildPage page = new BuildPage(settlement, settlement.build().get(), part, minecraft.level.registryAccess(), font, bodyLeft(), bodyTop(), bodyWidth(), scroll);
		scroll = page.first();
		return page;
	}

	private @Nullable ArmyPage armyPage() {
		if (data.settlements().isEmpty() || minecraft.level == null) {
			return null;
		}

		Views.SettlementView settlement = data.settlements().get(selected);
		Views.ArmyView view = data.armies().stream().filter(each -> each.settlement() == settlement.id()).findFirst().orElse(null);

		if (view == null) {
			return null;
		}

		ArmyPage page = new ArmyPage(view, settlement, goals(), army, minecraft.level.registryAccess(), font, bodyLeft(), bodyTop(), bodyWidth(), scroll, this::rebuildWidgets);
		scroll = page.first();
		return page;
	}

	/** Where companies can be sent: the ruler's own towns and then, in war, those of his enemies. */
	private List<ArmyPage.Goal> goals() {
		List<ArmyPage.Goal> goals = new ArrayList<>(data.settlements().stream().map(town -> new ArmyPage.Goal(town.id(), town.name(), false)).toList());
		data.diplomacy().ifPresent(view -> view.towns().stream().filter(town -> data.war().filter(war -> war.isEnemy(town.realm())).isPresent())
				.forEach(town -> goals.add(new ArmyPage.Goal(town.id(), town.name(), true))));
		return goals;
	}

	/** Who has taken one of the towns from its ruler, if anybody. */
	private @Nullable Component conqueror(int settlement) {
		WarView.Front front = data.war().flatMap(war -> war.fronts().stream().filter(each -> each.town() == settlement && each.holder() != each.realm()).findFirst()).orElse(null);
		return front == null ? null
				: Component.translatable("gui.kingdoms.war.occupied", data.world().stream().filter(realm -> realm.id() == front.holder()).findFirst().map(Views.RealmSummary::name).orElse("?"));
	}

	private void work(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		WorkPage page = workPage();

		if (page != null) {
			Views.SettlementView settlement = data.settlements().get(selected);
			Component name = Component.translatable("gui.kingdoms.work.title", settlement.name(), settlement.work().get().workers());
			Style.fitted(g, font, name, bodyLeft() + indent(), bodyTop() + 2, bodyWidth() - indent() - 80, Style.INK);
			page.draw(g, mouseX, mouseY);
		}
	}

	// --- input ----------------------------------------------------------------------------------

	private int rowHeight() {
		return switch (tab) {
			case SETTLEMENTS -> 40;
			case WORLD -> 28;
			default -> 0;
		};
	}

	private int listTop() {
		return tab == Tab.WORLD || tab == Tab.CHRONICLE ? bodyTop() + 17 : bodyTop();
	}

	private int listHeight() {
		return tab == Tab.SETTLEMENTS && isRuler() ? BODY_HEIGHT - 24 : BODY_HEIGHT - (listTop() - bodyTop());
	}

	private int contentHeight() {
		return switch (tab) {
			case SETTLEMENTS -> data.settlements().size() * rowHeight();
			case WORLD -> realms().size() * rowHeight();
			case CHRONICLE -> history().stream().mapToInt(entry -> chronicleLines(entry).size() * 9 + 5).sum();
			default -> 0;
		};
	}

	@Override
	public void tick() {
		age++;
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		// Let go of the key that opened the book: from now on it closes it.
		age = Math.max(age, KEY_PATIENCE);
		return super.keyReleased(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (searchBox != null && searchBox.isFocused() && !event.isEscape()) {
			return super.keyPressed(event);
		}

		List<Tab> tabs = tabs();
		int key = event.key();

		if (key >= InputConstants.KEY_0 && key <= InputConstants.KEY_9) {
			int number = key == InputConstants.KEY_0 ? 9 : key - InputConstants.KEY_1;

			if (number < tabs.size()) {
				open(tabs.get(number));
			}

			return true;
		}

		if (key == InputConstants.KEY_PAGEUP || key == InputConstants.KEY_PAGEDOWN) {
			open(tabs.get(Math.floorMod(tabs.indexOf(tab) + (key == InputConstants.KEY_PAGEUP ? -1 : 1), tabs.size())));
			return true;
		}

		if ((key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT) && isRuler() && tab.aboutTown() && data.settlements().size() > 1) {
			turnSettlement(key == InputConstants.KEY_LEFT ? -1 : 1);

			if (tab == Tab.SETTLEMENTS) {
				rebuildWidgets();
			}

			return true;
		}

		if (age >= KEY_PATIENCE && (KingdomsClient.isRegisterKey(event) || minecraft.options.keyInventory.matches(event))) {
			onClose();
			return true;
		}

		if (KingdomsClient.isMapKey(event)) {
			openMap();
			return true;
		}

		return super.keyPressed(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (tab.rulerOnly() && tab != Tab.ECONOMY || tab == Tab.REALM && isRuler()) {
			scroll = Math.max(0, scroll - (int) Math.signum(scrollY));
			rebuildWidgets();
			return true;
		}

		int limit = Math.max(0, contentHeight() - listHeight());
		scroll = (int) Math.clamp(scroll - scrollY * 14, 0, limit);
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}

		if (tab == Tab.ARMY) {
			ArmyPage page = armyPage();
			return page != null && page.click(event.x(), event.y());
		}

		if (tab == Tab.DIPLOMACY) {
			DiplomacyPage page = diplomacyPage();
			return page != null && page.click(event.x(), event.y());
		}

		if (tab == Tab.COURT) {
			CourtPage page = courtPage();
			return page != null && page.click(event.x(), event.y());
		}

		if (tab == Tab.PROGRESS) {
			ProgressPage page = progressPage();
			return page != null && page.click(event.x(), event.y());
		}

		boolean inside = event.x() >= bodyLeft() && event.x() < bodyLeft() + bodyWidth() && event.y() >= listTop() && event.y() < listTop() + listHeight();

		if (tab == Tab.WORLD && inside) {
			int row = (int) (event.y() - listTop() + scroll) / rowHeight();

			if (row >= 0 && row < realms().size()) {
				visit(realms().get(row), event.x() >= bodyLeft() + bodyWidth() - MAP_CORNER);
				return true;
			}
		}

		if (tab == Tab.SETTLEMENTS && inside) {
			int row = (int) (event.y() - bodyTop() + scroll) / rowHeight();

			if (row >= 0 && row < data.settlements().size()) {
				selected = row;

				if (doubleClick && isRuler()) {
					open(Tab.ECONOMY);
				} else {
					rebuildWidgets();
				}

				return true;
			}
		}

		return false;
	}

	/** What comes of clicking on a realm in the list: a talk with its ruler, or a look at where it is. */
	private void visit(Views.RealmSummary realm, boolean map) {
		if (map || !isRuler() || realm.id() == data.realm().id()) {
			showOnMap(realm.x(), realm.z());
			return;
		}

		tab = Tab.DIPLOMACY;
		scroll = 0;
		diplomacy.part = war(realm.id()) ? DiplomacyPage.Part.WAR : DiplomacyPage.Part.REALMS;
		diplomacy.realm = realm.id();
		rebuildWidgets();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// --- drawing --------------------------------------------------------------------------------

	private static String number(double value) {
		return String.format(Locale.ROOT, "%,d", Math.round(Math.floor(value + 0.001))).replace(',', '.');
	}

	private static Component signed(double value) {
		return Component.literal((value >= 0 ? "+" : "-") + String.format(Locale.ROOT, "%.1f", Math.abs(value)));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		Style.sprite(g, "panel", left(), top(), panelWidth(), HEIGHT);
		g.fill(bodyLeft() - 4, top() + 9, bodyLeft() - 3, top() + HEIGHT - 9, 0x507D5F3C);
		header(g);
		g.fill(bodyLeft(), top() + FOOTER, bodyLeft() + bodyWidth(), top() + FOOTER + 1, 0x507D5F3C);

		if (!word(g)) {
			footer(g, mouseX, mouseY);
		}

		switch (tab) {
			case REALM -> realm(g, mouseX, mouseY);
			case SETTLEMENTS -> list(g, () -> settlements(g));
			case ECONOMY -> data.books().ifPresent(books -> economy(g, books));
			case WORK -> work(g, mouseX, mouseY);
			case BUILD -> {
				BuildPage page = buildPage();

				if (page != null) {
					page.draw(g, mouseX, mouseY);
				}
			}
			case ARMY -> {
				ArmyPage page = armyPage();

				if (page != null) {
					page.draw(g, mouseX, mouseY);
				}
			}
			case DIPLOMACY -> {
				DiplomacyPage page = diplomacyPage();

				if (page != null) {
					page.draw(g, mouseX, mouseY);
				}
			}
			case COURT -> {
				CourtPage page = courtPage();

				if (page != null) {
					page.draw(g, mouseX, mouseY);
				}
			}
			case PROGRESS -> {
				ProgressPage page = progressPage();

				if (page != null) {
					page.draw(g, mouseX, mouseY);
				}
			}
			case WORLD -> {
				Style.sprite(g, "card", bodyLeft(), bodyTop() - 2, 186, 15);
				Style.icon(g, "lens", bodyLeft() + 5, bodyTop() + 2);

				if (searchBox != null && searchBox.getValue().isEmpty()) {
					g.text(font, Component.translatable("gui.kingdoms.world.search"), bodyLeft() + 20, bodyTop() + 2, Style.INK_SOFT, false);
				}

				list(g, () -> world(g, mouseX, mouseY));
			}
			case CHRONICLE -> list(g, () -> chronicle(g));
		}
	}

	/** What came of the last order, at the foot of the page. */
	private boolean word(GuiGraphicsExtractor g) {
		Component word = wordRead ? null : data.diplomacy().flatMap(DiplomacyView::word).orElse(null);

		if (word == null) {
			return false;
		}

		float size = font.width(word) <= bodyWidth() ? 1 : 0.75F;
		int y = top() + FOOTER + (size == 1 ? 7 : 4);

		for (FormattedCharSequence line : font.split(word, (int) (bodyWidth() / size)).stream().limit(2).toList()) {
			g.pose().pushMatrix();
			g.pose().translate(bodyLeft(), y);
			g.pose().scale(size);
			g.text(font, line, 0, 0, Style.BAD, false);
			g.pose().popMatrix();
			y += 8;
		}

		return true;
	}

	/** The numbers a ruler wants under his eyes on every page. */
	private void footer(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Views.Books books = data.books().orElse(null);

		if (books == null) {
			return;
		}

		double food = 0;
		double gained = 0;
		int room = 0;

		for (Views.SettlementView town : data.settlements()) {
			food += town.stock().get(Resource.FOOD.ordinal());
			gained += town.report().map(report -> report.foodProduced() - report.foodEaten()).orElse(0.0);
			room += town.capacity();
		}

		int y = top() + FOOTER + 6;
		int each = bodyWidth() / 4;
		figure(g, 0, y, "coin", number(books.treasury()), income(), mouseX, mouseY, "gui.kingdoms.footer.treasury");
		figure(g, each, y, "food", number(food), gained, mouseX, mouseY, "gui.kingdoms.footer.food");
		figure(g, 2 * each, y, "people", number(data.realm().population()) + "/" + number(room), 0, mouseX, mouseY, "gui.kingdoms.footer.people");
		figure(g, 3 * each, y, "sword", number(data.realm().soldiers()), 0, mouseX, mouseY, "gui.kingdoms.footer.soldiers");
	}

	private double income() {
		return data.settlements().stream().flatMap(town -> town.report().stream()).mapToDouble(report -> report.taxIncome() + report.trade() - report.wagesPaid() - report.upkeep() - report.works()).sum();
	}

	private void figure(GuiGraphicsExtractor g, int offset, int y, String icon, String text, double change, int mouseX, int mouseY, String hint) {
		int x = bodyLeft() + offset;
		Style.icon(g, icon, x, y);
		g.text(font, text, x + 11, y + 1, Style.INK, false);

		if (Math.abs(change) >= 0.05) {
			g.text(font, signed(change), x + 15 + font.width(text), y + 1, change < 0 ? Style.BAD : Style.GOOD, false);
		}

		if (mouseX >= x && mouseX < x + bodyWidth() / 4 && mouseY >= y - 3 && mouseY < y + 12) {
			g.setTooltipForNextFrame(font, font.split(Component.translatable(hint), 180), mouseX, mouseY);
		}
	}

	private void header(GuiGraphicsExtractor g) {
		g.pose().pushMatrix();
		g.pose().translate(bodyLeft() - 2, top() + 9);
		g.pose().scale(1.8F);
		g.item(banner, 0, 0);
		g.pose().popMatrix();

		Views.RealmSummary realm = data.realm();
		Component title = Component.translatable(realm.settlements() >= 4 ? "gui.kingdoms.empire_of" : "gui.kingdoms.realm_of", realm.name());
		g.pose().pushMatrix();
		g.pose().translate(bodyLeft() + 32, top() + 11);
		g.pose().scale(1.35F);
		g.text(font, title, 0, 0, Style.INK, false);
		g.pose().popMatrix();

		Component ruler = realm.ruler().isEmpty() ? Component.translatable("gui.kingdoms.vacant", Math.max(0, data.interregnumDays() - data.daysWithoutRuler()))
				: Component.translatable(realm.playerRuled() ? "gui.kingdoms.ruled_by_player" : "gui.kingdoms.ruled_by", realm.ruler());
		g.text(font, ruler, bodyLeft() + 32, top() + 27, realm.ruler().isEmpty() ? Style.BAD : Style.INK_SOFT, false);
		Style.right(g, font, Component.translatable("gui.kingdoms.day", data.day() + 1), bodyLeft() + bodyWidth(), top() + 27, Style.INK_SOFT);
	}

	private void stat(GuiGraphicsExtractor g, int column, int row, String icon, Component label, Component value) {
		int cell = bodyWidth() / 3;
		int x = bodyLeft() + column * cell;
		int y = bodyTop() + row * 28;
		Style.sprite(g, "card", x, y, column == 2 ? bodyWidth() - 2 * cell : cell - 3, 25);
		Style.icon(g, icon, x + 5, y + 4);
		Style.fitted(g, font, label, x + 16, y + 4, cell - 22, Style.INK_SOFT);
		Style.fitted(g, font, value, x + 5, y + 14, cell - 12, Style.INK);
	}

	private void realm(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Views.RealmSummary realm = data.realm();
		List<Views.SettlementView> settlements = data.settlements();
		if (data.books().isPresent()) {
			ownRealm(g, data.books().get(), mood(settlements), mouseX, mouseY);
			return;
		}

		String capital = settlements.stream().filter(s -> s.id() == data.capital()).map(Views.SettlementView::name).findFirst().orElse("-");
		double mood = mood(settlements);

		stat(g, 0, 0, "crown", Component.translatable("gui.kingdoms.capital"), Component.literal(capital));
		stat(g, 1, 0, "scales", Component.translatable("gui.kingdoms.culture"), Component.translatable(Culture.byId(realm.culture()).translationKey()));
		stat(g, 2, 0, "coin", Component.translatable("gui.kingdoms.treasury"),
				data.books().<Component>map(books -> Component.translatable("gui.kingdoms.coins", number(books.treasury()))).orElseGet(() -> Component.translatable("gui.kingdoms.secret")));
		stat(g, 0, 1, "people", Component.translatable("gui.kingdoms.population"), Component.literal(number(realm.population())));
		stat(g, 1, 1, "sword", Component.translatable("gui.kingdoms.soldiers"), Component.literal(number(realm.soldiers())));
		stat(g, 2, 1, "mood", Component.translatable(realm.playerRuled() ? "gui.kingdoms.settlements" : "gui.kingdoms.temperament"),
				realm.playerRuled() ? Component.literal(number(realm.settlements())) : Component.translatable("personality.kingdoms." + realm.personality()));

		if (mouseX >= bodyLeft() + bodyWidth() / 3 && mouseX < bodyLeft() + 2 * bodyWidth() / 3 && mouseY >= bodyTop() && mouseY < bodyTop() + 25) {
			g.setTooltipForNextFrame(font, font.split(Component.translatable(Trait.translationKey(Culture.byId(realm.culture()))), 200), mouseX, mouseY);
		}

		int y = bodyTop() + 60;
		gauge(g, bodyLeft(), y, bodyWidth(), "gui.kingdoms.satisfaction", mood);
		g.textWithWordWrap(font, Component.translatable("gui.kingdoms.visitor"), bodyLeft(), y + 24, bodyWidth(), Style.INK_SOFT, false);
	}

	private static double mood(List<Views.SettlementView> settlements) {
		return settlements.stream().mapToDouble(Views.SettlementView::satisfaction).average().orElse(0);
	}

	/** The first page of a ruler: how he stands, and what waits for him. */
	private void ownRealm(GuiGraphicsExtractor g, Views.Books books, double mood, int mouseX, int mouseY) {
		String culture = data.realm().culture();
		double income = income();
		stat(g, 0, 0, "crown", Component.translatable("gui.kingdoms.capital"),
				Component.literal(data.settlements().stream().filter(town -> town.id() == data.capital()).map(Views.SettlementView::name).findFirst().orElse("-")));
		stat(g, 1, 0, "flag", Component.translatable("gui.kingdoms.culture"), Component.translatable(Culture.byId(culture).translationKey()));
		stat(g, 2, 0, "coin", Component.translatable("gui.kingdoms.income"), signed(income));

		if (mouseX >= bodyLeft() + bodyWidth() / 3 && mouseX < bodyLeft() + 2 * bodyWidth() / 3 && mouseY >= bodyTop() && mouseY < bodyTop() + 25) {
			g.setTooltipForNextFrame(font, font.split(Component.translatable(Trait.translationKey(Culture.byId(culture))), 200), mouseX, mouseY);
		}

		int half = bodyWidth() / 2;
		int y = bodyTop() + 30;
		gauge(g, bodyLeft(), y, half - 6, "gui.kingdoms.satisfaction", mood);
		gauge(g, bodyLeft() + half + 6, y, half - 6, "gui.kingdoms.legitimacy", books.legitimacy());
		g.text(font, notices.isEmpty() ? Component.translatable("gui.kingdoms.notices.none") : Component.translatable("gui.kingdoms.notices", notices.size()), bodyLeft(), bodyTop() + NOTICES_TOP,
				Style.INK_SOFT, false);

		if (notices.size() > NOTICES_SHOWN) {
			Style.right(g, font, Component.translatable("gui.kingdoms.notices.more", scroll + 1, Math.min(notices.size(), scroll + NOTICES_SHOWN)), bodyLeft() + bodyWidth(), bodyTop() + NOTICES_TOP,
					Style.INK_SOFT);
		}
	}

	private void gauge(GuiGraphicsExtractor g, int x, int y, int width, String key, double percent) {
		Style.fitted(g, font, Component.translatable(key), x, y, width - 28, Style.INK);
		Style.right(g, font, Component.literal(Math.round(percent) + "%"), x + width, y, Style.INK);
		Style.bar(g, x, y + 10, width, percent / 100, Style.moodColor(percent));
	}

	private void list(GuiGraphicsExtractor g, Runnable rows) {
		g.enableScissor(bodyLeft(), listTop(), bodyLeft() + bodyWidth(), listTop() + listHeight());
		rows.run();
		g.disableScissor();
		int content = contentHeight();

		if (content > listHeight()) {
			int length = Math.max(12, listHeight() * listHeight() / content);
			int offset = (listHeight() - length) * Math.min(scroll, content - listHeight()) / (content - listHeight());
			g.fill(bodyLeft() + bodyWidth() + 2, listTop(), bodyLeft() + bodyWidth() + 4, listTop() + listHeight(), 0x40000000);
			g.fill(bodyLeft() + bodyWidth() + 2, listTop() + offset, bodyLeft() + bodyWidth() + 4, listTop() + offset + length, Style.INK_SOFT);
		}
	}

	private void settlements(GuiGraphicsExtractor g) {
		int y = bodyTop() - scroll;

		for (int i = 0; i < data.settlements().size(); i++) {
			Views.SettlementView s = data.settlements().get(i);
			int x = bodyLeft();
			Style.sprite(g, i == selected && isRuler() ? "card_selected" : "card", x, y, bodyWidth(), 37);

			if (s.id() == data.capital()) {
				Style.icon(g, "crown", x + 6, y + 5);
			}

			g.text(font, Component.literal(s.name()), x + (s.id() == data.capital() ? 17 : 6), y + 5, Style.INK, false);
			Style.right(g, font, Component.translatable("gui.kingdoms.position", s.x(), s.z()), x + bodyWidth() - 6, y + 5, Style.INK_SOFT);
			Style.fitted(g, font, Component.translatable("gui.kingdoms.arrival.detail", Component.translatable("level.kingdoms." + s.level()),
					Component.translatable(Culture.byId(s.culture()).translationKey())), x + 6, y + 15, bodyWidth() - 12, Style.INK_SOFT);
			Style.icon(g, "people", x + 6, y + 25);
			g.text(font, s.population() + "/" + s.capacity(), x + 16, y + 26, Style.INK, false);
			Style.icon(g, "sword", x + 60, y + 25);
			g.text(font, Integer.toString(s.soldiers()), x + 70, y + 26, Style.INK, false);
			Style.icon(g, "mood", x + 96, y + 25);
			Style.bar(g, x + 107, y + 25, 70, s.satisfaction() / 100, Style.moodColor(s.satisfaction()));
			Throne.Unrest unrest = Throne.Unrest.values()[s.unrest()];
			Component conqueror = conqueror(s.id());
			Style.fitted(g, font, conqueror != null ? conqueror : Component.translatable("unrest.kingdoms." + unrest.name().toLowerCase(Locale.ROOT)), x + 182, y + 26, bodyWidth() - 188,
					conqueror == null && unrest == Throne.Unrest.CALM ? Style.GOOD : Style.BAD);
			y += rowHeight();
		}
	}

	private void economy(GuiGraphicsExtractor g, Views.Books books) {
		g.text(font, Component.translatable("gui.kingdoms.taxes"), bodyLeft(), bodyTop(), Style.INK, false);
		Style.right(g, font, Component.translatable("gui.kingdoms.coins", number(books.treasury())), bodyLeft() + bodyWidth(), bodyTop(), Style.INK);
		Style.icon(g, "coin", bodyLeft() + bodyWidth() - font.width(Component.translatable("gui.kingdoms.coins", number(books.treasury()))) - 11, bodyTop() - 1);

		if (data.settlements().isEmpty()) {
			return;
		}

		Views.SettlementView s = data.settlements().get(selected);
		int y = bodyTop() + 36;
		Component name = Component.literal(s.name());
		g.text(font, name, bodyLeft() + (bodyWidth() - font.width(name)) / 2, y, Style.INK, false);
		y += 14;
		Resource[] resources = Resource.values();

		for (Resource resource : resources) {
			int x = bodyLeft() + resource.ordinal() * (bodyWidth() / resources.length);
			Style.icon(g, resource.id(), x, y);
			Style.fitted(g, font, Component.translatable(resource.translationKey()), x + 10, y, bodyWidth() / resources.length - 12, Style.INK_SOFT);
			g.text(font, number(s.stock().get(resource.ordinal())), x + 10, y + 10, Style.INK, false);
		}

		y += 24;

		if (s.report().isEmpty()) {
			g.text(font, Component.translatable("gui.kingdoms.no_report"), bodyLeft(), y, Style.INK_SOFT, false);
			return;
		}

		DayReport report = s.report().get();
		int half = bodyWidth() / 2;
		line(g, 0, y, "gui.kingdoms.report.food", signed(report.foodProduced() - report.foodEaten()), report.foodMissing() > 0);
		line(g, 0, y + 9, "gui.kingdoms.report.taxes", signed(report.taxIncome()), false);
		line(g, 0, y + 18, "gui.kingdoms.report.trade", signed(report.trade()), report.trade() < 0);
		line(g, 0, y + 27, "gui.kingdoms.report.wages", signed(-report.wagesPaid()), report.wagesPaid() + 0.01 < report.wagesDue());
		double upkeep = s.build().map(Views.BuildView::upkeep).orElse(0.0);
		line(g, 0, y + 36, "gui.kingdoms.report.upkeep", signed(-report.upkeep()), report.upkeep() <= 0 && upkeep > 0 && report.wagesPaid() > 0);
		line(g, half, y + 36, "gui.kingdoms.report.works", signed(-report.works()), false);
		line(g, half, y, "gui.kingdoms.report.mood_tax", signed(report.moodTax()), report.moodTax() < 0);
		line(g, half, y + 9, "gui.kingdoms.report.mood_hunger", signed(report.moodHunger()), report.moodHunger() < 0);
		line(g, half, y + 18, "gui.kingdoms.report.mood_wages", signed(report.moodWages()), report.moodWages() < 0);
		line(g, half, y + 27, "gui.kingdoms.report.mood_order", signed(report.moodOrder()), report.moodOrder() < 0);
	}

	private void line(GuiGraphicsExtractor g, int offset, int y, String key, Component value, boolean bad) {
		int x = bodyLeft() + offset;
		int right = x + bodyWidth() / 2 - 8;
		Style.fitted(g, font, Component.translatable(key), x, y, bodyWidth() / 2 - 12 - font.width(value), Style.INK_SOFT);
		Style.right(g, font, value, right, y, bad ? Style.BAD : Style.INK);
	}

	private int distance(Views.RealmSummary realm) {
		LocalPlayer player = minecraft.player;
		Views.RealmSummary own = data.realm();
		// From another world one can only tell how far it is from home.
		boolean here = player != null && player.level().dimension() == Level.OVERWORLD;
		return (int) Math.round(Math.hypot(realm.x() - (here ? player.getX() : own.x()), realm.z() - (here ? player.getZ() : own.z())));
	}

	/** The realms that match what is being looked for. */
	private List<Views.RealmSummary> realms() {
		String wanted = search.strip().toLowerCase(Locale.ROOT);
		Comparator<Views.RealmSummary> by = switch (order) {
			case DISTANCE -> Comparator.comparingInt(this::distance);
			case POPULATION -> Comparator.comparingInt(Views.RealmSummary::population).reversed();
			case SOLDIERS -> Comparator.comparingInt(Views.RealmSummary::soldiers).reversed();
			case NAME -> Comparator.comparing(Views.RealmSummary::name);
		};
		return data.world().stream().filter(realm -> wanted.isEmpty() || realm.name().toLowerCase(Locale.ROOT).contains(wanted) || realm.ruler().toLowerCase(Locale.ROOT).contains(wanted)
				|| Component.translatable(Culture.byId(realm.culture()).translationKey()).getString().toLowerCase(Locale.ROOT).contains(wanted)).sorted(by).toList();
	}

	private void world(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int y = listTop() - scroll;
		List<Views.RealmSummary> realms = realms();

		if (realms.isEmpty()) {
			g.text(font, Component.translatable("gui.kingdoms.world.none"), bodyLeft(), y + 4, Style.INK_SOFT, false);
		}

		for (Views.RealmSummary realm : realms) {
			int x = bodyLeft();

			if (y + rowHeight() > listTop() && y < listTop() + listHeight()) {
				boolean own = realm.id() == data.realm().id();
				boolean pointed = mouseX >= x && mouseX < x + bodyWidth() && mouseY >= Math.max(y, listTop()) && mouseY < Math.min(y + 25, listTop() + listHeight());
				Style.sprite(g, own || pointed ? "card_selected" : "card", x, y, bodyWidth(), 25);
				g.fill(x + 5, y + 5, x + 17, y + 20, 0xFF2E1E14);
				g.fill(x + 6, y + 6, x + 16, y + 13, 0xFF000000 | realm.heraldry().field().getTextureDiffuseColor());
				g.fill(x + 6, y + 13, x + 16, y + 19, 0xFF000000 | realm.heraldry().charge().getTextureDiffuseColor());
				Style.icon(g, "map", x + bodyWidth() - 13, y + 8);
				int right = x + bodyWidth() - MAP_CORNER - 2;
				Component distance = Component.translatable("gui.kingdoms.world.distance", number(distance(realm)));
				Component numbers = Component.translatable("gui.kingdoms.world.numbers", realm.population(), realm.soldiers());
				Component feeling = own ? null : feeling(realm.id());
				int taken = feeling == null ? 0 : font.width(feeling) + 8;
				int room = right - x - 30 - Math.max(font.width(numbers), font.width(distance));
				Style.right(g, font, distance, right, y + 4, Style.INK_SOFT);
				Style.right(g, font, numbers, right, y + 14, Style.INK_SOFT);
				Style.fitted(g, font, Component.literal(realm.name()), x + 22, y + 4, room - taken, Style.INK);

				if (feeling != null) {
					int trust = trust(realm.id());
					g.text(font, feeling, x + 30 + Math.min(room - taken, font.width(realm.name())), y + 4, war(realm.id()) || trust < -20 ? Style.BAD : trust >= 15 ? Style.GOOD : Style.INK_SOFT, false);
				}

				Component ruler = realm.ruler().isEmpty() ? Component.translatable("gui.kingdoms.no_ruler") : Component.literal(realm.ruler());
				Style.fitted(g, font, ruler, x + 22, y + 14, room, realm.playerRuled() ? Style.GOOD : Style.INK_SOFT);

				if (pointed) {
					boolean map = mouseX >= x + bodyWidth() - MAP_CORNER || own || !isRuler();
					g.setComponentTooltipForNextFrame(font, List.of(Component.translatable("gui.kingdoms.arrival.detail", realm.name(), Component.translatable(Culture.byId(realm.culture()).translationKey())),
							Component.translatable("gui.kingdoms.position", realm.x(), realm.z()), Component.translatable(map ? "gui.kingdoms.world.click.map" : "gui.kingdoms.world.click")), mouseX, mouseY);
				}
			}

			y += rowHeight();
		}
	}

	private boolean war(int realm) {
		return data.war().filter(war -> war.isEnemy(realm)).isPresent();
	}

	private int trust(int realm) {
		return data.diplomacy().flatMap(view -> view.neighbours().stream().filter(each -> each.id() == realm).findFirst()).map(DiplomacyView.Neighbour::trust).orElse(0);
	}

	/** How another realm feels about the reader's own. */
	private @Nullable Component feeling(int realm) {
		if (war(realm)) {
			return Component.translatable("gui.kingdoms.world.war");
		}

		return data.diplomacy().filter(view -> view.neighbours().stream().anyMatch(each -> each.id() == realm)).map(view -> Component.translatable(Relation.Mood.of(trust(realm)).translationKey()))
				.orElse(null);
	}

	/** Chronicles speak of realms, towns and rulers by name. */
	private List<ChronicleEntry> history() {
		if (!ownHistory) {
			return data.chronicle();
		}

		List<String> names = new ArrayList<>(data.settlements().stream().map(Views.SettlementView::name).toList());
		names.add(data.realm().name());
		names.add(data.realm().ruler());
		names.removeIf(String::isEmpty);
		return data.chronicle().stream().filter(entry -> entry.args().stream().anyMatch(names::contains)).toList();
	}

	private List<FormattedCharSequence> chronicleLines(ChronicleEntry entry) {
		return font.split(entry.text(), bodyWidth() - 46);
	}

	private void chronicle(GuiGraphicsExtractor g) {
		int y = listTop() - scroll + 2;

		if (history().isEmpty()) {
			g.textWithWordWrap(font, Component.translatable(ownHistory ? "gui.kingdoms.chronicle.empty.own" : "gui.kingdoms.chronicle.empty"), bodyLeft(), y, bodyWidth(), Style.INK_SOFT, false);
		}

		for (ChronicleEntry entry : history()) {
			g.text(font, Component.translatable("gui.kingdoms.day", entry.day() + 1), bodyLeft(), y, Style.BAD, false);

			for (FormattedCharSequence line : chronicleLines(entry)) {
				g.text(font, line, bodyLeft() + 44, y, Style.INK, false);
				y += 9;
			}

			y += 5;
		}
	}
}
