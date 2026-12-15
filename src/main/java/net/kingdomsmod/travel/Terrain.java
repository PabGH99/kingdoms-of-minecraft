package net.kingdomsmod.travel;

/** What a stretch of country is like for whoever has to cross it. */
public enum Terrain {
	LAND(1),
	/** Mountains: better to go round. */
	ROUGH(2.2),
	/** A ford or a ferry, and some lost time. */
	RIVER(1.6),
	SEA(5);

	private final double effort;

	Terrain(double effort) {
		this.effort = effort;
	}

	/** How much longer it takes than a plain, on foot. */
	public double effort() {
		return effort;
	}
}
