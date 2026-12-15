package net.kingdomsmod.land;

/** How well a province obeys. What the crown does not control pays no taxes: it is not a cause of anger by itself. */
public final class Control {
	/** Up to here the capital's word is as good as the king's own. */
	private static final double NEAR = 500;

	private Control() {
	}

	/**
	 * @param distance blocks from the capital
	 * @param road     whether a finished road leads there
	 * @param longing  how much people miss their old realm, 0 to 100
	 * @param outposts finished outposts of the province
	 * @return 0.4 to 1
	 */
	public static double of(double distance, boolean road, double longing, int outposts) {
		double far = Math.clamp((distance - NEAR) / 5000, 0, 0.4) * (road ? 0.5 : 1);
		return Math.clamp(1 - far - longing * 0.0035 + Math.min(0.12, outposts * 0.04), 0.4, 1);
	}
}
