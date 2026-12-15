package net.kingdomsmod.realm;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.entity.KingEntity;
import net.kingdomsmod.item.CrownData;
import net.kingdomsmod.item.CrownItem;
import net.kingdomsmod.court.Match;
import net.kingdomsmod.court.Noble;
import net.kingdomsmod.court.Succession;
import net.kingdomsmod.naming.NameGenerator;
import net.kingdomsmod.net.KingdomsNetwork;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.CultureRules;
import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.rule.TaxLevel;
import net.kingdomsmod.rule.Throne;
import net.kingdomsmod.work.Courts;
import net.kingdomsmod.work.Diplomacy;
import net.kingdomsmod.work.Military;
import net.kingdomsmod.work.Scholars;
import net.kingdomsmod.work.Wars;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Every way power changes hands, and every decision a ruler may take (GDD ch. 4 and 5). */
public final class Government {
	/** Attachment to the old realm right after an annexation. */
	private static final double LOYALTY_AFTER_ANNEXATION = 80;
	private static final int REFORGE_COST = 40;
	private static final int SHORTEST_NAME = 3;
	public static final int LONGEST_NAME = 20;
	/** Emeralds are the coin of every realm until the economy stage introduces anything finer. */
	private static final double REACH_OF_TREASURY = 12;

	private Government() {
	}

	// --- crown ----------------------------------------------------------------------------------

	/** Called repeatedly while a player wears a crown bound to a realm. */
	public static void wearCrown(ServerPlayer player, CrownData data) {
		MinecraftServer server = player.level().getServer();
		KingdomsState state = KingdomsState.get(server);
		Realm realm = state.realm(data.realm());

		if (realm == null || realm.crownSerial != data.serial()) {
			if (player.tickCount % 60 == 0) {
				player.sendOverlayMessage(Component.translatable("message.kingdoms.crown.obsolete", data.realmName()).withStyle(ChatFormatting.GRAY));
			}

			return;
		}

		if (realm.isRuledBy(player.getUUID())) {
			return;
		}

		Realm own = state.realmRuledBy(player.getUUID());

		if (own == null) {
			takeThrone(server, state, player, realm);
		} else {
			union(server, state, player, own, realm);
		}

		player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.0F);
	}

	private static void takeThrone(MinecraftServer server, KingdomsState state, ServerPlayer player, Realm realm) {
		String name = player.getGameProfile().name();
		boolean handedOver = realm.ruler != null && realm.ruler.isPlayer();
		String predecessor = realm.ruler == null ? "" : realm.ruler.fullName();
		realm.ruler = Ruler.player(name, player.getUUID(), state.lastDay());
		state.diplomacy().newRuler(realm.id);
		realm.interregnumSince = Realm.NO_INTERREGNUM;
		state.settlementsOf(realm).forEach(Military::recall);
		realm.legitimacy = (handedOver ? Throne.Claim.CROWN_GIVEN : Throne.Claim.CONQUEST).startingLegitimacy();
		// A crown that has been given away takes nobody by surprise.
		Courts.newHouse(state, realm, handedOver ? 4 : 18);
		Settlement capital = state.settlement(realm.capitalId);

		if (handedOver) {
			Chronicle.proclaim(server, "crown_given", predecessor, name, realm.name);
		} else {
			Chronicle.proclaim(server, "conquest", name, realm.name);

			if (capital != null && CultureRules.onConquest(capital.level, false) == CultureRules.Outcome.RULER_CHOOSES) {
				realm.awaitingCultureChoice = true;
				KingdomsNetwork.askCulture(player, realm);
			}
		}

		Garrison.pardon(player.getUUID());
		state.setDirty();
	}

	/** A player who already rules puts on another realm's crown: the two become one. */
	private static void union(MinecraftServer server, KingdomsState state, ServerPlayer player, Realm own, Realm taken) {
		for (Settlement settlement : state.settlementsOf(taken)) {
			annex(state, own, settlement);
		}

		own.treasury += taken.treasury;
		state.progress().win(own.id);
		state.removeRealm(taken);
		Scholars.refresh(state);
		// Both crowns melt into the one on the player's head, so only one true crown is left around.
		own.crownSerial++;
		player.setItemSlot(EquipmentSlot.HEAD, CrownItem.of(own));
		Chronicle.proclaim(server, "annexation", taken.name, own.name, player.getGameProfile().name());
		Garrison.pardon(player.getUUID());
		state.setDirty();
	}

	/** Another realm rules a settlement from now on, its soldiers included. */
	public static void handOver(KingdomsState state, Realm realm, Settlement settlement) {
		Realm former = state.realmOf(settlement);
		settlement.realmId = realm.id;
		settlement.angryDays = 0;
		state.wars().release(settlement.id);
		state.repaint(settlement);
		Military.changeHands(settlement);
		Courts.follow(state, former == realm ? null : former, realm, settlement);
		Scholars.refresh(state);
		state.setDirty();
	}

	/** A settlement is given away in a treaty. A realm that loses its capital rules from somewhere else; one that loses everything is no more. */
	public static void cede(MinecraftServer server, KingdomsState state, Realm winner, Settlement settlement) {
		Realm loser = state.realmOf(settlement);
		annex(state, winner, settlement);
		List<Settlement> left = state.settlementsOf(loser);

		if (left.isEmpty()) {
			winner.treasury += loser.treasury;
			Chronicle.tell(server, loser, Component.translatable("message.kingdoms.war.realm_lost", loser.name, winner.name));
			state.removeRealm(loser);
		} else if (loser.capitalId == settlement.id) {
			Settlement capital = left.stream().max(java.util.Comparator.comparingInt((Settlement town) -> town.level.index()).thenComparingInt(town -> town.population)).get();
			loser.capitalId = capital.id;

			if (loser.hasVillagerRuler()) {
				// He moves with his court: the body in the old palace is no longer his.
				loser.ruler = Ruler.villager(loser.ruler.name(), loser.ruler.dynasty(), loser.ruler.crownedOnDay());
			}

			Chronicle.proclaim(server, List.of(winner, loser), "capital_moved", loser.name, capital.name);
		}
	}

	private static void annex(KingdomsState state, Realm conqueror, Settlement settlement) {
		handOver(state, conqueror, settlement);
		settlement.oldLoyalty = settlement.foundingRealmId == conqueror.id ? 0 : LOYALTY_AFTER_ANNEXATION;

		if (CultureRules.onConquest(settlement.level, true) == CultureRules.Outcome.ADOPT_CONQUEROR) {
			settlement.culture = conqueror.culture;
		}

		state.setDirty();
	}

	/** The king has died, by whatever hand. Only a player's victim drops the crown (GDD 5.1). */
	public static void kingDied(ServerLevel level, KingEntity king, Player killer) {
		MinecraftServer server = level.getServer();
		KingdomsState state = KingdomsState.get(server);
		Realm realm = king.realm();

		if (realm == null || realm.ruler == null || realm.ruler.entity().filter(king.getUUID()::equals).isEmpty()) {
			return;
		}

		String name = realm.ruler.fullName();

		if (killer != null) {
			king.spawnAtLocation(level, CrownItem.of(realm));
			Chronicle.proclaim(server, "king_slain", name, realm.name, killer.getGameProfile().name());
			Realm own = state.realmRuledBy(killer.getUUID());

			if (own != null && own != realm) {
				Diplomacy.regicide(server, state, own, realm);
			}
		} else {
			Chronicle.proclaim(server, "king_fallen", name, realm.name);
		}

		vacate(server, state, realm);

		if (Courts.heir(state, realm).isEmpty()) {
			Courts.crisis(server, state, realm);
		}
	}

	private static void vacate(MinecraftServer server, KingdomsState state, Realm realm) {
		if (realm.ruler != null) {
			Courts.mourn(server, state, realm, Match.RULER);
		}

		realm.ruler = null;
		realm.interregnumSince = state.lastDay();
		state.settlementsOf(realm).forEach(Military::recall);
		realm.awaitingCultureChoice = false;
		state.setDirty();
	}

	/** Puts a villager on an empty throne. The old crown, wherever it is, stops meaning anything. */
	static void crownSuccessor(MinecraftServer server, KingdomsState state, Realm realm) {
		// After a revolt people want nothing to do with the old house.
		boolean open = !realm.dynasty.isEmpty();
		Optional<Succession.Claimant> heir = open ? Courts.heir(state, realm) : Optional.empty();

		if (heir.isPresent()) {
			inherit(state, realm, heir.get(), Throne.Claim.HEIR);
			Chronicle.proclaim(server, "succession", realm.ruler.fullName(), realm.name);
			return;
		}

		Succession.Outcome outcome = open ? Courts.decide(state, realm).orElse(null) : null;

		if (outcome != null) {
			Succession.Claimant rival = outcome.rival().orElse(null);
			Noble loser = rival == null || rival.kin() ? null : Courts.of(state, realm).noble(rival.id());
			inherit(state, realm, outcome.winner(), Throne.Claim.CLAIMANT);
			Chronicle.proclaim(server, "claimant", realm.ruler.fullName(), realm.name);

			if (loser != null) {
				defy(server, state, realm, loser);
			}

			return;
		}

		ThreadLocalRandom random = ThreadLocalRandom.current();
		realm.dynasty = NameGenerator.dynasty(realm.culture, random);
		enthrone(state, realm, NameGenerator.person(realm.culture, random), Personality.values()[random.nextInt(Personality.values().length)], Throne.Claim.CHOSEN_BY_PEOPLE);
		Courts.newHouse(state, realm, 0);
		Chronicle.proclaim(server, "election", realm.ruler.fullName(), realm.name);
	}

	private static void enthrone(KingdomsState state, Realm realm, String name, Personality nature, Throne.Claim claim) {
		realm.ruler = Ruler.villager(name, realm.dynasty, state.lastDay());
		realm.personality = nature;
		realm.legitimacy = claim.startingLegitimacy();
		realm.interregnumSince = Realm.NO_INTERREGNUM;
		realm.awaitingCultureChoice = false;
		realm.crownSerial++;
		state.diplomacy().newRuler(realm.id);
		state.setDirty();
	}

	/** Somebody of the court becomes the ruler, and the house carries on. A noble brings his own name, unless he was the heir. */
	private static void inherit(KingdomsState state, Realm realm, Succession.Claimant who, Throne.Claim claim) {
		var court = Courts.of(state, realm);
		Noble noble = who.kin() ? null : court.noble(who.id());
		String name = noble == null ? court.kin(who.id()).name : noble.name;
		Personality nature = noble == null ? court.kin(who.id()).nature : noble.nature;

		if (noble != null) {
			realm.dynasty = noble.house;
		}

		Courts.succeed(state, realm, who);
		enthrone(state, realm, name, nature, claim);
	}

	/** Somebody else thought the throne was his. If he has a town of his own he does not come to the coronation. */
	private static void defy(MinecraftServer server, KingdomsState state, Realm realm, Noble rival) {
		Settlement seat = state.settlement(rival.town);

		if (seat == null || seat.realmId != realm.id || seat.id == realm.capitalId || state.isOccupied(seat)) {
			rival.sway(5 - rival.loyalty());
			return;
		}

		Chronicle.proclaim(server, "pretender", rival.fullName(), seat.name, realm.name);
		Courts.of(state, realm).dismiss(rival);
		secede(server, state, realm, seat, Ruler.villager(rival.name, rival.house, state.lastDay()), rival.nature);
	}

	/** A villager ruler dies of old age. If he has an heir his court crowns him without a crisis. */
	static void naturalDeath(MinecraftServer server, KingdomsState state, Realm realm) {
		String late = realm.ruler.fullName();
		Optional<Succession.Claimant> heir = Courts.heir(state, realm);

		if (heir.isEmpty()) {
			Chronicle.proclaim(server, List.of(realm), "ruler_died", late, realm.name);
			vacate(server, state, realm);
			Courts.crisis(server, state, realm);
			return;
		}

		Courts.mourn(server, state, realm, Match.RULER);
		inherit(state, realm, heir.get(), Throne.Claim.HEIR);
		Chronicle.note(state, "natural_succession", late, realm.ruler.fullName(), realm.name);
	}

	/** Nobles or officers take the crown by night (GDD 5.6). The realm stays what it was. */
	public static void usurp(MinecraftServer server, KingdomsState state, Realm realm, String name, String house, Personality nature, boolean soldiers) {
		String late = realm.ruler == null ? "" : realm.ruler.fullName();
		state.settlementsOf(realm).forEach(Military::recall);
		Courts.mourn(server, state, realm, Match.RULER);
		realm.dynasty = house;
		enthrone(state, realm, name, nature, Throne.Claim.USURPED);
		Courts.newHouse(state, realm, 0);
		Chronicle.proclaim(server, soldiers ? "coup_army" : "coup", realm.ruler.fullName(), late, realm.name);
	}

	// --- unrest ---------------------------------------------------------------------------------

	/** The people of a settlement have had enough (GDD 5.6). The realm itself survives. */
	public static void revolt(MinecraftServer server, KingdomsState state, Realm realm, Settlement settlement) {
		settlement.angryDays = 0;
		// The anger has found its outlet; the next ruler gets a chance.
		settlement.satisfaction = Math.max(settlement.satisfaction, 45);

		if (settlement.id == realm.capitalId) {
			String name = realm.ruler == null ? "" : realm.ruler.fullName();
			Chronicle.proclaim(server, "revolt_capital", settlement.name, name, realm.name);
			realm.dynasty = "";
			realm.crownSerial++;
			vacate(server, state, realm);
			return;
		}

		Chronicle.proclaim(server, "revolt_secession", settlement.name, realm.name);
		ThreadLocalRandom random = ThreadLocalRandom.current();
		secede(server, state, realm, settlement, Ruler.villager(NameGenerator.person(settlement.culture, random), NameGenerator.dynasty(settlement.culture, random), state.lastDay()), Personality.DEFENSIVE);
	}

	/** Part of a realm goes its own way, and the rest may not let it. */
	private static void secede(MinecraftServer server, KingdomsState state, Realm realm, Settlement settlement, Ruler ruler, Personality nature) {
		double share = Math.floor(realm.treasury / (state.settlementsOf(realm).size() + 1));
		Realm free = new Realm(state.takeId(), settlement.name, settlement.culture, settlement.originalHeraldry, nature, ruler, settlement.id, share);
		free.legitimacy = Throne.Claim.CHOSEN_BY_PEOPLE.startingLegitimacy();
		realm.treasury -= share;
		settlement.oldLoyalty = 0;
		state.add(settlement, free);
		handOver(state, free, settlement);
		Wars.rebel(server, state, realm, free);
	}

	// --- decisions of a player ruler ------------------------------------------------------------

	private static void tell(ServerPlayer player, String key, Object... args) {
		player.sendSystemMessage(Component.translatable("message.kingdoms." + key, args));
	}

	public static void setTax(ServerPlayer player, Realm realm, TaxLevel tax) {
		realm.tax = tax;
		KingdomsState.get(player.level().getServer()).setDirty();
	}

	public static void setCapital(ServerPlayer player, Realm realm, int settlementId) {
		KingdomsState state = KingdomsState.get(player.level().getServer());
		Settlement settlement = state.settlement(settlementId);

		if (settlement != null && settlement.realmId == realm.id && realm.capitalId != settlementId && !state.isOccupied(settlement) && !state.isOccupied(state.settlement(realm.capitalId))) {
			realm.capitalId = settlementId;
			state.setDirty();
			Chronicle.proclaim(player.level().getServer(), "capital_moved", realm.name, settlement.name);
		}
	}

	public static void chooseCulture(ServerPlayer player, Realm realm, Culture culture) {
		if (!realm.awaitingCultureChoice) {
			return;
		}

		KingdomsState state = KingdomsState.get(player.level().getServer());
		realm.awaitingCultureChoice = false;
		realm.culture = culture;
		state.settlementsOf(realm).forEach(settlement -> settlement.culture = culture);
		state.setDirty();
		tell(player, "culture_chosen", realm.name, Component.translatable(culture.translationKey()));
	}

	public static void abdicate(ServerPlayer player, Realm realm) {
		MinecraftServer server = player.level().getServer();
		KingdomsState state = KingdomsState.get(server);
		Chronicle.proclaim(server, "abdication", player.getGameProfile().name(), realm.name);
		Optional<Succession.Claimant> heir = Courts.heir(state, realm);

		if (heir.isPresent()) {
			state.settlementsOf(realm).forEach(Military::recall);
			Courts.mourn(server, state, realm, Match.RULER);
			inherit(state, realm, heir.get(), Throne.Claim.HEIR);
			Chronicle.proclaim(server, "succession", realm.ruler.fullName(), realm.name);
			return;
		}

		// Nobody was named heir, so there will be a quarrel, and the crown must not crown him again.
		realm.crownSerial++;
		vacate(server, state, realm);
		Courts.crisis(server, state, realm);
	}

	/** Emeralds go in and out only in person, in front of the throne of the capital. */
	public static boolean atTreasury(ServerPlayer player, Realm realm) {
		Settlement capital = KingdomsState.get(player.level().getServer()).settlement(realm.capitalId);
		return capital != null && player.level().dimension() == net.minecraft.world.level.Level.OVERWORLD
				&& capital.site.seat().closerToCenterThan(player.position(), REACH_OF_TREASURY);
	}

	public static void deposit(ServerPlayer player, Realm realm, int amount) {
		if (amount <= 0 || !atTreasury(player, realm)) {
			return;
		}

		int taken = player.getInventory().clearOrCountMatchingItems(stack -> stack.is(Items.EMERALD), amount, player.inventoryMenu.getCraftSlots());

		if (taken > 0) {
			realm.treasury += taken;
			KingdomsState.get(player.level().getServer()).setDirty();
		} else {
			tell(player, "no_emeralds");
		}
	}

	public static void withdraw(ServerPlayer player, Realm realm, int amount) {
		if (amount <= 0 || !atTreasury(player, realm)) {
			return;
		}

		int given = Math.min(amount, (int) Math.floor(realm.treasury));

		if (given > 0) {
			realm.treasury -= given;
			KingdomsState.get(player.level().getServer()).setDirty();
			int left = given;

			while (left > 0) {
				int size = Math.min(left, 64);
				give(player, new ItemStack(Items.EMERALD, size));
				left -= size;
			}
		}
	}

	/** Replaces a lost crown. The old one becomes worthless, so it cannot be used twice. */
	public static void reforgeCrown(ServerPlayer player, Realm realm) {
		if (!atTreasury(player, realm)) {
			return;
		}

		if (realm.treasury < REFORGE_COST) {
			tell(player, "reforge_too_poor", REFORGE_COST);
			return;
		}

		realm.treasury -= REFORGE_COST;
		realm.crownSerial++;
		KingdomsState.get(player.level().getServer()).setDirty();
		give(player, CrownItem.of(realm));
		tell(player, "reforged", realm.name);
	}

	/** Gives the realm, or one of its towns, a name of the ruler's choice. No two may share one: orders and news go by name. */
	public static boolean rename(ServerPlayer player, Realm realm, int settlementId, String wanted) {
		MinecraftServer server = player.level().getServer();
		KingdomsState state = KingdomsState.get(server);
		String name = tidyName(wanted);
		boolean whole = settlementId == net.kingdomsmod.net.Payloads.RenameOrder.REALM;
		Settlement town = whole ? null : state.settlement(settlementId);

		if (!whole && (town == null || town.realmId != realm.id || state.isOccupied(town)) || name.equals(whole ? realm.name : town.name)) {
			return false;
		}

		if (name.length() < SHORTEST_NAME) {
			tell(player, "name.short", SHORTEST_NAME);
			return false;
		}

		boolean taken = whole ? state.realms().stream().anyMatch(other -> other != realm && other.name.equalsIgnoreCase(name))
				: state.settlementNames().stream().anyMatch(other -> !other.equals(town.name) && other.equalsIgnoreCase(name));

		if (taken) {
			tell(player, "name.taken", name);
			return false;
		}

		if (whole) {
			Chronicle.proclaim(server, List.of(realm), "realm_renamed", realm.name, name);
			realm.name = name;
		} else {
			Chronicle.proclaim(server, List.of(realm), "town_renamed", town.name, name);
			town.name = name;
		}

		state.setDirty();
		return true;
	}

	private static String tidyName(String wanted) {
		StringBuilder name = new StringBuilder();
		wanted.codePoints().filter(c -> Character.isLetterOrDigit(c) || c == ' ' || c == '\'' || c == '-').forEach(name::appendCodePoint);
		String tidy = name.toString().strip().replaceAll(" +", " ");
		return tidy.length() > LONGEST_NAME ? tidy.substring(0, LONGEST_NAME).strip() : tidy;
	}

	private static void give(ServerPlayer player, ItemStack stack) {
		if (!player.getInventory().add(stack)) {
			player.drop(stack, false);
		}
	}

	static List<Realm> realmsWithoutRuler(KingdomsState state) {
		return state.realms().stream().filter(realm -> realm.ruler == null).toList();
	}

	/** Used by tests and commands to hand out the true crown of a realm. */
	public static ItemStack trueCrown(Realm realm) {
		ItemStack crown = CrownItem.of(realm);
		return crown.is(ModContent.CROWN) ? crown : ItemStack.EMPTY;
	}
}
