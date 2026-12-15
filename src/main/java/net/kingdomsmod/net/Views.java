package net.kingdomsmod.net;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.army.Army;
import net.kingdomsmod.army.Contract;
import net.kingdomsmod.army.Experience;
import net.kingdomsmod.army.Hurdle;
import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.army.Unit;
import net.kingdomsmod.build.Building;
import net.kingdomsmod.build.Obstacle;
import net.kingdomsmod.build.Plot;
import net.kingdomsmod.build.Project;
import net.kingdomsmod.build.Shift;
import net.kingdomsmod.build.Works;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.labour.Area;
import net.kingdomsmod.labour.Grade;
import net.kingdomsmod.labour.Orders;
import net.kingdomsmod.labour.Trade;
import net.kingdomsmod.labour.Workforce;
import net.kingdomsmod.realm.ChronicleEntry;
import net.kingdomsmod.realm.DayReport;
import net.kingdomsmod.realm.Government;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.realm.Simulation;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.Specialization;
import net.kingdomsmod.rule.Throne;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.Goods;
import net.kingdomsmod.work.Labour;
import net.kingdomsmod.work.Military;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Snapshots of the world's politics, as shown to players. */
public final class Views {
	private static final int CHRONICLE_SHOWN = 60;

	public record SettlementView(int id, String name, int level, String culture, int x, int z, int population, int capacity, double satisfaction, int unrest,
			int soldiers, double oldLoyalty, List<Double> stock, Optional<DayReport> report, Optional<WorkView> work, Optional<BuildView> build) {
		static final Codec<SettlementView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(SettlementView::id),
				Codec.STRING.fieldOf("name").forGetter(SettlementView::name),
				Codec.INT.fieldOf("level").forGetter(SettlementView::level),
				Codec.STRING.fieldOf("culture").forGetter(SettlementView::culture),
				Codec.INT.fieldOf("x").forGetter(SettlementView::x),
				Codec.INT.fieldOf("z").forGetter(SettlementView::z),
				Codec.INT.fieldOf("population").forGetter(SettlementView::population),
				Codec.INT.fieldOf("capacity").forGetter(SettlementView::capacity),
				Codec.DOUBLE.fieldOf("satisfaction").forGetter(SettlementView::satisfaction),
				Codec.INT.fieldOf("unrest").forGetter(SettlementView::unrest),
				Codec.INT.fieldOf("soldiers").forGetter(SettlementView::soldiers),
				Codec.DOUBLE.fieldOf("old_loyalty").forGetter(SettlementView::oldLoyalty),
				Codec.DOUBLE.listOf().fieldOf("stock").forGetter(SettlementView::stock),
				DayReport.CODEC.optionalFieldOf("report").forGetter(SettlementView::report),
				WorkView.CODEC.optionalFieldOf("work").forGetter(SettlementView::work),
				BuildView.CODEC.optionalFieldOf("build").forGetter(SettlementView::build)
		).apply(i, SettlementView::new));

		static SettlementView of(MinecraftServer server, Realm realm, Settlement s, boolean ruler) {
			List<Double> stock = new ArrayList<>();

			for (Resource resource : Resource.values()) {
				stock.add(s.stock.getOrDefault(resource, 0.0));
			}

			return new SettlementView(s.id, s.name, s.level.index(), s.culture.id(), s.site.center().getX(), s.site.center().getZ(), s.population, Simulation.capacity(s),
					s.satisfaction, Throne.unrest(s.satisfaction, realm.legitimacy).ordinal(), s.soldiers(), s.oldLoyalty, stock, Optional.ofNullable(s.lastReport),
					ruler ? Optional.of(WorkView.of(server, s)) : Optional.empty(), ruler ? Optional.of(BuildView.of(server, realm, s)) : Optional.empty());
		}
	}

	/**
	 * One line of the work page.
	 *
	 * @param grades  workers by {@link net.kingdomsmod.labour.Grade}
	 * @param made    units brought in yesterday
	 * @param land    how much is left of what surrounds the settlement, 0 to 1, or -1 if the trade does not live off the land
	 */
	public record TradeView(String id, int count, int target, int away, int wanted, int priority, int funding, int places, List<Integer> grades, double made, double land) {
		static final Codec<TradeView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("id").forGetter(TradeView::id),
				Codec.INT.fieldOf("count").forGetter(TradeView::count),
				Codec.INT.fieldOf("target").forGetter(TradeView::target),
				Codec.INT.fieldOf("away").forGetter(TradeView::away),
				Codec.INT.fieldOf("wanted").forGetter(TradeView::wanted),
				Codec.INT.fieldOf("priority").forGetter(TradeView::priority),
				Codec.INT.fieldOf("funding").forGetter(TradeView::funding),
				Codec.INT.fieldOf("places").forGetter(TradeView::places),
				Codec.INT.listOf().fieldOf("grades").forGetter(TradeView::grades),
				Codec.DOUBLE.fieldOf("made").forGetter(TradeView::made),
				Codec.DOUBLE.fieldOf("land").forGetter(TradeView::land)
		).apply(i, TradeView::new));
	}

	public record PartyView(String trade, int people, int x, int z, int daysLeft) {
		static final Codec<PartyView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("trade").forGetter(PartyView::trade),
				Codec.INT.fieldOf("people").forGetter(PartyView::people),
				Codec.INT.fieldOf("x").forGetter(PartyView::x),
				Codec.INT.fieldOf("z").forGetter(PartyView::z),
				Codec.INT.fieldOf("days_left").forGetter(PartyView::daysLeft)
		).apply(i, PartyView::new));
	}

	/** Something the people ask the ruler to allow; {@code kind} is an index into {@link Labour.Request.Kind}. */
	public record RequestView(int kind, String trade, String resource) {
		static final Codec<RequestView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("kind").forGetter(RequestView::kind),
				Codec.STRING.fieldOf("trade").forGetter(RequestView::trade),
				Codec.STRING.fieldOf("resource").forGetter(RequestView::resource)
		).apply(i, RequestView::new));
	}

	public record WorkView(int workers, int moves, List<TradeView> trades, List<PartyView> parties, Optional<RequestView> request) {
		static final Codec<WorkView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("workers").forGetter(WorkView::workers),
				Codec.INT.fieldOf("moves").forGetter(WorkView::moves),
				TradeView.CODEC.listOf().fieldOf("trades").forGetter(WorkView::trades),
				PartyView.CODEC.listOf().fieldOf("parties").forGetter(WorkView::parties),
				RequestView.CODEC.optionalFieldOf("request").forGetter(WorkView::request)
		).apply(i, WorkView::new));

		static WorkView of(MinecraftServer server, Settlement s) {
			Labour.ensure(server, s);
			Workforce force = s.workforce;
			Map<String, Trade> trades = Labour.trades(server);
			Workforce.Conditions today = Labour.conditions(server, s);
			Map<String, Integer> targets = force.targets(trades, today);
			List<TradeView> rows = new ArrayList<>();

			trades.forEach((id, trade) -> {
				int[] grades = new int[Grade.values().length];
				force.workers().stream().filter(worker -> worker.trade().equals(id)).forEach(worker -> grades[worker.grade().ordinal()]++);
				Orders orders = force.orders(id);
				Area home = force.home(id);
				rows.add(new TradeView(id, force.count(id), targets.getOrDefault(id, 0), force.count(id) - force.atHome(id).size(), orders.wanted(), orders.priority().ordinal(),
						orders.funding(), force.places(id, trade, today), Arrays.stream(grades).boxed().toList(), force.yesterday(id),
						home == null || home.full <= 0 ? -1 : home.left() / home.full));
			});

			List<PartyView> parties = force.parties().stream().map(party -> new PartyView(party.trade, party.members.size(), party.x, party.z, party.daysLeft())).toList();
			return new WorkView(force.workers().size(), force.moves(), rows, parties,
					Labour.request(server, s).map(request -> new RequestView(request.kind().ordinal(), request.trade(), request.resource())));
		}
	}

	/** Something the people would like to build; {@code obstacle} is an index into {@link Obstacle}. */
	public record ProposalView(int id, String type, int level, String reason, int obstacle) {
		static final Codec<ProposalView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(ProposalView::id),
				Codec.STRING.fieldOf("type").forGetter(ProposalView::type),
				Codec.INT.fieldOf("level").forGetter(ProposalView::level),
				Codec.STRING.fieldOf("reason").forGetter(ProposalView::reason),
				Codec.INT.fieldOf("obstacle").forGetter(ProposalView::obstacle)
		).apply(i, ProposalView::new));
	}

	/**
	 * A building site.
	 *
	 * @param queued  whether it waits for another site to be finished
	 * @param missing goods still to be brought, in the order of {@link Resource}
	 */
	public record ProjectView(int id, String type, int level, double progress, boolean queued, boolean stuck, List<Double> missing, Optional<Plot> plot) {
		static final Codec<ProjectView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(ProjectView::id),
				Codec.STRING.fieldOf("type").forGetter(ProjectView::type),
				Codec.INT.fieldOf("level").forGetter(ProjectView::level),
				Codec.DOUBLE.fieldOf("progress").forGetter(ProjectView::progress),
				Codec.BOOL.fieldOf("queued").forGetter(ProjectView::queued),
				Codec.BOOL.fieldOf("stuck").forGetter(ProjectView::stuck),
				Codec.DOUBLE.listOf().fieldOf("missing").forGetter(ProjectView::missing),
				Plot.CODEC.optionalFieldOf("plot").forGetter(ProjectView::plot)
		).apply(i, ProjectView::new));
	}

	public record BuildingView(int id, String type, int level, int obstacle, Optional<Plot> plot) {
		static final Codec<BuildingView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(BuildingView::id),
				Codec.STRING.fieldOf("type").forGetter(BuildingView::type),
				Codec.INT.fieldOf("level").forGetter(BuildingView::level),
				Codec.INT.fieldOf("obstacle").forGetter(BuildingView::obstacle),
				Plot.CODEC.optionalFieldOf("plot").forGetter(BuildingView::plot)
		).apply(i, BuildingView::new));
	}

	/** A kind of building the ruler could order. Prices and effects are in the data packs, which clients know. */
	public record OfferView(String type, int count, int obstacle) {
		static final Codec<OfferView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("type").forGetter(OfferView::type),
				Codec.INT.fieldOf("count").forGetter(OfferView::count),
				Codec.INT.fieldOf("obstacle").forGetter(OfferView::obstacle)
		).apply(i, OfferView::new));
	}

	/**
	 * Everything about building in one settlement.
	 *
	 * @param shiftDays days left until {@code shift} is the new specialization, 0 if nothing is changing
	 * @param devoted   people working for the new specialization
	 * @param paths     what keeps the settlement from each {@link Specialization}, as indices into {@link Obstacle}
	 */
	public record BuildView(List<ProposalView> proposals, List<ProjectView> projects, List<BuildingView> buildings, List<OfferView> offers, Specialization focus,
			Specialization shift, int shiftDays, int devoted, List<Integer> paths, int builders, double upkeep) {
		static final Codec<BuildView> CODEC = RecordCodecBuilder.create(i -> i.group(
				ProposalView.CODEC.listOf().fieldOf("proposals").forGetter(BuildView::proposals),
				ProjectView.CODEC.listOf().fieldOf("projects").forGetter(BuildView::projects),
				BuildingView.CODEC.listOf().fieldOf("buildings").forGetter(BuildView::buildings),
				OfferView.CODEC.listOf().fieldOf("offers").forGetter(BuildView::offers),
				Specialization.CODEC.fieldOf("focus").forGetter(BuildView::focus),
				Specialization.CODEC.fieldOf("shift").forGetter(BuildView::shift),
				Codec.INT.fieldOf("shift_days").forGetter(BuildView::shiftDays),
				Codec.INT.fieldOf("devoted").forGetter(BuildView::devoted),
				Codec.INT.listOf().fieldOf("paths").forGetter(BuildView::paths),
				Codec.INT.fieldOf("builders").forGetter(BuildView::builders),
				Codec.DOUBLE.fieldOf("upkeep").forGetter(BuildView::upkeep)
		).apply(i, BuildView::new));

		static BuildView of(MinecraftServer server, Realm realm, Settlement s) {
			Works works = s.works;
			List<Project> active = works.active(Construction.effects(s));
			List<ProposalView> proposals = works.proposals().stream().filter(proposal -> Construction.catalogue().containsKey(proposal.type())).map(proposal -> {
				Building old = works.building(proposal.building());
				return new ProposalView(proposal.id(), proposal.type(), old == null ? 1 : old.level + 1, proposal.reason().id(),
						Construction.obstacle(KingdomsState.get(server), realm, s, proposal.type(), proposal.building()).ordinal());
			}).toList();
			List<ProjectView> projects = works.projects().stream().map(project -> new ProjectView(project.id, project.type, project.level, project.progress(), !active.contains(project),
					project.isStuck(), Arrays.stream(Resource.values()).map(project::missing).toList(), Optional.ofNullable(project.plot))).toList();
			List<BuildingView> buildings = works.buildings().stream().map(building -> new BuildingView(building.id, building.type, building.level,
					Construction.obstacle(KingdomsState.get(server), realm, s, building.type, building.id).ordinal(), Optional.ofNullable(building.plot))).toList();
			// Wonders have a page of their own.
			List<OfferView> offers = Construction.catalogue(s).keySet().stream().filter(type -> !Construction.catalogue().get(type).wonder())
					.map(type -> new OfferView(type, works.count(type), Construction.obstacle(KingdomsState.get(server), realm, s, type, 0).ordinal())).toList();
			Shift shift = works.shift();
			return new BuildView(proposals, projects, buildings, offers, works.focus(), shift == null ? Specialization.NONE : shift.to(), shift == null ? 0 : shift.daysLeft(),
					shift == null ? 0 : Construction.devoted(server, s, shift.to()),
					Arrays.stream(Specialization.values()).map(path -> Construction.shiftObstacle(realm, s, path).ordinal()).toList(),
					s.workforce.builders(Labour.trades(server), 1).size(), works.upkeep(Construction.catalogue()));
		}
	}

	/** How many people of a kind there are in a company. */
	public record PartView(String unit, int count) {
		static final Codec<PartView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("unit").forGetter(PartView::unit),
				Codec.INT.fieldOf("count").forGetter(PartView::count)
		).apply(i, PartView::new));
	}

	/**
	 * One kind of soldier. What it costs is in the data packs, which clients know.
	 *
	 * @param spare  how many are at home without a company
	 * @param grades people by {@link Experience}
	 * @param hurdle what keeps another one from being trained, as an index into {@link Hurdle}
	 */
	public record UnitView(String id, int count, int learning, int spare, List<Integer> grades, int hurdle) {
		static final Codec<UnitView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("id").forGetter(UnitView::id),
				Codec.INT.fieldOf("count").forGetter(UnitView::count),
				Codec.INT.fieldOf("learning").forGetter(UnitView::learning),
				Codec.INT.fieldOf("spare").forGetter(UnitView::spare),
				Codec.INT.listOf().fieldOf("grades").forGetter(UnitView::grades),
				Codec.INT.fieldOf("hurdle").forGetter(UnitView::hurdle)
		).apply(i, UnitView::new));
	}

	/** A band under contract. */
	public record BandView(int id, String name, double daily, int daysLeft, int term, double loyalty) {
		static final Codec<BandView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(BandView::id),
				Codec.STRING.fieldOf("name").forGetter(BandView::name),
				Codec.DOUBLE.fieldOf("daily").forGetter(BandView::daily),
				Codec.INT.fieldOf("days_left").forGetter(BandView::daysLeft),
				Codec.INT.fieldOf("term").forGetter(BandView::term),
				Codec.DOUBLE.fieldOf("loyalty").forGetter(BandView::loyalty)
		).apply(i, BandView::new));
	}

	/**
	 * A company.
	 *
	 * @param skill  experience of the captain, as an index into {@link Experience}
	 * @param target name of the settlement it marches to
	 */
	public record SquadView(int id, String captain, String temper, int skill, boolean general, List<PartView> parts, int formation, String order, String target, boolean away, int x, int z,
			double provisions, int hungry, Optional<BandView> band) {
		static final Codec<SquadView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(SquadView::id),
				Codec.STRING.fieldOf("captain").forGetter(SquadView::captain),
				Codec.STRING.fieldOf("temper").forGetter(SquadView::temper),
				Codec.INT.fieldOf("skill").forGetter(SquadView::skill),
				Codec.BOOL.fieldOf("general").forGetter(SquadView::general),
				PartView.CODEC.listOf().fieldOf("parts").forGetter(SquadView::parts),
				Codec.INT.fieldOf("formation").forGetter(SquadView::formation),
				Codec.STRING.fieldOf("order").forGetter(SquadView::order),
				Codec.STRING.fieldOf("target").forGetter(SquadView::target),
				Codec.BOOL.fieldOf("away").forGetter(SquadView::away),
				Codec.INT.fieldOf("x").forGetter(SquadView::x),
				Codec.INT.fieldOf("z").forGetter(SquadView::z),
				Codec.DOUBLE.fieldOf("provisions").forGetter(SquadView::provisions),
				Codec.INT.fieldOf("hungry").forGetter(SquadView::hungry),
				BandView.CODEC.optionalFieldOf("band").forGetter(SquadView::band)
		).apply(i, SquadView::new));

		public int people() {
			return parts.stream().mapToInt(PartView::count).sum();
		}
	}

	/** Mercenaries looking for work. */
	public record HireView(String name, String unit, int people, double daily, int days, double advance, int hurdle) {
		static final Codec<HireView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("name").forGetter(HireView::name),
				Codec.STRING.fieldOf("unit").forGetter(HireView::unit),
				Codec.INT.fieldOf("people").forGetter(HireView::people),
				Codec.DOUBLE.fieldOf("daily").forGetter(HireView::daily),
				Codec.INT.fieldOf("days").forGetter(HireView::days),
				Codec.DOUBLE.fieldOf("advance").forGetter(HireView::advance),
				Codec.INT.fieldOf("hurdle").forGetter(HireView::hurdle)
		).apply(i, HireView::new));
	}

	/** The army of one settlement. */
	public record ArmyView(int settlement, int regulars, int places, int quota, int horses, int stables, double training, int squadLimit, String general, boolean canForm, boolean canAppoint,
			boolean commandAll, List<UnitView> units, List<SquadView> squads, Optional<HireView> offer) {
		static final Codec<ArmyView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("settlement").forGetter(ArmyView::settlement),
				Codec.INT.fieldOf("regulars").forGetter(ArmyView::regulars),
				Codec.INT.fieldOf("places").forGetter(ArmyView::places),
				Codec.INT.fieldOf("quota").forGetter(ArmyView::quota),
				Codec.INT.fieldOf("horses").forGetter(ArmyView::horses),
				Codec.INT.fieldOf("stables").forGetter(ArmyView::stables),
				Codec.DOUBLE.fieldOf("training").forGetter(ArmyView::training),
				Codec.INT.fieldOf("squad_limit").forGetter(ArmyView::squadLimit),
				Codec.STRING.fieldOf("general").forGetter(ArmyView::general),
				Codec.BOOL.fieldOf("can_form").forGetter(ArmyView::canForm),
				Codec.BOOL.fieldOf("can_appoint").forGetter(ArmyView::canAppoint),
				Codec.BOOL.fieldOf("command_all").forGetter(ArmyView::commandAll),
				UnitView.CODEC.listOf().fieldOf("units").forGetter(ArmyView::units),
				SquadView.CODEC.listOf().fieldOf("squads").forGetter(ArmyView::squads),
				HireView.CODEC.optionalFieldOf("offer").forGetter(ArmyView::offer)
		).apply(i, ArmyView::new));

		static ArmyView of(MinecraftServer server, Realm realm, Settlement s) {
			Military.ensure(s);
			Army army = s.army;
			Map<String, Unit> units = Military.units();
			Army.Conditions town = Military.conditions(realm, s);
			List<UnitView> rows = new ArrayList<>();

			units.forEach((id, unit) -> {
				if (!unit.hired()) {
					List<Soldier> people = army.soldiers().stream().filter(soldier -> soldier.unit().equals(id)).toList();
					int[] grades = new int[Experience.values().length];
					people.forEach(soldier -> grades[soldier.experience().ordinal()]++);
					rows.add(new UnitView(id, people.size(), army.learning(id), (int) people.stream().filter(soldier -> soldier.squad() == 0).count(), Arrays.stream(grades).boxed().toList(),
							Military.hurdle(KingdomsState.get(server), realm, s, id).ordinal()));
				}
			});

			List<SquadView> squads = army.squads().stream().map(squad -> {
				Soldier captain = army.soldier(squad.captain());
				Map<String, Integer> parts = new LinkedHashMap<>();
				units.keySet().forEach(id -> parts.put(id, 0));
				army.members(squad).forEach(soldier -> parts.merge(soldier.unit(), 1, Integer::sum));
				Settlement target = KingdomsState.get(server).settlement(squad.target());
				Contract contract = army.contract(squad.contract());
				return new SquadView(squad.id, captain == null ? "" : captain.name, captain == null ? "" : captain.temper.id(), captain == null ? 0 : captain.experience().ordinal(),
						captain != null && army.general() == captain, parts.entrySet().stream().filter(entry -> entry.getValue() > 0).map(entry -> new PartView(entry.getKey(), entry.getValue())).toList(),
						squad.formation.ordinal(), squad.order().id(), target == null ? "" : target.name, squad.isAway(), (int) Math.floor(squad.x), (int) Math.floor(squad.z), squad.provisions(),
						squad.hungryDays(), contract == null ? Optional.empty()
								: Optional.of(new BandView(contract.id, contract.name, army.daily(contract), contract.daysLeft(), contract.term, contract.loyalty())));
			}).toList();

			return new ArmyView(s.id, army.regulars(), town.places(), army.quota(), army.horses(units), town.stables(), town.training(), army.squadLimit(town.level()),
					army.general() == null ? "" : army.general().name, army.canForm(town.level(), units), army.canAppoint(), Military.canCommandAll(s), rows, squads,
					Military.offer(server, s).map(offer -> new HireView(offer.name(), offer.unit(), offer.people(), offer.daily(), offer.days(), offer.advance(), Military.hiringHurdle(realm, s, offer).ordinal())));
		}
	}

	/**
	 * The books of one warehouse. Lists follow the order of {@link Resource}.
	 *
	 * @param capacity room for each kind of goods
	 * @param reserved goods set aside on the building sites
	 * @param wanted   goods the building sites are still waiting for
	 * @param goals    stock the settlement aims for
	 * @param ownGoals which of them the ruler has set himself
	 * @param near     whether the player stands by the desk and can touch the goods
	 */
	public record WarehouseView(int settlement, String name, List<Double> capacity, List<Double> stock, List<Double> reserved, List<Double> wanted, List<Double> change,
			List<Integer> goals, List<Boolean> ownGoals, boolean ruler, boolean near) {
		public static final Codec<WarehouseView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("settlement").forGetter(WarehouseView::settlement),
				Codec.STRING.fieldOf("name").forGetter(WarehouseView::name),
				Codec.DOUBLE.listOf().fieldOf("capacity").forGetter(WarehouseView::capacity),
				Codec.DOUBLE.listOf().fieldOf("stock").forGetter(WarehouseView::stock),
				Codec.DOUBLE.listOf().fieldOf("reserved").forGetter(WarehouseView::reserved),
				Codec.DOUBLE.listOf().fieldOf("wanted").forGetter(WarehouseView::wanted),
				Codec.DOUBLE.listOf().fieldOf("change").forGetter(WarehouseView::change),
				Codec.INT.listOf().fieldOf("goals").forGetter(WarehouseView::goals),
				Codec.BOOL.listOf().fieldOf("own_goals").forGetter(WarehouseView::ownGoals),
				Codec.BOOL.fieldOf("ruler").forGetter(WarehouseView::ruler),
				Codec.BOOL.fieldOf("near").forGetter(WarehouseView::near)
		).apply(i, WarehouseView::new));
	}

	static WarehouseView warehouse(ServerPlayer viewer, Settlement s) {
		List<Resource> all = List.of(Resource.values());
		boolean ruler = KingdomsState.get(viewer.level().getServer()).realmOf(s).isRuledBy(viewer.getUUID());
		Map<Resource, Double> reserved = s.works.reserved();
		Map<Resource, Double> missing = s.works.missing();
		return new WarehouseView(s.id, s.name, all.stream().map(resource -> Labour.capacity(s, resource)).toList(), all.stream().map(resource -> s.stock.getOrDefault(resource, 0.0)).toList(),
				all.stream().map(resource -> reserved.getOrDefault(resource, 0.0)).toList(), all.stream().map(resource -> missing.getOrDefault(resource, 0.0)).toList(),
				s.lastReport == null ? List.of() : s.lastReport.change(), all.stream().map(resource -> s.workforce.goal(resource, s.population)).toList(),
				all.stream().map(s.workforce::hasOwnGoal).toList(), ruler, Goods.atWarehouse(viewer, s));
	}

	/** What anybody may know about a realm. */
	public record RealmSummary(int id, String name, String culture, Heraldry heraldry, String ruler, boolean playerRuled, String personality, int settlements,
			int population, int soldiers, int x, int z) {
		static final Codec<RealmSummary> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(RealmSummary::id),
				Codec.STRING.fieldOf("name").forGetter(RealmSummary::name),
				Codec.STRING.fieldOf("culture").forGetter(RealmSummary::culture),
				Heraldry.CODEC.fieldOf("heraldry").forGetter(RealmSummary::heraldry),
				Codec.STRING.fieldOf("ruler").forGetter(RealmSummary::ruler),
				Codec.BOOL.fieldOf("player_ruled").forGetter(RealmSummary::playerRuled),
				Codec.STRING.fieldOf("personality").forGetter(RealmSummary::personality),
				Codec.INT.fieldOf("settlements").forGetter(RealmSummary::settlements),
				Codec.INT.fieldOf("population").forGetter(RealmSummary::population),
				Codec.INT.fieldOf("soldiers").forGetter(RealmSummary::soldiers),
				Codec.INT.fieldOf("x").forGetter(RealmSummary::x),
				Codec.INT.fieldOf("z").forGetter(RealmSummary::z)
		).apply(i, RealmSummary::new));

		static RealmSummary of(KingdomsState state, Realm realm) {
			List<Settlement> settlements = state.settlementsOf(realm);
			Settlement capital = state.settlement(realm.capitalId);
			return new RealmSummary(realm.id, realm.name, realm.culture.id(), realm.heraldry, realm.ruler == null ? "" : realm.ruler.fullName(),
					realm.ruler != null && realm.ruler.isPlayer(), realm.personality.id(), settlements.size(), settlements.stream().mapToInt(s -> s.population).sum(),
					settlements.stream().mapToInt(Settlement::soldiers).sum(), capital.site.center().getX(), capital.site.center().getZ());
		}
	}

	/** Numbers only the ruler sees. */
	public record Books(double treasury, int tax, double legitimacy, boolean atTreasury, boolean awaitingCultureChoice, int steward) {
		static final Codec<Books> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.DOUBLE.fieldOf("treasury").forGetter(Books::treasury),
				Codec.INT.fieldOf("tax").forGetter(Books::tax),
				Codec.DOUBLE.fieldOf("legitimacy").forGetter(Books::legitimacy),
				Codec.BOOL.fieldOf("at_treasury").forGetter(Books::atTreasury),
				Codec.BOOL.fieldOf("awaiting_culture_choice").forGetter(Books::awaitingCultureChoice),
				Codec.INT.fieldOf("steward").forGetter(Books::steward)
		).apply(i, Books::new));
	}

	/**
	 * @param armies one for each settlement, only for the ruler
	 * @param focus  settlement whose army the player asked about, 0 if none
	 */
	public record Register(RealmSummary realm, int capital, int day, int daysWithoutRuler, int interregnumDays, Optional<Books> books, List<SettlementView> settlements,
			List<RealmSummary> world, List<ChronicleEntry> chronicle, List<ArmyView> armies, int focus, Optional<DiplomacyView> diplomacy, Optional<WarView> war, Optional<CourtView> court, Optional<ProgressView> progress) {
		public static final Codec<Register> CODEC = RecordCodecBuilder.create(i -> i.group(
				RealmSummary.CODEC.fieldOf("realm").forGetter(Register::realm),
				Codec.INT.fieldOf("capital").forGetter(Register::capital),
				Codec.INT.fieldOf("day").forGetter(Register::day),
				Codec.INT.fieldOf("days_without_ruler").forGetter(Register::daysWithoutRuler),
				Codec.INT.fieldOf("interregnum_days").forGetter(Register::interregnumDays),
				Books.CODEC.optionalFieldOf("books").forGetter(Register::books),
				SettlementView.CODEC.listOf().fieldOf("settlements").forGetter(Register::settlements),
				RealmSummary.CODEC.listOf().fieldOf("world").forGetter(Register::world),
				ChronicleEntry.CODEC.listOf().fieldOf("chronicle").forGetter(Register::chronicle),
				ArmyView.CODEC.listOf().fieldOf("armies").forGetter(Register::armies),
				Codec.INT.fieldOf("focus").forGetter(Register::focus),
				DiplomacyView.CODEC.optionalFieldOf("diplomacy").forGetter(Register::diplomacy),
				WarView.CODEC.optionalFieldOf("war").forGetter(Register::war),
				CourtView.CODEC.optionalFieldOf("court").forGetter(Register::court),
				ProgressView.CODEC.optionalFieldOf("progress").forGetter(Register::progress)
		).apply(i, Register::new));
	}

	private Views() {
	}

	static Register register(ServerPlayer viewer, Realm realm, int focus, int foreign, int person, Optional<Component> word) {
		KingdomsState state = KingdomsState.get(viewer.level().getServer());
		boolean ruler = realm.isRuledBy(viewer.getUUID());
		Optional<Books> books = ruler
				? Optional.of(new Books(realm.treasury, realm.tax.ordinal(), realm.legitimacy, Government.atTreasury(viewer, realm), realm.awaitingCultureChoice, realm.steward))
				: Optional.empty();
		// A foreigner sees the towns but not their stores.
		List<SettlementView> settlements = state.settlementsOf(realm).stream().map(settlement -> SettlementView.of(viewer.level().getServer(), realm, settlement, ruler)).toList();
		List<ChronicleEntry> chronicle = state.chronicle();
		return new Register(RealmSummary.of(state, realm), realm.capitalId, state.lastDay(),
				realm.ruler == null ? state.lastDay() - realm.interregnumSince : -1, KingdomsConfig.get().interregnumDays, books, settlements,
				state.realms().stream().map(other -> RealmSummary.of(state, other)).toList(),
				List.copyOf(chronicle.subList(Math.max(0, chronicle.size() - CHRONICLE_SHOWN), chronicle.size())).reversed(),
				ruler ? state.settlementsOf(realm).stream().map(settlement -> ArmyView.of(viewer.level().getServer(), realm, settlement)).toList() : List.of(), focus,
				ruler ? Optional.of(DiplomacyView.of(viewer.level().getServer(), state, realm, foreign, word)) : Optional.empty(),
				ruler ? Optional.of(WarView.of(state, realm)) : Optional.empty(), ruler ? Optional.of(CourtView.of(state, realm, person)) : Optional.empty(),
				ruler ? Optional.of(ProgressView.of(state, realm)) : Optional.empty());
	}
}
