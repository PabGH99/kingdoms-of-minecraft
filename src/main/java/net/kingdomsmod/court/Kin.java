package net.kingdomsmod.court;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.rule.Personality;

/** Somebody of the ruling house besides the ruler himself. */
public final class Kin {
	/** Days until a child is a grown-up. */
	public static final int ADULT = 10;

	/** What they are to the ruler. */
	public enum Tie {
		CHILD,
		/** Brothers, sisters and their children. */
		RELATIVE
	}

	static final Codec<Kin> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(kin -> kin.id),
			Codec.STRING.fieldOf("name").forGetter(kin -> kin.name),
			Codec.STRING.fieldOf("house").forGetter(kin -> kin.house),
			Codec.STRING.xmap(Personality::byId, Personality::id).fieldOf("nature").forGetter(kin -> kin.nature),
			Codec.INT.fieldOf("age").forGetter(kin -> kin.age),
			Codec.BOOL.optionalFieldOf("child", false).forGetter(kin -> kin.tie == Tie.CHILD)
	).apply(i, (id, name, house, nature, age, child) -> new Kin(id, name, house, nature, age, child ? Tie.CHILD : Tie.RELATIVE)));

	public final int id;
	public final String name;
	public final String house;
	/** What kind of ruler they would make. */
	public final Personality nature;
	private int age;
	private Tie tie;

	public Kin(int id, String name, String house, Personality nature, int age, Tie tie) {
		this.id = id;
		this.name = name;
		this.house = house;
		this.nature = nature;
		this.age = age;
		this.tie = tie;
	}

	public int age() {
		return age;
	}

	public Tie tie() {
		return tie;
	}

	public boolean isAdult() {
		return age >= ADULT;
	}

	public String fullName() {
		return house.isEmpty() ? name : name + " " + house;
	}

	/** @return whether this was the day they grew up */
	boolean passDay() {
		return ++age == ADULT;
	}

	/** Somebody else of the house sits on the throne now. */
	void moveAside() {
		tie = Tie.RELATIVE;
	}
}
