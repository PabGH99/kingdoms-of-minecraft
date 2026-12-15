package net.kingdomsmod.realm;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Records events and tells players about them (GDD 17.1). */
public final class Chronicle {
	private Chronicle() {
	}

	/** Written down only: routine news that players look up when they care. */
	public static void note(KingdomsState state, String event, String... args) {
		state.record(new ChronicleEntry(state.lastDay(), event, List.of(args)));
	}

	/** A word to the ruler, if a player who is there to hear it. Not written down. */
	/** News that ask for a decision open the right page when they are clicked. */
	private static Component linked(Component message) {
		String key = message.getContents() instanceof TranslatableContents text ? text.getKey().replace("message.kingdoms.", "") : "";
		String page = key.startsWith("outpost") || key.equals("deposit") ? "map"
				: key.startsWith("build.") ? "register build" : key.startsWith("expedition.") ? "register work" : key.startsWith("progress.") || key.startsWith("event.") ? "register progress"
				: key.startsWith("offer") || key.startsWith("messenger.") || key.startsWith("deal.") || key.startsWith("treaty.") || key.startsWith("war.") || key.startsWith("peace.") ? "register diplomacy"
				: key.startsWith("plot.") || key.startsWith("wedding.") || key.startsWith("court.") || key.startsWith("ransom.") || key.startsWith("spy.") ? "register court"
				: key.startsWith("army.") || key.startsWith("band.") ? "register army" : key.equals("strike") || key.equals("desertion") || key.startsWith("flight") ? "register economy" : "";
		return page.isEmpty() ? message : message.copy().withStyle(style -> style.withClickEvent(new ClickEvent.RunCommand("/kingdoms " + page))
				.withHoverEvent(new HoverEvent.ShowText(Component.translatable("message.kingdoms.open_page"))));
	}

	public static void tell(MinecraftServer server, Realm realm, Component message) {
		if (realm.ruler != null && realm.ruler.isPlayer()) {
			ServerPlayer player = server.getPlayerList().getPlayer(realm.ruler.player().orElseThrow());

			if (player != null) {
				player.sendSystemMessage(linked(message));
			}
		}
	}

	/** Written down and announced to the whole world. */
	public static void proclaim(MinecraftServer server, String event, String... args) {
		KingdomsState state = KingdomsState.get(server);
		ChronicleEntry entry = new ChronicleEntry(state.lastDay(), event, List.of(args));
		state.record(entry);
		server.getPlayerList().broadcastSystemMessage(
				Component.translatable("chronicle.kingdoms.prefix").withStyle(ChatFormatting.GOLD).append(" ").append(entry.text().copy().withStyle(ChatFormatting.YELLOW)), false);
	}

	/** Announced if a player rules one of the realms it is about, or else only written down: the world is full of other people's business. */
	public static void proclaim(MinecraftServer server, List<Realm> concerned, String event, String... args) {
		if (concerned.stream().anyMatch(realm -> realm.ruler != null && realm.ruler.isPlayer())) {
			proclaim(server, event, args);
		} else {
			note(KingdomsState.get(server), event, args);
		}
	}

	/** Written down and told to the ruler it concerns, if a player. */
	public static void report(MinecraftServer server, Realm realm, String event, String... args) {
		KingdomsState state = KingdomsState.get(server);
		ChronicleEntry entry = new ChronicleEntry(state.lastDay(), event, List.of(args));
		state.record(entry);

		if (realm.ruler != null && realm.ruler.isPlayer()) {
			ServerPlayer player = server.getPlayerList().getPlayer(realm.ruler.player().orElseThrow());

			if (player != null) {
				player.sendSystemMessage(entry.text().copy().withStyle(ChatFormatting.RED));
			}
		}
	}
}
