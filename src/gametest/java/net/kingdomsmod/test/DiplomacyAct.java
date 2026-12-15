package net.kingdomsmod.test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.build.Plot;
import net.kingdomsmod.client.gui.RegisterScreen;
import net.kingdomsmod.diplomacy.Deal;
import net.kingdomsmod.diplomacy.Ledger;
import net.kingdomsmod.diplomacy.Road;
import net.kingdomsmod.diplomacy.Shipment;
import net.kingdomsmod.diplomacy.Treaty;
import net.kingdomsmod.entity.GuideEntity;
import net.kingdomsmod.entity.KingEntity;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.TaxLevel;
import net.kingdomsmod.travel.Route;
import net.kingdomsmod.work.Atlas;
import net.kingdomsmod.work.BuildingType;
import net.kingdomsmod.work.Commerce;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.world.BuildingPiece;
import net.kingdomsmod.world.BuildingSite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.boat.ChestBoat;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Dealings with other realms: treaties, contracts, caravans, roads, ships and a betrayal. */
final class DiplomacyAct {
	private final ReignScenario reign;
	private final ClientGameTestContext context;

	DiplomacyAct(ReignScenario reign, ClientGameTestContext context) {
		this.reign = reign;
		this.context = context;
	}

	private <T> T onServer(Function<MinecraftServer, T> question) {
		return reign.game().getServer().computeOnServer(question::apply);
	}

	private static KingdomsState state(MinecraftServer server) {
		return KingdomsState.get(server);
	}

	private static Settlement town(MinecraftServer server, int id) {
		return state(server).settlement(id);
	}

	private static Ledger ledger(MinecraftServer server) {
		return state(server).diplomacy();
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private void succeeds(String command) {
		int result = onServer(server -> {
			try {
				return server.getCommands().getDispatcher().execute(command, player(server).createCommandSourceStack());
			} catch (CommandSyntaxException e) {
				Kingdoms.LOGGER.warn("/{}: {}", command, e.getMessage());
				return -1;
			}
		});
		ReignScenario.check(result > 0, "/" + command + " should work, but returned " + result);
	}

	private void openPage(String part) {
		context.getInput().pressKey(InputConstants.KEY_K);
		context.waitForScreen(RegisterScreen.class);
		reign.click("gui.kingdoms.tab.diplomacy");
		reign.click("gui.kingdoms.diplomacy.part." + part);
		context.waitTicks(3);
	}

	private void close() {
		context.setScreen(() -> null);
		context.waitTicks(2);
	}

	private static int ground(ServerLevel level, double x, double z) {
		level.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
	}

	/** Trust and reputation between the player and another town's realm, and a full chest on both sides. */
	private void prepare(int own, int other, double trust) {
		onServer(server -> {
			KingdomsState state = state(server);
			Realm me = state.realmOf(town(server, own));
			Realm them = state.realmOf(town(server, other));
			ledger(server).sway(me.id, them.id, trust - ledger(server).trust(me.id, them.id));
			me.treasury = 3000;
			// Earlier acts leave high taxes behind, and those end in a revolt after a month.
			me.tax = TaxLevel.NORMAL;
			town(server, own).satisfaction = 80;
			them.treasury = 500;

			for (Resource resource : Resource.values()) {
				town(server, own).stock.put(resource, 600.0);
			}

			return null;
		});
	}

	// --- acts -----------------------------------------------------------------------------------

	void run(int own) {
		reign.command("gamemode creative @a");
		int other = onServer(server -> {
			KingdomsState state = state(server);
			Settlement home = town(server, own);
			Kingdoms.LOGGER.info("{} realms are known", state.realms().size());
			return state.settlements().stream().filter(town -> state.realmOf(town).hasVillagerRuler()).min(Comparator.comparingDouble(town -> town.site.center().distSqr(home.site.center()))).orElseThrow().id;
		});
		prepare(own, other, 40);
		messenger(own, other);
		kingInPerson(own, other);
		offers(own, other);
		contract(own, other);
		caravan(own, other);
		road(own, other);
		harbour();
		years(own);
		betrayal(own, other);
		reign.command("gamemode creative @a");
	}

	private boolean has(int own, int other, Treaty treaty) {
		return onServer(server -> ledger(server).has(town(server, own).realmId, town(server, other).realmId, treaty));
	}

	private void messenger(int own, int other) {
		succeeds("kingdoms relations");
		openPage("realms");
		onServer(server -> {
			// Closest to the capital is first in the list.
			Kingdoms.LOGGER.info("Dealing with {}", state(server).realmOf(town(server, other)).name);
			return null;
		});
		reign.shoot("100_realms");
		reign.click("treaty.kingdoms.trade");
		reign.click("gui.kingdoms.diplomacy.propose");
		context.waitTicks(5);
		reign.shoot("101_messenger");
		ReignScenario.check(onServer(server -> ledger(server).offers().stream().anyMatch(offer -> offer.from() == town(server, own).realmId)) || onServer(server -> !ledger(server).pacts().isEmpty()),
				"a messenger should be on his way");
		close();
		int partner = onServer(server -> ledger(server).offers().isEmpty() ? 0 : ledger(server).offers().getFirst().to());
		reign.until("an answer", 6000, server -> ledger(server).offers().stream().noneMatch(offer -> offer.from() == town(server, own).realmId));
		Kingdoms.LOGGER.info("Answered by {}: {} treaties", partner, onServer(server -> ledger(server).pacts().size()));
	}

	private void kingInPerson(int own, int other) {
		prepare(own, other, 80);
		onServer(server -> {
			ledger(server).honour(town(server, own).realmId, 30);
			return null;
		});
		succeeds("kingdoms tp " + onServer(server -> town(server, other).name));
		reign.until("the other king", 1200, server -> king(server, other) != null);
		onServer(server -> {
			KingEntity king = king(server, other);
			player(server).teleportTo(king.getX() + 1.5, king.getY(), king.getZ() + 1.5);
			return null;
		});
		context.waitTicks(10);
		onServer(server -> player(server).interactOn(king(server, other), InteractionHand.MAIN_HAND, king(server, other).position()));
		context.waitForScreen(RegisterScreen.class);
		context.waitTicks(5);
		reign.shoot("102_king");
		reign.click("treaty.kingdoms.alliance");
		reign.click("gui.kingdoms.diplomacy.propose");
		context.waitTicks(5);
		ReignScenario.check(has(own, other, Treaty.ALLIANCE), "a friend should ally at once, face to face");
		reign.click("treaty.kingdoms.tribute");
		context.waitTicks(3);
		reign.shoot("103_allied");

		if (!has(own, other, Treaty.TRADE)) {
			reign.click("treaty.kingdoms.trade");
			reign.click("gui.kingdoms.diplomacy.propose");
			context.waitTicks(5);
		}

		ReignScenario.check(has(own, other, Treaty.TRADE), "a friend should trade");
		double before = onServer(server -> state(server).realmOf(town(server, own)).treasury);
		reign.click("gui.kingdoms.diplomacy.gift");
		context.waitTicks(5);
		ReignScenario.check(onServer(server -> state(server).realmOf(town(server, own)).treasury) == before - 10, "a gift should cost ten coins");
		close();
		succeeds("kingdoms treaties");
	}

	private static KingEntity king(MinecraftServer server, int settlement) {
		Realm realm = state(server).realmOf(town(server, settlement));
		return realm.ruler == null ? null : realm.ruler.entity().map(server.overworld()::getEntity).filter(KingEntity.class::isInstance).map(KingEntity.class::cast).orElse(null);
	}

	private void offers(int own, int other) {
		onServer(server -> {
			// Others may have sent somebody in the meantime.
			ledger(server).offers().clear();
			Deal deal = new Deal(other, own, Resource.IRON, 12, 2, 4, 4.5, Optional.empty(), 0, 2);
			ledger(server).propose(town(server, other).realmId, town(server, own).realmId, deal, false, 0, state(server).lastDay() + 3);
			ledger(server).propose(town(server, other).realmId, town(server, own).realmId, Treaty.PROTECTION, true, 2.5, 0, false, false, 0, state(server).lastDay() + 3);
			return null;
		});
		context.waitTicks(30);
		openPage("offers");
		reign.shoot("104_offers");
		reign.click("gui.kingdoms.diplomacy.decline");
		context.waitTicks(5);
		ReignScenario.check(onServer(server -> ledger(server).offers().size()) == 1, "declined offers should go");
		close();
		onServer(server -> {
			ledger(server).offers().clear();
			return null;
		});
	}

	private void contract(int own, int other) {
		openPage("trade");
		reign.click("gui.kingdoms.trade.new");
		context.waitTicks(3);
		reign.shoot("105_contract_form");
		reign.click("gui.kingdoms.trade.barter.none");
		context.waitTicks(3);
		reign.shoot("106_barter_form");
		close();
		prepare(own, other, 60);
		boolean sent = onServer(server -> {
			town(server, other).stock.put(Resource.STONE, 0.0);
			town(server, own).stock.put(Resource.STONE, 500.0);
			return Commerce.propose(server, state(server), state(server).realmOf(town(server, own)), new Deal(own, other, Resource.STONE, 20, 1, 3, 0.8, Optional.empty(), 0, 1));
		});
		ReignScenario.check(sent, "there should be a way between the two towns");
		reign.until("an answer to the contract", 6000, server -> ledger(server).offers().stream().noneMatch(offer -> offer.deal().isPresent() && !offer.counter()));
		onServer(server -> {
			ledger(server).offers().stream().filter(offer -> offer.counter()).forEach(offer -> Kingdoms.LOGGER.info("Counter offer: {}", offer));
			return null;
		});
		// Haggling is for another day: this one is signed as the other side wants it.
		reign.until("a signed contract", 6000, server -> {
			List.copyOf(ledger(server).offers()).forEach(offer -> net.kingdomsmod.work.Diplomacy.accept(server, state(server), offer));
			return !ledger(server).contracts().isEmpty();
		});
		double had = onServer(server -> town(server, other).stock.get(Resource.STONE));
		succeeds("kingdoms trade");
		reign.command("kingdoms day 1");
		openPage("trade");
		reign.shoot("107_contracts");
		close();
		reign.command("kingdoms day 4");
		boolean delivered = onServer(server -> town(server, other).stock.get(Resource.STONE) > had || ledger(server).contracts().stream().anyMatch(contract -> contract.delivered > 0));
		ReignScenario.check(delivered, "the goods should have got there");
		reign.command("kingdoms day 4");
		Kingdoms.LOGGER.info("After nine days: {} contracts, {} caravans", onServer(server -> ledger(server).contracts().size()), onServer(server -> ledger(server).shipments().size()));
	}

	private int send(MinecraftServer server, int from, int to, Route route, double start) {
		Shipment shipment = new Shipment(ledger(server).takeId(), 0, from, to, Map.of(Resource.FOOD, 40.0, Resource.IRON, 30.0), 0, route);
		shipment.advance(start);
		ledger(server).shipments().add(shipment);
		return shipment.id;
	}

	private void caravan(int own, int other) {
		// Caravans catch up with a clock that is set forward: let that happen before this one leaves.
		reign.command("time set 3000");
		context.waitTicks(30);
		int id = onServer(server -> {
			Route route = Atlas.trade(state(server), state(server).realmOf(town(server, own)), town(server, own), town(server, other)).orElseThrow();
			Kingdoms.LOGGER.info("The way is {} blocks long, {} turns, by sea: {}", route.length(), route.points().size(), route.sea());
			return send(server, own, other, route, Math.min(260, route.length() / 2));
		});
		openPage("travel");
		reign.shoot("108_travel");
		close();
		reign.command("gamemode spectator @a");
		follow(id, 12);
		reign.until("a merchant on the road", 400, server -> !guides(server, id).isEmpty());
		follow(id, 12);
		context.waitTicks(60);
		follow(id, 11);
		context.waitTicks(4);
		reign.shoot("109_caravan");
		double[] start = onServer(server -> new double[] {ledger(server).shipment(id).travelled, server.overworld().getGameTime()});
		context.waitTicks(200);
		double pace = onServer(server -> (ledger(server).shipment(id).travelled - start[0]) / (server.overworld().getGameTime() - start[1]) * 20);
		double lag = onServer(server -> {
			Route.Place place = ledger(server).shipment(id).place();
			return guides(server, id).isEmpty() ? 999 : Math.hypot(guides(server, id).getFirst().getX() - place.x(), guides(server, id).getFirst().getZ() - place.z());
		});
		int llamas = onServer(server -> server.overworld().getEntitiesOfClass(TraderLlama.class, player(server).getBoundingBox().inflate(90)).size());
		Kingdoms.LOGGER.info("The caravan makes {} blocks a second, the merchant is {} blocks off, {} llamas", pace, lag, llamas);
		ReignScenario.check(pace > 1 && llamas >= 2, "a caravan should move, with its llamas");
		follow(id, 10);
		context.waitTicks(3);
		reign.shoot("110_caravan_later");
		reign.command("gamemode creative @a");
		double trust = onServer(server -> ledger(server).trust(town(server, own).realmId, town(server, other).realmId));
		reign.until("the merchant again", 400, server -> !guides(server, id).isEmpty());
		onServer(server -> {
			GuideEntity guide = guides(server, id).getFirst();
			guide.hurtServer(server.overworld(), server.overworld().damageSources().generic(), 1000);
			return null;
		});
		context.waitTicks(10);
		ReignScenario.check(onServer(server -> ledger(server).shipment(id) == null), "a caravan without its merchant is lost");
		ReignScenario.check(onServer(server -> !server.overworld().getEntitiesOfClass(ItemEntity.class, player(server).getBoundingBox().inflate(90)).isEmpty()), "part of the goods should be on the ground");
		Kingdoms.LOGGER.info("Trust was {}", trust);
	}

	private static List<GuideEntity> guides(MinecraftServer server, int shipment) {
		return server.overworld().getEntitiesOfClass(GuideEntity.class, new AABB(player(server).blockPosition()).inflate(120), guide -> guide.isAlive() && guide.shipmentId() == shipment);
	}

	/** Looks at a caravan from the side and a little above. */
	private void follow(int id, double distance) {
		double[] view = onServer(server -> {
			Route.Place place = ledger(server).shipment(id).place();
			List<GuideEntity> guides = guides(server, id);
			double x = guides.isEmpty() ? place.x() : guides.getFirst().getX();
			double z = guides.isEmpty() ? place.z() : guides.getFirst().getZ();
			double foot = guides.isEmpty() ? ground(server.overworld(), x, z) : guides.getFirst().getY();
			return open(server, x - place.dx() * 3, foot + 1.5, z - place.dz() * 3, distance, 0);
		});
		reign.go(view[0], view[1], view[2], (float) view[3], (float) view[4]);
	}

	/** A place to look at something from, with as few trees as possible in between. The player stands a little lower than he sees. */
	private static double[] open(MinecraftServer server, double x, double y, double z, double distance, double turn) {
		double[] best = null;
		double most = -1;

		for (double height : new double[] {3, 5, 8}) {
			for (int i = 0; i < 24; i++) {
				double angle = Math.toRadians(turn + i * 15);
				Vec3 eye = new Vec3(x - Math.sin(angle) * distance, y + height, z + Math.cos(angle) * distance);
				double clear = 0;

				for (int dx = -4; dx <= 4; dx += 2) {
					for (int dz = -4; dz <= 4; dz += 2) {
						Vec3 aim = new Vec3(x + dx, y, z + dz);
						clear += server.overworld().clip(new ClipContext(eye, aim, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player(server))).getLocation().distanceTo(eye) / aim.distanceTo(eye);
					}
				}

				if (clear > most) {
					most = clear;
					best = new double[] {eye.x, eye.y - 1.6, eye.z, Math.toDegrees(Math.atan2(-(x - eye.x), z - eye.z)), Math.toDegrees(Math.atan2(height, distance))};
				}
			}
		}

		return best;
	}

	private void road(int own, int other) {
		prepare(own, other, 60);
		Commerce.Obstruction obstruction = onServer(server -> Commerce.obstruction(state(server), state(server).realmOf(town(server, own)), town(server, own), town(server, other)));
		Kingdoms.LOGGER.info("Road to the neighbour: {}", obstruction);

		if (obstruction != Commerce.Obstruction.NONE) {
			return;
		}

		ReignScenario.check(onServer(server -> Commerce.buildRoad(server, state(server), state(server).realmOf(town(server, own)), town(server, own), town(server, other))), "the road should be begun");
		int days = onServer(server -> (int) Math.ceil(ledger(server).road(own, other).route.length() / Road.PACE));
		reign.command("kingdoms day " + days);
		ReignScenario.check(onServer(server -> ledger(server).road(own, other).isDone()), "the road should be finished after " + days + " days");
		reign.command("time set 4000");
		reign.command("gamemode spectator @a");
		double[] view = onServer(server -> {
			Route route = ledger(server).road(own, other).route;
			double best = 0;
			Route.Place place = route.after(Math.min(230, route.length() / 2));
			return new double[] {place.x(), ground(server.overworld(), place.x(), place.z()) + 16 + best, place.z(), Math.toDegrees(Math.atan2(-place.dx(), place.dz()))};
		});
		reign.go(view[0], view[1], view[2], (float) view[3], 35);
		reign.until("a road to walk on", 1200, server -> {
			BlockPos below = player(server).blockPosition();
			int paved = 0;

			for (BlockPos pos : BlockPos.betweenClosed(below.offset(-20, -30, -20), below.offset(20, 0, 20))) {
				paved += server.overworld().getBlockState(pos).is(Blocks.DIRT_PATH) || server.overworld().getBlockState(pos).is(Blocks.SPRUCE_PLANKS) ? 1 : 0;
			}

			return paved > 20;
		});
		context.waitTicks(200);
		reign.shoot("111_road");

		for (int i = 0; i < 3; i++) {
			int part = i;
			double[] low = onServer(server -> {
				Route route = ledger(server).road(own, other).route;
				Route.Place place = route.after(Math.min(230, route.length() / 2) - 30 + part * 30);
				return open(server, place.x(), ground(server.overworld(), place.x(), place.z()) + 1, place.z(), 13, 0);
			});
			reign.go(low[0], low[1], low[2], (float) low[3], (float) low[4]);
			context.waitTicks(40);
			reign.shoot("111_road_" + i);
		}

		openPage("travel");
		reign.shoot("112_travel_road");
		close();
	}

	/** Wherever there is a town by the sea, with a ship leaving its new harbour. */
	private void harbour() {
		List<Integer> coastal = onServer(server -> new ArrayList<>(state(server).settlements().stream().filter(town -> Atlas.isCoastal(town)).map(town -> town.id).toList()));
		Kingdoms.LOGGER.info("{} towns are near the sea", coastal.size());

		for (int id : coastal) {
			BlockPos center = onServer(server -> town(server, id).site.center());
			reign.command("gamemode spectator @a");
			reign.go(center.getX(), center.getY() + 60, center.getZ(), 0, 80);
			context.waitTicks(100);
			Plot plot = onServer(server -> {
				BuildingType kind = Construction.type(server, "kingdoms:harbour");
				long start = System.nanoTime();
				Plot found = BuildingSite.findShore(server.overworld(), town(server, id), BuildingPiece.width(kind.look()), BuildingPiece.depth(kind.look()), List.of());
				Kingdoms.LOGGER.info("Shore of {}: {} in {} ms", town(server, id).name, found, (System.nanoTime() - start) / 1_000_000);

				if (found != null) {
					Settlement town = town(server, id);
					BuildingPiece.of(found, kind.look(), 2, town.culture, town.heraldry).raise(server.overworld());
				}

				return found;
			});

			if (plot == null) {
				continue;
			}

			Direction out = Direction.from2DDataValue(plot.facing());
			boolean alongZ = out.getAxis() == Direction.Axis.Z;
			double x = plot.x() + (alongZ ? 5.5 : 9.5);
			double z = plot.z() + (alongZ ? 9.5 : 5.5);
			Direction side = out.getClockWise();
			reign.command("time set 4000");
			int ship = onServer(server -> {
				Route.Point from = new Route.Point(x + side.getStepX() * 8 + out.getStepX() * 3, z + side.getStepZ() * 8 + out.getStepZ() * 3);
				Route.Point to = new Route.Point(from.x() + out.getStepX() * 160, from.z() + out.getStepZ() * 160);
				return send(server, id, id, new Route(List.of(from, to), true), 2);
			});
			reign.go(x + side.getStepX() * 19 - out.getStepX() * 6, plot.y() + 9, z + side.getStepZ() * 19 - out.getStepZ() * 6, (float) Math.toDegrees(Math.atan2(side.getStepX() * 19 - out.getStepX() * 10, -(side.getStepZ() * 19 - out.getStepZ() * 10))), 22);
			context.waitTicks(50);
			reign.shoot("113_harbour");
			int boats = onServer(server -> server.overworld().getEntitiesOfClass(ChestBoat.class, player(server).getBoundingBox().inflate(60)).size());
			Kingdoms.LOGGER.info("{} ships at sea", boats);
			onServer(server -> {
				server.overworld().getEntitiesOfClass(ChestBoat.class, player(server).getBoundingBox().inflate(60)).forEach(boat -> Kingdoms.LOGGER.info("Ship at {}, passengers {}, books say {}", boat.position(),
						boat.getPassengers().stream().map(Entity::getType).toList(), ledger(server).shipment(ship) == null ? null : ledger(server).shipment(ship).place()));
				ledger(server).shipments().removeIf(shipment -> shipment.id == ship);
				return null;
			});
			return;
		}
	}

	/** Lets the villager rulers get on with it for a while. */
	private void years(int own) {
		long start = System.nanoTime();

		for (int i = 0; i < 5; i++) {
			reign.command("kingdoms day 8");
			onServer(server -> {
				Settlement home = town(server, own);
				Realm realm = state(server).realmOf(home);
				Kingdoms.LOGGER.info("  Mood of {} {}, legitimacy {}, people {}, soldiers {}, {}", home.name, home.satisfaction, realm.legitimacy, home.population, home.soldiers(), home.lastReport);
				// Nobody looks after them in this test, and their ruler is needed later on.
				home.satisfaction = Math.max(70, home.satisfaction);
				home.stock.put(Resource.FOOD, 600.0);
				return null;
			});
		}

		long time = (System.nanoTime() - start) / 1_000_000;
		onServer(server -> {
			Ledger ledger = ledger(server);
			Kingdoms.LOGGER.info("Forty days in {} ms: {} realms, {} treaties, {} contracts, {} caravans, {} roads", time, state(server).realms().size(), ledger.pacts().size(), ledger.contracts().size(), ledger.shipments().size(),
					ledger.roads().size());
			ledger.pacts().forEach(pact -> Kingdoms.LOGGER.info("  {} {} {} for {}", pact.treaty, state(server).realm(pact.first).name, state(server).realm(pact.second).name, pact.fee));
			state(server).realms().forEach(realm -> Kingdoms.LOGGER.info("  {}: {}, {} coins, reputation {}", realm.name, realm.personality, Math.round(realm.treasury), Math.round(ledger.reputation(realm.id))));
			state(server).chronicle().stream().map(entry -> entry.text().getString()).skip(Math.max(0, state(server).chronicle().size() - 40)).forEach(text -> Kingdoms.LOGGER.info("  Chronicle: {}", text));
			return null;
		});
		openPage("offers");
		reign.shoot("114_offers_later");
		close();
	}

	private void betrayal(int own, int other) {
		if (onServer(server -> state(server).realmOf(town(server, own)).ruler == null || !state(server).realmOf(town(server, other)).hasVillagerRuler())) {
			Kingdoms.LOGGER.warn("Nobody left to betray");
			return;
		}

		onServer(server -> {
			Ledger ledger = ledger(server);
			int me = town(server, own).realmId;
			int them = town(server, other).realmId;
			List.copyOf(ledger.pacts()).stream().filter(pact -> pact.binds(me, them)).forEach(ledger::drop);
			ledger.sign(Treaty.ALLIANCE, me, them, 0, 0, state(server).lastDay());
			return null;
		});
		double before = onServer(server -> ledger(server).reputation(town(server, own).realmId));
		onServer(server -> {
			Ledger ledger = ledger(server);
			ledger.pacts().stream().filter(pact -> pact.binds(town(server, own).realmId, town(server, other).realmId)).findFirst()
					.ifPresent(pact -> net.kingdomsmod.work.Diplomacy.betray(server, state(server), pact, state(server).realmOf(town(server, own))));
			return null;
		});
		double after = onServer(server -> ledger(server).reputation(town(server, own).realmId));
		Kingdoms.LOGGER.info("Reputation {} after a betrayal, {} before", after, before);
		ReignScenario.check(after < before - 10, "a traitor should lose his good name");
		openPage("realms");
		reign.shoot("115_traitor");
		close();
	}
}
