package net.kingdomsmod.realm;

import java.util.Random;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.kingdomsmod.config.KingdomsConfig;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.naming.NameGenerator;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Personality;
import net.kingdomsmod.rule.SettlementLevel;
import net.kingdomsmod.world.CastlePiece;
import net.kingdomsmod.world.KingdomVillageStructure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Turns generated villages into settlements the first time their chunk is loaded. */
public final class Discovery {
	private static final double[] STARTING_TREASURY = {10, 35, 90, 180, 400};

	private Discovery() {
	}

	public static void register() {
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> inspect(level, chunk));
	}

	private static void inspect(ServerLevel level, LevelChunk chunk) {
		if (level.dimension() != Level.OVERWORLD || chunk.getAllStarts().isEmpty()) {
			return;
		}

		chunk.getAllStarts().forEach((structure, start) -> {
			if (structure instanceof KingdomVillageStructure village && start.isValid()) {
				found(level, village, start);
			}
		});
	}

	private static void found(ServerLevel level, KingdomVillageStructure village, StructureStart start) {
		KingdomsState state = KingdomsState.get(level.getServer());
		long chunk = start.getChunkPos().pack();

		if (state.knowsVillage(chunk)) {
			return;
		}

		// The same seed always produces the same kings and names, whatever order players explore in.
		Random random = new Random(level.getSeed() ^ chunk * 0x5DEECE66DL);
		Culture culture = village.culture();
		// Villages from before the mod was installed have no residence and count as ordinary ones.
		SettlementLevel size = SettlementLevel.byIndex(0);
		Heraldry heraldry = Heraldry.random(culture, random);

		for (StructurePiece piece : start.getPieces()) {
			if (piece instanceof CastlePiece castle) {
				size = castle.level();
				culture = castle.culture();
				heraldry = castle.heraldry();
			}
		}

		String name = NameGenerator.settlement(culture, random, state.settlementNames());
		int settlementId = state.takeId();
		int realmId = state.takeId();
		Ruler ruler = Ruler.villager(NameGenerator.person(culture, random), NameGenerator.dynasty(culture, random), state.lastDay());
		Personality personality = Personality.values()[random.nextInt(Personality.values().length)];
		double treasury = STARTING_TREASURY[size.index()] * (0.8 + random.nextDouble() * 0.4);
		Settlement settlement = new Settlement(settlementId, chunk, name, size, culture, heraldry, Site.of(start), realmId);
		state.add(settlement, new Realm(realmId, name, culture, heraldry, personality, ruler, settlementId, Math.floor(treasury)));
	}
}
