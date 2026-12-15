package net.kingdomsmod.realm;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.ModContent;
import net.kingdomsmod.block.GoodsBlock;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.work.Labour;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The building where a settlement's goods can be seen (GDD 7.3).
 *
 * @param slots where the piles stand, by resource, in the order they are filled
 */
public record Storehouse(BlockPos desk, Map<Resource, List<BlockPos>> slots) {
	static final Codec<Storehouse> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("desk").forGetter(Storehouse::desk),
			Codec.unboundedMap(Resource.CODEC, BlockPos.CODEC.listOf()).fieldOf("slots").forGetter(Storehouse::slots)
	).apply(i, Storehouse::new));

	public Storehouse {
		Map<Resource, List<BlockPos>> ordered = new EnumMap<>(Resource.class);
		ordered.putAll(slots);
		slots = Collections.unmodifiableMap(ordered);
	}

	public boolean holds(BlockPos pos) {
		return desk.equals(pos) || slots.values().stream().anyMatch(pile -> pile.contains(pos));
	}

	/** Makes the piles as high as the warehouse is full. */
	void refresh(ServerLevel level, Settlement settlement) {
		if (!level.isPositionEntityTicking(desk)) {
			return;
		}

		if (level.getBlockState(desk).isAir()) {
			level.setBlockAndUpdate(desk, ModContent.WAREHOUSE.defaultBlockState());
		}

		slots.forEach((resource, pile) -> {
			double capacity = Labour.capacity(settlement, resource);
			double amount = settlement.stock.getOrDefault(resource, 0.0);
			// Iron and tools are never piled as high as grain: the goal is a better measure of plenty.
			double plenty = Math.min(capacity, Math.max(1, settlement.workforce.goal(resource, settlement.population)) * 2.0);
			int height = amount < 1 ? 0 : Math.clamp((int) Math.ceil(pile.size() * amount / plenty), 1, pile.size());

			for (int i = 0; i < pile.size(); i++) {
				BlockPos pos = pile.get(i);
				BlockState state = level.getBlockState(pos);
				boolean goods = state.is(ModContent.GOODS);

				if (i < height && (state.isAir() || goods && GoodsBlock.resource(state) != resource)) {
					level.setBlock(pos, GoodsBlock.of(resource), Block.UPDATE_ALL);
				} else if (i >= height && goods) {
					level.removeBlock(pos, false);
				}
			}
		});
	}
}
