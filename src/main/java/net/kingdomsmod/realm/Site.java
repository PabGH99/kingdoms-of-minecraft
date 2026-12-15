package net.kingdomsmod.realm;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.army.Walls;
import net.kingdomsmod.world.CastlePiece;
import net.kingdomsmod.world.GatePiece;
import net.kingdomsmod.world.KingdomPiece;
import net.kingdomsmod.world.TowerPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Where things stand in a settlement. Fixed when the world generates it. */
public record Site(BlockPos center, BoundingBox area, Optional<Palace> palace, List<BoundingBox> gates, List<BlockPos> guardPosts, List<BlockPos> lookouts) {
	public record Palace(BlockPos throne, Direction facing, BlockPos hall, BlockPos entrance) {
		static final Codec<Palace> CODEC = RecordCodecBuilder.create(i -> i.group(
				BlockPos.CODEC.fieldOf("throne").forGetter(Palace::throne),
				Direction.CODEC.fieldOf("facing").forGetter(Palace::facing),
				BlockPos.CODEC.fieldOf("hall").forGetter(Palace::hall),
				BlockPos.CODEC.fieldOf("entrance").forGetter(Palace::entrance)
		).apply(i, Palace::new));
	}

	public static final Codec<Site> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("center").forGetter(Site::center),
			BoundingBox.CODEC.fieldOf("area").forGetter(Site::area),
			Palace.CODEC.optionalFieldOf("palace").forGetter(Site::palace),
			BoundingBox.CODEC.listOf().optionalFieldOf("gates", List.of()).forGetter(Site::gates),
			BlockPos.CODEC.listOf().optionalFieldOf("guard_posts", List.of()).forGetter(Site::guardPosts),
			BlockPos.CODEC.listOf().optionalFieldOf("lookouts", List.of()).forGetter(Site::lookouts)
	).apply(i, Site::new));

	public static Site of(StructureStart start) {
		List<StructurePiece> pieces = start.getPieces();
		Optional<Palace> palace = Optional.empty();
		List<BoundingBox> gates = new ArrayList<>();
		List<BlockPos> guardPosts = new ArrayList<>();
		List<BlockPos> lookouts = new ArrayList<>();

		for (StructurePiece piece : pieces) {
			switch (piece) {
				case CastlePiece castle -> palace = Optional.of(new Palace(castle.thronePos(), castle.throneFacing(), castle.hallPos(), castle.entrancePos()));
				case GatePiece gate -> {
					gates.add(gate.portcullis());
					guardPosts.add(gate.guardPos(true));
					guardPosts.add(gate.guardPos(false));
				}
				case TowerPiece tower -> lookouts.add(tower.lookoutPos());
				default -> {
				}
			}
		}

		BoundingBox stored = start.getBoundingBox();
		// Undo the terrain blending margin so that "inside the settlement" matches what players see.
		BoundingBox area = new BoundingBox(stored.minX() + 8, -64, stored.minZ() + 8, stored.maxX() - 8, 320, stored.maxZ() - 8);
		area = withoutOverhang(area, pieces);
		BlockPos center = pieces.getFirst().getBoundingBox().getCenter();
		return new Site(center, area, palace, List.copyOf(gates), List.copyOf(guardPosts), List.copyOf(lookouts));
	}

	/** The border runs along the walls, not along the eaves of their towers. */
	private static BoundingBox withoutOverhang(BoundingBox area, List<StructurePiece> pieces) {
		BoundingBox boxes = pieces.getFirst().getBoundingBox();
		BoundingBox ground = boxes;

		for (StructurePiece piece : pieces) {
			boxes = BoundingBox.encapsulating(boxes, piece.getBoundingBox());
			ground = BoundingBox.encapsulating(ground, piece instanceof KingdomPiece own ? own.footprint() : piece.getBoundingBox());
		}

		return new BoundingBox(area.minX() + ground.minX() - boxes.minX(), area.minY(), area.minZ() + ground.minZ() - boxes.minZ(),
				area.maxX() + ground.maxX() - boxes.maxX(), area.maxY(), area.maxZ() + ground.maxZ() - boxes.maxZ());
	}

	/** Where the ruler lives: the throne if there is a castle, the town square otherwise. */
	public BlockPos seat() {
		return palace.map(Palace::throne).orElse(center);
	}

	public Walls walls() {
		return new Walls(area.minX(), area.minZ(), area.maxX() + 1, area.maxZ() + 1, gates.stream().map(gate -> {
			boolean alongX = gate.getXSpan() > gate.getZSpan();
			double x = (gate.minX() + gate.maxX() + 1) / 2.0;
			double z = (gate.minZ() + gate.maxZ() + 1) / 2.0;
			return new Walls.Gate(x, z, alongX ? 0 : x > center.getX() ? 1 : -1, alongX ? z > center.getZ() ? 1 : -1 : 0);
		}).toList());
	}

	public boolean contains(BlockPos pos) {
		return area.isInside(pos);
	}
}
