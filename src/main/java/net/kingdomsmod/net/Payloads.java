package net.kingdomsmod.net;

import java.util.Optional;

import java.util.List;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.Component;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.diplomacy.Deal;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.war.Terms;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Messages between server and client. The client only ever asks; the server decides. */
public final class Payloads {
	/** Opens the royal register, or refreshes it if it is already open. */
	/** @param page what the register opens on, empty to leave it to the reader */
	public record OpenRegister(Views.Register register, String page) implements CustomPacketPayload {
		public static final Type<OpenRegister> TYPE = new Type<>(Kingdoms.id("open_register"));
		public static final StreamCodec<RegistryFriendlyByteBuf, OpenRegister> CODEC = StreamCodec.composite(
				ByteBufCodecs.fromCodecWithRegistries(Views.Register.CODEC), OpenRegister::register,
				ByteBufCodecs.STRING_UTF8, OpenRegister::page,
				OpenRegister::new);

		@Override
		public Type<OpenRegister> type() {
			return TYPE;
		}
	}

	/** The player has walked into a settlement. */
	public record Arrival(String settlement, String realm, String ruler, String culture, int level, boolean own, Heraldry heraldry) implements CustomPacketPayload {
		public static final Type<Arrival> TYPE = new Type<>(Kingdoms.id("arrival"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Arrival> CODEC = StreamCodec.composite(
				ByteBufCodecs.STRING_UTF8, Arrival::settlement,
				ByteBufCodecs.STRING_UTF8, Arrival::realm,
				ByteBufCodecs.STRING_UTF8, Arrival::ruler,
				ByteBufCodecs.STRING_UTF8, Arrival::culture,
				ByteBufCodecs.VAR_INT, Arrival::level,
				ByteBufCodecs.BOOL, Arrival::own,
				ByteBufCodecs.fromCodecWithRegistries(Heraldry.CODEC), Arrival::heraldry,
				Arrival::new);

		@Override
		public Type<Arrival> type() {
			return TYPE;
		}
	}

	/** A first, small conquest lets the new ruler pick the culture (GDD 4.2). */
	public record ChooseCulture(String realm, String current) implements CustomPacketPayload {
		public static final Type<ChooseCulture> TYPE = new Type<>(Kingdoms.id("choose_culture"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ChooseCulture> CODEC = StreamCodec.composite(
				ByteBufCodecs.STRING_UTF8, ChooseCulture::realm,
				ByteBufCodecs.STRING_UTF8, ChooseCulture::current,
				ChooseCulture::new);

		@Override
		public Type<ChooseCulture> type() {
			return TYPE;
		}
	}

	/**
	 * Opens the map of the realms.
	 *
	 * @param refresh only meant for a map that is open already
	 */
	public record ShowMap(MapView view, boolean refresh) implements CustomPacketPayload {
		public static final Type<ShowMap> TYPE = new Type<>(Kingdoms.id("show_map"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ShowMap> CODEC = StreamCodec.composite(
				ByteBufCodecs.fromCodecWithRegistries(MapView.CODEC), ShowMap::view,
				ByteBufCodecs.BOOL, ShowMap::refresh,
				ShowMap::new);

		@Override
		public Type<ShowMap> type() {
			return TYPE;
		}
	}

	/** A sheet of ground for the map, see {@link net.kingdomsmod.work.Cartographer}. */
	public record MapSheet(int x, int z, byte[] ground) implements CustomPacketPayload {
		public static final Type<MapSheet> TYPE = new Type<>(Kingdoms.id("map_sheet"));
		public static final StreamCodec<RegistryFriendlyByteBuf, MapSheet> CODEC = StreamCodec.composite(
				ByteBufCodecs.INT, MapSheet::x,
				ByteBufCodecs.INT, MapSheet::z,
				ByteBufCodecs.byteArray(16384), MapSheet::ground,
				MapSheet::new);

		@Override
		public Type<MapSheet> type() {
			return TYPE;
		}
	}

	/** The player wants to see the map, or fresh news for the one he has open. */
	public record RequestMap(boolean refresh) implements CustomPacketPayload {
		public static final Type<RequestMap> TYPE = new Type<>(Kingdoms.id("request_map"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RequestMap> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, RequestMap::refresh, RequestMap::new);

		@Override
		public Type<RequestMap> type() {
			return TYPE;
		}
	}

	public record RequestSheet(int x, int z) implements CustomPacketPayload {
		public static final Type<RequestSheet> TYPE = new Type<>(Kingdoms.id("request_sheet"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RequestSheet> CODEC = StreamCodec.composite(ByteBufCodecs.INT, RequestSheet::x, ByteBufCodecs.INT, RequestSheet::z, RequestSheet::new);

		@Override
		public Type<RequestSheet> type() {
			return TYPE;
		}
	}

	/**
	 * What a ruler decides on the map.
	 *
	 * @param a town an outpost is for or a company comes from, or number of the plan or outpost
	 * @param b number of the company, or town it goes to
	 */
	public record MapOrder(Kind kind, int a, int b, int x, int z) implements CustomPacketPayload {
		public enum Kind {
			/** An outpost at a place. */
			FOUND,
			APPROVE,
			REFUSE,
			ABANDON,
			/** A company to a place in the country. */
			SEND,
			/** A company home. */
			RECALL,
			/** Families to an outpost, to make a village of it. */
			SETTLE
		}

		public static final Type<MapOrder> TYPE = new Type<>(Kingdoms.id("map_order"));
		public static final StreamCodec<RegistryFriendlyByteBuf, MapOrder> CODEC = StreamCodec.composite(
				ByteBufCodecs.idMapper(id -> Kind.values()[Math.floorMod(id, Kind.values().length)], Kind::ordinal), MapOrder::kind,
				ByteBufCodecs.VAR_INT, MapOrder::a,
				ByteBufCodecs.VAR_INT, MapOrder::b,
				ByteBufCodecs.INT, MapOrder::x,
				ByteBufCodecs.INT, MapOrder::z,
				MapOrder::new);

		@Override
		public Type<MapOrder> type() {
			return TYPE;
		}
	}

	/** The player pressed the register key. */
	/**
	 * What a ruler should know in the morning.
	 *
	 * @param change     in the treasury since yesterday, empty if nobody remembers
	 * @param waiting    how many things wait for a decision
	 * @param first      the most pressing one
	 * @param returning  whether the ruler has just come back to the world
	 */
	public record DayNews(int day, double treasury, Optional<Double> change, int population, int soldiers, int waiting, Optional<Component> first, boolean urgent, boolean returning)
			implements CustomPacketPayload {
		public static final Type<DayNews> TYPE = new Type<>(Kingdoms.id("day_news"));
		public static final StreamCodec<RegistryFriendlyByteBuf, DayNews> CODEC = ByteBufCodecs.fromCodecWithRegistries(RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("day").forGetter(DayNews::day),
				Codec.DOUBLE.fieldOf("treasury").forGetter(DayNews::treasury),
				Codec.DOUBLE.optionalFieldOf("change").forGetter(DayNews::change),
				Codec.INT.fieldOf("population").forGetter(DayNews::population),
				Codec.INT.fieldOf("soldiers").forGetter(DayNews::soldiers),
				Codec.INT.fieldOf("waiting").forGetter(DayNews::waiting),
				ComponentSerialization.CODEC.optionalFieldOf("first").forGetter(DayNews::first),
				Codec.BOOL.fieldOf("urgent").forGetter(DayNews::urgent),
				Codec.BOOL.fieldOf("returning").forGetter(DayNews::returning)
		).apply(i, DayNews::new)));

		@Override
		public Type<DayNews> type() {
			return TYPE;
		}
	}

	/** The rules of the world, in the order of {@link net.kingdomsmod.config.Setting}. */
	public record ShowOptions(List<Double> values, boolean allowed) implements CustomPacketPayload {
		public static final Type<ShowOptions> TYPE = new Type<>(Kingdoms.id("show_options"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ShowOptions> CODEC = StreamCodec.composite(
				ByteBufCodecs.DOUBLE.apply(ByteBufCodecs.list(64)), ShowOptions::values,
				ByteBufCodecs.BOOL, ShowOptions::allowed,
				ShowOptions::new);

		@Override
		public Type<ShowOptions> type() {
			return TYPE;
		}
	}

	/** Asks for the rules of the world, changing one first if {@code setting} is not negative. */
	public record OptionOrder(int setting, double value) implements CustomPacketPayload {
		public static final Type<OptionOrder> TYPE = new Type<>(Kingdoms.id("option_order"));
		public static final StreamCodec<RegistryFriendlyByteBuf, OptionOrder> CODEC = StreamCodec.composite(
				ByteBufCodecs.INT, OptionOrder::setting,
				ByteBufCodecs.DOUBLE, OptionOrder::value,
				OptionOrder::new);

		@Override
		public Type<OptionOrder> type() {
			return TYPE;
		}
	}

	public record RequestRegister() implements CustomPacketPayload {
		public static final Type<RequestRegister> TYPE = new Type<>(Kingdoms.id("request_register"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RequestRegister> CODEC = StreamCodec.unit(new RequestRegister());

		@Override
		public Type<RequestRegister> type() {
			return TYPE;
		}
	}

	/** A new name for a town of the ruler, or for the realm when the settlement is {@link #REALM}. */
	public record RenameOrder(int settlement, String name) implements CustomPacketPayload {
		public static final int REALM = -1;
		public static final Type<RenameOrder> TYPE = new Type<>(Kingdoms.id("rename"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RenameOrder> CODEC = StreamCodec.composite(
				ByteBufCodecs.INT, RenameOrder::settlement,
				ByteBufCodecs.stringUtf8(64), RenameOrder::name,
				RenameOrder::new);

		@Override
		public Type<RenameOrder> type() {
			return TYPE;
		}
	}

	/** A decision taken by a ruler in the register. */
	public record Decree(Kind kind, int value) implements CustomPacketPayload {
		public enum Kind {
			TAX,
			CAPITAL,
			CULTURE,
			DEPOSIT,
			WITHDRAW,
			REFORGE,
			ABDICATE,
			/** The value is the task given to the steward, or taken back from him. */
			STEWARD
		}

		public static final Type<Decree> TYPE = new Type<>(Kingdoms.id("decree"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Decree> CODEC = StreamCodec.composite(
				ByteBufCodecs.idMapper(id -> id >= 0 && id < Kind.values().length ? Kind.values()[id] : Kind.TAX, Kind::ordinal), Decree::kind,
				ByteBufCodecs.VAR_INT, Decree::value,
				Decree::new);

		@Override
		public Type<Decree> type() {
			return TYPE;
		}
	}

	/** What a ruler wants from one trade of one settlement. */
	public record WorkOrder(int settlement, String trade, Kind kind, int value) implements CustomPacketPayload {
		public enum Kind {
			PRIORITY,
			WANTED,
			FUNDING,
			EXPEDITION
		}

		public static final Type<WorkOrder> TYPE = new Type<>(Kingdoms.id("work_order"));
		public static final StreamCodec<RegistryFriendlyByteBuf, WorkOrder> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, WorkOrder::settlement,
				ByteBufCodecs.stringUtf8(256), WorkOrder::trade,
				ByteBufCodecs.idMapper(id -> Kind.values()[Math.floorMod(id, Kind.values().length)], Kind::ordinal), WorkOrder::kind,
				ByteBufCodecs.INT, WorkOrder::value,
				WorkOrder::new);

		@Override
		public Type<WorkOrder> type() {
			return TYPE;
		}
	}

	/**
	 * What a ruler decides about building in one of his settlements.
	 *
	 * @param target kind of building or specialization, for orders that start something new
	 * @param value  number of the proposal, building or site meant, for the others
	 */
	public record BuildOrder(int settlement, Kind kind, String target, int value) implements CustomPacketPayload {
		public enum Kind {
			APPROVE,
			REFUSE,
			BUILD,
			IMPROVE,
			CANCEL,
			SPECIALIZE
		}

		public static final Type<BuildOrder> TYPE = new Type<>(Kingdoms.id("build_order"));
		public static final StreamCodec<RegistryFriendlyByteBuf, BuildOrder> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, BuildOrder::settlement,
				ByteBufCodecs.idMapper(id -> Kind.values()[Math.floorMod(id, Kind.values().length)], Kind::ordinal), BuildOrder::kind,
				ByteBufCodecs.stringUtf8(256), BuildOrder::target,
				ByteBufCodecs.VAR_INT, BuildOrder::value,
				BuildOrder::new);

		@Override
		public Type<BuildOrder> type() {
			return TYPE;
		}
	}

	/**
	 * What a ruler decides about the army of one of his settlements.
	 *
	 * @param target kind of soldier, or id of the order given
	 * @param value  number of the company or contract meant; 0 stands for every company
	 * @param extra  settlement to march to
	 */
	public record ArmyOrder(int settlement, Kind kind, String target, int value, int extra) implements CustomPacketPayload {
		public enum Kind {
			QUOTA,
			TRAIN,
			FORM,
			DISBAND,
			JOIN,
			LEAVE,
			FORMATION,
			CAPTAIN,
			GENERAL,
			COMMAND,
			HIRE,
			RENEW,
			DISMISS,
			/** The rally key: companies nearby follow or halt. */
			RALLY
		}

		public static final Type<ArmyOrder> TYPE = new Type<>(Kingdoms.id("army_order"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ArmyOrder> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, ArmyOrder::settlement,
				ByteBufCodecs.idMapper(id -> Kind.values()[Math.floorMod(id, Kind.values().length)], Kind::ordinal), ArmyOrder::kind,
				ByteBufCodecs.stringUtf8(256), ArmyOrder::target,
				ByteBufCodecs.INT, ArmyOrder::value,
				ByteBufCodecs.INT, ArmyOrder::extra,
				ArmyOrder::new);

		@Override
		public Type<ArmyOrder> type() {
			return TYPE;
		}
	}

	/**
	 * Something a ruler wants from another one.
	 *
	 * @param target realm it is about; for answers the number of the offer or contract; for roads the town they start from
	 * @param extra  town a road leads to
	 * @param treaty treaty meant, as an index
	 * @param first  whether the sender would be the first side of it, the one who gets paid
	 * @param gift   coins for the signature, negative to ask for them; or just a present
	 */
	/**
	 * @param target a realm for {@link Kind#DECLARE}, a war for everything else
	 * @param cause  why, for a declaration
	 * @param terms  what peace should look like, for a proposal
	 */
	/**
	 * What a ruler has to say about knowledge, wonders and the days' events.
	 *
	 * @param target technology or wonder
	 * @param value  town, or the event he does something about
	 */
	public record ProgressOrder(Kind kind, String target, int value) implements CustomPacketPayload {
		public enum Kind {
			RESEARCH,
			WONDER,
			RELIEVE
		}

		public static final Type<ProgressOrder> TYPE = new Type<>(Kingdoms.id("progress_order"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ProgressOrder> CODEC = StreamCodec.composite(
				ByteBufCodecs.idMapper(id -> Kind.values()[Math.floorMod(id, Kind.values().length)], Kind::ordinal), ProgressOrder::kind,
				ByteBufCodecs.stringUtf8(256), ProgressOrder::target,
				ByteBufCodecs.VAR_INT, ProgressOrder::value,
				ProgressOrder::new);

		@Override
		public Type<ProgressOrder> type() {
			return TYPE;
		}
	}

	/**
	 * Something a ruler decides about his court.
	 *
	 * @param target realm, noble, prisoner, proposal or whatever else the order is about
	 * @param person the one whose hand is asked for
	 * @param value  who is to marry, what the spy has to do
	 */
	public record CourtOrder(Kind kind, int target, int person, int value, double coins) implements CustomPacketPayload {
		public enum Kind {
			GIFT,
			PROMOTE,
			ARREST,
			ARREST_PLOTTER,
			HEIR,
			MARRY,
			ACCEPT,
			REFUSE,
			WATCH,
			FAITH,
			TOLERANCE,
			SPY,
			FREE,
			RANSOM,
			PAY,
			EXECUTE
		}

		public static final Type<CourtOrder> TYPE = new Type<>(Kingdoms.id("court_order"));
		public static final StreamCodec<RegistryFriendlyByteBuf, CourtOrder> CODEC = StreamCodec.composite(
				ByteBufCodecs.idMapper(id -> Kind.values()[Math.floorMod(id, Kind.values().length)], Kind::ordinal), CourtOrder::kind,
				ByteBufCodecs.VAR_INT, CourtOrder::target,
				ByteBufCodecs.VAR_INT, CourtOrder::person,
				ByteBufCodecs.VAR_INT, CourtOrder::value,
				ByteBufCodecs.DOUBLE, CourtOrder::coins,
				CourtOrder::new);

		@Override
		public Type<CourtOrder> type() {
			return TYPE;
		}
	}

	public record WarOrder(Kind kind, int target, String cause, Terms terms) implements CustomPacketPayload {
		public enum Kind {
			DECLARE,
			JOIN,
			REFUSE,
			PROPOSE,
			ACCEPT,
			DECLINE,
			SURRENDER
		}

		public static final Type<WarOrder> TYPE = new Type<>(Kingdoms.id("war_order"));
		public static final StreamCodec<RegistryFriendlyByteBuf, WarOrder> CODEC = StreamCodec.composite(
				ByteBufCodecs.idMapper(id -> Kind.values()[Math.floorMod(id, Kind.values().length)], Kind::ordinal), WarOrder::kind,
				ByteBufCodecs.VAR_INT, WarOrder::target,
				ByteBufCodecs.stringUtf8(40), WarOrder::cause,
				ByteBufCodecs.fromCodecWithRegistries(Terms.CODEC), WarOrder::terms,
				WarOrder::new);

		@Override
		public Type<WarOrder> type() {
			return TYPE;
		}
	}

	public record DiplomacyOrder(Kind kind, int target, int extra, int treaty, boolean first, double fee, double gift, Optional<Deal> deal) implements CustomPacketPayload {
		public enum Kind {
			PROPOSE,
			GIFT,
			ACCEPT,
			DECLINE,
			RENOUNCE,
			BETRAY,
			TRADE,
			CANCEL,
			ROAD
		}

		public static final Type<DiplomacyOrder> TYPE = new Type<>(Kingdoms.id("diplomacy_order"));
		public static final StreamCodec<RegistryFriendlyByteBuf, DiplomacyOrder> CODEC = StreamCodec.composite(
				ByteBufCodecs.idMapper(id -> Kind.values()[Math.floorMod(id, Kind.values().length)], Kind::ordinal), DiplomacyOrder::kind,
				ByteBufCodecs.VAR_INT, DiplomacyOrder::target,
				ByteBufCodecs.VAR_INT, DiplomacyOrder::extra,
				ByteBufCodecs.VAR_INT, DiplomacyOrder::treaty,
				ByteBufCodecs.BOOL, DiplomacyOrder::first,
				ByteBufCodecs.DOUBLE, DiplomacyOrder::fee,
				ByteBufCodecs.DOUBLE, DiplomacyOrder::gift,
				ByteBufCodecs.optional(ByteBufCodecs.fromCodecWithRegistries(Deal.CODEC)), DiplomacyOrder::deal,
				DiplomacyOrder::new);

		public DiplomacyOrder(Kind kind, int target) {
			this(kind, target, 0, 0, true, 0, 0, Optional.empty());
		}

		@Override
		public Type<DiplomacyOrder> type() {
			return TYPE;
		}
	}

	/** Opens the books of a warehouse, or refreshes them. */
	public record OpenWarehouse(Views.WarehouseView view) implements CustomPacketPayload {
		public static final Type<OpenWarehouse> TYPE = new Type<>(Kingdoms.id("open_warehouse"));
		public static final StreamCodec<RegistryFriendlyByteBuf, OpenWarehouse> CODEC = ByteBufCodecs.fromCodecWithRegistries(Views.WarehouseView.CODEC)
				.map(OpenWarehouse::new, OpenWarehouse::view);

		@Override
		public Type<OpenWarehouse> type() {
			return TYPE;
		}
	}

	/** Something done at a warehouse; {@code resource} is an index into {@link net.kingdomsmod.rule.Resource}. */
	public record WarehouseOrder(int settlement, int resource, Kind kind, int value) implements CustomPacketPayload {
		public enum Kind {
			LOOK,
			GOAL,
			DEPOSIT,
			WITHDRAW,
			/** Everything the player carries that the warehouse can use, whatever it is. */
			DEPOSIT_ALL
		}

		public static final Type<WarehouseOrder> TYPE = new Type<>(Kingdoms.id("warehouse_order"));
		public static final StreamCodec<RegistryFriendlyByteBuf, WarehouseOrder> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, WarehouseOrder::settlement,
				ByteBufCodecs.VAR_INT, WarehouseOrder::resource,
				ByteBufCodecs.idMapper(id -> Kind.values()[Math.floorMod(id, Kind.values().length)], Kind::ordinal), WarehouseOrder::kind,
				ByteBufCodecs.INT, WarehouseOrder::value,
				WarehouseOrder::new);

		@Override
		public Type<WarehouseOrder> type() {
			return TYPE;
		}
	}

	private Payloads() {
	}
}
