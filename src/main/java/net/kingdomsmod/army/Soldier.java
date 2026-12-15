package net.kingdomsmod.army;

import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jspecify.annotations.Nullable;

/** One person under arms, known by name whether or not anybody is around to see him. */
public final class Soldier {
	/** Learning to be something else. */
	public record Course(String unit, double daysLeft) {
		static final Codec<Course> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("unit").forGetter(Course::unit),
				Codec.DOUBLE.fieldOf("days_left").forGetter(Course::daysLeft)
		).apply(i, Course::new));
	}

	static final Codec<Soldier> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(soldier -> soldier.id),
			Codec.STRING.fieldOf("name").forGetter(soldier -> soldier.name),
			Codec.STRING.fieldOf("unit").forGetter(soldier -> soldier.unit),
			Temper.CODEC.fieldOf("temper").forGetter(soldier -> soldier.temper),
			Codec.DOUBLE.optionalFieldOf("points", 0.0).forGetter(soldier -> soldier.points),
			Codec.INT.optionalFieldOf("squad", 0).forGetter(soldier -> soldier.squad),
			Codec.INT.optionalFieldOf("contract", 0).forGetter(soldier -> soldier.contract),
			Course.CODEC.optionalFieldOf("course").forGetter(soldier -> Optional.ofNullable(soldier.course)),
			Codec.LONG.optionalFieldOf("post").forGetter(soldier -> Optional.ofNullable(soldier.post)),
			Codec.STRING.xmap(UUID::fromString, UUID::toString).optionalFieldOf("body").forGetter(soldier -> Optional.ofNullable(soldier.body))
	).apply(i, Soldier::new));

	public final int id;
	public final String name;
	String unit;
	/** Shows once he is given a command. */
	public final Temper temper;
	double points;
	/** Company he belongs to, 0 for those who only guard the town. */
	int squad;
	/** Contract he serves under, 0 for the realm's own people. */
	final int contract;
	@Nullable Course course;
	/** Packed position of the post he was given at home. */
	public @Nullable Long post;
	/** The entity that plays him while players are nearby. */
	public @Nullable UUID body;

	Soldier(int id, String name, String unit, Temper temper, double points, int contract) {
		this(id, name, unit, temper, points, 0, contract, Optional.empty(), Optional.empty(), Optional.empty());
	}

	private Soldier(int id, String name, String unit, Temper temper, double points, int squad, int contract, Optional<Course> course, Optional<Long> post, Optional<UUID> body) {
		this.id = id;
		this.name = name;
		this.unit = unit;
		this.temper = temper;
		this.points = points;
		this.squad = squad;
		this.contract = contract;
		this.course = course.orElse(null);
		this.post = post.orElse(null);
		this.body = body.orElse(null);
	}

	public String unit() {
		return unit;
	}

	public int squad() {
		return squad;
	}

	public boolean isHired() {
		return contract != 0;
	}

	public @Nullable Course course() {
		return course;
	}

	public double points() {
		return points;
	}

	public Experience experience() {
		return Experience.of(points);
	}

	public void learn(double more) {
		points += more;
	}
}
