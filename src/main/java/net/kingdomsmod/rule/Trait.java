package net.kingdomsmod.rule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * What sets a culture apart from the others besides what its land gives: one talent each. It belongs to
 * the settlement, except for those of the crown, which follow the culture of the realm.
 *
 * @param infantry    how much better foot soldiers fight, 0.1 for a tenth more health and damage
 * @param cavalryCost price of training cavalry compared to others
 * @param cavalryPace speed of cavalry compared to others
 * @param horses      war horses kept without any stables
 * @param poison      seconds the arrows poison for
 * @param thrift      how much longer provisions last on the road, 0.5 for half as long again
 * @param patience    part of the anger at high taxes that people swallow
 * @param majesty     legitimacy gained every day on top of the usual, while the people are not unhappy
 * @param trade       what merchants earn more, 0.2 for a fifth
 * @param voyage      speed of caravans and ships compared to others
 * @param growth      extra daily chance that the population grows
 * @param renewal     how much faster the land gives back what is taken, 1 for twice as fast
 * @param materials   goods needed on building sites compared to others
 * @param labour      work needed on building sites compared to others
 * @param learning    how much faster people become good at anything, 0.5 for half as fast again
 */
public record Trait(double infantry, double cavalryCost, double cavalryPace, int horses, double poison, double thrift, double patience, double majesty, double trade, double voyage,
		double growth, double renewal, double materials, double labour, double learning) {
	public static final Trait NONE = new Trait(0, 1, 1, 0, 0, 0, 0, 0, 0, 1, 0, 0, 1, 1, 0);

	public static final Codec<Trait> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.DOUBLE.optionalFieldOf("infantry", 0.0).forGetter(Trait::infantry),
			Codec.DOUBLE.optionalFieldOf("cavalry_cost", 1.0).forGetter(Trait::cavalryCost),
			Codec.DOUBLE.optionalFieldOf("cavalry_pace", 1.0).forGetter(Trait::cavalryPace),
			Codec.INT.optionalFieldOf("horses", 0).forGetter(Trait::horses),
			Codec.DOUBLE.optionalFieldOf("poison", 0.0).forGetter(Trait::poison),
			Codec.DOUBLE.optionalFieldOf("thrift", 0.0).forGetter(Trait::thrift),
			Codec.DOUBLE.optionalFieldOf("patience", 0.0).forGetter(Trait::patience),
			Codec.DOUBLE.optionalFieldOf("majesty", 0.0).forGetter(Trait::majesty),
			Codec.DOUBLE.optionalFieldOf("trade", 0.0).forGetter(Trait::trade),
			Codec.DOUBLE.optionalFieldOf("voyage", 1.0).forGetter(Trait::voyage),
			Codec.DOUBLE.optionalFieldOf("growth", 0.0).forGetter(Trait::growth),
			Codec.DOUBLE.optionalFieldOf("renewal", 0.0).forGetter(Trait::renewal),
			Codec.DOUBLE.optionalFieldOf("materials", 1.0).forGetter(Trait::materials),
			Codec.DOUBLE.optionalFieldOf("labour", 1.0).forGetter(Trait::labour),
			Codec.DOUBLE.optionalFieldOf("learning", 0.0).forGetter(Trait::learning)
	).apply(i, Trait::new));

	public static Trait of(Culture culture) {
		return culture.type().trait();
	}

	public static String translationKey(Culture culture) {
		return Catalogue.translationKey("trait", culture.id());
	}
}
