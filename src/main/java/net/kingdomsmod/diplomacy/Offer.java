package net.kingdomsmod.diplomacy;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Something one realm has put to another, waiting for an answer: a treaty or a trade contract.
 *
 * @param from    realm that makes it
 * @param to      realm that has to answer
 * @param asFirst whether the one who offers would be the first side of the treaty: the one who gets paid
 * @param fee     coins a day, for treaties with unequal duties
 * @param gift    coins for the signature, from whoever offers; if negative he asks for them instead
 * @param demand  whether it comes with a threat
 * @param counter whether it answers an offer of the other side
 * @param due     day the messenger arrives, with fractions
 * @param expires last day it stands
 */
public record Offer(int id, int from, int to, Optional<Treaty> treaty, boolean asFirst, double fee, double gift, boolean demand, Optional<Deal> deal, boolean counter, double due, int expires) {
	static final Codec<Offer> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(Offer::id),
			Codec.INT.fieldOf("from").forGetter(Offer::from),
			Codec.INT.fieldOf("to").forGetter(Offer::to),
			Treaty.CODEC.optionalFieldOf("treaty").forGetter(Offer::treaty),
			Codec.BOOL.optionalFieldOf("as_first", true).forGetter(Offer::asFirst),
			Codec.DOUBLE.optionalFieldOf("fee", 0.0).forGetter(Offer::fee),
			Codec.DOUBLE.optionalFieldOf("gift", 0.0).forGetter(Offer::gift),
			Codec.BOOL.optionalFieldOf("demand", false).forGetter(Offer::demand),
			Deal.CODEC.optionalFieldOf("deal").forGetter(Offer::deal),
			Codec.BOOL.optionalFieldOf("counter", false).forGetter(Offer::counter),
			Codec.DOUBLE.fieldOf("due").forGetter(Offer::due),
			Codec.INT.fieldOf("expires").forGetter(Offer::expires)
	).apply(i, Offer::new));
}
