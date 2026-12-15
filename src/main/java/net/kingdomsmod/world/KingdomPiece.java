package net.kingdomsmod.world;

import java.util.LinkedHashMap;
import java.util.Map;

import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.jspecify.annotations.Nullable;

/**
 * Base of everything the mod builds around a village. Pieces draw in a local frame where +x is east
 * and +z is north, then get turned to face the settlement.
 *
 * <p>The same piece is drawn by several world generation threads at once, one chunk each, so drawing
 * state lives in a {@link Canvas} and never in the piece.
 */
public abstract class KingdomPiece extends StructurePiece {
	protected final Culture culture;
	protected final Heraldry heraldry;

	protected KingdomPiece(StructurePieceType type, BoundingBox box, Direction orientation, Culture culture, Heraldry heraldry) {
		super(type, 0, box);
		this.setOrientation(orientation);
		this.culture = culture;
		this.heraldry = heraldry;
	}

	protected KingdomPiece(StructurePieceType type, CompoundTag tag) {
		super(type, tag);
		this.culture = Culture.byId(tag.getStringOr("culture", ""));
		this.heraldry = tag.read("heraldry", Heraldry.CODEC).orElse(Heraldry.PLAIN);
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.putString("culture", culture.id());
		tag.store("heraldry", Heraldry.CODEC, heraldry);
	}

	@Override
	public final void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
			BoundingBox chunkBB, ChunkPos chunkPos, BlockPos referencePos) {
		draw(new Canvas(level, chunkBB), Palette.of(culture));
	}

	/** Builds the whole piece at once in a world that is already being played. */
	public final void raise(ServerLevel level) {
		BoundingBox box = getBoundingBox();
		draw(new Canvas(level, withFootings()), Palette.of(culture));

		// World generation does this on its own; here neighbours have to be joined up by hand.
		for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			BlockState state = level.getBlockState(pos);
			BlockState joined = Block.updateFromNeighbourShapes(state, level, pos);

			if (joined != state) {
				level.setBlock(pos, joined, Block.UPDATE_CLIENTS);
			}
		}
	}

	/** How far below its floor the piece reaches. */
	protected int depthBelow() {
		return 1;
	}

	private BoundingBox withFootings() {
		BoundingBox box = getBoundingBox();
		return new BoundingBox(box.minX(), box.minY() - depthBelow(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
	}

	/** What every block of the piece should be, without touching the world. Footings depend on the ground as it is now. */
	public final Map<BlockPos, BlockState> plan(ServerLevel level) {
		Map<BlockPos, BlockState> sheet = new LinkedHashMap<>();
		draw(new Canvas(level, withFootings(), sheet), Palette.of(culture));
		return sheet;
	}

	protected abstract void draw(Canvas canvas, Palette palette);

	/** Draws another piece as a part of this one. It is never seen outside the box of this one. */
	protected final void include(Canvas canvas, KingdomPiece part) {
		part.draw(part.new Canvas(canvas.level, canvas.clip, canvas.sheet), Palette.of(part.culture));
	}

	/** How far roofs and turrets stick out of the ground plan, on all sides. Local coordinates count from the ground plan. */
	protected int overhang() {
		return 0;
	}

	/** The ground the piece really stands on. */
	public final BoundingBox footprint() {
		BoundingBox box = getBoundingBox();
		int edge = overhang();
		return new BoundingBox(box.minX() + edge, box.minY(), box.minZ() + edge, box.maxX() - edge, box.maxY(), box.maxZ() - edge);
	}

	@Override
	protected int getWorldX(int x, int z) {
		return super.getWorldX(x + overhang(), z + overhang());
	}

	@Override
	protected int getWorldZ(int x, int z) {
		return super.getWorldZ(x + overhang(), z + overhang());
	}

	/** Box with the given size in the local frame, turned to {@code orientation}. */
	protected static BoundingBox box(int minX, int minY, int minZ, int width, int height, int depth, Direction orientation) {
		return makeBoundingBox(minX, minY, minZ, orientation, width, height, depth);
	}

	public Culture culture() {
		return culture;
	}

	public Heraldry heraldry() {
		return heraldry;
	}

	protected final BlockPos worldPos(int x, int y, int z) {
		return getWorldPos(x, y, z).immutable();
	}

	protected final class Canvas {
		final WorldGenLevel level;
		private final BoundingBox clip;
		/** Where to write blocks down instead of placing them. */
		private final @Nullable Map<BlockPos, BlockState> sheet;

		Canvas(WorldGenLevel level, BoundingBox clip) {
			this(level, clip, null);
		}

		Canvas(WorldGenLevel level, BoundingBox clip, @Nullable Map<BlockPos, BlockState> sheet) {
			this.level = level;
			this.clip = clip;
			this.sheet = sheet;
		}

		boolean covers(int x, int z) {
			int worldX = getWorldX(x, z);
			int worldZ = getWorldZ(x, z);
			return worldX >= clip.minX() && worldX <= clip.maxX() && worldZ >= clip.minZ() && worldZ <= clip.maxZ();
		}

		void set(int x, int y, int z, BlockState state) {
			BlockPos pos = getWorldPos(x, y, z);

			if (!clip.isInside(pos)) {
				return;
			}

			if (sheet != null) {
				sheet.put(pos.immutable(), state.mirror(getMirror()).rotate(getRotation()));
				return;
			}

			if (level instanceof ServerLevel) {
				level.setBlock(pos, state.mirror(getMirror()).rotate(getRotation()), Block.UPDATE_CLIENTS);
				return;
			}

			placeBlock(level, state, x, y, z, clip);
			Block block = state.getBlock();

			// These blocks join up with their neighbours, which may still be missing at this point.
			if (block instanceof StairBlock || block instanceof WallBlock || block instanceof FenceBlock || block instanceof IronBarsBlock) {
				level.getChunk(pos).markPosForPostProcessing(pos);
			}
		}

		void set(int x, int y, int z, BlockMix mix) {
			BlockPos pos = getWorldPos(x, y, z);
			set(x, y, z, mix.at(pos.getX(), pos.getY(), pos.getZ()));
		}

		void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
			for (int x = x0; x <= x1; x++) {
				for (int z = z0; z <= z1; z++) {
					if (covers(x, z)) {
						for (int y = y0; y <= y1; y++) {
							set(x, y, z, state);
						}
					}
				}
			}
		}

		void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockMix mix) {
			for (int x = x0; x <= x1; x++) {
				for (int z = z0; z <= z1; z++) {
					if (covers(x, z)) {
						for (int y = y0; y <= y1; y++) {
							set(x, y, z, mix);
						}
					}
				}
			}
		}

		/** The four vertical sides of a box. */
		void shell(int x0, int y0, int z0, int x1, int y1, int z1, BlockMix mix) {
			fill(x0, y0, z0, x1, y1, z0, mix);
			fill(x0, y0, z1, x1, y1, z1, mix);
			fill(x0, y0, z0, x0, y1, z1, mix);
			fill(x1, y0, z0, x1, y1, z1, mix);
		}

		void clear(int x0, int y0, int z0, int x1, int y1, int z1) {
			fill(x0, y0, z0, x1, y1, z1, Blocks.AIR.defaultBlockState());
		}

		/** Extends the column below {@code y} down to solid ground so nothing floats. */
		void footing(int x, int y, int z, BlockMix mix) {
			BlockPos pos = getWorldPos(x, y, z);

			if (sheet != null) {
				BlockState fill = mix.at(pos.getX(), pos.getY(), pos.getZ());
				BlockPos.MutableBlockPos below = pos.mutable();

				while (clip.isInside(pos) && isOpen(below) && below.getY() > level.getMinY() + 1) {
					sheet.put(below.immutable(), fill);
					below.move(Direction.DOWN);
				}
			} else if (clip.isInside(pos)) {
				fillColumnDown(level, mix.at(pos.getX(), pos.getY(), pos.getZ()), x, y, z, clip);
			}
		}

		private boolean isOpen(BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			return isReplaceableByStructures(state) || state.canBeReplaced() || !state.blocksMotion();
		}

		/** Like {@link #set}, but allowed to leave the box. Only for worlds that are already being played. */
		private void setAnywhere(BlockPos pos, BlockState state) {
			BlockState turned = state.mirror(getMirror()).rotate(getRotation());

			if (sheet != null) {
				sheet.put(pos.immutable(), turned);
			} else {
				level.setBlock(pos, turned, Block.UPDATE_CLIENTS);
			}
		}

		/**
		 * Steps from a doorway to the ground outside, up or down, three blocks wide. Does nothing on level ground.
		 *
		 * @param z row right outside the piece
		 * @param out +1 or -1, the way that leads off
		 */
		void steps(int x, int z, int out, Palette palette) {
			if (!(level instanceof ServerLevel)) {
				return;
			}

			Direction home = out < 0 ? Direction.NORTH : Direction.SOUTH;
			int y = 0;

			for (int i = 0; i < MAX_STEPS; i++, z += out) {
				BlockPos here = getWorldPos(x, y, z);

				if (!level.hasChunk(here.getX() >> 4, here.getZ() >> 4)) {
					return;
				}

				boolean up = !isOpen(here.above());

				if (up ? !BuildingSite.isNatural(level.getBlockState(here.above())) : !isOpen(here)) {
					return;
				}

				int step = up ? y + 1 : y;

				for (int dx = -1; dx <= 1; dx++) {
					setAnywhere(getWorldPos(x + dx, step, z), palette.stairs(up ? home.getOpposite() : home, false));

					for (int above = 1; above <= 3; above++) {
						BlockPos pos = getWorldPos(x + dx, step + above, z);

						if (BuildingSite.isNatural(level.getBlockState(pos))) {
							setAnywhere(pos, Blocks.AIR.defaultBlockState());
						}
					}

					BlockPos.MutableBlockPos below = getWorldPos(x + dx, step - 1, z).mutable();

					for (int depth = 0; depth < 8 && isOpen(below); depth++) {
						setAnywhere(below, palette.plinth.at(below.getX(), below.getY(), below.getZ()));
						below.move(Direction.DOWN);
					}
				}

				y += up ? 1 : -1;
			}
		}

		/** Surface height at a local column, as the world Y of the first free block. */
		int surface(int x, int z) {
			return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, getWorldX(x, z), getWorldZ(x, z));
		}

		void door(int x, int y, int z, Block door, Direction facing, DoorHingeSide hinge) {
			BlockState lower = door.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HINGE, hinge);
			set(x, y, z, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
			set(x, y + 1, z, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		}

		/** Hangs the settlement's coat of arms; {@code facing} is the side it looks at. */
		void banner(int x, int y, int z, Direction facing) {
			BlockPos pos = getWorldPos(x, y, z);

			if (clip.isInside(pos)) {
				set(x, y, z, Blocks.WALL_BANNER.pick(heraldry.field()).defaultBlockState().setValue(WallBannerBlock.FACING, facing));

				if (sheet == null && level.getBlockEntity(pos) instanceof BannerBlockEntity banner) {
					banner.applyComponentsFromItemStack(heraldry.toBanner(level.registryAccess()));
				}
			}
		}

		void hangingLight(int x, int ceiling, int bottom, int z, Palette palette) {
			for (int y = ceiling; y > bottom; y--) {
				set(x, y, z, CHAIN);
			}

			set(x, bottom, z, palette.hangingLight());
		}
	}

	/** Longest flight of steps in front of a door. */
	private static final int MAX_STEPS = 10;
	private static final BlockState CHAIN = Palette.block("iron_chain").defaultBlockState();
}
