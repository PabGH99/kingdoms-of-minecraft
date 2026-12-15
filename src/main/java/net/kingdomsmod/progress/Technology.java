package net.kingdomsmod.progress;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.build.Effects;

/**
 * Something a realm can learn, as written in its data file. Which buildings and troops it makes possible
 * is written in theirs.
 *
 * @param cost     knowledge it takes
 * @param coins    paid by the crown when its scholars begin
 * @param requires what has to be known before
 * @param common   level of town whose people have always known it, 5 for nobody
 * @param effects  what it does in every town of the realm
 * @param siege    how much faster soldiers break a gate down, 0.5 for half as fast again
 */
public record Technology(Branch branch, double cost, double coins, List<String> requires, int common, Effects effects, double siege) {
	public static final MapCodec<Technology> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Branch.CODEC.fieldOf("branch").forGetter(Technology::branch),
			Codec.doubleRange(1, 1e6).fieldOf("cost").forGetter(Technology::cost),
			Codec.doubleRange(0, 1e6).optionalFieldOf("coins", 0.0).forGetter(Technology::coins),
			Codec.STRING.listOf().optionalFieldOf("requires", List.of()).forGetter(Technology::requires),
			Codec.intRange(0, 5).optionalFieldOf("common", 5).forGetter(Technology::common),
			Effects.CODEC.optionalFieldOf("effects", Effects.NONE).forGetter(Technology::effects),
			Codec.doubleRange(0, 10).optionalFieldOf("siege", 0.0).forGetter(Technology::siege)
	).apply(i, Technology::new));
}
