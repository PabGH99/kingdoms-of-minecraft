package net.kingdomsmod.war;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Two realms at war, and those who have come to help the one or the other. */
public final class War {
	/**
	 * A peace somebody has put on the table.
	 *
	 * @param by the side it comes from: one of the two realms the war is about
	 */
	public record Proposal(int by, Terms terms, int expires) {
		static final Codec<Proposal> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("by").forGetter(Proposal::by),
				Terms.CODEC.fieldOf("terms").forGetter(Proposal::terms),
				Codec.INT.fieldOf("expires").forGetter(Proposal::expires)
		).apply(i, Proposal::new));
	}

	/** How it goes for each of the two: what they started with and what it has cost them. */
	private record Toll(double firstPower, double secondPower, int firstLost, int secondLost) {
		static final Codec<Toll> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.DOUBLE.fieldOf("first_power").forGetter(Toll::firstPower),
				Codec.DOUBLE.fieldOf("second_power").forGetter(Toll::secondPower),
				Codec.INT.optionalFieldOf("first_lost", 0).forGetter(Toll::firstLost),
				Codec.INT.optionalFieldOf("second_lost", 0).forGetter(Toll::secondLost)
		).apply(i, Toll::new));
	}

	static final Codec<War> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(war -> war.id),
			Cause.CODEC.fieldOf("cause").forGetter(war -> war.cause),
			Codec.INT.fieldOf("first").forGetter(war -> war.first),
			Codec.INT.fieldOf("second").forGetter(war -> war.second),
			Codec.INT.optionalFieldOf("goal", 0).forGetter(war -> war.goal),
			Codec.INT.fieldOf("started").forGetter(war -> war.started),
			Codec.INT.listOf().optionalFieldOf("with_first", List.of()).forGetter(war -> war.withFirst),
			Codec.INT.listOf().optionalFieldOf("with_second", List.of()).forGetter(war -> war.withSecond),
			Codec.INT.listOf().optionalFieldOf("called", List.of()).forGetter(war -> war.called),
			Codec.DOUBLE.optionalFieldOf("score", 0.0).forGetter(war -> war.score),
			Codec.INT.optionalFieldOf("calm", 0).forGetter(war -> war.calm),
			Toll.CODEC.fieldOf("toll").forGetter(war -> new Toll(war.firstPower, war.secondPower, war.firstLost, war.secondLost)),
			Proposal.CODEC.optionalFieldOf("proposal").forGetter(war -> Optional.ofNullable(war.proposal))
	).apply(i, War::new));

	public final int id;
	public final Cause cause;
	/** Who declared it, or the crown in a civil war. */
	public final int first;
	public final int second;
	/** Settlement it is about, 0 if none in particular. */
	public final int goal;
	int started;
	private final List<Integer> withFirst;
	private final List<Integer> withSecond;
	/** Players who have been asked for help and have not answered yet. */
	private final List<Integer> called;
	/** From 100, the first has won, to -100. */
	double score;
	/** Days without anything happening. */
	int calm;
	final double firstPower;
	final double secondPower;
	private int firstLost;
	private int secondLost;
	public Proposal proposal;

	War(int id, Cause cause, int first, int second, int goal, int day, double firstPower, double secondPower) {
		this(id, cause, first, second, goal, day, List.of(), List.of(), List.of(), 0, 0, new Toll(firstPower, secondPower, 0, 0), Optional.empty());
	}

	private War(int id, Cause cause, int first, int second, int goal, int started, List<Integer> withFirst, List<Integer> withSecond, List<Integer> called, double score, int calm, Toll toll,
			Optional<Proposal> proposal) {
		this.id = id;
		this.cause = cause;
		this.first = first;
		this.second = second;
		this.goal = goal;
		this.started = started;
		this.withFirst = new ArrayList<>(withFirst);
		this.withSecond = new ArrayList<>(withSecond);
		this.called = new ArrayList<>(called);
		this.score = score;
		this.calm = calm;
		this.firstPower = toll.firstPower;
		this.secondPower = toll.secondPower;
		this.firstLost = toll.firstLost;
		this.secondLost = toll.secondLost;
		this.proposal = proposal.orElse(null);
	}

	public int started() {
		return started;
	}

	public int calm() {
		return calm;
	}

	/** 1 for the side of the one who declared it, -1 for the other, 0 for those who have nothing to do with it. */
	public int side(int realm) {
		return realm == first || withFirst.contains(realm) ? 1 : realm == second || withSecond.contains(realm) ? -1 : 0;
	}

	/** Whether the war is about this realm, and not only fought for somebody else's sake. */
	public boolean isPrincipal(int realm) {
		return realm == first || realm == second;
	}

	public int leader(int side) {
		return side >= 0 ? first : second;
	}

	public int opponent(int realm) {
		return leader(-side(realm));
	}

	/** Everybody on one side, the one it is about first. */
	public List<Integer> people(int side) {
		return Stream.concat(Stream.of(leader(side)), (side >= 0 ? withFirst : withSecond).stream()).toList();
	}

	public boolean opposes(int a, int b) {
		return side(a) * side(b) < 0;
	}

	public boolean unites(int a, int b) {
		return side(a) * side(b) > 0;
	}

	/** How well it goes for a realm, from -100 to 100. */
	public double score(int realm) {
		return score * side(realm);
	}

	public int lost(int side) {
		return side >= 0 ? firstLost : secondLost;
	}

	public double power(int side) {
		return side >= 0 ? firstPower : secondPower;
	}

	public List<Integer> called() {
		return called;
	}

	void join(int realm, int side) {
		called.remove((Integer) realm);

		if (side(realm) == 0) {
			(side >= 0 ? withFirst : withSecond).add(realm);
		}
	}

	void leave(int realm) {
		withFirst.remove((Integer) realm);
		withSecond.remove((Integer) realm);
		called.remove((Integer) realm);
	}

	/** Good news for one side, bad for the other. */
	public void turn(int side, double amount) {
		score = Math.clamp(score + side * amount, -100, 100);
		calm = 0;
	}

	/** People have fallen on one side. The fewer there were to begin with, the worse. */
	public void bury(int side, int dead) {
		if (side >= 0) {
			firstLost += dead;
		} else {
			secondLost += dead;
		}

		turn(-side, 45.0 * dead / Math.max(8, power(side)));
	}

	/** Old victories count for less and less. */
	void passDay() {
		calm++;
		score *= calm > 2 ? 0.95 : 0.99;
	}
}
