package net.kingdomsmod.army;

import java.util.Locale;

/** What a soldier has learnt from drill, patrols and fights (GDD ch. 11). Figures are provisional. */
public enum Experience {
	GREEN(0, 0.9, 0.9),
	TRAINED(6, 1, 1),
	SEASONED(18, 1.12, 1.1),
	VETERAN(40, 1.25, 1.2),
	ELITE(80, 1.4, 1.35);

	private final double points;
	private final double might;
	private final double pay;

	Experience(double points, double might, double pay) {
		this.points = points;
		this.might = might;
		this.pay = pay;
	}

	public double points() {
		return points;
	}

	/** Multiplies both the blows he deals and those he can take. */
	public double might() {
		return might;
	}

	public double pay() {
		return pay;
	}

	public String translationKey() {
		return "experience.kingdoms." + name().toLowerCase(Locale.ROOT);
	}

	public static Experience of(double points) {
		Experience result = GREEN;

		for (Experience each : values()) {
			if (points >= each.points) {
				result = each;
			}
		}

		return result;
	}
}
