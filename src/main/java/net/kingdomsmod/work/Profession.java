package net.kingdomsmod.work;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.labour.Trade;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/**
 * A trade people can follow, read from {@code data/<namespace>/kingdoms/profession/<name>.json}. The
 * mod's own professions are such files too, so add-ons can define new ones on equal terms.
 *
 * <p>Names come from the language file: {@code profession.<namespace>.<name>}, the same plus
 * {@code .plural}, and {@code profession.<namespace>.<name>.<specialty>}.
 *
 * @param sort   place in the register, lowest first
 * @param tool   what workers hold, also the icon in the register
 * @param outfit texture worn over the plain villager body
 */
public record Profession(int sort, Item tool, Identifier outfit, Work work, Trade trade) {
	/** What a worker is seen doing. */
	public enum Activity implements StringRepresentable {
		/** Tends and harvests crops. */
		HARVEST("harvest"),
		/** Cuts natural trees and replants them. */
		FELL("fell"),
		/** Chips at the blocks in {@link Work#blocks} found on the surface. */
		HEW("hew"),
		/** Casts a line from the shore. */
		FISH("fish"),
		/** Looks after farm animals. */
		TEND("tend"),
		/** Works at the blocks in {@link Work#blocks}, usually indoors. */
		CRAFT("craft"),
		/** Keeps watch and fights monsters. */
		PATROL("patrol"),
		/** Works at the building sites. */
		BUILD("build"),
		/** Walks about town. */
		STROLL("stroll");

		static final Codec<Activity> CODEC = StringRepresentable.fromEnum(Activity::values);
		private final String id;

		Activity(String id) {
			this.id = id;
		}

		@Override
		public String getSerializedName() {
			return id;
		}
	}

	public record Work(Activity activity, HolderSet<Block> blocks) {
		static final Codec<Work> CODEC = RecordCodecBuilder.create(i -> i.group(
				Activity.CODEC.optionalFieldOf("activity", Activity.STROLL).forGetter(Work::activity),
				RegistryCodecs.homogeneousList(Registries.BLOCK).optionalFieldOf("blocks", HolderSet.empty()).forGetter(Work::blocks)
		).apply(i, Work::new));
	}

	public static final ResourceKey<Registry<Profession>> REGISTRY = ResourceKey.createRegistryKey(Kingdoms.id("profession"));

	public static final Codec<Profession> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("sort", 1000).forGetter(Profession::sort),
			BuiltInRegistries.ITEM.byNameCodec().fieldOf("tool").forGetter(Profession::tool),
			Identifier.CODEC.fieldOf("outfit").forGetter(Profession::outfit),
			Work.CODEC.optionalFieldOf("work", new Work(Activity.STROLL, HolderSet.empty())).forGetter(Profession::work),
			Trade.CODEC.forGetter(Profession::trade)
	).apply(i, Profession::new));

	public static void register() {
		DynamicRegistries.registerSynced(REGISTRY, CODEC);
	}

	private static String key(String id) {
		return Optional.ofNullable(Identifier.tryParse(id)).map(name -> name.toLanguageKey("profession")).orElse("profession.kingdoms.unknown");
	}

	public static Component name(String id) {
		return Component.translatable(id.isEmpty() ? "profession.kingdoms.none" : key(id));
	}

	public static Component plural(String id) {
		return Component.translatable(key(id) + ".plural");
	}

	public static Component specialty(String id, String specialty) {
		return Component.translatable(key(id) + "." + specialty);
	}
}
