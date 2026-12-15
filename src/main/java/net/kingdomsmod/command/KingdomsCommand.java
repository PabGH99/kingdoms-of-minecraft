package net.kingdomsmod.command;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.kingdomsmod.court.Captive;
import net.kingdomsmod.court.Court;
import net.kingdomsmod.court.Intrigue;
import net.kingdomsmod.court.Kin;
import net.kingdomsmod.court.Mission;
import net.kingdomsmod.court.Noble;
import net.kingdomsmod.court.Plot;
import net.kingdomsmod.army.Army;
import net.kingdomsmod.army.Soldier;
import net.kingdomsmod.army.Squad;
import net.kingdomsmod.diplomacy.Offer;
import net.kingdomsmod.diplomacy.Pact;
import net.kingdomsmod.diplomacy.Relation;
import net.kingdomsmod.diplomacy.Shipment;
import net.kingdomsmod.diplomacy.TradeContract;
import net.kingdomsmod.net.KingdomsNetwork;
import net.kingdomsmod.realm.Government;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.land.Land;
import net.kingdomsmod.land.Outpost;
import net.kingdomsmod.realm.Borders;
import net.kingdomsmod.work.Lands;
import net.kingdomsmod.work.Statesman;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.realm.Simulation;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.TaxLevel;
import net.kingdomsmod.war.Terms;
import net.kingdomsmod.war.War;
import net.kingdomsmod.work.Commerce;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.Courts;
import net.kingdomsmod.work.Diplomacy;
import net.kingdomsmod.work.Labour;
import net.kingdomsmod.work.Military;
import net.kingdomsmod.work.Spies;
import net.kingdomsmod.work.Wars;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * {@code /kingdoms}: looking things up for everyone, quick orders for rulers, shortcuts for testing
 * for operators. {@code /kingdoms help} lists them all.
 */
public final class KingdomsCommand {
	private static final SimpleCommandExceptionType NO_SETTLEMENTS = new SimpleCommandExceptionType(Component.translatable("commands.kingdoms.none"));
	private static final SimpleCommandExceptionType NO_REALM = new SimpleCommandExceptionType(Component.translatable("commands.kingdoms.no_realm"));
	private static final SimpleCommandExceptionType NO_ARMY = new SimpleCommandExceptionType(Component.translatable("commands.kingdoms.army.none"));
	private static final SimpleCommandExceptionType NO_GENERAL = new SimpleCommandExceptionType(Component.translatable("commands.kingdoms.army.no_general"));
	private static final SimpleCommandExceptionType OVERWORLD = new SimpleCommandExceptionType(Component.translatable("commands.kingdoms.overworld"));
	private static final DynamicCommandExceptionType UNKNOWN = new DynamicCommandExceptionType(name -> Component.translatable("commands.kingdoms.unknown", name));

	private static final DynamicCommandExceptionType NO_WAR = new DynamicCommandExceptionType(name -> Component.translatable("commands.kingdoms.war.none", name));

	private static final String ALL = "all";
	private static final int LIST_LIMIT = 40;
	private static final String[] PAGES = {"realm", "settlements", "economy", "work", "build", "army", "diplomacy", "court", "progress", "world", "chronicle"};
	private static final String[] HELP = {"register", "info", "list", "list level 3", "list mine", "find ", "near", "near 3", "home", "stock", "tax normal", "army", "army all follow", "army 1 patrol", "relations", "treaties", "offers", "accept 1", "trade", "caravans",
			"map", "land", "borders", "outposts", "powers", "court", "faith", "prisoners", "spy watch ", "research", "research writing", "wonders", "events", "wars", "war declare ", "war peace ", "war surrender ", "war join ", "war refuse "};
	private static final String[] HELP_OPERATORS = {"tp ", "day 1", "crown", "finish", "soldiers 5", "treasury add 100", "stores add wood 100", "mood 80", "trust 60", "plot", "event famine", "learn writing", "war between "};

	private KingdomsCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("kingdoms").executes(KingdomsCommand::openRegister)
				.then(Commands.literal("help").executes(KingdomsCommand::help))
				.then(Commands.literal("register").executes(KingdomsCommand::openRegister)
						.then(Commands.argument("page", StringArgumentType.word()).suggests((context, builder) -> SharedSuggestionProvider.suggest(PAGES, builder)).executes(KingdomsCommand::openPage)))
				.then(Commands.literal("info").executes(context -> info(context, nearest(context)))
						.then(settlement().executes(context -> info(context, named(context)))))
				.then(Commands.literal("list").executes(context -> list(context, settlement -> true))
						.then(Commands.literal("mine").executes(context -> {
							Realm realm = ownRealm(context);
							return list(context, settlement -> settlement.realmId == realm.id);
						}))
						.then(Commands.literal("level").then(level().executes(context -> {
							int level = IntegerArgumentType.getInteger(context, "level");
							return list(context, settlement -> settlement.level.index() == level);
						}))))
				.then(Commands.literal("find").then(Commands.argument("name", StringArgumentType.greedyString()).suggests(KNOWN).executes(KingdomsCommand::find)))
				.then(Commands.literal("near").executes(context -> near(context, settlement -> true))
						.then(level().executes(context -> {
							int level = IntegerArgumentType.getInteger(context, "level");
							return near(context, settlement -> settlement.level.index() == level);
						})))
				.then(Commands.literal("home").executes(KingdomsCommand::home))
				.then(Commands.literal("stock").executes(context -> stock(context, hereOrNearest(context)))
						.then(settlement().executes(context -> stock(context, named(context)))))
				.then(tax())
				.then(army())
				.then(Commands.literal("relations").executes(KingdomsCommand::relations))
				.then(Commands.literal("treaties").executes(KingdomsCommand::treaties))
				.then(Commands.literal("offers").executes(KingdomsCommand::offers))
				.then(Commands.literal("accept").then(offer().executes(context -> answer(context, true))))
				.then(Commands.literal("decline").then(offer().executes(context -> answer(context, false))))
				.then(Commands.literal("trade").executes(KingdomsCommand::trade))
				.then(Commands.literal("caravans").executes(KingdomsCommand::caravans))
				.then(Commands.literal("wars").executes(KingdomsCommand::wars))
				.then(Commands.literal("map").executes(context -> {
					KingdomsNetwork.openMap(context.getSource().getPlayerOrException());
					return 1;
				}))
				.then(Commands.literal("land").executes(KingdomsCommand::land))
				.then(Commands.literal("borders").executes(KingdomsCommand::borders))
				.then(Commands.literal("outposts").executes(KingdomsCommand::outposts))
				.then(Commands.literal("powers").executes(KingdomsCommand::powers))
				.then(Commands.literal("court").executes(KingdomsCommand::court))
				.then(Commands.literal("faith").executes(KingdomsCommand::faith))
				.then(Commands.literal("prisoners").executes(KingdomsCommand::prisoners))
				.then(spies())
				.then(war());

		operators(root);
		ProgressCommands.register(root);
		dispatcher.register(root);
	}

	private static void operators(LiteralArgumentBuilder<CommandSourceStack> root) {
		root.then(operator("plot").executes(context -> plot(context, false)).then(Commands.literal("strike").executes(context -> plot(context, true))));
		root.then(operator("day").executes(context -> day(context, 1))
				.then(Commands.argument("days", IntegerArgumentType.integer(1, 365)).executes(context -> day(context, IntegerArgumentType.getInteger(context, "days")))));
		root.then(operator("crown").executes(KingdomsCommand::crown));
		root.then(operator("tp").then(settlement().executes(KingdomsCommand::teleport)));
		root.then(operator("finish").executes(KingdomsCommand::finish));
		root.then(operator("soldiers").then(Commands.argument("count", IntegerArgumentType.integer(1, 200)).executes(KingdomsCommand::soldiers)));
		root.then(operator("mood").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100)).executes(KingdomsCommand::mood)));
		root.then(operator("trust").then(Commands.argument("amount", IntegerArgumentType.integer(-100, 100)).executes(KingdomsCommand::trust)));
		root.then(Commands.literal("war").then(operator("between").then(Commands.argument("first", StringArgumentType.string()).suggests(QUOTED)
				.then(Commands.argument("second", StringArgumentType.string()).suggests(QUOTED).executes(KingdomsCommand::between)))));
		root.then(operator("treasury")
				.then(Commands.literal("add").then(amount().executes(context -> treasury(context, true))))
				.then(Commands.literal("set").then(amount().executes(context -> treasury(context, false)))));
		LiteralArgumentBuilder<CommandSourceStack> add = Commands.literal("add");
		LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set");

		for (Resource resource : Resource.values()) {
			add.then(Commands.literal(resource.id()).then(amount().executes(context -> changeStock(context, resource, true))));
			set.then(Commands.literal(resource.id()).then(amount().executes(context -> changeStock(context, resource, false))));
		}

		// A literal of the same name merges with the one everybody may use.
		root.then(operator("stores").then(add).then(set));
	}

	static LiteralArgumentBuilder<CommandSourceStack> operator(String name) {
		return Commands.literal(name).requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
	}

	private static ArgumentBuilder<CommandSourceStack, ?> tax() {
		LiteralArgumentBuilder<CommandSourceStack> tax = Commands.literal("tax");

		for (TaxLevel level : TaxLevel.values()) {
			tax.then(Commands.literal(level.id()).executes(context -> {
				Realm realm = ownRealm(context);
				Government.setTax(context.getSource().getPlayerOrException(), realm, level);
				context.getSource().sendSuccess(() -> Component.translatable("commands.kingdoms.tax", realm.name, Component.translatable(level.translationKey())), false);
				return 1;
			}));
		}

		return tax;
	}

	private static ArgumentBuilder<CommandSourceStack, ?> army() {
		RequiredArgumentBuilder<CommandSourceStack, String> company = Commands.argument("company", StringArgumentType.word()).suggests((context, builder) -> {
			ServerPlayer player = context.getSource().getPlayer();
			builder.suggest(ALL);

			if (player != null) {
				Realm realm = state(context).realmRuledBy(player.getUUID());

				if (realm != null) {
					for (int i = 1; i <= companies(state(context), realm).size(); i++) {
						builder.suggest(i);
					}
				}
			}

			return builder.buildFuture();
		});

		for (Squad.Order order : Squad.Order.values()) {
			if (order == Squad.Order.MARCH) {
				company.then(Commands.literal(order.id()).then(settlement().suggests(GOALS).executes(context -> command(context, order, named(context)))));
			} else {
				company.then(Commands.literal(order.id()).executes(context -> command(context, order, null)));
			}
		}

		return Commands.literal("army").executes(KingdomsCommand::companies).then(company);
	}

	// --- arguments ------------------------------------------------------------------------------

	private static final SuggestionProvider<CommandSourceStack> KNOWN = (context, builder) -> SharedSuggestionProvider.suggest(state(context).settlements().stream().map(settlement -> settlement.name), builder);

	private static final SuggestionProvider<CommandSourceStack> REALMS = (context, builder) -> SharedSuggestionProvider.suggest(state(context).realms().stream().map(realm -> realm.name), builder);

	private static final SuggestionProvider<CommandSourceStack> QUOTED = (context, builder) -> SharedSuggestionProvider.suggest(state(context).realms().stream().map(realm -> '"' + realm.name + '"'), builder);

	/** Where the companies of a ruler may go: his own towns, and those of his enemies. */
	private static final SuggestionProvider<CommandSourceStack> GOALS = (context, builder) -> {
		ServerPlayer player = context.getSource().getPlayer();
		Realm realm = player == null ? null : state(context).realmRuledBy(player.getUUID());
		return SharedSuggestionProvider.suggest(realm == null ? Stream.empty()
				: state(context).settlements().stream().filter(town -> Diplomacy.mayCross(state(context), realm, town)).map(town -> town.name), builder);
	};

	private static RequiredArgumentBuilder<CommandSourceStack, String> settlement() {
		return Commands.argument("settlement", StringArgumentType.greedyString()).suggests(KNOWN);
	}

	private static RequiredArgumentBuilder<CommandSourceStack, Integer> level() {
		return Commands.argument("level", IntegerArgumentType.integer(0, 4)).suggests((context, builder) -> {
			for (int level = 0; level <= 4; level++) {
				builder.suggest(level, Component.translatable("level.kingdoms." + level));
			}

			return builder.buildFuture();
		});
	}

	private static RequiredArgumentBuilder<CommandSourceStack, Integer> offer() {
		return Commands.argument("offer", IntegerArgumentType.integer(1));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, Double> amount() {
		return Commands.argument("amount", DoubleArgumentType.doubleArg(0, 1e6));
	}

	static KingdomsState state(CommandContext<CommandSourceStack> context) {
		return KingdomsState.get(context.getSource().getServer());
	}

	private static BlockPos position(CommandContext<CommandSourceStack> context) {
		return BlockPos.containing(context.getSource().getPosition());
	}

	private static double distance(BlockPos from, Settlement settlement) {
		return Math.hypot(from.getX() - settlement.site.center().getX(), from.getZ() - settlement.site.center().getZ());
	}

	static Settlement nearest(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Settlement settlement = state(context).nearest(position(context));

		if (settlement == null) {
			throw NO_SETTLEMENTS.create();
		}

		return settlement;
	}

	/** The settlement the player stands in, or else the nearest of his own, or else the nearest. */
	private static Settlement hereOrNearest(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Settlement here = state(context).settlementAt(position(context));
		ServerPlayer player = context.getSource().getPlayer();
		Realm realm = player == null ? null : state(context).realmRuledBy(player.getUUID());

		if (here != null || realm == null) {
			return here == null ? nearest(context) : here;
		}

		return state(context).settlementsOf(realm).stream().min(Comparator.comparingDouble(settlement -> distance(position(context), settlement))).orElseThrow(NO_SETTLEMENTS::create);
	}

	private static Settlement named(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		String name = StringArgumentType.getString(context, "settlement").strip();
		return matches(state(context), name).stream().findFirst().orElseThrow(() -> UNKNOWN.create(name));
	}

	/** Exact names first, then whatever begins with or contains the text. */
	private static List<Settlement> matches(KingdomsState state, String text) {
		String wanted = text.toLowerCase(Locale.ROOT);
		return state.settlements().stream().filter(settlement -> settlement.name.toLowerCase(Locale.ROOT).contains(wanted))
				.sorted(Comparator.comparingInt(settlement -> {
					String name = settlement.name.toLowerCase(Locale.ROOT);
					return name.equals(wanted) ? 0 : name.startsWith(wanted) ? 1 : 2;
				})).toList();
	}

	static Realm ownRealm(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Realm realm = state(context).realmRuledBy(context.getSource().getPlayerOrException().getUUID());

		if (realm == null) {
			throw NO_REALM.create();
		}

		return realm;
	}

	static void say(CommandContext<CommandSourceStack> context, Component text) {
		context.getSource().sendSuccess(() -> text, false);
	}

	private static Component number(double value) {
		return Component.literal(String.format(Locale.ROOT, "%,d", Math.round(value)).replace(',', '.'));
	}

	// --- looking things up ----------------------------------------------------------------------

	private static int help(CommandContext<CommandSourceStack> context) {
		say(context, Component.translatable("commands.kingdoms.help").withStyle(ChatFormatting.GOLD));
		help(context, HELP);

		if (Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(context.getSource())) {
			say(context, Component.translatable("commands.kingdoms.help.operators").withStyle(ChatFormatting.GOLD));
			help(context, HELP_OPERATORS);
			say(context, Component.literal(" ").append(Places.action(Component.literal("/locate village 3"), "/locate village 3", Component.translatable("commands.kingdoms.help.hint"))).append(" ")
					.append(Component.translatable("commands.kingdoms.help.locate").withStyle(ChatFormatting.GRAY)));
		}

		return 1;
	}

	private static void help(CommandContext<CommandSourceStack> context, String[] commands) {
		for (String example : commands) {
			String command = "/kingdoms " + example;
			Component shown = command.endsWith(" ") ? Component.literal(command).append(Component.translatable("commands.kingdoms.help.name")) : Component.literal(command);
			String key = "commands.kingdoms.help." + example.strip().replace(' ', '_');
			say(context, Component.literal(" ").append(Places.action(shown, command, Component.translatable("commands.kingdoms.help.hint"))).append(" ")
					.append(Component.translatable(key).withStyle(ChatFormatting.GRAY)));
		}
	}

	private static int openPage(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		if (!KingdomsNetwork.openPage(context.getSource().getPlayerOrException(), StringArgumentType.getString(context, "page"))) {
			context.getSource().sendFailure(Component.translatable("commands.kingdoms.no_realm"));
			return 0;
		}

		return Command.SINGLE_SUCCESS;
	}

	private static int openRegister(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		KingdomsNetwork.openOwnRegister(context.getSource().getPlayerOrException());
		return Command.SINGLE_SUCCESS;
	}

	private static int info(CommandContext<CommandSourceStack> context, Settlement settlement) {
		Realm realm = state(context).realmOf(settlement);
		say(context, describe(context, settlement));

		if (context.getSource().getPlayer() != null) {
			KingdomsNetwork.openRegister(context.getSource().getPlayer(), realm);
		}

		return 1;
	}

	private static int list(CommandContext<CommandSourceStack> context, Predicate<Settlement> filter) throws CommandSyntaxException {
		BlockPos from = position(context);
		List<Settlement> found = state(context).settlements().stream().filter(filter).sorted(Comparator.comparingDouble(settlement -> distance(from, settlement))).toList();

		if (found.isEmpty()) {
			throw NO_SETTLEMENTS.create();
		}

		found.stream().limit(LIST_LIMIT).forEach(settlement -> say(context, describe(context, settlement)));

		if (found.size() > LIST_LIMIT) {
			say(context, Component.translatable("commands.kingdoms.more", found.size() - LIST_LIMIT).withStyle(ChatFormatting.GRAY));
		}

		return found.size();
	}

	private static int find(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		String name = StringArgumentType.getString(context, "name").strip();
		List<Settlement> found = matches(state(context), name);

		if (found.isEmpty()) {
			throw UNKNOWN.create(name);
		}

		found.stream().limit(5).forEach(settlement -> say(context, describe(context, settlement)));
		return found.size();
	}

	private static int near(CommandContext<CommandSourceStack> context, Predicate<Settlement> filter) throws CommandSyntaxException {
		BlockPos from = position(context);
		Settlement settlement = state(context).settlements().stream().filter(filter).min(Comparator.comparingDouble(each -> distance(from, each))).orElseThrow(NO_SETTLEMENTS::create);
		say(context, describe(context, settlement));
		return Math.max(1, (int) distance(from, settlement));
	}

	private static int home(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Realm realm = ownRealm(context);
		Settlement capital = state(context).settlement(realm.capitalId);
		say(context, describe(context, capital));
		return Math.max(1, (int) distance(position(context), capital));
	}

	private static Component describe(CommandContext<CommandSourceStack> context, Settlement settlement) {
		Realm realm = state(context).realmOf(settlement);
		MutableComponent name = Component.literal(settlement.name).withStyle(ChatFormatting.GOLD);
		return Component.translatable("commands.kingdoms.entry", name, settlement.level.index(), Component.translatable(settlement.culture.translationKey()), realm.name,
				realm.ruler == null ? Component.translatable("gui.kingdoms.no_ruler") : realm.ruler.fullName(), Places.link(settlement.site.center(), context.getSource().getServer().overworld()),
				(int) distance(position(context), settlement));
	}

	private static int stock(CommandContext<CommandSourceStack> context, Settlement settlement) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayer();
		Realm realm = state(context).realmOf(settlement);

		// What is in the stores is the ruler's business (and the operators').
		if (player != null && !realm.isRuledBy(player.getUUID()) && !Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(context.getSource())) {
			throw NO_REALM.create();
		}

		say(context, Component.translatable("commands.kingdoms.stock", Component.literal(settlement.name).withStyle(ChatFormatting.GOLD), number(realm.treasury), settlement.population, settlement.soldiers(),
				Math.round(settlement.satisfaction) + "%"));

		for (Resource resource : Resource.values()) {
			double change = settlement.lastReport == null || settlement.lastReport.change().isEmpty() ? 0 : settlement.lastReport.change().get(resource.ordinal());
			say(context, Component.translatable("commands.kingdoms.stock.line", Component.translatable(resource.translationKey()), number(settlement.stock.getOrDefault(resource, 0.0)),
					number(Labour.capacity(settlement, resource)),
					Component.literal(String.format(Locale.ROOT, "%+.1f", change)).withStyle(change < 0 ? ChatFormatting.RED : ChatFormatting.GREEN)));
		}

		return 1;
	}

	// --- the army -------------------------------------------------------------------------------

	private record Company(Settlement home, Squad squad) {
	}

	private static List<Company> companies(KingdomsState state, Realm realm) {
		return state.settlementsOf(realm).stream().flatMap(home -> home.army.squads().stream().map(squad -> new Company(home, squad))).toList();
	}

	private static int companies(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Realm realm = ownRealm(context);
		List<Company> companies = companies(state(context), realm);

		for (Settlement settlement : state(context).settlementsOf(realm)) {
			say(context, Component.translatable("commands.kingdoms.army.town", Component.literal(settlement.name).withStyle(ChatFormatting.GOLD), settlement.army.regulars(), Simulation.garrison(settlement),
					settlement.army.size() - settlement.army.regulars()));
		}

		for (int i = 0; i < companies.size(); i++) {
			Squad squad = companies.get(i).squad;
			Army army = companies.get(i).home.army;
			Soldier captain = army.soldier(squad.captain());
			Component where = squad.isAway() ? Places.link(BlockPos.containing(squad.x, 0, squad.z), context.getSource().getServer().overworld()) : Component.literal(companies.get(i).home.name);
			say(context, Component.translatable("commands.kingdoms.army.company", i + 1, captain == null ? "-" : captain.name, army.members(squad).size(), Component.translatable(squad.order().translationKey()), where));
		}

		if (companies.isEmpty()) {
			say(context, Component.translatable("commands.kingdoms.army.none").withStyle(ChatFormatting.GRAY));
		}

		return companies.size();
	}

	private static int command(CommandContext<CommandSourceStack> context, Squad.Order order, Settlement target) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		Realm realm = ownRealm(context);
		KingdomsState state = state(context);
		List<Company> companies = companies(state, realm);
		String wanted = StringArgumentType.getString(context, "company");

		if (player.level().dimension() != Level.OVERWORLD) {
			throw OVERWORLD.create();
		}

		int obeyed = 0;

		if (wanted.equals(ALL)) {
			List<Settlement> towns = state.settlementsOf(realm).stream().filter(town -> !town.army.squads().isEmpty()).toList();

			if (towns.isEmpty()) {
				throw NO_ARMY.create();
			}

			for (Settlement town : towns) {
				if (Military.canCommandAll(town)) {
					obeyed += KingdomsNetwork.commandAll(state, realm, town, order, player.blockPosition(), player.getYRot(), target);
				}
			}

			if (obeyed == 0) {
				throw NO_GENERAL.create();
			}
		} else {
			int index = wanted.chars().allMatch(Character::isDigit) && wanted.length() < 5 ? Integer.parseInt(wanted) - 1 : -1;

			if (index < 0 || index >= companies.size()) {
				throw NO_ARMY.create();
			}

			Company company = companies.get(index);
			obeyed = Military.command(state, realm, company.home, company.squad, order, player.blockPosition(), player.getYRot(), target) ? 1 : 0;
		}

		if (obeyed == 0) {
			context.getSource().sendFailure(Component.translatable("commands.kingdoms.army.refused"));
			return 0;
		}

		state.setDirty();
		int count = obeyed;
		context.getSource().sendSuccess(() -> Component.translatable("commands.kingdoms.army.ordered", count, Component.translatable(order.translationKey())), false);
		return obeyed;
	}

	// --- other realms ---------------------------------------------------------------------------

	private static int relations(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Realm realm = ownRealm(context);
		KingdomsState state = state(context);
		List<Realm> known = Diplomacy.neighbours(state, realm);
		say(context, Component.translatable("commands.kingdoms.relations", Component.literal(realm.name).withStyle(ChatFormatting.GOLD), Math.round(state.diplomacy().reputation(realm.id))));

		for (Realm other : known) {
			double trust = state.diplomacy().trust(realm.id, other.id);
			Component mood = Component.translatable(Relation.Mood.of(trust).translationKey()).withStyle(trust >= 15 ? ChatFormatting.GREEN : trust >= -20 ? ChatFormatting.YELLOW : ChatFormatting.RED);
			say(context, Component.translatable("commands.kingdoms.relations.line", Component.literal(other.name).withStyle(ChatFormatting.GOLD), mood, Math.round(trust), (int) Diplomacy.distance(state, realm, other)));
		}

		return known.size();
	}

	private static int treaties(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Realm realm = ownRealm(context);
		KingdomsState state = state(context);
		List<Pact> pacts = state.diplomacy().pacts().stream().filter(pact -> pact.binds(realm.id) && state.realm(pact.other(realm.id)) != null).toList();

		for (Pact pact : pacts) {
			Component treaty = Component.translatable(pact.treaty.translationKey());
			String other = state.realm(pact.other(realm.id)).name;
			say(context, pact.fee <= 0 ? Component.translatable("commands.kingdoms.treaties.line", treaty, other)
					: Component.translatable(pact.first == realm.id ? "commands.kingdoms.treaties.line.get" : "commands.kingdoms.treaties.line.pay", treaty, other, Diplomacy.number(pact.fee)));
		}

		if (pacts.isEmpty()) {
			say(context, Component.translatable("commands.kingdoms.treaties.none").withStyle(ChatFormatting.GRAY));
		}

		return pacts.size();
	}

	private static List<Offer> offers(CommandContext<CommandSourceStack> context, Realm realm) {
		return state(context).diplomacy().offers().stream().filter(offer -> offer.to() == realm.id && Diplomacy.hasArrived(context.getSource().getServer(), offer)).toList();
	}

	private static int offers(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Realm realm = ownRealm(context);
		List<Offer> offers = offers(context, realm);

		for (int i = 0; i < offers.size(); i++) {
			Realm from = state(context).realm(offers.get(i).from());

			if (from != null) {
				say(context, Component.literal((i + 1) + ". ").append(Diplomacy.describe(state(context), offers.get(i), from)).append(" ")
						.append(Places.action(Component.translatable("gui.kingdoms.diplomacy.accept"), "/kingdoms accept " + (i + 1), Component.translatable("commands.kingdoms.help.hint"))).append(" ")
						.append(Places.action(Component.translatable("gui.kingdoms.diplomacy.decline"), "/kingdoms decline " + (i + 1), Component.translatable("commands.kingdoms.help.hint"))));
			}
		}

		if (offers.isEmpty()) {
			say(context, Component.translatable("gui.kingdoms.diplomacy.offers.none").withStyle(ChatFormatting.GRAY));
		}

		return offers.size();
	}

	private static int answer(CommandContext<CommandSourceStack> context, boolean yes) throws CommandSyntaxException {
		Realm realm = ownRealm(context);
		List<Offer> offers = offers(context, realm);
		int index = IntegerArgumentType.getInteger(context, "offer") - 1;

		if (index >= offers.size()) {
			context.getSource().sendFailure(Component.translatable("gui.kingdoms.diplomacy.offers.none"));
			return 0;
		}

		if (!yes) {
			Diplomacy.decline(context.getSource().getServer(), state(context), offers.get(index));
			say(context, Component.translatable("commands.kingdoms.declined"));
		} else if (!Diplomacy.accept(context.getSource().getServer(), state(context), offers.get(index))) {
			context.getSource().sendFailure(Component.translatable("message.kingdoms.offer.impossible"));
			return 0;
		}

		return 1;
	}

	private static int trade(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Realm realm = ownRealm(context);
		KingdomsState state = state(context);
		List<TradeContract> contracts = state.diplomacy().contracts().stream().filter(contract -> isOwn(state, realm, contract.deal.seller()) || isOwn(state, realm, contract.deal.buyer())).toList();
		contracts.forEach(contract -> say(context, Component.empty().append(Commerce.describe(state, contract.deal)).append(" ")
				.append(Component.translatable("gui.kingdoms.trade.state", contract.left(), Math.max(0, contract.next - state.lastDay())).withStyle(ChatFormatting.GRAY))));

		if (contracts.isEmpty()) {
			say(context, Component.translatable("gui.kingdoms.trade.none").withStyle(ChatFormatting.GRAY));
		}

		return contracts.size();
	}

	private static boolean isOwn(KingdomsState state, Realm realm, int settlement) {
		Settlement town = state.settlement(settlement);
		return town != null && town.realmId == realm.id;
	}

	private static int caravans(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Realm realm = ownRealm(context);
		KingdomsState state = state(context);
		List<Shipment> shipments = state.diplomacy().shipments().stream().filter(shipment -> isOwn(state, realm, shipment.home) || isOwn(state, realm, shipment.target)).toList();

		for (Shipment shipment : shipments) {
			Settlement from = state.settlement(shipment.back ? shipment.target : shipment.home);
			Settlement to = state.settlement(shipment.back ? shipment.home : shipment.target);

			if (from != null && to != null) {
				say(context, Component.translatable("commands.kingdoms.caravans.line", from.name, to.name, shipment.cargo.isEmpty() && shipment.coins <= 0 ? Component.translatable("gui.kingdoms.trade.empty") : Commerce.load(shipment),
						Places.link(BlockPos.containing(shipment.place().x(), 0, shipment.place().z()), context.getSource().getServer().overworld())));
			}
		}

		if (shipments.isEmpty()) {
			say(context, Component.translatable("commands.kingdoms.caravans.none").withStyle(ChatFormatting.GRAY));
		}

		return shipments.size();
	}

	// --- war ------------------------------------------------------------------------------------

	private interface Deed {
		int run(CommandContext<CommandSourceStack> context, Realm own, Realm other) throws CommandSyntaxException;
	}

	private static ArgumentBuilder<CommandSourceStack, ?> war() {
		LiteralArgumentBuilder<CommandSourceStack> war = Commands.literal("war").executes(KingdomsCommand::wars);
		deed(war, "declare", (context, own, other) -> {
			KingdomsState state = state(context);

			if (!Wars.declare(context.getSource().getServer(), state, own, other, Wars.causes(state, own, other).getFirst())) {
				context.getSource().sendFailure(Component.translatable("message.kingdoms.war.impossible", other.name));
				return 0;
			}

			return 1;
		});
		deed(war, "peace", (context, own, other) -> {
			War between = principal(context, own, other);
			say(context, KingdomsNetwork.propose(context.getSource().getServer(), state(context), own, between, Terms.WHITE));
			return 1;
		});
		deed(war, "surrender", (context, own, other) -> Wars.surrender(context.getSource().getServer(), state(context), principal(context, own, other), own) ? 1 : 0);
		deed(war, "join", (context, own, other) -> respond(context, own, other, true));
		deed(war, "refuse", (context, own, other) -> respond(context, own, other, false));
		return war;
	}

	private static void deed(LiteralArgumentBuilder<CommandSourceStack> war, String name, Deed deed) {
		war.then(Commands.literal(name).then(Commands.argument("realm", StringArgumentType.greedyString()).suggests(REALMS)
				.executes(context -> deed.run(context, ownRealm(context), realm(context, StringArgumentType.getString(context, "realm"))))));
	}

	/** A realm by its name, or else the one a town of that name belongs to. */
	private static Realm realm(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
		KingdomsState state = state(context);
		String wanted = name.strip().toLowerCase(Locale.ROOT);
		return state.realms().stream().filter(realm -> realm.name.toLowerCase(Locale.ROOT).contains(wanted)).min(Comparator.comparingInt(realm -> realm.name.length()))
				.or(() -> matches(state, wanted).stream().findFirst().map(state::realmOf)).orElseThrow(() -> UNKNOWN.create(name));
	}

	/** The war the two realms lead against each other. */
	private static War principal(CommandContext<CommandSourceStack> context, Realm own, Realm other) throws CommandSyntaxException {
		War war = state(context).wars().between(own.id, other.id);

		if (war == null || !war.isPrincipal(own.id)) {
			throw NO_WAR.create(other.name);
		}

		return war;
	}

	private static int respond(CommandContext<CommandSourceStack> context, Realm own, Realm friend, boolean yes) throws CommandSyntaxException {
		KingdomsState state = state(context);
		War war = state.wars().wars().stream().filter(each -> each.called().contains(own.id) && each.isPrincipal(friend.id)).findFirst().orElseThrow(() -> NO_WAR.create(friend.name));
		return Wars.answer(context.getSource().getServer(), state, war, own, yes) ? 1 : 0;
	}

	/** Every war in the world: those in the chronicle are already common knowledge. */
	// --- the land -------------------------------------------------------------------------------

	private static int land(CommandContext<CommandSourceStack> context) {
		KingdomsState state = state(context);
		BlockPos here = position(context);
		Land.Claim claim = Lands.at(state, here.getX(), here.getZ());
		say(context, Borders.describe(state, claim));
		Settlement town = claim == null ? null : state.settlement(claim.town());

		if (town != null) {
			Land.Tract tract = Lands.of(state).tract(town.id);
			say(context, Component.translatable("commands.kingdoms.land.province", town.name, tract.cells(), tract.contested(), Math.round(Lands.control(state, town) * 100)).withStyle(ChatFormatting.GRAY));
			Lands.riches(state, town).forEach(deposit -> say(context, Component.translatable("commands.kingdoms.land.riches", Component.translatable(deposit.riches().translationKey()), deposit.x(), deposit.z(),
					Math.round(deposit.distanceTo(here.getX(), here.getZ()))).withStyle(ChatFormatting.GRAY)));
		}

		return claim == null ? 0 : 1;
	}

	private static int borders(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		boolean on = Borders.toggle(context.getSource().getPlayerOrException());
		say(context, Component.translatable(on ? "commands.kingdoms.borders.on" : "commands.kingdoms.borders.off"));
		return on ? 1 : 0;
	}

	private static int outposts(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Realm realm = ownRealm(context);
		KingdomsState state = state(context);
		int count = 0;

		for (Outpost post : state.lands().outposts()) {
			Settlement town = state.settlement(post.town);

			if (town != null && town.realmId == realm.id) {
				count++;
				say(context, post.isReady() ? Component.translatable("commands.kingdoms.outposts.line", post.name, town.name, post.x, post.z)
						: Component.translatable("commands.kingdoms.outposts.building", post.name, town.name, post.x, post.z, Math.round(post.progress() * 100)));
			}
		}

		if (count == 0) {
			say(context, Component.translatable("commands.kingdoms.outposts.none").withStyle(ChatFormatting.GRAY));
		}

		return count;
	}

	private static int court(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Realm realm = ownRealm(context);
		KingdomsState state = state(context);
		Court court = Courts.of(state, realm);
		say(context, Courts.heir(state, realm).<Component>map(heir -> Component.translatable("commands.kingdoms.court.heir", realm.name, heir.name())).orElseGet(() -> Component.translatable("commands.kingdoms.court.no_heir", realm.name)));
		court.family().forEach(kin -> say(context, Component.translatable(kin.tie() == Kin.Tie.CHILD ? "commands.kingdoms.court.child" : "commands.kingdoms.court.relative", kin.fullName(), kin.age()).withStyle(ChatFormatting.GRAY)));
		court.nobles().forEach(noble -> say(context, Component.translatable("commands.kingdoms.court.noble", Component.translatable(noble.title().translationKey()), noble.fullName(), state.settlement(noble.town) == null ? "?" : state.settlement(noble.town).name,
				Math.round(noble.loyalty())).withStyle(noble.loyalty() < Intrigue.DISLOYAL ? ChatFormatting.RED : ChatFormatting.WHITE)));
		return court.nobles().size();
	}

	private static int faith(CommandContext<CommandSourceStack> context) {
		KingdomsState state = state(context);

		for (Realm realm : state.realms()) {
			Court court = Courts.of(state, realm);
			say(context, Component.translatable(court.tolerant ? "commands.kingdoms.faith.line" : "commands.kingdoms.faith.strict", realm.name, Component.translatable(court.faith.translationKey())));
		}

		return state.realms().size();
	}

	private static int prisoners(CommandContext<CommandSourceStack> context) {
		KingdomsState state = state(context);

		for (Captive captive : state.court().captives()) {
			Realm from = state.realm(captive.from());
			Realm holder = state.realm(captive.holder());
			say(context, Component.translatable("commands.kingdoms.prisoners.line", captive.name(), Component.translatable(captive.kind().translationKey()), from == null ? "?" : from.name, holder == null ? "?" : holder.name, captive.days()));
		}

		if (state.court().captives().isEmpty()) {
			say(context, Component.translatable("commands.kingdoms.prisoners.none").withStyle(ChatFormatting.GRAY));
		}

		return state.court().captives().size();
	}

	private static LiteralArgumentBuilder<CommandSourceStack> spies() {
		LiteralArgumentBuilder<CommandSourceStack> spy = Commands.literal("spy");

		for (Mission mission : Mission.values()) {
			spy.then(Commands.literal(mission.id()).then(Commands.argument("realm", StringArgumentType.greedyString()).suggests(REALMS).executes(context -> {
				KingdomsState state = state(context);
				Realm own = ownRealm(context);
				String name = StringArgumentType.getString(context, "realm");
				Realm other = state.realms().stream().filter(realm -> realm.name.equalsIgnoreCase(name)).findFirst().orElse(null);

				if (other == null) {
					say(context, Component.translatable("commands.kingdoms.spy.unknown", name));
					return 0;
				}

				say(context, Spies.send(state, own, other, mission));
				return 1;
			})));
		}

		return spy;
	}

	/** Stages a conspiracy against the ruler of the place, for trying things out. */
	private static int plot(CommandContext<CommandSourceStack> context, boolean strike) throws CommandSyntaxException {
		KingdomsState state = state(context);
		Settlement town = nearest(context);
		Realm realm = state.realmOf(town);
		Court court = Courts.of(state, realm);
		Noble leader = Courts.seated(state, court).stream().min(Comparator.comparingDouble(Noble::loyalty)).orElse(null);

		if (leader == null || realm.ruler == null) {
			say(context, Component.translatable("commands.kingdoms.plot.nobody", realm.name));
			return 0;
		}

		leader.sway(-100);
		court.plot = new Plot(false, leader.id, leader.fullName(), leader.town, 0.5, true, false);
		say(context, Component.translatable("commands.kingdoms.plot", leader.fullName(), realm.name));

		if (strike) {
			Courts.strike(context.getSource().getServer(), state, realm, court, 0);
		}

		state.setDirty();
		return 1;
	}

	private static int powers(CommandContext<CommandSourceStack> context) {
		KingdomsState state = state(context);
		List<Realm> realms = state.realms().stream().sorted(Comparator.comparingDouble((Realm realm) -> -Statesman.power(state, realm))).limit(10).toList();

		for (int i = 0; i < realms.size(); i++) {
			Realm realm = realms.get(i);
			say(context, Component.translatable("commands.kingdoms.powers.line", i + 1, realm.name, Math.round(Statesman.power(state, realm)), state.settlementsOf(realm).size(),
					state.settlementsOf(realm).stream().mapToInt(Settlement::soldiers).sum())
					.withStyle(state.lands().hegemon == realm.id ? ChatFormatting.GOLD : ChatFormatting.WHITE));
		}

		return realms.size();
	}

	private static int wars(CommandContext<CommandSourceStack> context) {
		KingdomsState state = state(context);

		for (War war : state.wars().wars()) {
			say(context, Component.translatable("commands.kingdoms.wars.line", names(state, war, 1), names(state, war, -1), Component.translatable(war.cause.translationKey()), state.lastDay() - war.started() + 1,
					Math.round(war.score(war.first)), war.lost(1), war.lost(-1)));
		}

		for (Settlement town : state.settlements()) {
			if (state.isOccupied(town)) {
				say(context, Component.translatable("gui.kingdoms.war.front.held", town.name, state.holder(town).name).withStyle(ChatFormatting.GRAY));
			}
		}

		if (state.wars().wars().isEmpty()) {
			say(context, Component.translatable("commands.kingdoms.wars.none").withStyle(ChatFormatting.GRAY));
		}

		return state.wars().wars().size();
	}

	private static Component names(KingdomsState state, War war, int side) {
		return Component.literal(String.join(", ", war.people(side).stream().map(state::realm).filter(java.util.Objects::nonNull).map(realm -> realm.name).toList())).withStyle(ChatFormatting.GOLD);
	}

	// --- operators ------------------------------------------------------------------------------

	private static int between(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		KingdomsState state = state(context);
		Realm first = realm(context, StringArgumentType.getString(context, "first"));
		Realm second = realm(context, StringArgumentType.getString(context, "second"));

		if (first == second || state.wars().areAtWar(first.id, second.id) || state.wars().areComrades(first.id, second.id)) {
			context.getSource().sendFailure(Component.translatable("message.kingdoms.war.impossible", second.name));
			return 0;
		}

		Wars.begin(context.getSource().getServer(), state, first, second, Wars.causes(state, first, second).getFirst());
		context.getSource().sendSuccess(() -> Component.translatable("commands.kingdoms.war.between", first.name, second.name), true);
		return 1;
	}

	/** Sets how much the nearest foreign realm thinks of the player's own. */
	private static int trust(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Realm realm = ownRealm(context);
		KingdomsState state = state(context);
		BlockPos from = position(context);
		Realm other = state.realmOf(state.settlements().stream().filter(town -> town.realmId != realm.id).min(Comparator.comparingDouble(town -> distance(from, town))).orElseThrow(NO_SETTLEMENTS::create));
		int amount = IntegerArgumentType.getInteger(context, "amount");
		state.diplomacy().sway(realm.id, other.id, amount - state.diplomacy().trust(realm.id, other.id));
		state.setDirty();
		context.getSource().sendSuccess(() -> Component.translatable("commands.kingdoms.trust", other.name, amount), true);
		return Math.max(1, amount);
	}

	private static int day(CommandContext<CommandSourceStack> context, int days) {
		for (int i = 0; i < days; i++) {
			Simulation.passExtraDay(context.getSource().getServer(), state(context));
		}

		context.getSource().sendSuccess(() -> Component.translatable("commands.kingdoms.day", days), true);
		return days;
	}

	private static int crown(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Realm realm = state(context).realmOf(nearest(context));
		context.getSource().getPlayerOrException().getInventory().add(Government.trueCrown(realm));
		context.getSource().sendSuccess(() -> Component.translatable("commands.kingdoms.crown", realm.name), true);
		return 1;
	}

	private static int teleport(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Settlement settlement = named(context);
		ServerPlayer player = context.getSource().getPlayerOrException();
		MinecraftServer server = context.getSource().getServer();
		ServerLevel level = server.overworld();
		// In front of the castle, where there is sky above; the town square otherwise.
		BlockPos goal = settlement.site.palace().map(palace -> palace.entrance().relative(palace.facing(), 3)).orElse(settlement.site.center());
		level.getChunk(goal);
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, goal.getX(), goal.getZ());
		player.teleportTo(level, goal.getX() + 0.5, y, goal.getZ() + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), true);
		context.getSource().sendSuccess(() -> Component.translatable("commands.kingdoms.tp", settlement.name), true);
		return 1;
	}

	private static int finish(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Settlement settlement = hereOrNearest(context);
		int finished = Construction.finishAll(context.getSource().getServer(), state(context).realmOf(settlement), settlement)
				+ Lands.finishAll(context.getSource().getServer(), state(context), settlement);
		state(context).setDirty();
		context.getSource().sendSuccess(() -> Component.translatable("commands.kingdoms.finish", finished, settlement.name), true);
		return finished;
	}

	private static int soldiers(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Settlement settlement = hereOrNearest(context);
		int count = IntegerArgumentType.getInteger(context, "count");

		for (int i = 0; i < count; i++) {
			Military.enlist(settlement);
		}

		state(context).setDirty();
		context.getSource().sendSuccess(() -> Component.translatable("commands.kingdoms.soldiers", count, settlement.name), true);
		return count;
	}

	private static int mood(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Settlement settlement = hereOrNearest(context);
		int percent = IntegerArgumentType.getInteger(context, "percent");
		settlement.satisfaction = percent;
		state(context).setDirty();
		context.getSource().sendSuccess(() -> Component.translatable("commands.kingdoms.mood", settlement.name, percent), true);
		return percent;
	}

	private static int treasury(CommandContext<CommandSourceStack> context, boolean add) throws CommandSyntaxException {
		Realm realm = state(context).realmOf(hereOrNearest(context));
		realm.treasury = DoubleArgumentType.getDouble(context, "amount") + (add ? realm.treasury : 0);
		state(context).setDirty();
		context.getSource().sendSuccess(() -> Component.translatable("commands.kingdoms.treasury", realm.name, number(realm.treasury)), true);
		return (int) realm.treasury;
	}

	private static int changeStock(CommandContext<CommandSourceStack> context, Resource resource, boolean add) throws CommandSyntaxException {
		Settlement settlement = hereOrNearest(context);
		double wanted = DoubleArgumentType.getDouble(context, "amount") + (add ? settlement.stock.getOrDefault(resource, 0.0) : 0);
		double amount = Math.min(wanted, Labour.capacity(settlement, resource));
		settlement.stock.put(resource, amount);
		state(context).setDirty();
		context.getSource().sendSuccess(() -> Component.translatable("commands.kingdoms.stores", settlement.name, Component.translatable(resource.translationKey()), number(amount)), true);
		return (int) amount;
	}
}
