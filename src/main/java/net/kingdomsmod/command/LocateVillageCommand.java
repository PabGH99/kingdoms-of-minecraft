package net.kingdomsmod.command;

import java.util.List;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.world.CastlePiece;
import net.kingdomsmod.world.KingdomVillageStructure;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import org.jspecify.annotations.Nullable;

/** Adds {@code /locate village <level> [culture]} to the game's own command. */
public final class LocateVillageCommand {
	/** Squares of the village grid searched in every direction; one is a little over 500 blocks. */
	private static final int REACH = 64;
	/** A search never holds the game up for longer than this. */
	private static final long PATIENCE_NANOS = 10_000_000_000L;

	private static final SuggestionProvider<CommandSourceStack> LEVELS = (context, builder) -> {
		for (int level = 0; level <= 4; level++) {
			builder.suggest(level, Component.translatable("level.kingdoms." + level));
		}

		return builder.buildFuture();
	};

	private record Find(BlockPos pos, double distance) {
	}

	private LocateVillageCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		// The dispatcher merges this with the "locate" that is already there.
		dispatcher.register(Commands.literal("locate").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("village")
						.then(Commands.argument("level", IntegerArgumentType.integer(0, 4)).suggests(LEVELS)
								.executes(context -> locate(context, null))
								.then(Commands.argument("culture", StringArgumentType.greedyString())
										.suggests((context, builder) -> {
											for (Culture culture : Culture.values()) {
												builder.suggest(culture.id(), Component.translatable(culture.translationKey()));
											}

											return builder.buildFuture();
										})
										.executes(context -> locate(context, StringArgumentType.getString(context, "culture")))))));
	}

	private static int locate(CommandContext<CommandSourceStack> context, @Nullable String cultureId) {
		CommandSourceStack source = context.getSource();
		int level = IntegerArgumentType.getInteger(context, "level");
		Culture culture = null;

		for (Culture each : Culture.values()) {
			if (each.id().equals(cultureId)) {
				culture = each;
			}
		}

		if (cultureId != null && culture == null) {
			source.sendFailure(Component.translatable("commands.kingdoms.culture.unknown", cultureId));
			return 0;
		}

		if (source.getLevel().dimension() != Level.OVERWORLD) {
			source.sendFailure(Component.translatable("commands.kingdoms.overworld"));
			return 0;
		}

		BlockPos from = BlockPos.containing(source.getPosition());
		Find find = search(source.getLevel(), from, level, culture);
		Component kind = culture == null ? Component.translatable("level.kingdoms." + level)
				: Component.translatable("gui.kingdoms.arrival.detail", Component.translatable("level.kingdoms." + level), Component.translatable(culture.translationKey()));

		if (find == null) {
			source.sendFailure(Component.translatable("commands.kingdoms.locate.none", level, kind));
			return 0;
		}

		Settlement known = KingdomsState.get(source.getServer()).settlementAt(find.pos);
		int distance = (int) find.distance;
		Component place = Places.link(find.pos, source.getLevel());
		source.sendSuccess(() -> known == null ? Component.translatable("commands.kingdoms.locate.found", level, kind, place, distance)
				: Component.translatable("commands.kingdoms.locate.known", known.name, level, kind, place, distance), false);
		return Math.max(1, distance);
	}

	private static double distance(BlockPos a, BlockPos b) {
		return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
	}

	private static @Nullable Find nearer(@Nullable Find best, @Nullable Find other) {
		return best == null || other != null && other.distance < best.distance ? other : best;
	}

	/** The nearest village of a level, explored or not. */
	private static @Nullable Find search(ServerLevel level, BlockPos from, int wanted, @Nullable Culture culture) {
		Find best = null;

		// Towns that are already known may be older than the mod, or than its settings.
		for (Settlement settlement : KingdomsState.get(level.getServer()).settlements()) {
			if (settlement.level.index() == wanted && (culture == null || settlement.originalCulture == culture)) {
				best = nearer(best, new Find(settlement.site.center(), distance(from, settlement.site.center())));
			}
		}

		StructureSet villages = level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET)
				.getOrThrow(ResourceKey.create(Registries.STRUCTURE_SET, Identifier.withDefaultNamespace("villages"))).value();

		if (!(villages.placement() instanceof RandomSpreadStructurePlacement placement)) {
			return best;
		}

		List<KingdomVillageStructure> kinds = villages.structures().stream().map(entry -> entry.structure().value()).filter(KingdomVillageStructure.class::isInstance)
				.map(KingdomVillageStructure.class::cast).filter(village -> culture == null || village.culture() == culture).toList();
		long start = System.nanoTime();
		int cell = placement.spacing();
		int originX = Math.floorDiv(from.getX() >> 4, cell);
		int originZ = Math.floorDiv(from.getZ() >> 4, cell);

		for (int ring = 0; ring <= REACH; ring++) {
			// Whatever lies in the rings still to come is at least this far.
			if (best != null && best.distance <= (ring - 1) * cell * 16.0 || System.nanoTime() - start > PATIENCE_NANOS) {
				break;
			}

			for (int x = -ring; x <= ring; x++) {
				for (int z = -ring; z <= ring; z += Math.abs(x) == ring ? 1 : Math.max(1, ring * 2)) {
					ChunkPos chunk = placement.getPotentialStructureChunk(level.getSeed(), (originX + x) * cell, (originZ + z) * cell);

					if (KingdomVillageStructure.levelAt(level.getSeed(), chunk).index() == wanted && suits(level, chunk, kinds)) {
						best = nearer(best, inspect(level, from, chunk, wanted, culture));
					}
				}
			}
		}

		return best;
	}

	/** Whether any of these villages could stand around a chunk, going by the biome alone: far quicker than trying to place one. */
	private static boolean suits(ServerLevel level, ChunkPos chunk, List<KingdomVillageStructure> kinds) {
		ChunkGenerator generator = level.getChunkSource().getGenerator();
		RandomState random = level.getChunkSource().randomState();
		int y = generator.getBaseHeight(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), Heightmap.Types.WORLD_SURFACE_WG, level, random);

		for (int x = -16; x <= 32; x += 8) {
			for (int z = -16; z <= 32; z += 8) {
				Holder<Biome> biome = generator.getBiomeSource().getNoiseBiome(chunk.getMinBlockX() + x >> 2, y >> 2, chunk.getMinBlockZ() + z >> 2, random.sampler());

				if (kinds.stream().anyMatch(village -> village.biomes().contains(biome))) {
					return true;
				}
			}
		}

		return false;
	}

	/** Lays the village out, if the land allows for one, without generating any terrain. */
	private static @Nullable Find inspect(ServerLevel level, BlockPos from, ChunkPos pos, int wanted, @Nullable Culture culture) {
		ChunkAccess chunk = level.getChunk(pos.x(), pos.z(), ChunkStatus.STRUCTURE_STARTS);

		for (var entry : chunk.getAllStarts().entrySet()) {
			Structure structure = entry.getKey();
			StructureStart start = entry.getValue();

			if (!(structure instanceof KingdomVillageStructure village) || !start.isValid() || culture != null && village.culture() != culture) {
				continue;
			}

			int found = start.getPieces().stream().filter(CastlePiece.class::isInstance).mapToInt(piece -> ((CastlePiece) piece).level().index()).findFirst().orElse(0);

			if (found == wanted) {
				BlockPos center = start.getPieces().getFirst().getBoundingBox().getCenter();
				return new Find(center, distance(from, center));
			}
		}

		return null;
	}
}
