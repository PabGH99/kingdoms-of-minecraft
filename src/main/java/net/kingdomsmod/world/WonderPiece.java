package net.kingdomsmod.world;

import java.util.List;
import java.util.Objects;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.build.Plot;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.work.BuildingType.Look;
import net.kingdomsmod.work.BuildingType.Shape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;

/** The largest of buildings. Every people has its own idea of what is great, see {@link TownStyles}. */
final class WonderPiece extends KingdomPiece {
	private final Look look;
	private final int right;
	private final int back;
	private final int mid;

	WonderPiece(Plot plot, Look look, Culture culture, Heraldry heraldry) {
		super(ModContent.BUILDING_PIECE, box(plot.x(), plot.y(), plot.z(), look.width(), height(look.shape()), look.depth(), Direction.from2DDataValue(plot.facing())),
				Direction.from2DDataValue(plot.facing()), culture, heraldry);
		this.look = look;
		this.right = look.width() - 1;
		this.back = look.depth() - 1;
		this.mid = look.width() / 2;
	}

	static boolean isFor(Shape shape) {
		return shape == Shape.CATHEDRAL || shape == Shape.COLOSSUS || shape == Shape.FORTRESS || shape == Shape.MONUMENT;
	}

	private static int height(Shape shape) {
		return switch (shape) {
			case CATHEDRAL -> 46;
			case COLOSSUS -> 38;
			case FORTRESS -> 38;
			default -> 28;
		};
	}

	@Override
	protected void draw(Canvas c, Palette p) {
		for (int x = 0; x <= right; x++) {
			for (int z = 0; z <= back; z++) {
				c.set(x, 0, z, p.road);
				c.footing(x, -1, z, p.plinth);
			}
		}

		c.clear(0, 1, 0, right, height(look.shape()) - 1, back);
		c.steps(mid, -1, -1, p);
		// Peoples of add-ons without a design of their own build like the royal ones, out of their own materials.
		TownArt art = TownArt.of(Objects.requireNonNullElse(CastleDesign.of(culture), CastleDesign.ROYAL), this, c, p, look.width(), look.depth());

		switch (look.shape()) {
			case CATHEDRAL -> art.cathedral();
			case COLOSSUS -> {
				art.pedestal();
				art.colossus();
			}
			case FORTRESS -> fortress(c);
			default -> art.monument();
		}
	}

	// --- fortress -------------------------------------------------------------------------------

	private static final int TOWER = 7;
	private static final int THICK = 4;
	private static final int WALK = 7;

	/** Walls, towers and a gate like those around a town, only closer together, with a keep in the middle. */
	private void fortress(Canvas c) {
		int edge = WallArt.OVERHANG;
		int far = right - edge;
		int end = back - edge;
		Direction in = getOrientation();
		Direction east = in.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
		int gate = mid - GatePiece.WIDTH / 2;
		wall(c, edge + TOWER, edge, gate - 1, edge + THICK - 1, in);
		wall(c, gate + GatePiece.WIDTH, edge, far - TOWER, edge + THICK - 1, in);
		wall(c, edge + TOWER, end - THICK + 1, far - TOWER, end, in.getOpposite());
		wall(c, edge, edge + TOWER, edge + THICK - 1, end - TOWER, east);
		wall(c, far - THICK + 1, edge + TOWER, far, end - TOWER, east.getOpposite());

		for (int x : new int[] {edge, far - TOWER + 1}) {
			for (int z : new int[] {edge, end - TOWER + 1}) {
				BlockPos at = corner(x, z, x + TOWER - 1, z + TOWER - 1);
				include(c, new TowerPiece(at.getX(), at.getY(), at.getZ(), z == edge ? in : in.getOpposite(), x == edge ? 1 : -1, TOWER, WALK + 8, WALK, THICK, culture, heraldry));
			}
		}

		BlockPos door = corner(gate, edge - 1, gate + GatePiece.WIDTH - 1, edge + THICK);
		include(c, new GatePiece(door.getX(), door.getY(), door.getZ(), in, THICK, WALK, culture, heraldry));

		int size = 11;
		int x0 = mid - size / 2;
		int z0 = look.depth() / 2 - 4;
		BlockPos keep = corner(x0, z0, x0 + size - 1, z0 + size - 1);
		Look hall = new Look(Shape.HALL, size, size, 4, true, List.of(Blocks.BARREL.defaultBlockState(), Blocks.SMITHING_TABLE.defaultBlockState(), Blocks.TARGET.defaultBlockState(), Blocks.CHEST.defaultBlockState()));
		include(c, BuildingPiece.of(new Plot(keep.getX(), keep.getY(), keep.getZ(), in.get2DDataValue()), hall, 1, culture, heraldry));
	}

	private void wall(Canvas c, int x0, int z0, int x1, int z1, Direction inward) {
		if (x1 < x0 || z1 < z0) {
			return;
		}

		BlockPos at = corner(x0, z0, x1, z1);
		include(c, new RampartPiece(at.getX(), at.getY(), at.getZ(), inward, Math.max(x1 - x0, z1 - z0) + 1, THICK, WALK, 0, 0, culture, heraldry));
	}

	/** Corner of a local rectangle with the lowest world coordinates. */
	private BlockPos corner(int x0, int z0, int x1, int z1) {
		BlockPos one = worldPos(x0, 0, z0);
		BlockPos other = worldPos(x1, 0, z1);
		return new BlockPos(Math.min(one.getX(), other.getX()), one.getY(), Math.min(one.getZ(), other.getZ()));
	}
}
