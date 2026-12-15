package net.kingdomsmod.rule;

import java.util.Locale;

import com.mojang.serialization.Codec;

/** What a crown is working on at the moment (GDD 15.3). It colours every decision of a villager king, and forbids none. */
public enum Aim {
	/** Money, bread or patience have run out: first of all get back on one's feet. */
	RECOVER(-30, 0.2, 1, 0, 0.6),
	/** Homes, fields and workshops. */
	PROSPER(-8, 0.6, 0, 0.8, 0.9),
	COMMERCE(-10, 0.5, 0, 0.8, 0.9),
	/** Outposts and new land, without a fight if possible. */
	EXPAND(2, 0.8, 0, 2, 1),
	ARM(0, 1.6, 1, 0.8, 1),
	CONQUER(10, 1.4, 1, 1.2, 1),
	/** Somebody stronger is too close. */
	DEFEND(-18, 1.4, 0, 1, 1);

	public static final Codec<Aim> CODEC = Codec.STRING.xmap(Aim::byId, Aim::id);

	private final double appetite;
	private final double zeal;
	private final int levy;
	private final double settling;
	private final double garrison;

	Aim(double appetite, double zeal, int levy, double settling, double garrison) {
		this.appetite = appetite;
		this.zeal = zeal;
		this.levy = levy;
		this.settling = settling;
		this.garrison = garrison;
	}

	/** Added to how much he would like to go to war. */
	public double appetite() {
		return appetite;
	}

	/** How eagerly soldiers are trained, 1 for as usual. */
	public double zeal() {
		return zeal;
	}

	/** Steps taxes go up for it, as long as people can bear it. */
	public int levy() {
		return levy;
	}

	/** How glad he is to hear of a place for an outpost, 1 for as usual. */
	public double settling() {
		return settling;
	}

	/** Part of the soldiers there is room for that he wants to pay. */
	public double garrison() {
		return garrison;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String translationKey() {
		return "aim.kingdoms." + id();
	}

	public static Aim byId(String id) {
		for (Aim aim : values()) {
			if (aim.id().equals(id)) {
				return aim;
			}
		}

		return PROSPER;
	}
}
