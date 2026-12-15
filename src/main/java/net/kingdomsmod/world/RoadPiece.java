package net.kingdomsmod.world;

import java.util.Set;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** A straight road that drapes over the terrain, only ever replacing bare ground. */
public final class RoadPiece extends KingdomPiece {
	private static final Set<Block> GROUND = Set.of(
			Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.SAND, Blocks.RED_SAND, Blocks.GRAVEL, Blocks.SNOW_BLOCK,
			Blocks.STONE, Blocks.MUD, Blocks.MOSS_BLOCK, Blocks.ROOTED_DIRT, Blocks.TERRACOTTA, Blocks.CLAY, Blocks.MYCELIUM);

	public RoadPiece(BoundingBox box, Culture culture, Heraldry heraldry) {
		// Facing south makes local coordinates plain offsets from the north-west corner.
		super(ModContent.ROAD_PIECE, box, Direction.SOUTH, culture, heraldry);
	}

	public RoadPiece(CompoundTag tag) {
		super(ModContent.ROAD_PIECE, tag);
	}

	/** Keeps the terrain adaptation from flattening a strip of land under the road. */
	@Override
	public boolean isCloseToChunk(ChunkPos pos, int distance) {
		return false;
	}

	@Override
	protected void draw(Canvas c, Palette p) {
		int width = boundingBox.getXSpan();
		int depth = boundingBox.getZSpan();
		boolean alongX = width > depth;
		CastleDesign design = CastleDesign.of(culture);

		for (int x = 0; x < width; x++) {
			for (int z = 0; z < depth; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				int worldX = boundingBox.minX() + x;
				int worldZ = boundingBox.minZ() + z;
				// Unlike the _WG map this one already counts the houses, so roofs are left alone.
				BlockPos pos = new BlockPos(worldX, c.level.getHeight(Heightmap.Types.WORLD_SURFACE, worldX, worldZ) - 1, worldZ);
				BlockState ground = c.level.getBlockState(pos);

				if (ground.is(Blocks.WATER) || ground.is(Blocks.ICE)) {
					c.level.setBlock(pos, p.floor, 2);
				} else if (GROUND.contains(ground.getBlock())) {
					BlockState paved = Paving.road(design, p, Math.abs(alongX ? z - depth / 2 : x - width / 2), alongX ? worldX : worldZ, pos);

					if (paved != null) {
						c.level.setBlock(pos, paved, 2);
					}
				}
			}
		}
	}
}
