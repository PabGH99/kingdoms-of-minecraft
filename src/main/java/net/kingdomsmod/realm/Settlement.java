package net.kingdomsmod.realm;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.army.Army;
import net.kingdomsmod.build.Effects;
import net.kingdomsmod.build.Plot;
import net.kingdomsmod.build.Works;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.labour.Workforce;
import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.SettlementLevel;
import net.kingdomsmod.work.Construction;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/** A physical town (GDD 2.1). Its level, its culture and its political allegiance are separate facts. */
public final class Settlement {
	/** Parts that change as days go by, grouped because a codec holds at most sixteen fields. */
	private record Life(int population, double satisfaction, Map<Resource, Double> stock, int soldiers, Optional<Army> army, boolean settled,
			boolean bannersOutdated, int angryDays, Optional<DayReport> report, Workforce workforce, Optional<Storehouse> storehouse, Works works) {
		static final Codec<Life> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("population").forGetter(Life::population),
				Codec.DOUBLE.fieldOf("satisfaction").forGetter(Life::satisfaction),
				Codecs.STOCK.fieldOf("stock").forGetter(Life::stock),
				// Up to version 0.3.0 soldiers were just a number.
				Codec.INT.optionalFieldOf("soldiers", 0).forGetter(Life::soldiers),
				Army.CODEC.optionalFieldOf("army").forGetter(Life::army),
				Codec.BOOL.optionalFieldOf("settled", false).forGetter(Life::settled),
				Codec.BOOL.optionalFieldOf("banners_outdated", false).forGetter(Life::bannersOutdated),
				Codec.INT.optionalFieldOf("angry_days", 0).forGetter(Life::angryDays),
				DayReport.CODEC.optionalFieldOf("report").forGetter(Life::report),
				Workforce.CODEC.optionalFieldOf("workforce").xmap(saved -> saved.orElseGet(Workforce::new), Optional::of).forGetter(Life::workforce),
				Storehouse.CODEC.optionalFieldOf("storehouse").forGetter(Life::storehouse),
				Works.CODEC.optionalFieldOf("works").xmap(saved -> saved.orElseGet(Works::new), Optional::of).forGetter(Life::works)
		).apply(i, Life::new));
	}

	static final Codec<Settlement> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(s -> s.id),
			Codec.LONG.fieldOf("start_chunk").forGetter(s -> s.startChunk),
			Codec.STRING.fieldOf("name").forGetter(s -> s.name),
			Codec.INT.fieldOf("level").forGetter(s -> s.level.index()),
			Codecs.CULTURE.fieldOf("culture").forGetter(s -> s.culture),
			Codecs.CULTURE.fieldOf("original_culture").forGetter(s -> s.originalCulture),
			Heraldry.CODEC.fieldOf("heraldry").forGetter(s -> s.heraldry),
			Site.CODEC.fieldOf("site").forGetter(s -> s.site),
			Codec.INT.fieldOf("realm").forGetter(s -> s.realmId),
			Codec.INT.fieldOf("founding_realm").forGetter(s -> s.foundingRealmId),
			Codec.DOUBLE.optionalFieldOf("old_loyalty", 0.0).forGetter(s -> s.oldLoyalty),
			Heraldry.CODEC.fieldOf("original_heraldry").forGetter(s -> s.originalHeraldry),
			Life.CODEC.fieldOf("life").forGetter(Settlement::life)
	).apply(i, Settlement::new));

	public final int id;
	/** Packed position of the structure start, which identifies the village in the world. */
	public final long startChunk;
	public String name;
	public final SettlementLevel level;
	public Culture culture;
	public final Culture originalCulture;
	public final Heraldry originalHeraldry;
	public Heraldry heraldry;
	public final Site site;
	public int realmId;
	public final int foundingRealmId;
	/** How much the people still long for the realm they were taken from, 0 to 100 (GDD 4.4). */
	public double oldLoyalty;

	public int population;
	public double satisfaction;
	public Map<Resource, Double> stock;
	/** Everybody under arms, whether or not the place is loaded. */
	public final Army army;
	/** Whether the golems that guard the place have been added for the first time. */
	public boolean settled;
	/** The old ruler's colours still fly and must be changed next time the place is loaded. */
	public boolean bannersOutdated;
	/** Consecutive days of revolt-level anger. */
	public int angryDays;
	public @Nullable DayReport lastReport;
	public final Workforce workforce;
	/** Where the goods can be seen and handled, once it has been built. */
	public @Nullable Storehouse storehouse;
	/** Buildings raised since the world was made, work in progress and ideas. */
	public final Works works;
	/** What knowledge, wonders and events do for the place. Worked out anew whenever any of them changes, and not saved. */
	public Effects bonus = Effects.NONE;

	public Settlement(int id, long startChunk, String name, SettlementLevel level, Culture culture, Heraldry heraldry, Site site, int realmId) {
		this.id = id;
		this.startChunk = startChunk;
		this.name = name;
		this.level = level;
		this.culture = culture;
		this.originalCulture = culture;
		this.heraldry = heraldry;
		this.originalHeraldry = heraldry;
		this.site = site;
		this.realmId = realmId;
		this.foundingRealmId = realmId;
		this.population = 12 + level.index() * 9;
		this.satisfaction = 62;
		this.stock = new EnumMap<>(Resource.class);
		this.stock.put(Resource.FOOD, population * 6.0);
		this.stock.put(Resource.WOOD, 40.0 + level.index() * 40);
		this.stock.put(Resource.STONE, 30.0 + level.index() * 50);
		this.stock.put(Resource.IRON, 8.0 + level.index() * 20);
		this.stock.put(Resource.TOOLS, 5.0 + level.index() * 5);
		this.army = new Army(level.soldiers());
		this.workforce = new Workforce();
		this.works = new Works();
	}

	private Settlement(int id, long startChunk, String name, int level, Culture culture, Culture originalCulture, Heraldry heraldry, Site site, int realmId,
			int foundingRealmId, double oldLoyalty, Heraldry originalHeraldry, Life life) {
		this.id = id;
		this.startChunk = startChunk;
		this.name = name;
		this.level = SettlementLevel.byIndex(level);
		this.culture = culture;
		this.originalCulture = originalCulture;
		this.heraldry = heraldry;
		this.originalHeraldry = originalHeraldry;
		this.site = site;
		this.realmId = realmId;
		this.foundingRealmId = foundingRealmId;
		this.oldLoyalty = oldLoyalty;
		this.population = life.population;
		this.satisfaction = life.satisfaction;
		this.stock = life.stock;
		this.army = life.army.orElseGet(() -> new Army(life.soldiers));
		this.settled = life.settled;
		this.bannersOutdated = life.bannersOutdated;
		this.angryDays = life.angryDays;
		this.lastReport = life.report.orElse(null);
		this.workforce = life.workforce;
		this.storehouse = life.storehouse.orElse(null);
		this.works = life.works;
	}

	/** Whether a place is part of the town, outlying new buildings included. */
	public boolean covers(BlockPos pos) {
		return site.contains(pos) || storehouse != null && storehouse.desk().closerThan(pos, 12) || works.buildings().stream().anyMatch(building -> building.plot != null && isBy(building.plot, pos, Construction.isGreat(building.type) ? 15 : 6));
	}

	/** @param half about half the size of the building */
	private static boolean isBy(Plot plot, BlockPos pos, int half) {
		return Math.abs(plot.x() + half - pos.getX()) <= half + 8 && Math.abs(plot.z() + half - pos.getZ()) <= half + 8;
	}

	public int soldiers() {
		return army.size();
	}

	private Life life() {
		return new Life(population, satisfaction, stock, soldiers(), Optional.of(army), settled, bannersOutdated, angryDays, Optional.ofNullable(lastReport),
				workforce, Optional.ofNullable(storehouse), works);
	}
}
