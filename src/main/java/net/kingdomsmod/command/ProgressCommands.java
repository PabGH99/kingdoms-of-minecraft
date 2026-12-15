package net.kingdomsmod.command;

import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.kingdomsmod.progress.Happening;
import net.kingdomsmod.progress.Research;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.work.BuildingType;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.EventType;
import net.kingdomsmod.work.Events;
import net.kingdomsmod.work.Scholars;
import net.kingdomsmod.work.TechnologyType;
import net.kingdomsmod.work.Wonders;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/** Research, wonders and events from the chat. */
final class ProgressCommands {
	private static final String EVERYTHING = "all";

	private ProgressCommands() {
	}

	static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
		root.then(Commands.literal("research").executes(ProgressCommands::research).then(word("technology", () -> Scholars.catalogue().keySet()).executes(ProgressCommands::study)));
		root.then(Commands.literal("wonders").executes(ProgressCommands::wonders));
		root.then(Commands.literal("events").executes(ProgressCommands::events));
		root.then(KingdomsCommand.operator("event").then(word("event", () -> Events.catalogue().keySet()).executes(ProgressCommands::event)));
		root.then(KingdomsCommand.operator("learn").then(word("technology", () -> Scholars.catalogue().keySet()).executes(ProgressCommands::learn)));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, String> word(String name, Supplier<Collection<String>> words) {
		return Commands.argument(name, StringArgumentType.word()).suggests((context, builder) -> SharedSuggestionProvider.suggest(words.get().stream().map(id -> Identifier.parse(id).getPath()), builder));
	}

	private static Component list(List<Component> parts) {
		MutableComponent all = Component.empty();
		parts.forEach(part -> all.append(all.getSiblings().isEmpty() ? "" : ", ").append(part));
		return all;
	}

	private static int research(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		KingdomsState state = KingdomsCommand.state(context);
		Realm realm = KingdomsCommand.ownRealm(context);
		Research research = Scholars.of(state, realm);
		KingdomsCommand.say(context, Component.translatable("commands.kingdoms.research.known", list(Scholars.catalogue().keySet().stream().filter(research::knows).map(TechnologyType::name).toList())));
		String current = research.current();
		KingdomsCommand.say(context, current.isEmpty() ? Component.translatable("commands.kingdoms.research.none")
				: Component.translatable("commands.kingdoms.research.current", TechnologyType.name(current), Math.round(100 * Math.min(1, research.progress(current) / Scholars.cost(state, realm, current)))));
		return research.known().size();
	}

	private static int study(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Realm realm = KingdomsCommand.ownRealm(context);
		String word = StringArgumentType.getString(context, "technology");
		String id = Scholars.named(word);

		if (id == null) {
			context.getSource().sendFailure(Component.translatable("commands.kingdoms.research.unknown", word));
			return 0;
		}

		Research.Hurdle hurdle = Scholars.begin(KingdomsCommand.state(context), realm, id);

		if (hurdle != Research.Hurdle.NONE) {
			context.getSource().sendFailure(Component.translatable(hurdle.translationKey()));
			return 0;
		}

		KingdomsCommand.say(context, Component.translatable("commands.kingdoms.research.begun", TechnologyType.name(id)));
		return 1;
	}

	private static int wonders(CommandContext<CommandSourceStack> context) {
		KingdomsState state = KingdomsCommand.state(context);
		int standing = 0;

		for (String id : Construction.catalogue().keySet()) {
			if (!Construction.catalogue().get(id).wonder()) {
				continue;
			}

			Settlement home = Wonders.home(state, id);
			List<Settlement> sites = Wonders.sites(state, id);

			if (home != null) {
				standing++;
				KingdomsCommand.say(context, Component.translatable("commands.kingdoms.wonders.stands", BuildingType.name(id), home.name, state.realmOf(home).name).withStyle(ChatFormatting.GOLD));
			} else {
				KingdomsCommand.say(context, sites.isEmpty() ? Component.translatable("commands.kingdoms.wonders.free", BuildingType.name(id))
						: Component.translatable("commands.kingdoms.wonders.rivals", BuildingType.name(id), list(sites.stream().<Component>map(town -> Component.literal(town.name)).toList())));
			}
		}

		return standing;
	}

	private static int events(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		KingdomsState state = KingdomsCommand.state(context);
		int count = 0;

		for (Settlement town : state.settlementsOf(KingdomsCommand.ownRealm(context))) {
			for (Happening happening : state.progress().in(town.id)) {
				KingdomsCommand.say(context, Component.translatable("commands.kingdoms.events.line", town.name, EventType.name(happening.event()), happening.days()));
				count++;
			}
		}

		if (count == 0) {
			KingdomsCommand.say(context, Component.translatable("commands.kingdoms.events.none"));
		}

		return count;
	}

	private static int event(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Settlement town = KingdomsCommand.nearest(context);
		String word = StringArgumentType.getString(context, "event");
		String id = Events.named(word);

		if (id == null) {
			context.getSource().sendFailure(Component.translatable("commands.kingdoms.event.unknown", word));
			return 0;
		}

		if (!Events.strike(context.getSource().getServer(), KingdomsCommand.state(context), town, id)) {
			context.getSource().sendFailure(Component.translatable("commands.kingdoms.event.impossible", town.name));
			return 0;
		}

		KingdomsCommand.say(context, Component.translatable("commands.kingdoms.event.done", town.name, EventType.name(id)));
		return 1;
	}

	private static int learn(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		KingdomsState state = KingdomsCommand.state(context);
		Realm realm = state.realmOf(KingdomsCommand.nearest(context));
		String word = StringArgumentType.getString(context, "technology");
		String id = Scholars.named(word);

		if (id == null && !word.equals(EVERYTHING)) {
			context.getSource().sendFailure(Component.translatable("commands.kingdoms.research.unknown", word));
			return 0;
		}

		List<String> lessons = (id == null ? Scholars.catalogue().keySet().stream() : java.util.stream.Stream.of(id)).filter(each -> !Scholars.knows(state, realm, each)).toList();
		lessons.forEach(each -> Scholars.teach(context.getSource().getServer(), state, realm, each));
		KingdomsCommand.say(context, Component.translatable("commands.kingdoms.learn", realm.name, list(lessons.stream().map(TechnologyType::name).toList())));
		return lessons.size();
	}
}
