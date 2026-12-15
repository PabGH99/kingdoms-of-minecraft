package net.kingdomsmod.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.client.KingdomsClient;
import net.kingdomsmod.land.Deposit;
import net.kingdomsmod.land.Ground;
import net.kingdomsmod.land.Land;
import net.kingdomsmod.land.Outpost;
import net.kingdomsmod.land.Riches;
import net.kingdomsmod.land.Survey;
import net.kingdomsmod.net.MapView;
import net.kingdomsmod.net.MapView.Mover;
import net.kingdomsmod.net.MapView.PlanView;
import net.kingdomsmod.net.MapView.PostView;
import net.kingdomsmod.net.MapView.RealmView;
import net.kingdomsmod.net.MapView.RoadView;
import net.kingdomsmod.net.MapView.TownView;
import net.kingdomsmod.net.Payloads;
import net.kingdomsmod.net.Payloads.MapOrder;
import net.kingdomsmod.realm.Colonies;
import net.kingdomsmod.rule.Aim;
import net.kingdomsmod.work.Lands;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** The map of the realms (GDD ch. 16): whose land is whose, what is worth having, and who is on the road. */
public final class MapScreen extends Screen {
	private static final int SIDE = 132;
	/** Blocks for each dot of the window. */
	private static final double[] SCALES = {1, 2, 3, 4, 6, 8, 11, 16, 24};
	/** From here on there is no room for small things and for names. */
	private static final double CROWDED = 12;
	private static final double FULL = 17;
	private static final int REFRESH = 50;
	private static final int GRIP = 7;

	private enum Kind {
		PLACE,
		TOWN,
		POST,
		PLAN,
		DEPOSIT,
		COMPANY,
		OTHER
	}

	/** Something on the map; {@code id} tells it from others of its kind. */
	private record Spot(Kind kind, int id, int home, double x, double z) {
		boolean isSame(Spot other) {
			return kind == other.kind && id == other.id && home == other.home && (id != 0 || x == other.x && z == other.z);
		}
	}

	/** Where the player looked last, to come back to. */
	private static double lastX = Double.NaN;
	private static double lastZ;
	private static int lastZoom = 5;

	private final boolean fromRegister;
	private MapView data;
	private @Nullable MapCanvas canvas;
	private double centerX;
	private double centerZ;
	private int zoom = lastZoom;
	private @Nullable Spot selected;
	private boolean confirming;
	private double dragged;
	private boolean dragging;
	private int age;
	/** Height of the text in the side panel, where the buttons begin. */
	private List<Line> lines = List.of();

	private record Line(Component text, int color, int indent, @Nullable String icon) {
		Line(Component text, int color) {
			this(text, color, 0, null);
		}
	}

	/** @param fromRegister whether the player was reading the register, to which he goes back */
	public MapScreen(MapView data, boolean fromRegister) {
		super(Component.translatable("gui.kingdoms.map"));
		this.data = data;
		this.fromRegister = fromRegister;
		MapCanvas.refresh();
	}

	/** The next map opens on this place. */
	public static void aim(double x, double z) {
		lastX = x;
		lastZ = z;
		lastZoom = Math.min(lastZoom, 4);
	}

	@Override
	public void onClose() {
		super.onClose();

		if (fromRegister) {
			ClientPlayNetworking.send(new Payloads.RequestRegister());
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (super.keyPressed(event)) {
			return true;
		}

		if (minecraft.options.keyInventory.matches(event) || KingdomsClient.isMapKey(event)) {
			onClose();
			return true;
		}

		if (KingdomsClient.isRegisterKey(event)) {
			ClientPlayNetworking.send(new Payloads.RequestRegister());
			return true;
		}

		return false;
	}

	/** Fresh news for an open map. */
	public void update(MapView fresh) {
		boolean answered = fresh.word().isPresent();
		MapView before = data;
		data = answered ? fresh : new MapView(fresh.salt(), fresh.own(), fresh.realms(), fresh.towns(), fresh.posts(), fresh.plans(), fresh.deposits(), fresh.roads(), fresh.movers(), before.word());

		if (canvas != null) {
			canvas.update(data);
		}

		if (selected != null) {
			// Companies move, plans are carried out.
			Spot old = selected;
			selected = spots().stream().filter(old::isSame).findFirst().orElseGet(() ->
					spots().stream().filter(spot -> spot.kind == Kind.POST && spot.x == old.x && spot.z == old.z).findFirst().orElse(old.kind == Kind.PLACE ? old : null));
		}

		rebuildWidgets();
	}

	// --- layout ---------------------------------------------------------------------------------

	private int panelWidth() {
		return Math.min(width - 12, 520);
	}

	private int panelHeight() {
		return Math.min(height - 12, 300);
	}

	private int left() {
		return (width - panelWidth()) / 2;
	}

	private int top() {
		return (height - panelHeight()) / 2;
	}

	private int mapLeft() {
		return left() + 12;
	}

	private int mapTop() {
		return top() + 12;
	}

	private int mapWidth() {
		return panelWidth() - SIDE - 30;
	}

	private int mapHeight() {
		return panelHeight() - 24;
	}

	private int sideLeft() {
		return mapLeft() + mapWidth() + 7;
	}

	private double scale() {
		return SCALES[zoom];
	}

	private double screenX(double x) {
		return mapLeft() + mapWidth() / 2.0 + (x - centerX) / scale();
	}

	private double screenY(double z) {
		return mapTop() + mapHeight() / 2.0 + (z - centerZ) / scale();
	}

	private double worldX(double x) {
		return centerX + (x - mapLeft() - mapWidth() / 2.0) * scale();
	}

	private double worldZ(double y) {
		return centerZ + (y - mapTop() - mapHeight() / 2.0) * scale();
	}

	private boolean isOnMap(double x, double y) {
		return x >= mapLeft() && y >= mapTop() && x < mapLeft() + mapWidth() && y < mapTop() + mapHeight();
	}

	// --- looking things up ----------------------------------------------------------------------

	private @Nullable RealmView realm(int id) {
		return data.realms().stream().filter(realm -> realm.id() == id).findFirst().orElse(null);
	}

	private @Nullable TownView town(int id) {
		return data.towns().stream().filter(town -> town.id() == id).findFirst().orElse(null);
	}

	private @Nullable PostView post(int id) {
		return data.posts().stream().filter(post -> post.id() == id).findFirst().orElse(null);
	}

	private @Nullable PlanView plan(int id) {
		return data.plans().stream().filter(plan -> plan.id() == id).findFirst().orElse(null);
	}

	private @Nullable Mover mover(Spot spot) {
		return data.movers().stream().filter(mover -> mover.id() == spot.id && mover.home() == spot.home && (mover.kind() == Mover.COMPANY) == (spot.kind == Kind.COMPANY)).findFirst().orElse(null);
	}

	private boolean isOwn(int town) {
		TownView view = town(town);
		return data.own() != 0 && view != null && view.realm() == data.own();
	}

	private int color(int realm) {
		RealmView view = realm(realm);
		return 0xFF000000 | (view == null ? 0x808080 : view.color());
	}

	/** Everything there is to click, the most important first. */
	private List<Spot> spots() {
		List<Spot> spots = new ArrayList<>();
		data.movers().stream().filter(this::isOut).forEach(mover -> spots.add(new Spot(mover.kind() == Mover.COMPANY ? Kind.COMPANY : Kind.OTHER, mover.id(), mover.home(), mover.x(), mover.z())));
		data.plans().forEach(plan -> spots.add(new Spot(Kind.PLAN, plan.id(), plan.town(), plan.x(), plan.z())));
		data.posts().forEach(post -> spots.add(new Spot(Kind.POST, post.id(), 0, post.x(), post.z())));
		data.towns().forEach(town -> spots.add(new Spot(Kind.TOWN, town.id(), 0, town.x(), town.z())));
		data.deposits().stream().filter(deposit -> isVisible(deposit) && scale() < CROWDED).forEach(deposit -> spots.add(new Spot(Kind.DEPOSIT, 0, 0, deposit.x(), deposit.z())));
		return spots;
	}

	/** Companies at home are listed with their town. */
	private boolean isOut(Mover mover) {
		return mover.kind() != Mover.COMPANY || !mover.order().equals("garrison") || town(mover.home()) != null && Math.hypot(town(mover.home()).x() - mover.x(), town(mover.home()).z() - mover.z()) > 60;
	}

	private boolean isVisible(Deposit deposit) {
		return MapCanvas.ground(deposit.x(), deposit.z()) != Ground.UNKNOWN && data.posts().stream().noneMatch(post -> deposit.distanceTo(post.x(), post.z()) < 24)
				&& data.plans().stream().noneMatch(plan -> deposit.distanceTo(plan.x(), plan.z()) < 24);
	}

	private @Nullable Spot under(double x, double y) {
		return isOnMap(x, y) ? spots().stream().filter(spot -> Math.abs(screenX(spot.x) - x) <= GRIP && Math.abs(screenY(spot.z) - y) <= GRIP)
				.min(Comparator.comparingDouble(spot -> Math.hypot(screenX(spot.x) - x, screenY(spot.z) - y) + (spot.kind == Kind.DEPOSIT ? 5 : 0))).orElse(null) : null;
	}

	/** The town that would look after an outpost at a place, and whether anything speaks against it. */
	private @Nullable TownView founder(double x, double z) {
		return data.towns().stream().filter(town -> town.realm() == data.own() && town.holder() == data.own()).min(Comparator.comparingDouble(town -> Math.hypot(town.x() - x, town.z() - z))).orElse(null);
	}

	private Survey.Hurdle hurdle(TownView town, double x, double z) {
		List<Outpost> posts = data.posts().stream().map(post -> new Outpost(post.id(), post.name(), post.town(), post.x(), post.z(), null)).toList();
		List<Land.Holding> towns = data.towns().stream().map(each -> new Land.Holding(each.id(), each.realm(), each.x(), each.z(), each.reach())).toList();
		Survey.Hurdle place = Survey.hurdle(land(), town.id(), town.realm(), x, z, posts, towns, (px, pz) -> MapCanvas.ground(px, pz) == Ground.SEA);
		return place != Survey.Hurdle.NONE ? place : posts.stream().filter(post -> post.town == town.id()).count() >= Survey.limit(town.level()) ? Survey.Hurdle.LIMIT : Survey.Hurdle.NONE;
	}

	private Land land() {
		return Objects.requireNonNull(canvas).land();
	}

	// --- widgets --------------------------------------------------------------------------------

	@Override
	protected void init() {
		if (canvas == null) {
			canvas = new MapCanvas(data);

			if (Double.isNaN(lastX)) {
				home();
			} else {
				centerX = lastX;
				centerZ = lastZ;
			}
		}

		int y = mapTop() + mapHeight() - 16;
		int third = SIDE / 3;
		addRenderableWidget(new RoyalButton(sideLeft(), y, third - 2, 16, Component.literal("-"), () -> zoom(1, mapLeft() + mapWidth() / 2.0, mapTop() + mapHeight() / 2.0)));
		addRenderableWidget(new RoyalButton(sideLeft() + third, y, third - 2, 16, Component.literal("+"), () -> zoom(-1, mapLeft() + mapWidth() / 2.0, mapTop() + mapHeight() / 2.0)));
		addRenderableWidget(new RoyalButton(sideLeft() + 2 * third, y, third, 16, Component.translatable("gui.kingdoms.map.home"), () -> {
			home();
			rebuildWidgets();
		}));
		lines = describe();
		buttons(y - 20);
	}

	/** Back to the player, or to his capital if he is somewhere else altogether. */
	private void home() {
		TownView capital = data.towns().stream().filter(town -> town.realm() == data.own() && town.capital()).findFirst().orElse(data.towns().isEmpty() ? null : data.towns().getFirst());

		if (minecraft.player != null && minecraft.player.level().dimension() == Level.OVERWORLD) {
			centerX = minecraft.player.getX();
			centerZ = minecraft.player.getZ();
		} else if (capital != null) {
			centerX = capital.x();
			centerZ = capital.z();
		}
	}

	private void button(int y, int column, int columns, String key, boolean active, Runnable action) {
		int each = SIDE / columns;
		RoyalButton button = new RoyalButton(sideLeft() + column * each, y, each - (column == columns - 1 ? 0 : 2), 17, Component.translatable(key), action);
		button.active = active;
		addRenderableWidget(button);
	}

	private static void send(MapOrder.Kind kind, int a, int b, double x, double z) {
		ClientPlayNetworking.send(new MapOrder(kind, a, b, (int) Math.floor(x), (int) Math.floor(z)));
	}

	private void buttons(int y) {
		if (selected == null) {
			return;
		}

		switch (selected.kind) {
			case PLACE, DEPOSIT -> {
				TownView town = data.own() == 0 ? null : founder(selected.x, selected.z);

				if (town != null) {
					button(y, 0, 1, "gui.kingdoms.map.found", hurdle(town, selected.x, selected.z) == Survey.Hurdle.NONE, () -> send(MapOrder.Kind.FOUND, town.id(), 0, selected.x, selected.z));
				}
			}
			case PLAN -> {
				button(y, 0, 2, "gui.kingdoms.map.approve", true, () -> send(MapOrder.Kind.APPROVE, selected.id, 0, 0, 0));
				button(y, 1, 2, "gui.kingdoms.map.refuse", true, () -> send(MapOrder.Kind.REFUSE, selected.id, 0, 0, 0));
			}
			case POST -> {
				PostView post = post(selected.id);

				if (post != null && isOwn(post.town())) {
					button(y - 18, 0, 1, "gui.kingdoms.map.settle", post.settling() == 0, () -> send(MapOrder.Kind.SETTLE, post.id(), 0, 0, 0));
					button(y, 0, 1, confirming ? "gui.kingdoms.map.abandon.confirm" : "gui.kingdoms.map.abandon", true, () -> {
						if (confirming) {
							send(MapOrder.Kind.ABANDON, post.id(), 0, 0, 0);
						}

						confirming = !confirming;
						rebuildWidgets();
					});
				}
			}
			case TOWN -> {
				if (isOwn(selected.id)) {
					button(y, 0, 1, "gui.kingdoms.map.register", true, () -> ClientPlayNetworking.send(new Payloads.RequestRegister()));
				}
			}
			case COMPANY -> button(y, 0, 1, "gui.kingdoms.map.recall", true, () -> send(MapOrder.Kind.RECALL, selected.home, selected.id, 0, 0));
			case OTHER -> {
			}
		}
	}

	private void select(@Nullable Spot spot) {
		selected = spot;
		confirming = false;
		data = new MapView(data.salt(), data.own(), data.realms(), data.towns(), data.posts(), data.plans(), data.deposits(), data.roads(), data.movers(), java.util.Optional.empty());
		rebuildWidgets();
	}

	// --- the side panel -------------------------------------------------------------------------

	private static String number(double value) {
		return String.format(Locale.ROOT, "%,d", Math.round(value)).replace(',', '.');
	}

	private List<Line> describe() {
		List<Line> text = new ArrayList<>();

		if (selected == null) {
			RealmView own = realm(data.own());
			text.add(new Line(title, Style.INK));
			text.add(new Line(Component.translatable("gui.kingdoms.map.help"), Style.INK_SOFT));

			if (own != null) {
				about(text, own);
			}

			text.add(new Line(Component.translatable("gui.kingdoms.map.powers"), Style.INK));
			data.realms().stream().limit(4).forEach(realm -> text.add(new Line(Component.literal(realm.rank() + ". " + realm.name()), realm.id() == data.own() ? Style.GOOD : Style.INK_SOFT, 4, null)));
			return text;
		}

		switch (selected.kind) {
			case TOWN -> {
				TownView town = town(selected.id);

				if (town != null) {
					describe(text, town);
				}
			}
			case POST -> {
				PostView post = post(selected.id);

				if (post != null) {
					describe(text, post);
				}
			}
			case PLAN -> {
				PlanView plan = plan(selected.id);
				TownView town = plan == null ? null : town(plan.town());

				if (town != null) {
					text.add(new Line(Component.translatable("gui.kingdoms.map.plan"), Style.INK));
					text.add(new Line(Component.translatable(plan.border() ? "gui.kingdoms.map.plan.border" : "gui.kingdoms.map.plan.riches", town.name()), Style.INK_SOFT));

					if (!plan.riches().isEmpty()) {
						riches(text, Riches.byId(plan.riches()), true);
					}

					cost(text);
				}
			}
			case DEPOSIT, PLACE -> place(text);
			case COMPANY, OTHER -> {
				Mover mover = mover(selected);
				TownView home = mover == null ? null : town(mover.home());

				if (home != null) {
					describe(text, mover, home);
				}
			}
		}

		return text;
	}

	private void about(List<Line> text, RealmView realm) {
		text.add(new Line(realm.ruler().isEmpty() ? Component.translatable("gui.kingdoms.map.no_ruler") : Component.translatable(realm.playerRuled() ? "gui.kingdoms.ruled_by_player" : "gui.kingdoms.ruled_by", realm.ruler()),
				Style.INK_SOFT, 10, "crown"));
		text.add(new Line(Component.translatable("gui.kingdoms.map.rank", realm.rank(), data.realms().size()), Style.INK_SOFT, 10, "scales"));
		text.add(new Line(Component.translatable("gui.kingdoms.map.people", number(realm.population()), realm.soldiers()), Style.INK_SOFT, 10, "people"));

		if (realm.hegemon()) {
			text.add(new Line(Component.translatable("gui.kingdoms.map.hegemon"), Style.FAIR));
		}

		if (realm.crisis()) {
			text.add(new Line(Component.translatable("gui.kingdoms.map.crisis"), Style.BAD));
		}

		if (realm.bond() != MapView.Bond.OWN) {
			text.add(new Line(Component.translatable(realm.bond().translationKey()), realm.bond() == MapView.Bond.ENEMY ? Style.BAD : realm.bond() == MapView.Bond.STRANGER ? Style.INK_SOFT : Style.GOOD));

			if (!realm.aim().isEmpty()) {
				text.add(new Line(Component.translatable("gui.kingdoms.map.aim", Component.translatable("personality.kingdoms." + realm.personality()), Component.translatable(Aim.byId(realm.aim()).translationKey())), Style.INK_SOFT));
			}
		}
	}

	private void describe(List<Line> text, TownView town) {
		RealmView realm = realm(town.realm());
		text.add(new Line(Component.literal(town.name()), Style.INK));
		text.add(new Line(Component.translatable("level.kingdoms." + town.level()).append(town.capital() ? Component.translatable("gui.kingdoms.map.capital") : Component.empty()), Style.INK_SOFT));

		if (town.holder() != town.realm() && realm(town.holder()) != null) {
			text.add(new Line(Component.translatable("gui.kingdoms.war.occupied", realm(town.holder()).name()), Style.BAD));
		}

		text.add(new Line(Component.translatable("gui.kingdoms.map.province", town.land()), Style.INK_SOFT));

		if (town.contested() > 0) {
			text.add(new Line(Component.translatable("gui.kingdoms.map.province.contested", town.contested()), Style.FAIR));
		}

		if (town.control() >= 0) {
			text.add(new Line(Component.translatable("gui.kingdoms.map.mood", Math.round(town.mood())), Style.moodColor(town.mood()), 10, "mood"));
			text.add(new Line(Component.translatable("gui.kingdoms.map.control", Math.round(town.control() * 100)), town.control() > 0.85 ? Style.GOOD : town.control() > 0.65 ? Style.FAIR : Style.BAD, 10, "coin"));
			text.add(new Line(Component.translatable("gui.kingdoms.map.outposts", data.posts().stream().filter(post -> post.town() == town.id()).count(), Survey.limit(town.level())), Style.INK_SOFT, 10, "post"));
			long companies = data.movers().stream().filter(mover -> mover.kind() == Mover.COMPANY && mover.home() == town.id() && !isOut(mover)).count();

			if (companies > 0) {
				text.add(new Line(Component.translatable("gui.kingdoms.map.companies", companies), Style.INK_SOFT, 10, "sword"));
			}
		}

		Land land = land();

		for (Deposit deposit : data.deposits()) {
			Land.Claim claim = land.at(deposit.x(), deposit.z());

			if (claim != null && claim.town() == town.id() && !claim.contested() && MapCanvas.ground(deposit.x(), deposit.z()) != Ground.UNKNOWN) {
				text.add(new Line(Component.translatable(deposit.riches().translationKey()), Style.GOOD, 10, icon(deposit.riches())));
			}
		}

		if (realm != null && realm.id() != data.own()) {
			text.add(new Line(Component.translatable("gui.kingdoms.realm_of", realm.name()), Style.INK));
			about(text, realm);
		}
	}

	private void describe(List<Line> text, PostView post) {
		TownView town = town(post.town());
		RealmView realm = town == null ? null : realm(town.realm());
		text.add(new Line(Component.literal(post.name()), Style.INK));
		text.add(new Line(Component.translatable("gui.kingdoms.map.post.of", town == null ? "?" : town.name(), realm == null ? "?" : realm.name()), Style.INK_SOFT));

		if (post.progress() < 1) {
			text.add(new Line(Component.translatable("gui.kingdoms.map.post.building", Math.round(post.progress() * 100)), Style.FAIR));
		} else if (!post.riches().isEmpty()) {
			riches(text, Riches.byId(post.riches()), true);
		}

		if (post.unpaid()) {
			text.add(new Line(Component.translatable("gui.kingdoms.map.post.unpaid"), Style.BAD));
		}

		if (post.progress() >= 1 && isOwn(post.town())) {
			Colonies.Hurdle hurdle = Colonies.Hurdle.values()[post.settling()];
			text.add(new Line(Component.translatable("gui.kingdoms.map.settle.price", Colonies.COINS, Colonies.WOOD, Colonies.STONE, Colonies.FOOD, Colonies.PEOPLE), Style.INK_SOFT));

			if (hurdle != Colonies.Hurdle.NONE) {
				text.add(new Line(Component.translatable(hurdle.translationKey()), Style.BAD));
			}
		} else {
			text.add(new Line(Component.translatable("gui.kingdoms.map.post.use"), Style.INK_SOFT));
		}
	}

	private void describe(List<Line> text, Mover mover, TownView home) {
		switch (mover.kind()) {
			case Mover.COMPANY -> {
				text.add(new Line(Component.translatable("gui.kingdoms.map.company", home.name()), Style.INK));
				text.add(new Line(Component.translatable("gui.kingdoms.map.company.people", mover.count()), Style.INK_SOFT, 10, "sword"));
				text.add(new Line(Component.translatable("order.kingdoms." + mover.order()), Style.INK_SOFT));
				text.add(new Line(Component.translatable("gui.kingdoms.map.company.hint"), Style.INK_SOFT));
			}
			case Mover.ENEMY -> {
				RealmView realm = realm(home.realm());
				text.add(new Line(Component.translatable("gui.kingdoms.map.enemy", realm == null ? "?" : realm.name()), Style.BAD));
				text.add(new Line(Component.translatable("gui.kingdoms.map.company.people", mover.count()), Style.INK_SOFT, 10, "sword"));
			}
			default -> {
				text.add(new Line(Component.translatable(mover.kind() == Mover.SHIP ? "gui.kingdoms.map.ship" : "gui.kingdoms.map.caravan", home.name()), Style.INK));
				text.add(new Line(Component.literal(mover.order()), Style.INK_SOFT));
			}
		}
	}

	private static String icon(Riches riches) {
		return riches.resource() == null ? "coin" : riches.resource().id();
	}

	/** @param worked what an outpost gets out of it, instead of what it is worth to the province */
	private static void riches(List<Line> text, Riches riches, boolean worked) {
		text.add(new Line(Component.translatable(riches.translationKey()), Style.GOOD, 10, icon(riches)));

		if (worked) {
			text.add(new Line(riches.resource() == null ? Component.translatable("gui.kingdoms.map.yield.coins", number(riches.yield()))
					: Component.translatable("gui.kingdoms.map.yield", number(riches.yield()), Component.translatable(riches.resource().translationKey())), Style.INK_SOFT));
		} else if (riches.resource() != null) {
			text.add(new Line(Component.translatable("gui.kingdoms.map.boost"), Style.INK_SOFT));
		}
	}

	private static void cost(List<Line> text) {
		text.add(new Line(Component.translatable("gui.kingdoms.map.cost", Lands.COINS, Lands.WOOD, Lands.STONE), Style.INK_SOFT));
	}

	private void place(List<Line> text) {
		Land.Claim claim = land().at(selected.x, selected.z);
		RealmView realm = claim == null ? null : realm(claim.realm());
		RealmView rival = claim == null || !claim.contested() ? null : realm(claim.rival());
		TownView province = claim == null ? null : town(claim.town());
		Deposit deposit = data.deposits().stream().filter(each -> selected.kind == Kind.DEPOSIT && each.distanceTo(selected.x, selected.z) < 1).findFirst().orElse(null);

		if (deposit != null) {
			text.add(new Line(Component.translatable("gui.kingdoms.map.deposit"), Style.INK));
			riches(text, deposit.riches(), false);
		}

		if (realm == null) {
			text.add(new Line(Component.translatable("message.kingdoms.land.nobody"), Style.INK));
		} else if (rival != null) {
			text.add(new Line(Component.translatable("message.kingdoms.land.contested", realm.name(), rival.name()), Style.FAIR));
			text.add(new Line(Component.translatable("gui.kingdoms.map.contested.hint"), Style.INK_SOFT));
		} else {
			text.add(new Line(Component.translatable("gui.kingdoms.realm_of", realm.name()), Style.INK));

			if (province != null && !province.name().equals(realm.name())) {
				text.add(new Line(Component.translatable("gui.kingdoms.map.province.of", province.name()), Style.INK_SOFT));
			}

			if (realm.id() != data.own()) {
				about(text, realm);
			}
		}

		TownView town = data.own() == 0 ? null : founder(selected.x, selected.z);

		if (town != null) {
			Survey.Hurdle hurdle = hurdle(town, selected.x, selected.z);

			if (hurdle == Survey.Hurdle.NONE) {
				text.add(new Line(Component.translatable("gui.kingdoms.map.founder", town.name()), Style.INK_SOFT));
				cost(text);
			} else if (hurdle != Survey.Hurdle.FOREIGN || deposit != null) {
				text.add(new Line(hurdle(hurdle, town), Style.INK_SOFT));
			}
		}
	}

	private static Component hurdle(Survey.Hurdle hurdle, TownView town) {
		return Component.translatable("gui.kingdoms.map.hurdle." + hurdle.name().toLowerCase(Locale.ROOT), town.name(), Lands.COINS, Lands.WOOD, Lands.STONE, Survey.limit(town.level()));
	}

	// --- input ----------------------------------------------------------------------------------

	private void zoom(int steps, double x, double y) {
		double atX = worldX(x);
		double atZ = worldZ(y);
		zoom = Math.clamp(zoom + steps, 0, SCALES.length - 1);
		// What is under the mouse stays there.
		centerX += atX - worldX(x);
		centerZ += atZ - worldZ(y);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (isOnMap(x, y) && scrollY != 0) {
			zoom(scrollY > 0 ? -1 : 1, x, y);
			return true;
		}

		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}

		if (!isOnMap(event.x(), event.y())) {
			return false;
		}

		if (event.button() == 1) {
			order(event.x(), event.y());
		} else {
			dragging = true;
			dragged = 0;
		}

		return true;
	}

	/** The right button sends the chosen company somewhere, to a town or an outpost if there is one. */
	private void order(double x, double y) {
		if (selected == null) {
			return;
		}

		Spot company = selected;

		if (company.kind == Kind.TOWN && isOwn(company.id)) {
			// With a town chosen, the first of its companies at home goes.
			Mover ready = data.movers().stream().filter(mover -> mover.kind() == Mover.COMPANY && mover.home() == selected.id && !isOut(mover)).findFirst().orElse(null);
			company = ready == null ? company : new Spot(Kind.COMPANY, ready.id(), ready.home(), ready.x(), ready.z());
		}

		if (company.kind == Kind.COMPANY) {
			Spot goal = under(x, y);
			boolean place = goal == null || goal.kind == Kind.COMPANY || goal.kind == Kind.OTHER;
			send(MapOrder.Kind.SEND, company.home, company.id, place ? worldX(x) : goal.x, place ? worldZ(y) : goal.z);
			selected = company;
		}
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging) {
			dragged += Math.abs(dx) + Math.abs(dy);
			centerX = Math.clamp(centerX - dx * scale(), -3e7, 3e7);
			centerZ = Math.clamp(centerZ - dy * scale(), -3e7, 3e7);
			return true;
		}

		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging) {
			dragging = false;

			if (dragged < 4 && isOnMap(event.x(), event.y())) {
				Spot spot = under(event.x(), event.y());
				select(spot != null ? spot : new Spot(Kind.PLACE, 0, 0, Math.floor(worldX(event.x())), Math.floor(worldZ(event.y()))));
			}

			return true;
		}

		return super.mouseReleased(event);
	}

	@Override
	public void tick() {
		if (++age % REFRESH == 0 && ClientPlayNetworking.canSend(Payloads.RequestMap.TYPE)) {
			ClientPlayNetworking.send(new Payloads.RequestMap(true));
		}
	}

	@Override
	public void removed() {
		lastX = centerX;
		lastZ = centerZ;
		lastZoom = zoom;

		if (canvas != null) {
			canvas.close();
			canvas = null;
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	public static void receive(Payloads.MapSheet sheet) {
		MapCanvas.receive(sheet);
	}

	/** Another world, another map. */
	public static void forget() {
		lastX = Double.NaN;
		MapCanvas.forget();
	}

	// --- for tests ------------------------------------------------------------------------------

	/** Shows a place and chooses whatever is there. */
	public void look(double x, double z, int zoom) {
		this.zoom = Math.clamp(zoom, 0, SCALES.length - 1);
		centerX = x;
		centerZ = z;
		Spot spot = under(screenX(x), screenY(z));
		select(spot != null ? spot : new Spot(Kind.PLACE, 0, 0, x, z));
	}

	/** Shows a place and leaves the choice as it is. */
	public void move(double x, double z) {
		centerX = x;
		centerZ = z;
	}

	public double middleX() {
		return mapLeft() + mapWidth() / 2.0;
	}

	public double middleY() {
		return mapTop() + mapHeight() / 2.0;
	}

	// --- drawing --------------------------------------------------------------------------------

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);

		if (canvas == null) {
			return;
		}

		Style.sprite(g, "panel", left(), top(), panelWidth(), panelHeight());
		int x = mapLeft();
		int y = mapTop();
		canvas.draw(clip(g), x, y, mapWidth(), mapHeight(), centerX, centerZ, scale());
		roads(g);
		goals(g);

		if (scale() < CROWDED) {
			data.deposits().stream().filter(this::isVisible).forEach(deposit -> small(g, icon(deposit.riches()), deposit.x(), deposit.z(), 0xB0FFFFFF));
		}

		data.posts().forEach(post -> post(g, post));
		data.towns().forEach(town -> town(g, town));
		data.plans().forEach(plan -> mark(g, "plan", plan.x(), plan.z(), -1));
		data.movers().stream().filter(this::isOut).forEach(mover -> mark(g, switch (mover.kind()) {
			case Mover.COMPANY -> "company";
			case Mover.ENEMY -> "enemy";
			case Mover.SHIP -> "ship";
			default -> "caravan";
		}, mover.x(), mover.z(), mover.kind() == Mover.COMPANY ? 0xFF000000 | 0xFFFFFF : -1));
		player(g);
		ring(g);
		g.disableScissor();
		g.outline(x - 1, y - 1, mapWidth() + 2, mapHeight() + 2, Style.INK);
		side(g);
		hints(g, mouseX, mouseY);
	}

	private GuiGraphicsExtractor clip(GuiGraphicsExtractor g) {
		g.enableScissor(mapLeft(), mapTop(), mapLeft() + mapWidth(), mapTop() + mapHeight());
		return g;
	}

	private void mark(GuiGraphicsExtractor g, String icon, double x, double z, int color) {
		Style.sprite(g, "icon/" + icon, (int) Math.round(screenX(x)) - 4, (int) Math.round(screenY(z)) - 4, 8, 8, color);
	}

	private void small(GuiGraphicsExtractor g, String icon, double x, double z, int color) {
		mark(g, icon, x, z, color);
	}

	private void roads(GuiGraphicsExtractor g) {
		for (RoadView road : data.roads()) {
			for (int i = 0; i + 3 < road.points().size(); i += 2) {
				dots(g, road.points().get(i), road.points().get(i + 1), road.points().get(i + 2), road.points().get(i + 3), road.done() ? 2 : 5, road.done() ? 0xD06B4A2B : 0x806B4A2B);
			}
		}
	}

	private void dots(GuiGraphicsExtractor g, double fromX, double fromZ, double toX, double toZ, int step, int color) {
		double x0 = screenX(fromX);
		double y0 = screenY(fromZ);
		double x1 = screenX(toX);
		double y1 = screenY(toZ);
		double length = Math.hypot(x1 - x0, y1 - y0);

		// Nobody needs a thousand dots outside the window.
		for (double way = 0; way < Math.min(length, 4000); way += step) {
			int x = (int) (x0 + (x1 - x0) * way / length);
			int y = (int) (y0 + (y1 - y0) * way / length);

			if (isOnMap(x, y)) {
				g.fill(x, y, x + 1, y + 1, color);
			}
		}
	}

	/** Where companies are heading. */
	private void goals(GuiGraphicsExtractor g) {
		for (Mover mover : data.movers()) {
			if (mover.kind() == Mover.COMPANY && Math.hypot(mover.goalX() - mover.x(), mover.goalZ() - mover.z()) > 20) {
				dots(g, mover.x(), mover.z(), mover.goalX(), mover.goalZ(), 4, 0xFFB3262F);
				int x = (int) screenX(mover.goalX());
				int y = (int) screenY(mover.goalZ());
				g.fill(x - 1, y - 1, x + 2, y + 2, 0xFFB3262F);
			}
		}
	}

	private void post(GuiGraphicsExtractor g, PostView post) {
		TownView town = town(post.town());
		mark(g, post.progress() < 1 ? "site" : "post", post.x(), post.z(), town == null ? -1 : color(town.realm()));
	}

	private void town(GuiGraphicsExtractor g, TownView town) {
		int x = (int) Math.round(screenX(town.x()));
		int y = (int) Math.round(screenY(town.z()));

		if (!isOnMap(x, y) && !isOnMap(x + 40, y) && !isOnMap(x - 40, y)) {
			return;
		}

		String icon = town.level() >= 3 ? "city" : town.level() >= 1 ? "town" : "village";
		Style.sprite(g, "icon/" + icon, x - 6, y - 6, 12, 12, color(town.realm()));

		if (town.capital()) {
			Style.icon(g, "crown", x - 4, y - 14);
		}

		if (town.holder() != town.realm()) {
			Style.sprite(g, "icon/flag", x + 4, y - 9, 8, 8, color(town.holder()));
		}

		if (scale() < FULL) {
			label(g, town.name(), x, y + 7, town.realm() == data.own() ? Style.GOLD : Style.CREAM);
		}
	}

	/** Small letters with a dark edge, readable on any ground. */
	private void label(GuiGraphicsExtractor g, String text, int x, int y, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(0.75F);
		int left = -font.width(text) / 2;

		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				if (dx != 0 || dy != 0) {
					g.text(font, text, left + dx, dy, 0xC03A2414, false);
				}
			}
		}

		g.text(font, text, left, 0, color, false);
		g.pose().popMatrix();
	}

	private void player(GuiGraphicsExtractor g) {
		if (minecraft.player == null || minecraft.player.level().dimension() != Level.OVERWORLD) {
			return;
		}

		g.pose().pushMatrix();
		g.pose().translate((float) screenX(minecraft.player.getX()), (float) screenY(minecraft.player.getZ()));
		g.pose().rotate((float) Math.toRadians(minecraft.player.getYRot() + 180));
		Style.sprite(g, "icon/player", -4, -4, 8, 8);
		g.pose().popMatrix();
	}

	private void ring(GuiGraphicsExtractor g) {
		if (selected == null) {
			return;
		}

		int x = (int) Math.round(screenX(selected.x));
		int y = (int) Math.round(screenY(selected.z));
		int size = selected.kind == Kind.TOWN ? 9 : selected.kind == Kind.PLACE ? 3 : 7;
		g.outline(x - size, y - size, size * 2, size * 2, Style.GOLD);
		g.outline(x - size - 1, y - size - 1, size * 2 + 2, size * 2 + 2, 0xA03A2414);
	}

	private void side(GuiGraphicsExtractor g) {
		int x = sideLeft();
		int y = mapTop();
		int bottom = mapTop() + mapHeight() - 40;
		RealmView realm = selected == null ? realm(data.own()) : switch (selected.kind) {
			case TOWN -> town(selected.id) == null ? null : realm(town(selected.id).realm());
			case POST -> post(selected.id) == null || town(post(selected.id).town()) == null ? null : realm(town(post(selected.id).town()).realm());
			case PLACE, DEPOSIT -> {
				Land.Claim claim = land().at(selected.x, selected.z);
				yield claim == null ? null : realm(claim.realm());
			}
			default -> null;
		};
		int room = SIDE;

		if (realm != null && minecraft.level != null) {
			ItemStack banner = realm.heraldry().toBanner(minecraft.level.registryAccess());
			g.item(banner, x + SIDE - 17, y - 2);
			room -= 18;
		}

		g.enableScissor(x, y, x + SIDE, bottom);

		for (int i = 0; i < lines.size() && y < bottom; i++) {
			Line line = lines.get(i);

			if (line.icon != null) {
				Style.icon(g, line.icon, x, y);
			}

			for (FormattedCharSequence row : font.split(line.text, (y < mapTop() + 14 ? room : SIDE) - line.indent)) {
				g.text(font, row, x + line.indent, y, line.color, false);
				y += 9;
			}

			y += 2;
		}

		g.disableScissor();

		data.word().ifPresent(word -> {
			for (FormattedCharSequence each : font.split(word, mapWidth() - 20)) {
				int wide = font.width(each) + 10;
				int x0 = mapLeft() + (mapWidth() - wide) / 2;
				g.fill(x0, mapTop() + 3, x0 + wide, mapTop() + 15, 0xD03A2414);
				g.text(font, each, x0 + 5, mapTop() + 5, Style.CREAM, false);
				break;
			}
		});
	}

	private void hints(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (!isOnMap(mouseX, mouseY) || dragging) {
			return;
		}

		label(g, (int) worldX(mouseX) + ", " + (int) worldZ(mouseY), mapLeft() + 30, mapTop() + mapHeight() - 9, Style.CREAM);
		Spot spot = under(mouseX, mouseY);

		if (spot == null) {
			return;
		}

		Component name = switch (spot.kind) {
			case TOWN -> town(spot.id) == null ? null : Component.translatable("gui.kingdoms.map.tip.town", town(spot.id).name(), realm(town(spot.id).realm()) == null ? "?" : realm(town(spot.id).realm()).name());
			case POST -> post(spot.id) == null ? null : Component.translatable("gui.kingdoms.map.tip.post", post(spot.id).name());
			case PLAN -> Component.translatable("gui.kingdoms.map.plan");
			case DEPOSIT -> data.deposits().stream().filter(deposit -> deposit.distanceTo(spot.x, spot.z) < 1).findFirst().map(deposit -> Component.translatable(deposit.riches().translationKey())).orElse(null);
			case COMPANY -> town(spot.home) == null ? null : Component.translatable("gui.kingdoms.map.company", town(spot.home).name());
			case OTHER -> {
				Mover mover = mover(spot);
				yield mover == null || town(mover.home()) == null ? null
						: Component.translatable(mover.kind() == Mover.ENEMY ? "gui.kingdoms.map.tip.enemy" : mover.kind() == Mover.SHIP ? "gui.kingdoms.map.ship" : "gui.kingdoms.map.caravan", town(mover.home()).name());
			}
			case PLACE -> null;
		};

		if (name != null) {
			g.setTooltipForNextFrame(font, name, mouseX, mouseY);
		}
	}
}
