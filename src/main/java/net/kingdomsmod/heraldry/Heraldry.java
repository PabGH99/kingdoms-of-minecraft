package net.kingdomsmod.heraldry;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.rule.Culture;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;

/** Coat of arms of a settlement or realm, expressed as a vanilla banner so it can be hung anywhere. */
public record Heraldry(DyeColor field, DyeColor charge, List<Layer> layers) {
	public record Layer(ResourceKey<BannerPattern> pattern, DyeColor color) {
		static final Codec<Layer> CODEC = RecordCodecBuilder.create(i -> i.group(
				ResourceKey.codec(Registries.BANNER_PATTERN).fieldOf("pattern").forGetter(Layer::pattern),
				DyeColor.CODEC.fieldOf("color").forGetter(Layer::color)
		).apply(i, Layer::new));
	}

	public static final Codec<Heraldry> CODEC = RecordCodecBuilder.create(i -> i.group(
			DyeColor.CODEC.fieldOf("field").forGetter(Heraldry::field),
			DyeColor.CODEC.fieldOf("charge").forGetter(Heraldry::charge),
			Layer.CODEC.listOf().fieldOf("layers").forGetter(Heraldry::layers)
	).apply(i, Heraldry::new));

	public static final Heraldry PLAIN = new Heraldry(DyeColor.RED, DyeColor.YELLOW, List.of());

	private static final DyeColor[] METALS = {DyeColor.WHITE, DyeColor.YELLOW, DyeColor.LIGHT_GRAY, DyeColor.ORANGE};

	private static final List<ResourceKey<BannerPattern>> DIVISIONS = List.of(
			BannerPatterns.HALF_VERTICAL, BannerPatterns.HALF_HORIZONTAL, BannerPatterns.STRIPE_CENTER, BannerPatterns.STRIPE_MIDDLE,
			BannerPatterns.STRAIGHT_CROSS, BannerPatterns.CROSS, BannerPatterns.STRIPE_DOWNRIGHT, BannerPatterns.STRIPE_DOWNLEFT,
			BannerPatterns.TRIANGLE_BOTTOM, BannerPatterns.TRIANGLE_TOP, BannerPatterns.DIAGONAL_LEFT, BannerPatterns.STRIPE_SMALL);
	private static final List<ResourceKey<BannerPattern>> CHARGES = List.of(
			BannerPatterns.CIRCLE_MIDDLE, BannerPatterns.RHOMBUS_MIDDLE, BannerPatterns.FLOWER, BannerPatterns.GLOBE, BannerPatterns.SKULL,
			BannerPatterns.PIGLIN, BannerPatterns.FLOW, BannerPatterns.GUSTER, BannerPatterns.CREEPER);

	/**
	 * Follows the old rule of heraldry, metal on colour or colour on metal, which is what keeps
	 * random banners readable from a distance.
	 */
	public static Heraldry random(Culture culture, RandomGenerator random) {
		List<String> tinctures = culture.type().colors();
		DyeColor tincture = DyeColor.byName(tinctures.get(random.nextInt(tinctures.size())), DyeColor.RED);
		DyeColor metal = METALS[random.nextInt(METALS.length)];
		boolean metalField = random.nextInt(3) == 0;
		DyeColor field = metalField ? metal : tincture;
		DyeColor charge = metalField ? tincture : metal;

		List<Layer> layers = new ArrayList<>();
		layers.add(new Layer(DIVISIONS.get(random.nextInt(DIVISIONS.size())), charge));

		if (random.nextInt(4) > 0) {
			layers.add(new Layer(CHARGES.get(random.nextInt(CHARGES.size())), random.nextBoolean() ? DyeColor.BLACK : field));
		}

		if (random.nextBoolean()) {
			layers.add(new Layer(random.nextBoolean() ? BannerPatterns.BORDER : BannerPatterns.CURLY_BORDER, random.nextBoolean() ? charge : DyeColor.BLACK));
		}

		return new Heraldry(field, charge, List.copyOf(layers));
	}

	/** The tincture by which a realm is known on maps: white and yellow are everybody's. */
	public int color() {
		return (List.of(METALS).contains(field) ? charge : field).getTextureDiffuseColor();
	}

	public BannerPatternLayers patterns(HolderLookup.Provider registries) {
		BannerPatternLayers.Builder builder = new BannerPatternLayers.Builder();
		HolderLookup.RegistryLookup<BannerPattern> lookup = registries.lookupOrThrow(Registries.BANNER_PATTERN);

		for (Layer layer : layers) {
			lookup.get(layer.pattern()).ifPresent(pattern -> builder.add(pattern, layer.color()));
		}

		return builder.build();
	}

	public ItemStack toBanner(HolderLookup.Provider registries) {
		ItemStack stack = new ItemStack(Items.BANNER.pick(field));
		stack.set(DataComponents.BANNER_PATTERNS, patterns(registries));
		return stack;
	}
}
