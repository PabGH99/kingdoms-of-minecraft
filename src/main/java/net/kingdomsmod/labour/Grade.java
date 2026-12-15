package net.kingdomsmod.labour;

import java.util.Locale;

/** Mastery of a trade, earned by days of practice (GDD 6.2). Figures are provisional. */
public enum Grade {
	NOVICE(0, 0.8),
	APPRENTICE(4, 0.95),
	SKILLED(12, 1.1),
	EXPERT(30, 1.3),
	MASTER(60, 1.5);

	private final double practice;
	private final double output;

	Grade(double practice, double output) {
		this.practice = practice;
		this.output = output;
	}

	/** Days of practice needed to reach this grade. */
	public double practice() {
		return practice;
	}

	public double output() {
		return output;
	}

	/** Better workers expect better pay. */
	public double pay() {
		return 1 + ordinal() * 0.25;
	}

	public String translationKey() {
		return "grade.kingdoms." + name().toLowerCase(Locale.ROOT);
	}

	public static Grade of(double practice) {
		Grade grade = NOVICE;

		for (Grade each : values()) {
			if (practice >= each.practice) {
				grade = each;
			}
		}

		return grade;
	}
}
