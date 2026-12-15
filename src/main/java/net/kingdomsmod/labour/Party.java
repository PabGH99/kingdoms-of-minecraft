package net.kingdomsmod.labour;

import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.rule.Resource;

/** Workers gone to fetch something far away (GDD 7.2). What they bring only counts once they are back. */
public final class Party {
	static final Codec<Party> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(party -> party.id),
			Codec.STRING.fieldOf("trade").forGetter(party -> party.trade),
			Codec.INT.fieldOf("x").forGetter(party -> party.x),
			Codec.INT.fieldOf("z").forGetter(party -> party.z),
			Codec.INT.listOf().fieldOf("members").forGetter(party -> party.members),
			Codec.INT.fieldOf("days").forGetter(party -> party.days),
			Codec.INT.fieldOf("days_left").forGetter(party -> party.daysLeft),
			Codec.unboundedMap(Resource.CODEC, Codec.DOUBLE).fieldOf("load").forGetter(party -> party.load)
	).apply(i, Party::new));

	public final int id;
	public final String trade;
	public final int x;
	public final int z;
	public final List<Integer> members;
	public final int days;
	int daysLeft;
	public final Map<Resource, Double> load;

	Party(int id, String trade, int x, int z, List<Integer> members, int days, int daysLeft, Map<Resource, Double> load) {
		this.id = id;
		this.trade = trade;
		this.x = x;
		this.z = z;
		this.members = List.copyOf(members);
		this.days = days;
		this.daysLeft = daysLeft;
		this.load = Map.copyOf(load);
	}

	public int daysLeft() {
		return daysLeft;
	}
}
