package net.kingdomsmod.world;

import net.minecraft.world.level.block.state.BlockState;

/** A wall texture made of several blocks, picked by position so that chunk borders always agree. */
public record BlockMix(BlockState main, BlockState... variants) {
	public BlockState at(int x, int y, int z) {
		if (variants.length == 0) {
			return main;
		}

		long hash = x * 3129871L ^ z * 116129781L ^ y * 42317861L;
		hash = hash * hash * 42317861L + hash * 11L;
		int roll = (int) (hash >>> 16 & 0xFF);
		// Roughly one block in five comes from the variants.
		return roll < 52 ? variants[roll % variants.length] : main;
	}

	/** The same with another share of variants, from 0 to 1. */
	public BlockState at(int x, int y, int z, double share) {
		if (variants.length == 0) {
			return main;
		}

		long hash = x * 3129871L ^ z * 116129781L ^ y * 42317861L;
		hash = hash * hash * 42317861L + hash * 11L;
		int roll = (int) (hash >>> 16 & 0xFF);
		return roll < share * 256 ? variants[roll % variants.length] : main;
	}
}
