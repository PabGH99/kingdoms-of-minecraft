package net.kingdomsmod.rule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The state of a realm.
 *
 * @param since  day the crown has set out for its aim
 * @param debts  days it could not pay its people, less those since in which it could
 * @param crisis whether everybody knows
 */
public record Affairs(Aim aim, int since, int debts, boolean crisis) {
	public static final Affairs NONE = new Affairs(Aim.PROSPER, Integer.MIN_VALUE / 2, 0, false);
	/** Days without pay that make a crisis. */
	static final int CRISIS = 4;
	/** Days of crisis a weak crown survives. */
	private static final int COLLAPSE = 8;
	private static final int WORST = 14;

	public static final Codec<Affairs> CODEC = RecordCodecBuilder.create(i -> i.group(
			Aim.CODEC.fieldOf("aim").forGetter(Affairs::aim),
			Codec.INT.fieldOf("since").forGetter(Affairs::since),
			Codec.INT.optionalFieldOf("debts", 0).forGetter(Affairs::debts),
			Codec.BOOL.optionalFieldOf("crisis", false).forGetter(Affairs::crisis)
	).apply(i, Affairs::new));

	public Affairs towards(Aim next, int day) {
		return next == aim && since >= 0 ? this : new Affairs(next, day, debts, crisis);
	}

	/** Another day gone by. A crisis begins slowly and ends slowly. */
	public Affairs afterDay(boolean paid) {
		int now = Math.clamp(debts + (paid ? -1 : 1), 0, WORST);
		return new Affairs(aim, since, now, crisis ? now > 0 : now >= CRISIS);
	}

	/** Whether a realm like this falls apart (GDD 15.1). */
	public boolean isCollapsing(double legitimacy, double mood) {
		return crisis && debts >= COLLAPSE && legitimacy < 45 && mood < 45;
	}
}
