package net.kingdomsmod.net;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.JavaOps;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.kingdomsmod.army.Army;
import net.kingdomsmod.army.Contract;
import net.kingdomsmod.army.Formation;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.build.Building;
import net.kingdomsmod.build.Project;
import net.kingdomsmod.build.Proposal;
import net.kingdomsmod.court.Captive;
import net.kingdomsmod.court.Court;
import net.kingdomsmod.court.CourtBook;
import net.kingdomsmod.court.Faith;
import net.kingdomsmod.court.Mission;
import net.kingdomsmod.court.Noble;
import net.kingdomsmod.court.Suit;
import net.kingdomsmod.diplomacy.Broker;
import net.kingdomsmod.diplomacy.Deal;
import net.kingdomsmod.diplomacy.Offer;
import net.kingdomsmod.diplomacy.Pact;
import net.kingdomsmod.diplomacy.TradeContract;
import net.kingdomsmod.diplomacy.Treaty;
import net.kingdomsmod.labour.Orders;
import net.kingdomsmod.labour.Priority;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.config.Setting;
import net.kingdomsmod.realm.Colonies;
import net.kingdomsmod.realm.Government;
import net.kingdomsmod.progress.Happening;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.Specialization;
import net.kingdomsmod.rule.TaxLevel;
import net.kingdomsmod.work.Commerce;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.Courts;
import net.kingdomsmod.work.Diplomacy;
import net.kingdomsmod.work.Goods;
import net.kingdomsmod.work.Labour;
import net.kingdomsmod.work.Events;
import net.kingdomsmod.work.Military;
import net.kingdomsmod.work.Scholars;
import net.kingdomsmod.work.Prisons;
import net.kingdomsmod.work.Spies;
import net.kingdomsmod.work.Wars;
import net.kingdomsmod.work.Weddings;
import net.kingdomsmod.work.Profession;
import net.kingdomsmod.war.Cause;
import net.kingdomsmod.war.Terms;
import net.kingdomsmod.war.War;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.kingdomsmod.land.LandBook;
import net.kingdomsmod.land.Outpost;
import net.kingdomsmod.land.Survey;
import net.kingdomsmod.work.Atlas;
import net.kingdomsmod.work.Cartographer;
import net.kingdomsmod.work.Lands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

public final class KingdomsNetwork {
	private static final int MAX_EMERALDS = 64 * 36;
	/** The register grows with the known world, beyond the usual payload limit. */
	private static final int REGISTER_LIMIT = 4 * 1024 * 1024;

	/** Sheets of the map from the middle of the world. */
	private static final int MAP_LIMIT = 1000;

	private KingdomsNetwork() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().registerLarge(Payloads.OpenRegister.TYPE, Payloads.OpenRegister.CODEC, REGISTER_LIMIT);
		PayloadTypeRegistry.clientboundPlay().register(Payloads.DayNews.TYPE, Payloads.DayNews.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Payloads.ShowOptions.TYPE, Payloads.ShowOptions.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.OptionOrder.TYPE, Payloads.OptionOrder.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Payloads.OptionOrder.TYPE, (payload, context) -> options(context.player(), payload));
		PayloadTypeRegistry.clientboundPlay().register(Payloads.Arrival.TYPE, Payloads.Arrival.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Payloads.ChooseCulture.TYPE, Payloads.ChooseCulture.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Payloads.OpenWarehouse.TYPE, Payloads.OpenWarehouse.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Payloads.ShowMap.TYPE, Payloads.ShowMap.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Payloads.MapSheet.TYPE, Payloads.MapSheet.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.RequestMap.TYPE, Payloads.RequestMap.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.RequestSheet.TYPE, Payloads.RequestSheet.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.MapOrder.TYPE, Payloads.MapOrder.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.WorkOrder.TYPE, Payloads.WorkOrder.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.BuildOrder.TYPE, Payloads.BuildOrder.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.ArmyOrder.TYPE, Payloads.ArmyOrder.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.DiplomacyOrder.TYPE, Payloads.DiplomacyOrder.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.WarOrder.TYPE, Payloads.WarOrder.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.CourtOrder.TYPE, Payloads.CourtOrder.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.ProgressOrder.TYPE, Payloads.ProgressOrder.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.WarehouseOrder.TYPE, Payloads.WarehouseOrder.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.RequestRegister.TYPE, Payloads.RequestRegister.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.Decree.TYPE, Payloads.Decree.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.RenameOrder.TYPE, Payloads.RenameOrder.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Payloads.RequestMap.TYPE, (payload, context) -> openMap(context.player(), Optional.empty(), payload.refresh()));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.RequestSheet.TYPE, (payload, context) -> sendSheet(context.player(), payload.x(), payload.z()));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.MapOrder.TYPE, (payload, context) -> plan(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.RequestRegister.TYPE, (payload, context) -> openOwnRegister(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.RenameOrder.TYPE, (payload, context) -> {
			Realm realm = KingdomsState.get(context.player().level().getServer()).realmRuledBy(context.player().getUUID());

			if (realm != null) {
				Government.rename(context.player(), realm, payload.settlement(), payload.name());
				openRegister(context.player(), realm);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(Payloads.Decree.TYPE, (payload, context) -> carryOut(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.WorkOrder.TYPE, (payload, context) -> organise(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.BuildOrder.TYPE, (payload, context) -> build(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.ArmyOrder.TYPE, (payload, context) -> command(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.DiplomacyOrder.TYPE, (payload, context) -> negotiate(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.WarOrder.TYPE, (payload, context) -> wage(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.CourtOrder.TYPE, (payload, context) -> reign(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.ProgressOrder.TYPE, (payload, context) -> advance(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.WarehouseOrder.TYPE, (payload, context) -> handleGoods(context.player(), payload));
	}

	public static void openRegister(ServerPlayer player, Realm realm) {
		openRegister(player, realm, 0);
	}

	/** Opens the register on the army of one settlement. */
	public static void openArmy(ServerPlayer player, Realm realm, Settlement settlement) {
		openRegister(player, realm, settlement.id);
	}

	/** Opens a ruler's own register on his dealings with another realm. */
	public static void openDiplomacy(ServerPlayer player, Realm own, Realm other) {
		openRegister(player, own, 0, other.id, Optional.empty());
	}

	/** Opens a ruler's register on somebody of his court. */
	public static void openCourt(ServerPlayer player, Realm realm, int person) {
		if (ServerPlayNetworking.canSend(player, Payloads.OpenRegister.TYPE)) {
			ServerPlayNetworking.send(player, new Payloads.OpenRegister(Views.register(player, realm, 0, 0, person, Optional.empty()), ""));
		}
	}

	/** Opens a ruler's register on one of its pages. */
	public static boolean openPage(ServerPlayer player, String page) {
		Realm realm = KingdomsState.get(player.level().getServer()).realmRuledBy(player.getUUID());

		if (realm == null || !ServerPlayNetworking.canSend(player, Payloads.OpenRegister.TYPE)) {
			return false;
		}

		ServerPlayNetworking.send(player, new Payloads.OpenRegister(Views.register(player, realm, 0, 0, 0, Optional.empty()), page));
		return true;
	}

	/** Whoever plays alone, and the operators of a server, may change the rules of the world. */
	private static boolean mayChangeRules(ServerPlayer player) {
		return player.level().getServer().isSingleplayerOwner(player.nameAndId()) || Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack());
	}

	private static void options(ServerPlayer player, Payloads.OptionOrder order) {
		boolean allowed = mayChangeRules(player);

		if (allowed && order.setting() >= 0 && order.setting() < Setting.values().length && Setting.values()[order.setting()].set(order.value())) {
			KingdomsConfig.save();
		}

		if (ServerPlayNetworking.canSend(player, Payloads.ShowOptions.TYPE)) {
			ServerPlayNetworking.send(player, new Payloads.ShowOptions(Setting.all(), allowed));
		}
	}

	private static void openRegister(ServerPlayer player, Realm realm, int focus) {
		openRegister(player, realm, focus, 0, Optional.empty());
	}

	private static void openRegister(ServerPlayer player, Realm realm, int focus, int foreign, Optional<Component> word) {
		if (ServerPlayNetworking.canSend(player, Payloads.OpenRegister.TYPE)) {
			ServerPlayNetworking.send(player, new Payloads.OpenRegister(Views.register(player, realm, focus, foreign, 0, word), ""));
		}
	}

	// --- the map --------------------------------------------------------------------------------

	public static void openMap(ServerPlayer player) {
		openMap(player, Optional.empty(), false);
	}

	private static void openMap(ServerPlayer player, Optional<Component> word, boolean refresh) {
		if (ServerPlayNetworking.canSend(player, Payloads.ShowMap.TYPE)) {
			ServerPlayNetworking.send(player, new Payloads.ShowMap(MapView.of(player, word), refresh));
		}
	}

	private static void sendSheet(ServerPlayer player, int x, int z) {
		// The world ends somewhere, and so do maps.
		if (Math.abs(x) <= MAP_LIMIT && Math.abs(z) <= MAP_LIMIT) {
			Cartographer.ask(player, x, z, ground -> {
				if (!player.hasDisconnected() && ServerPlayNetworking.canSend(player, Payloads.MapSheet.TYPE)) {
					ServerPlayNetworking.send(player, new Payloads.MapSheet(x, z, ground));
				}
			});
		}
	}

	private static void plan(ServerPlayer player, Payloads.MapOrder order) {
		MinecraftServer server = player.level().getServer();
		KingdomsState state = KingdomsState.get(server);

		Optional<Component> word = switch (order.kind()) {
			case FOUND -> {
				Settlement town = freeSettlement(player, order.a());
				yield town == null ? Optional.empty() : answer(Lands.found(server, state, town, order.x(), order.z()), town);
			}
			case APPROVE, REFUSE -> {
				LandBook.Plan plan = state.lands().plan(order.a());
				Settlement town = plan == null ? null : freeSettlement(player, plan.town());

				if (town == null) {
					yield Optional.empty();
				}

				if (order.kind() == Payloads.MapOrder.Kind.APPROVE) {
					yield answer(Lands.found(server, state, town, plan.x(), plan.z()), town);
				}

				state.lands().refuse(plan);
				yield Optional.empty();
			}
			case ABANDON -> {
				Outpost post = state.lands().outpost(order.a());

				if (post != null && freeSettlement(player, post.town) != null) {
					Lands.abandon(server, state, post);
				}

				yield Optional.empty();
			}
			case SETTLE -> {
				Outpost post = state.lands().outpost(order.a());

				if (post == null || freeSettlement(player, post.town) == null) {
					yield Optional.empty();
				}

				Colonies.Hurdle hurdle = Colonies.hurdle(state, post);
				yield Colonies.found(server, state, post).<Component>map(town -> Component.translatable("gui.kingdoms.map.settled", town.name)).or(() -> Optional.of(Component.translatable(hurdle.translationKey())));
			}
			case SEND, RECALL -> {
				Settlement home = freeSettlement(player, order.a());
				Squad squad = home == null ? null : home.army.squad(order.b());

				if (squad == null) {
					yield Optional.empty();
				}

				Realm realm = state.realmOf(home);
				Settlement goal = order.kind() == Payloads.MapOrder.Kind.RECALL ? home
						: state.settlements().stream().filter(town -> town.covers(new BlockPos(order.x(), town.site.center().getY(), order.z()))).findFirst().orElse(null);
				boolean done = goal == home ? Military.command(state, realm, home, squad, Squad.Order.GARRISON, null, 0, null)
						: goal != null ? Military.command(state, realm, home, squad, Squad.Order.MARCH, null, 0, goal)
						: !Atlas.isSea(new BlockPos(order.x(), 64, order.z())) && Military.command(state, realm, home, squad, Squad.Order.HOLD, new BlockPos(order.x(), 64, order.z()), squad.yaw, null);
				yield Optional.of(Component.translatable(done ? "gui.kingdoms.map.sent" : "gui.kingdoms.map.not_sent"));
			}
		};

		state.setDirty();
		openMap(player, word, true);
	}

	private static Optional<Component> answer(Survey.Hurdle hurdle, Settlement town) {
		return Optional.of(Component.translatable("gui.kingdoms.map.hurdle." + hurdle.name().toLowerCase(java.util.Locale.ROOT), town.name, Lands.COINS, Lands.WOOD, Lands.STONE, Survey.limit(town.level.index())));
	}

	public static void openWarehouse(ServerPlayer player, Settlement settlement) {
		if (ServerPlayNetworking.canSend(player, Payloads.OpenWarehouse.TYPE)) {
			ServerPlayNetworking.send(player, new Payloads.OpenWarehouse(Views.warehouse(player, settlement)));
		}
	}

	public static void askCulture(ServerPlayer player, Realm realm) {
		if (ServerPlayNetworking.canSend(player, Payloads.ChooseCulture.TYPE)) {
			ServerPlayNetworking.send(player, new Payloads.ChooseCulture(realm.name, realm.culture.id()));
		}
	}

	public static void announceArrival(ServerPlayer player, Realm realm, Settlement settlement) {
		if (ServerPlayNetworking.canSend(player, Payloads.Arrival.TYPE)) {
			ServerPlayNetworking.send(player, new Payloads.Arrival(settlement.name, realm.name, realm.ruler == null ? "" : realm.ruler.fullName(), settlement.culture.id(),
					settlement.level.index(), realm.isRuledBy(player.getUUID()), settlement.heraldry));
		}
	}

	/** Rulers get their own books; everybody else learns about the place they are standing in. */
	public static void openOwnRegister(ServerPlayer player) {
		KingdomsState state = KingdomsState.get(player.level().getServer());
		Realm realm = state.realmRuledBy(player.getUUID());

		if (realm == null && player.level().dimension() == Level.OVERWORLD) {
			Settlement settlement = state.settlementAt(player.blockPosition());
			realm = settlement == null ? null : state.realmOf(settlement);
		}

		if (realm == null) {
			player.sendOverlayMessage(Component.translatable("message.kingdoms.register.nowhere"));
		} else {
			openRegister(player, realm);
		}
	}

	/** The settlement named in a message, if the sender rules it. */
	private static @Nullable Settlement ownSettlement(ServerPlayer player, int id) {
		KingdomsState state = KingdomsState.get(player.level().getServer());
		Settlement settlement = state.settlement(id);
		return settlement != null && state.realmOf(settlement).isRuledBy(player.getUUID()) ? settlement : null;
	}

	/** The same, if it is not in the hands of an enemy at the moment: there nobody listens to him. */
	private static @Nullable Settlement freeSettlement(ServerPlayer player, int id) {
		Settlement settlement = ownSettlement(player, id);
		KingdomsState state = KingdomsState.get(player.level().getServer());

		if (settlement != null && state.isOccupied(settlement)) {
			player.sendSystemMessage(Component.translatable("message.kingdoms.war.occupied", settlement.name, state.holder(settlement).name));
			return null;
		}

		return settlement;
	}

	private static void organise(ServerPlayer player, Payloads.WorkOrder order) {
		Settlement settlement = freeSettlement(player, order.settlement());

		if (settlement == null) {
			return;
		}

		MinecraftServer server = player.level().getServer();
		KingdomsState state = KingdomsState.get(server);
		Orders now = settlement.workforce.orders(order.trade());

		switch (order.kind()) {
			case PRIORITY -> Labour.order(server, settlement, order.trade(), new Orders(Priority.byIndex(order.value()), now.wanted(), now.funding()));
			case WANTED -> Labour.order(server, settlement, order.trade(), new Orders(now.priority(), order.value(), now.funding()));
			case FUNDING -> Labour.order(server, settlement, order.trade(), new Orders(now.priority(), now.wanted(), order.value()));
			case EXPEDITION -> Labour.sendExpedition(server, settlement, order.trade()).ifPresentOrElse(
					party -> player.sendSystemMessage(Component.translatable("message.kingdoms.expedition.departed", Profession.plural(party.trade), settlement.name, party.x, party.z, party.days)),
					() -> player.sendSystemMessage(Component.translatable("message.kingdoms.expedition.impossible", Profession.plural(order.trade()), settlement.name)));
		}

		state.setDirty();
		openRegister(player, state.realmOf(settlement));
	}

	private static void build(ServerPlayer player, Payloads.BuildOrder order) {
		Settlement settlement = freeSettlement(player, order.settlement());

		if (settlement == null) {
			return;
		}

		MinecraftServer server = player.level().getServer();
		KingdomsState state = KingdomsState.get(server);
		Realm realm = state.realmOf(settlement);
		Proposal proposal = settlement.works.proposal(order.value());

		switch (order.kind()) {
			case APPROVE -> {
				if (proposal != null) {
					Construction.authorise(server, realm, settlement, proposal.type(), proposal.building());
				}
			}
			case REFUSE -> {
				if (proposal != null) {
					settlement.works.refuse(proposal);
				}
			}
			case BUILD -> Construction.authorise(server, realm, settlement, order.target(), 0);
			case IMPROVE -> {
				Building building = settlement.works.building(order.value());

				if (building != null) {
					Construction.authorise(server, realm, settlement, building.type, building.id);
				}
			}
			case CANCEL -> {
				Project project = settlement.works.project(order.value());

				if (project != null) {
					Construction.cancel(realm, settlement, project);
				}
			}
			case SPECIALIZE -> Specialization.CODEC.parse(JavaOps.INSTANCE, order.target()).result().ifPresent(to -> Construction.shift(realm, settlement, to));
		}

		state.setDirty();
		openRegister(player, realm);
	}

	private static void command(ServerPlayer player, Payloads.ArmyOrder order) {
		MinecraftServer server = player.level().getServer();
		KingdomsState state = KingdomsState.get(server);

		if (order.kind() == Payloads.ArmyOrder.Kind.RALLY) {
			Realm own = state.realmRuledBy(player.getUUID());

			if (own == null) {
				player.sendOverlayMessage(Component.translatable("message.kingdoms.rally.no_realm"));
			} else if (player.level().dimension() == Level.OVERWORLD) {
				Military.rally(player, own);
			}

			return;
		}

		// Companies in the field obey even if their town has been taken.
		Settlement settlement = order.kind() == Payloads.ArmyOrder.Kind.COMMAND ? ownSettlement(player, order.settlement()) : freeSettlement(player, order.settlement());

		if (settlement == null) {
			return;
		}

		Realm realm = state.realmOf(settlement);
		Army army = settlement.army;
		Army.Conditions town = Military.conditions(realm, settlement);
		Squad squad = army.squad(order.value());
		Contract contract = army.contract(order.value());

		switch (order.kind()) {
			case QUOTA -> army.setQuota(Math.min(order.value(), town.places()));
			case TRAIN -> Military.train(state, realm, settlement, order.target());
			case FORM -> army.form(town.level(), Military.units(), Army.SQUAD_SIZE / 2);
			case GENERAL -> army.appointGeneral();
			case HIRE -> Military.hire(server, realm, settlement);
			case COMMAND -> {
				Squad.Order wish = Squad.Order.byId(order.target());
				Settlement target = state.settlement(order.extra());
				BlockPos here = player.level().dimension() == Level.OVERWORLD ? player.blockPosition() : null;

				if (squad != null) {
					Military.command(state, realm, settlement, squad, wish, here, player.getYRot(), target);
				} else if (order.value() == 0 && Military.canCommandAll(settlement)) {
					commandAll(state, realm, settlement, wish, here, player.getYRot(), target);
				}
			}
			case RENEW -> {
				if (contract != null) {
					Military.renew(realm, settlement, contract);
				}
			}
			case DISMISS -> {
				if (contract != null) {
					army.dismiss(contract);
				}
			}
			default -> {
				if (squad != null) {
					arrange(army, squad, order);
				}
			}
		}

		state.setDirty();
		openRegister(player, realm);
	}

	/** Every company of a settlement gets the same order. Those told to hold line up side by side. */
	public static int commandAll(KingdomsState state, Realm realm, Settlement settlement, Squad.Order order, @Nullable BlockPos place, float yaw, @Nullable Settlement target) {
		int obeyed = 0;

		for (Squad squad : settlement.army.squads()) {
			double side = (obeyed - (settlement.army.squads().size() - 1) / 2.0) * 14;
			double angle = Math.toRadians(yaw);
			BlockPos spot = place == null ? null : BlockPos.containing(place.getX() - Math.cos(angle) * side, place.getY(), place.getZ() - Math.sin(angle) * side);
			obeyed += Military.command(state, realm, settlement, squad, order, spot, yaw, target) ? 1 : 0;
		}

		return obeyed;
	}

	private static void arrange(Army army, Squad squad, Payloads.ArmyOrder order) {
		switch (order.kind()) {
			case DISBAND -> army.disband(squad);
			case JOIN -> army.join(squad, order.target());
			case LEAVE -> army.leave(squad, order.target());
			case FORMATION -> squad.formation = Formation.byIndex(order.extra());
			case CAPTAIN -> army.changeCaptain(squad);
			default -> {
			}
		}
	}

	private static void negotiate(ServerPlayer player, Payloads.DiplomacyOrder order) {
		MinecraftServer server = player.level().getServer();
		KingdomsState state = KingdomsState.get(server);
		Realm realm = state.realmRuledBy(player.getUUID());

		if (realm == null || !Double.isFinite(order.fee()) || !Double.isFinite(order.gift())) {
			return;
		}

		// An old offer on a page that has been open for long is no longer there; then nothing happens but a refresh.
		Component word = negotiate(server, state, realm, order);
		state.setDirty();

		// A betrayal may have cost him more than a friend.
		if (state.realm(realm.id) != null) {
			openRegister(player, realm, 0, 0, Optional.ofNullable(word));
		}
	}

	private static @Nullable Component negotiate(MinecraftServer server, KingdomsState state, Realm realm, Payloads.DiplomacyOrder order) {
		Realm other = state.realm(order.target());
		Treaty treaty = Treaty.values()[Math.floorMod(order.treaty(), Treaty.values().length)];
		Pact pact = other == null ? null : state.diplomacy().pacts().stream().filter(each -> each.treaty == treaty && each.binds(realm.id, other.id)).findFirst().orElse(null);

		return switch (order.kind()) {
			case PROPOSE -> {
				if (other == null || other == realm) {
					yield null;
				}

				boolean left = Diplomacy.propose(server, state, realm, other, treaty, !treaty.isPaid() || order.first(), Math.clamp(order.fee(), 0, 1000), Math.clamp(order.gift(), -1000, 1000));
				List<Offer> offers = state.diplomacy().offers();
				// Face to face the answer is already there.
				yield Component.translatable(!left ? "message.kingdoms.messenger.no" : offers.stream().anyMatch(offer -> offer.from() == realm.id && offer.to() == other.id && offer.treaty().isPresent())
						? "message.kingdoms.messenger.left" : state.diplomacy().has(realm.id, other.id, treaty) ? "message.kingdoms.messenger.yes"
						: offers.stream().anyMatch(offer -> offer.from() == other.id && offer.to() == realm.id && offer.counter()) ? "message.kingdoms.messenger.haggle" : "message.kingdoms.messenger.refused", other.name);
			}
			case GIFT -> {
				double won = other == null ? 0 : Diplomacy.give(server, state, realm, other, Math.min(order.gift(), 1000));
				yield won <= 0 ? Component.translatable("message.kingdoms.gift.no") : Component.translatable("message.kingdoms.gift.sent", other.name, Math.max(1, Math.round(won)));
			}
			case ACCEPT, DECLINE -> {
				Offer offer = state.diplomacy().offer(order.target());

				if (offer == null || offer.to() != realm.id) {
					yield null;
				}

				if (order.kind() == Payloads.DiplomacyOrder.Kind.DECLINE) {
					Diplomacy.decline(server, state, offer);
					yield null;
				}

				yield Diplomacy.accept(server, state, offer) ? null : Component.translatable("message.kingdoms.offer.impossible");
			}
			case RENOUNCE -> {
				if (pact != null) {
					Diplomacy.renounce(server, state, pact, realm);
				}

				yield null;
			}
			case BETRAY -> {
				if (pact != null) {
					Diplomacy.betray(server, state, pact, realm);
				}

				yield null;
			}
			case TRADE -> {
				Deal deal = order.deal().filter(Deal::isSound).orElse(null);

				if (deal == null) {
					yield Component.translatable("message.kingdoms.deal.impossible");
				}

				Deal fair = new Deal(deal.seller(), deal.buyer(), deal.good(), deal.amount(), deal.every(), deal.times(), deal.coins(), deal.barter(), deal.returned(),
						Broker.penalty(Commerce.price(deal.good()) * deal.amount()));
				yield Component.translatable(Commerce.propose(server, state, realm, fair) ? "message.kingdoms.deal.sent" : "message.kingdoms.deal.impossible");
			}
			case CANCEL -> {
				TradeContract contract = state.diplomacy().contract(order.target());

				if (contract != null && (isOwn(state, realm, contract.deal.seller()) || isOwn(state, realm, contract.deal.buyer()))) {
					Commerce.cancel(server, state, contract, realm);
				}

				yield null;
			}
			case ROAD -> {
				Settlement from = state.settlement(order.target());
				Settlement to = state.settlement(order.extra());

				if (from == null || to == null || from == to || from.realmId != realm.id) {
					yield null;
				}

				Commerce.Obstruction obstruction = Commerce.obstruction(state, realm, from, to);
				yield obstruction == Commerce.Obstruction.NONE && Commerce.buildRoad(server, state, realm, from, to) ? null : Commerce.report(state, realm, from, to, obstruction);
			}
		};
	}

	private static boolean isOwn(KingdomsState state, Realm realm, int settlement) {
		Settlement town = state.settlement(settlement);
		return town != null && town.realmId == realm.id;
	}

	private static void wage(ServerPlayer player, Payloads.WarOrder order) {
		MinecraftServer server = player.level().getServer();
		KingdomsState state = KingdomsState.get(server);
		Realm realm = state.realmRuledBy(player.getUUID());

		if (realm == null || !Double.isFinite(order.terms().coins()) || !Double.isFinite(order.terms().tribute()) || order.terms().ceded().size() > 100) {
			return;
		}

		Component word = wage(server, state, realm, order);
		state.setDirty();

		// Peace may have cost him everything.
		if (state.realm(realm.id) != null) {
			openRegister(player, realm, 0, 0, Optional.ofNullable(word));
		}
	}

	private static @Nullable Component wage(MinecraftServer server, KingdomsState state, Realm realm, Payloads.WarOrder order) {
		if (order.kind() == Payloads.WarOrder.Kind.DECLARE) {
			Realm other = state.realm(order.target());
			return other == null || Wars.declare(server, state, realm, other, Cause.byId(order.cause())) ? null : Component.translatable("message.kingdoms.war.impossible", other.name);
		}

		War war = state.wars().war(order.target());

		if (war == null) {
			return null;
		}

		switch (order.kind()) {
			case JOIN, REFUSE -> Wars.answer(server, state, war, realm, order.kind() == Payloads.WarOrder.Kind.JOIN);
			case ACCEPT, DECLINE -> Wars.reply(server, state, war, realm, order.kind() == Payloads.WarOrder.Kind.ACCEPT);
			case SURRENDER -> Wars.surrender(server, state, war, realm);
			case PROPOSE -> {
				return propose(server, state, realm, war, order.terms());
			}
			default -> {
			}
		}

		return null;
	}

	/** Offers peace and says what has come of it. */
	public static Component propose(MinecraftServer server, KingdomsState state, Realm realm, War war, Terms terms) {
		Realm other = state.realm(war.opponent(realm.id));
		return Component.translatable("message.kingdoms.peace." + Wars.offer(server, state, war, realm, terms), other == null ? "?" : other.name);
	}

	private static void advance(ServerPlayer player, Payloads.ProgressOrder order) {
		MinecraftServer server = player.level().getServer();
		KingdomsState state = KingdomsState.get(server);
		Realm realm = state.realmRuledBy(player.getUUID());

		if (realm == null) {
			return;
		}

		switch (order.kind()) {
			case RESEARCH -> {
				if (Scholars.catalogue().containsKey(order.target())) {
					Scholars.begin(state, realm, order.target());
				}
			}
			case WONDER -> {
				Settlement town = state.settlement(order.value());

				if (town != null && town.realmId == realm.id && !state.isOccupied(town)) {
					Construction.authorise(server, realm, town, order.target(), 0);
				}
			}
			case RELIEVE -> {
				Happening happening = state.progress().happening(order.value());

				if (happening != null) {
					Events.relieve(server, state, realm, happening);
				}
			}
		}

		state.setDirty();
		openRegister(player, realm, 0, 0, Optional.empty());
	}

	private static void reign(ServerPlayer player, Payloads.CourtOrder order) {
		MinecraftServer server = player.level().getServer();
		KingdomsState state = KingdomsState.get(server);
		Realm realm = state.realmRuledBy(player.getUUID());

		if (realm != null && Double.isFinite(order.coins())) {
			Component word = reign(server, state, realm, order);
			state.setDirty();
			openRegister(player, realm, 0, 0, Optional.ofNullable(word));
		}
	}

	/** Whatever the message says is looked up again: people may have died, or never have been his to command. */
	private static @Nullable Component reign(MinecraftServer server, KingdomsState state, Realm realm, Payloads.CourtOrder order) {
		Court court = Courts.of(state, realm);
		CourtBook book = state.court();
		Noble noble = court.noble(order.target());
		Realm other = state.realm(order.target());
		Suit suit = book.suit(order.target());
		Captive captive = book.captive(order.target());
		boolean present = noble != null && !Courts.isAbsent(state, noble.id);
		boolean held = captive != null && captive.holder() == realm.id;

		switch (order.kind()) {
			case GIFT -> {
				if (present) {
					Courts.gift(state, realm, noble, Math.clamp(order.coins(), 0, 100));
				}
			}
			case PROMOTE -> {
				if (present) {
					Courts.promote(server, state, realm, noble);
				}
			}
			case ARREST -> {
				if (present) {
					Courts.arrest(server, state, realm, noble);
				}
			}
			case ARREST_PLOTTER -> Courts.arrestPlotter(server, state, realm);
			case HEIR -> {
				if ((present || court.kin(order.target()) != null && court.kin(order.target()).isAdult()) && !Courts.isAbsent(state, order.target())) {
					Courts.nameHeir(server, state, realm, order.target());
				}
			}
			case MARRY -> {
				return other == null ? null : Weddings.propose(server, state, realm, order.value(), other, order.person(), order.coins());
			}
			case ACCEPT, REFUSE -> {
				if (suit != null && suit.to() == realm.id) {
					boolean yes = order.kind() == Payloads.CourtOrder.Kind.ACCEPT;
					return Weddings.answer(server, state, suit, yes) || !yes ? null : Component.translatable("message.kingdoms.wedding.impossible");
				}
			}
			case WATCH -> court.setWatch(order.target());
			case FAITH -> Courts.convert(server, state, realm, Faith.values().get(Math.floorMod(order.target(), Faith.values().size())));
			case TOLERANCE -> court.tolerant = !court.tolerant;
			case SPY -> {
				return other == null ? null : Spies.send(state, realm, other, Mission.values()[Math.floorMod(order.value(), Mission.values().length)]);
			}
			case FREE -> {
				if (held) {
					Prisons.free(server, state, captive);
				}
			}
			case RANSOM -> {
				if (held) {
					Prisons.ask(server, state, captive, order.coins());
				}
			}
			case PAY -> {
				if (captive != null && captive.from() == realm.id) {
					Prisons.pay(server, state, captive);
				}
			}
			case EXECUTE -> {
				if (held) {
					Prisons.execute(server, state, captive);
				}
			}
		}

		return null;
	}

	private static void handleGoods(ServerPlayer player, Payloads.WarehouseOrder order) {
		Settlement settlement = freeSettlement(player, order.settlement());

		if (settlement == null || order.resource() < 0 || order.resource() >= Resource.values().length) {
			return;
		}

		Resource resource = Resource.values()[order.resource()];

		switch (order.kind()) {
			case LOOK -> {
			}
			case GOAL -> {
				settlement.workforce.setGoal(resource, (int) Math.min(order.value(), Labour.capacity(settlement, resource)));
				KingdomsState.get(player.level().getServer()).setDirty();
			}
			case DEPOSIT -> Goods.deposit(player, settlement, resource, Math.min(order.value(), MAX_EMERALDS));
			case WITHDRAW -> Goods.withdraw(player, settlement, resource, Math.min(order.value(), MAX_EMERALDS));
			case DEPOSIT_ALL -> Goods.depositAll(player, settlement);
		}

		openWarehouse(player, settlement);
	}

	private static void carryOut(ServerPlayer player, Payloads.Decree decree) {
		KingdomsState state = KingdomsState.get(player.level().getServer());
		// Looked up here and never taken from the client: a player can only command his own realm.
		Realm realm = state.realmRuledBy(player.getUUID());

		if (realm == null) {
			return;
		}

		int value = decree.value();

		switch (decree.kind()) {
			case TAX -> {
				if (value >= 0 && value < TaxLevel.values().length) {
					Government.setTax(player, realm, TaxLevel.values()[value]);
				}
			}
			case CAPITAL -> Government.setCapital(player, realm, value);
			case CULTURE -> {
				if (value >= 0 && value < Culture.values().size()) {
					Government.chooseCulture(player, realm, Culture.values().get(value));
				}

				return;
			}
			case DEPOSIT -> Government.deposit(player, realm, Math.min(value, MAX_EMERALDS));
			case WITHDRAW -> Government.withdraw(player, realm, Math.min(value, MAX_EMERALDS));
			case REFORGE -> Government.reforgeCrown(player, realm);
			case ABDICATE -> Government.abdicate(player, realm);
			case STEWARD -> {
				realm.steward ^= value & (Realm.STEWARD_BUILDS | Realm.STEWARD_STUDIES);
				state.setDirty();
			}
		}

		openRegister(player, realm);
	}
}
