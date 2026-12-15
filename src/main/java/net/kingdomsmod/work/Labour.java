package net.kingdomsmod.work;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.labour.Orders;
import net.kingdomsmod.labour.Party;
import net.kingdomsmod.labour.Trade;
import net.kingdomsmod.labour.Worker;
import net.kingdomsmod.labour.Workforce;
import net.kingdomsmod.naming.NameGenerator;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Economy;
import net.kingdomsmod.rule.Resource;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/** Connects the bookkeeping of the workforce to the professions of the data packs and to the world around a settlement. */
public final class Labour {
	private Labour() {
	}

	public static Registry<Profession> professions(MinecraftServer server) {
		return server.registryAccess().lookupOrThrow(Profession.REGISTRY);
	}

	public static @Nullable Profession profession(MinecraftServer server, String id) {
		Identifier key = id.isEmpty() ? null : Identifier.tryParse(id);
		return key == null ? null : professions(server).getValue(key);
	}

	/** Every profession, in the order of the register. */
	public static Map<String, Trade> trades(MinecraftServer server) {
		Map<String, Trade> trades = new LinkedHashMap<>();
		professions(server).entrySet().stream()
				.sorted(Comparator.<Map.Entry<net.minecraft.resources.ResourceKey<Profession>, Profession>>comparingInt(entry -> entry.getValue().sort())
						.thenComparing(entry -> entry.getKey().identifier().toString()))
				.forEach(entry -> trades.put(entry.getKey().identifier().toString(), entry.getValue().trade()));
		return trades;
	}

	private static int hands(Settlement settlement) {
		return (int) Math.round(settlement.population * KingdomsConfig.get().economy.workforceShare);
	}

	/** Room for one kind of goods, specialised stores included. */
	public static double capacity(Settlement settlement, Resource resource) {
		return Economy.capacity(settlement.population, KingdomsConfig.get().economy) + Construction.effects(settlement).storage().getOrDefault(resource, 0.0);
	}

	public static Workforce.Conditions conditions(MinecraftServer server, Settlement settlement) {
		Map<Resource, Double> room = new EnumMap<>(Resource.class);

		for (Resource resource : Resource.values()) {
			room.put(resource, capacity(settlement, resource));
		}

		Economy.Tuning tuning = KingdomsConfig.get().economy;
		boolean hungry = settlement.lastReport != null && settlement.lastReport.foodMissing() > 0.001;
		return new Workforce.Conditions(settlement.level.index(), settlement.population, settlement.population + settlement.army.mouths(), settlement.stock, room::get,
				Economy.productivity(settlement.satisfaction) * (hungry ? tuning.hungerOutput : 1), resource -> Economy.leaning(settlement.culture, resource),
				resource -> resource.ordinal() < tuning.prices.length ? tuning.prices[resource.ordinal()] : 0, Construction.support(server, settlement));
	}

	private static Supplier<String> names(Settlement settlement) {
		return () -> NameGenerator.person(settlement.culture, ThreadLocalRandom.current());
	}

	/** Takes the first census. Settlements from before people had professions get theirs here too. */
	public static void ensure(MinecraftServer server, Settlement settlement) {
		if (settlement.workforce.workers().isEmpty()) {
			settlement.workforce.found(hands(settlement), trades(server), conditions(server, settlement), new Countryside(server.overworld(), settlement.site.center()), names(settlement),
					ThreadLocalRandom.current());
		}
	}

	public static Workforce.Outcome passDay(MinecraftServer server, Settlement settlement) {
		ensure(server, settlement);
		return settlement.workforce.passDay(hands(settlement), trades(server), conditions(server, settlement), new Countryside(server.overworld(), settlement.site.center()), names(settlement),
				ThreadLocalRandom.current());
	}

	// --- the ruler's wishes ---------------------------------------------------------------------

	public static void order(MinecraftServer server, Settlement settlement, String trade, Orders wish) {
		Map<String, Trade> trades = trades(server);

		if (trades.containsKey(trade)) {
			settlement.workforce.order(trade, wish);
			settlement.workforce.obey(trade, trades, conditions(server, settlement));
		}
	}

	/** Sends the best people of a trade to a rich area far away, now. */
	public static Optional<Party> sendExpedition(MinecraftServer server, Settlement settlement, String trade) {
		Trade terms = trades(server).get(trade);

		if (terms == null) {
			return Optional.empty();
		}

		List<Worker> members = settlement.workforce.candidates(trade);
		return settlement.workforce.send(trade, terms, members, conditions(server, settlement), new Countryside(server.overworld(), settlement.site.center()));
	}

	// --- what the people ask for ----------------------------------------------------------------

	/** Something the inhabitants would like the ruler to allow (GDD 6.3). Nothing happens until he does. */
	public record Request(Kind kind, String trade, String resource) {
		public enum Kind {
			/** A resource runs short: give its trade more weight. */
			MORE_HANDS,
			/** The land around is nearly exhausted: look further away. */
			EXPEDITION
		}
	}

	public static Optional<Request> request(MinecraftServer server, Settlement settlement) {
		Workforce force = settlement.workforce;
		Map<String, Trade> trades = trades(server);
		Workforce.Conditions today = conditions(server, settlement);
		Request best = null;
		double worst = 0.6;

		for (Resource resource : Resource.values()) {
			double ratio = settlement.stock.getOrDefault(resource, 0.0) / Math.max(1, force.goal(resource, settlement.population));

			if (ratio >= worst) {
				continue;
			}

			for (Map.Entry<String, Trade> entry : trades.entrySet()) {
				String id = entry.getKey();

				if (entry.getValue().yield(resource) <= 0 || entry.getValue().share() <= 0) {
					continue;
				}

				boolean room = force.count(id) < force.places(id, entry.getValue(), today);

				if (room && force.orders(id).priority().ordinal() < 2 && force.orders(id).wanted() < 0) {
					best = new Request(Request.Kind.MORE_HANDS, id, resource.id());
					worst = ratio;
					break;
				}

				if (!room && entry.getValue().source().isPresent() && force.parties().stream().noneMatch(party -> party.trade.equals(id)) && !force.atHome(id).isEmpty()) {
					best = new Request(Request.Kind.EXPEDITION, id, resource.id());
					worst = ratio;
					break;
				}
			}
		}

		return Optional.ofNullable(best);
	}
}
