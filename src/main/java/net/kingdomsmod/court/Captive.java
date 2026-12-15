package net.kingdomsmod.court;

import java.util.Locale;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Somebody who matters, behind bars (GDD ch. 18).
 *
 * @param from   realm that would like to have him back
 * @param holder realm that has him
 * @param person number at his own court, for those who have one
 * @param days   he has been there for
 * @param asked  coins asked for him, 0 if nobody has spoken about it
 */
public record Captive(int id, Kind kind, String name, int from, int holder, int person, int days, double asked) {
	public enum Kind {
		CAPTAIN(30),
		SPY(18),
		NOBLE(60),
		/** Of a ruling house. */
		ROYAL(120),
		/** One of the realm's own nobles, caught plotting. */
		TRAITOR(0);

		private final int ransom;

		Kind(int ransom) {
			this.ransom = ransom;
		}

		/** Coins anybody would think fair. */
		public int ransom() {
			return ransom;
		}

		public String id() {
			return name().toLowerCase(Locale.ROOT);
		}

		public String translationKey() {
			return "captive.kingdoms." + id();
		}

		static Kind byId(String id) {
			for (Kind kind : values()) {
				if (kind.id().equals(id)) {
					return kind;
				}
			}

			return CAPTAIN;
		}
	}

	static final Codec<Captive> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(Captive::id),
			Codec.STRING.xmap(Kind::byId, Kind::id).fieldOf("kind").forGetter(Captive::kind),
			Codec.STRING.fieldOf("name").forGetter(Captive::name),
			Codec.INT.fieldOf("from").forGetter(Captive::from),
			Codec.INT.fieldOf("holder").forGetter(Captive::holder),
			Codec.INT.fieldOf("person").forGetter(Captive::person),
			Codec.INT.fieldOf("days").forGetter(Captive::days),
			Codec.DOUBLE.optionalFieldOf("asked", 0.0).forGetter(Captive::asked)
	).apply(i, Captive::new));

	Captive passDay() {
		return new Captive(id, kind, name, from, holder, person, days + 1, asked);
	}

	public Captive ask(double coins) {
		return new Captive(id, kind, name, from, holder, person, days, coins);
	}
}
