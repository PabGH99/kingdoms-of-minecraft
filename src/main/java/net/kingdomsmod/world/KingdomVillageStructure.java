package net.kingdomsmod.world;

import java.util.List;
import java.util.Optional;
import java.util.Random;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.ModContent;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.SettlementLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

/**
 * A vanilla jigsaw village with a level, a culture and a royal residence. The vanilla village
 * structures are redefined to this type, so {@code /locate}, maps and other mods keep finding them.
 */
public final class KingdomVillageStructure extends Structure {
	public static final MapCodec<KingdomVillageStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			settingsCodec(i),
			StructureTemplatePool.CODEC.fieldOf("start_pool").forGetter(s -> s.startPool),
			Codec.STRING.xmap(Culture::byId, Culture::id).fieldOf("culture").forGetter(s -> s.culture)
	).apply(i, KingdomVillageStructure::new));

	private final Holder<StructureTemplatePool> startPool;
	private final Culture culture;

	public KingdomVillageStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool, Culture culture) {
		super(settings);
		this.startPool = startPool;
		this.culture = culture;
	}

	public Culture culture() {
		return culture;
	}

	private static Random layout(long seed, ChunkPos chunk) {
		return new Random(seed ^ chunk.pack() * 0x9E3779B97F4A7C15L);
	}

	private static SettlementLevel pickLevel(Random random) {
		return SettlementLevel.pick(KingdomsConfig.get().levelWeights, random.nextFloat());
	}

	/** Level of the village that starts, or would start, in a chunk. Costs nothing: no terrain is generated. */
	public static SettlementLevel levelAt(long seed, ChunkPos chunk) {
		return pickLevel(layout(seed, chunk));
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		ChunkPos chunk = context.chunkPos();
		// Own random stream: the village layout must not depend on how many numbers the mod consumes.
		Random random = layout(context.seed(), chunk);
		SettlementLevel level = pickLevel(random);
		Heraldry heraldry = Heraldry.random(culture, random);
		// Higher levels sprawl further, with some overlap between neighbouring levels.
		int depth = 6 + (level.index() + random.nextInt(2)) / 2;
		BlockPos start = new BlockPos(chunk.getMinBlockX(), 0, chunk.getMinBlockZ());

		return JigsawPlacement.addPieces(context, startPool, Optional.empty(), depth, start, true, Optional.of(Heightmap.Types.WORLD_SURFACE_WG),
				new JigsawStructure.MaxDistance(80), PoolAliasLookup.EMPTY, DimensionPadding.ZERO, LiquidSettings.APPLY_WATERLOGGING
		).map(stub -> new GenerationStub(stub.position(), builder -> {
			StructurePiecesBuilder layout = stub.getPiecesBuilder();
			List<StructurePiece> village = layout.build().pieces();

			if (!village.isEmpty()) {
				List<StructurePiece> town = new VillagePlanner(context, level, culture, heraldry, village).plan();
				CottagePiece.settle(town, context.structureTemplateManager(), culture, heraldry).forEach(builder::addPiece);
			}
		}));
	}

	@Override
	public void afterPlace(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random, BoundingBox chunkBB,
			ChunkPos chunkPos, PiecesContainer pieces) {
		// The larger the town, the more of its streets are paved.
		int rank = pieces.pieces().stream().filter(CastlePiece.class::isInstance).mapToInt(piece -> ((CastlePiece) piece).level().index()).findFirst().orElse(0);

		for (StructurePiece piece : pieces.pieces()) {
			if (piece instanceof PoolElementStructurePiece && piece.getBoundingBox().intersects(chunkBB)) {
				Restyler.apply(level, culture, piece.getBoundingBox(), chunkBB);
				Restyler.pave(level, culture, 30 + rank * 14, piece.getBoundingBox(), chunkBB);
			}
		}
	}

	@Override
	public StructureType<?> type() {
		return ModContent.VILLAGE_STRUCTURE;
	}
}
