package net.kingdomsmod.realm;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.rule.TaxLevel;
import net.kingdomsmod.rule.Throne;
import org.jspecify.annotations.Nullable;

/** A political entity governing one or more settlements (GDD 2.2). */
public final class Realm {
	/** What a player may leave to his steward. */
	public static final int STEWARD_BUILDS = 1;
	public static final int STEWARD_STUDIES = 2;
	public static final int NO_INTERREGNUM = Integer.MIN_VALUE;

	static final Codec<Realm> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(r -> r.id),
			Codec.STRING.fieldOf("name").forGetter(r -> r.name),
			Codecs.CULTURE.fieldOf("culture").forGetter(r -> r.culture),
			Heraldry.CODEC.fieldOf("heraldry").forGetter(r -> r.heraldry),
			Codecs.PERSONALITY.fieldOf("personality").forGetter(r -> r.personality),
			Ruler.CODEC.optionalFieldOf("ruler").forGetter(r -> Optional.ofNullable(r.ruler)),
			Codec.STRING.optionalFieldOf("dynasty", "").forGetter(r -> r.dynasty),
			Codec.INT.fieldOf("capital").forGetter(r -> r.capitalId),
			Codec.INT.fieldOf("crown").forGetter(r -> r.crownSerial),
			Codec.DOUBLE.fieldOf("treasury").forGetter(r -> r.treasury),
			Codecs.TAX.fieldOf("tax").forGetter(r -> r.tax),
			Codec.DOUBLE.fieldOf("legitimacy").forGetter(r -> r.legitimacy),
			Codec.INT.optionalFieldOf("interregnum_since", NO_INTERREGNUM).forGetter(r -> r.interregnumSince),
			Codec.BOOL.optionalFieldOf("culture_choice", false).forGetter(r -> r.awaitingCultureChoice),
			Codec.INT.optionalFieldOf("steward", 0).forGetter(r -> r.steward)
	).apply(i, Realm::new));

	public final int id;
	public String name;
	public Culture culture;
	public Heraldry heraldry;
	public Personality personality;
	/** Null while the throne is empty. */
	public @Nullable Ruler ruler;
	/** House of the last villager ruler, which provides heirs. */
	public String dynasty;
	public int capitalId;
	/** Only the crown carrying this number is the real one; a succession mints a new one. */
	public int crownSerial;
	public double treasury;
	public TaxLevel tax;
	public double legitimacy;
	public int interregnumSince;
	/** The new ruler may still pick the culture of a first, small conquest (GDD 4.2). */
	public boolean awaitingCultureChoice;
	/** Sum of the tasks the steward sees to. Only counts under a player: villagers on the throne decide everything. */
	public int steward;

	public Realm(int id, String name, Culture culture, Heraldry heraldry, Personality personality, Ruler ruler, int capitalId, double treasury) {
		this(id, name, culture, heraldry, personality, Optional.of(ruler), ruler.dynasty(), capitalId, 1, treasury, personality.preferredTax(),
				Throne.Claim.FOUNDER.startingLegitimacy(), NO_INTERREGNUM, false, 0);
	}

	private Realm(int id, String name, Culture culture, Heraldry heraldry, Personality personality, Optional<Ruler> ruler, String dynasty, int capitalId, int crownSerial,
			double treasury, TaxLevel tax, double legitimacy, int interregnumSince, boolean awaitingCultureChoice, int steward) {
		this.id = id;
		this.name = name;
		this.culture = culture;
		this.heraldry = heraldry;
		this.personality = personality;
		this.ruler = ruler.orElse(null);
		this.dynasty = dynasty;
		this.capitalId = capitalId;
		this.crownSerial = crownSerial;
		this.treasury = treasury;
		this.tax = tax;
		this.legitimacy = legitimacy;
		this.interregnumSince = interregnumSince;
		this.awaitingCultureChoice = awaitingCultureChoice;
		this.steward = steward;
	}

	/** Its colour on maps. There are more realms than dyes, so each gets a shade of its own. */
	public int color() {
		int base = heraldry.color();
		double light = 0.85 + (id * 37 % 11) / 10.0 * 0.4;
		int turn = id * 23 % 41 - 20;
		int red = Math.clamp((int) ((base >> 16 & 0xFF) * light) + turn, 24, 235);
		int green = Math.clamp((int) ((base >> 8 & 0xFF) * light) - turn / 2, 24, 235);
		int blue = Math.clamp((int) ((base & 0xFF) * light) - turn, 24, 235);
		return red << 16 | green << 8 | blue;
	}

	public boolean isRuledBy(java.util.UUID player) {
		return ruler != null && ruler.isPlayer(player);
	}

	public boolean leavesToSteward(int task) {
		return ruler != null && ruler.isPlayer() && (steward & task) != 0;
	}

	public boolean hasVillagerRuler() {
		return ruler != null && !ruler.isPlayer();
	}
}
