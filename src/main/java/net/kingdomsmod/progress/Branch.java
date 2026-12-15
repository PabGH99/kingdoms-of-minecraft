package net.kingdomsmod.progress;

import java.util.Locale;

import com.mojang.serialization.Codec;
import net.kingdomsmod.rule.Aim;
import net.kingdomsmod.rule.Personality;

/** Fields of knowledge (GDD ch. 19). */
public enum Branch {
	TRADES,
	BUILDING,
	SOCIETY,
	WAR;

	public static final Codec<Branch> CODEC = Codec.STRING.xmap(Branch::byId, Branch::id);

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String translationKey() {
		return "branch.kingdoms." + id();
	}

	public static Branch byId(String id) {
		for (Branch branch : values()) {
			if (branch.id().equals(id)) {
				return branch;
			}
		}

		return TRADES;
	}

	/** How much a villager king cares for it, 1 for as much as anybody. */
	public double appeal(Personality personality, Aim aim) {
		double taste = switch (personality) {
			case MILITARIST -> this == WAR ? 2.2 : 0.8;
			case DEFENSIVE -> this == BUILDING ? 1.8 : this == WAR ? 1.3 : 0.9;
			case MERCANTILE -> this == SOCIETY ? 2 : this == TRADES ? 1.4 : 0.7;
			case PEACEFUL -> this == WAR ? 0.3 : this == SOCIETY ? 1.6 : 1.2;
			case ISOLATIONIST -> this == TRADES ? 1.8 : 0.9;
			case AMBITIOUS -> this == BUILDING ? 1.6 : 1.1;
			case EXPANSIONIST, OPPORTUNIST -> 1;
		};
		double need = switch (aim) {
			case RECOVER, PROSPER -> this == TRADES ? 1.6 : this == WAR ? 0.5 : 1;
			case COMMERCE -> this == SOCIETY ? 1.6 : 1;
			case ARM, CONQUER -> this == WAR ? 1.8 : 0.9;
			case DEFEND -> this == WAR || this == BUILDING ? 1.5 : 0.8;
			case EXPAND -> 1;
		};
		return taste * need;
	}
}
