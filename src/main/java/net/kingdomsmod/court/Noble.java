package net.kingdomsmod.court;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.rule.Personality;

/** The head of a noble house, with a seat in one of the towns of the realm. */
public final class Noble {
	static final Codec<Noble> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(noble -> noble.id),
			Codec.STRING.fieldOf("name").forGetter(noble -> noble.name),
			Codec.STRING.fieldOf("house").forGetter(noble -> noble.house),
			Codec.STRING.xmap(Personality::byId, Personality::id).fieldOf("nature").forGetter(noble -> noble.nature),
			Codec.INT.fieldOf("town").forGetter(noble -> noble.town),
			Title.CODEC.fieldOf("title").forGetter(noble -> noble.title),
			Codec.DOUBLE.fieldOf("loyalty").forGetter(noble -> noble.loyalty),
			Codec.INT.optionalFieldOf("gifted", 0).forGetter(noble -> noble.gifted)
	).apply(i, (id, name, house, nature, town, title, loyalty, gifted) -> {
		Noble noble = new Noble(id, name, house, nature, town, title, loyalty);
		noble.gifted = gifted;
		return noble;
	}));

	public final int id;
	public final String name;
	public final String house;
	public final Personality nature;
	public int town;
	private Title title;
	private double loyalty;
	/** Days the last present is still talked about. */
	private int gifted;

	public Noble(int id, String name, String house, Personality nature, int town, Title title, double loyalty) {
		this.id = id;
		this.name = name;
		this.house = house;
		this.nature = nature;
		this.town = town;
		this.title = title;
		this.loyalty = loyalty;
	}

	public Title title() {
		return title;
	}

	/** From 0, a sworn enemy, to 100. */
	public double loyalty() {
		return loyalty;
	}

	public String fullName() {
		return name + " " + house;
	}

	public void sway(double amount) {
		loyalty = Math.clamp(loyalty + amount, 0, 100);
	}

	public void promote() {
		if (!title.isHighest()) {
			title = title.next();
			sway(18);
		}
	}

	/** @return what a present of so many coins does for his loyalty: less, if he has just had one */
	public double gift(double coins) {
		double joy = Math.min(14, coins * 0.5) / (1 + gifted * 0.35);
		gifted += 4;
		sway(joy);
		return joy;
	}

	/** Grows used to things as they are, a little every day. */
	void passDay(double target) {
		gifted = Math.max(0, gifted - 1);
		loyalty = Math.clamp(loyalty + Math.clamp(target - loyalty, -2.5, 1.5), 0, 100);
	}
}
