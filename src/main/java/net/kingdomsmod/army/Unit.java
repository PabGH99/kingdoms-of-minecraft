package net.kingdomsmod.army;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.Trait;

/**
 * The bare facts about a kind of soldier, as written in its data file.
 *
 * @param hired   whether such people only serve for money, by contract
 * @param mounted whether they ride; each takes a place in the stables
 * @param health  hit points of somebody with ordinary experience
 * @param damage  damage dealt on top of the weapon's
 * @param pace    speed compared to somebody on foot
 * @param wage    daily pay, 1 being that of an ordinary soldier
 * @param from    kinds of soldier that can be trained into this one; whoever enlists starts as the kind that has none
 * @param coins   price of the training
 * @param kit     goods it takes
 * @param days    how long it lasts
 * @param drill   how good the barracks and training grounds have to be
 * @param capital whether only the capital may have them
 * @param limit   how many a settlement may have, 0 for no limit
 * @param share   how many of them a villager ruler would like, compared to the others
 */
public record Unit(Role role, boolean hired, boolean mounted, double health, double damage, double pace, double wage, List<String> from, double coins, Map<Resource, Double> kit,
		int days, double drill, boolean capital, int limit, double share, int minLevel) {
	public static final MapCodec<Unit> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Role.CODEC.fieldOf("role").forGetter(Unit::role),
			Codec.BOOL.optionalFieldOf("hired", false).forGetter(Unit::hired),
			Codec.BOOL.optionalFieldOf("mounted", false).forGetter(Unit::mounted),
			Codec.doubleRange(1, 1000).fieldOf("health").forGetter(Unit::health),
			Codec.doubleRange(0, 100).fieldOf("damage").forGetter(Unit::damage),
			Codec.doubleRange(0.3, 3).optionalFieldOf("pace", 1.0).forGetter(Unit::pace),
			Codec.doubleRange(0, 1000).optionalFieldOf("wage", 1.0).forGetter(Unit::wage),
			Codec.STRING.listOf().optionalFieldOf("from", List.of()).forGetter(Unit::from),
			Codec.doubleRange(0, 1e5).optionalFieldOf("coins", 0.0).forGetter(Unit::coins),
			Codec.unboundedMap(Resource.CODEC, Codec.doubleRange(0, 1e5)).optionalFieldOf("kit", Map.of()).forGetter(Unit::kit),
			Codec.intRange(0, 100).optionalFieldOf("days", 2).forGetter(Unit::days),
			Codec.doubleRange(0, 10).optionalFieldOf("drill", 0.0).forGetter(Unit::drill),
			Codec.BOOL.optionalFieldOf("capital", false).forGetter(Unit::capital),
			Codec.intRange(0, 1000).optionalFieldOf("limit", 0).forGetter(Unit::limit),
			Codec.doubleRange(0, 100).optionalFieldOf("share", 1.0).forGetter(Unit::share),
			Codec.intRange(0, 4).optionalFieldOf("min_level", 0).forGetter(Unit::minLevel)
	).apply(i, Unit::new));

	/** The same soldier raised by people with a talent for it. Hired bands stay what they are. */
	public Unit with(Trait trait) {
		if (hired) {
			return this;
		}

		return switch (role) {
			case INFANTRY -> new Unit(role, false, mounted, health * (1 + trait.infantry()), damage * (1 + trait.infantry()), pace, wage, from, coins, kit, days, drill, capital, limit, share, minLevel);
			case CAVALRY -> {
				Map<Resource, Double> cheaper = new EnumMap<>(Resource.class);
				kit.forEach((resource, amount) -> cheaper.put(resource, (double) Math.round(amount * trait.cavalryCost())));
				yield new Unit(role, false, mounted, health, damage, pace * trait.cavalryPace(), wage, from, Math.round(coins * trait.cavalryCost()), cheaper, Math.max(1, (int) Math.round(days * trait.cavalryCost())),
						drill, capital, limit, share, minLevel);
			}
			default -> this;
		};
	}

	/** Whether people enlist as this kind of soldier. */
	public boolean isEntry() {
		return !hired && from.isEmpty();
	}
}
