package net.kingdomsmod.land;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.build.Plot;
import org.jspecify.annotations.Nullable;

/**
 * A palisade with a watchtower, out in the country (GDD 11.4 and 16). It carries the border further, works
 * the riches next to it, feeds companies that pass by and sees enemies coming. It belongs to a town, and
 * goes with it when the town changes hands.
 */
public final class Outpost {
	/** How far anybody listens to the people of an outpost. */
	public static final double REACH = 210;
	/** Enemies are seen from here. */
	public static final double SIGHT = 260;
	/** Days it takes to build one, and as many more for every thousand blocks of road. */
	private static final double DAYS = 2;
	private static final double DAYS_PER_BLOCK = 0.001;

	static final Codec<Outpost> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(post -> post.id),
			Codec.STRING.fieldOf("name").forGetter(post -> post.name),
			Codec.INT.fieldOf("town").forGetter(post -> post.town),
			Codec.INT.fieldOf("x").forGetter(post -> post.x),
			Codec.INT.fieldOf("z").forGetter(post -> post.z),
			Riches.CODEC.optionalFieldOf("riches").forGetter(post -> Optional.ofNullable(post.riches)),
			Codec.DOUBLE.optionalFieldOf("progress", 0.0).forGetter(post -> post.progress),
			Plot.CODEC.optionalFieldOf("plot").forGetter(post -> Optional.ofNullable(post.plot)),
			Codec.BOOL.optionalFieldOf("raised", false).forGetter(post -> post.raised),
			Codec.BOOL.optionalFieldOf("banners_outdated", false).forGetter(post -> post.bannersOutdated),
			Codec.BOOL.optionalFieldOf("unpaid", false).forGetter(post -> post.unpaid),
			Codec.INT.optionalFieldOf("war", 0).forGetter(post -> post.war),
			Codec.INT.optionalFieldOf("former", 0).forGetter(post -> post.former)
	).apply(i, (id, name, town, x, z, riches, progress, plot, raised, outdated, unpaid, war, former) -> {
		Outpost post = new Outpost(id, name, town, x, z, riches.orElse(null));
		post.progress = progress;
		post.plot = plot.orElse(null);
		post.raised = raised;
		post.bannersOutdated = outdated;
		post.unpaid = unpaid;
		post.war = war;
		post.former = former;
		return post;
	}));

	public final int id;
	public final String name;
	/** The town its people come from. */
	public int town;
	public final int x;
	public final int z;
	/** What it was built next to, if anything. */
	public final @Nullable Riches riches;
	private double progress;
	/** Null until somebody loads the place and level ground is found. */
	public @Nullable Plot plot;
	/** Whether every block is in the world. */
	public boolean raised;
	public boolean bannersOutdated;
	/** Nobody works for nothing. */
	public boolean unpaid;
	/** The war it was taken in and the town it belonged to before, until there is peace. */
	private int war;
	private int former;
	/** Seconds enemies have been alone here. Not worth saving. */
	private double held;

	public Outpost(int id, String name, int town, int x, int z, @Nullable Riches riches) {
		this.id = id;
		this.name = name;
		this.town = town;
		this.x = x;
		this.z = z;
		this.riches = riches;
	}

	public double progress() {
		return progress;
	}

	public boolean isReady() {
		return progress >= 1;
	}

	/** @return whether this was the last of the work */
	public boolean build(double days, double distance) {
		boolean before = isReady();
		progress = Math.min(1, progress + days / (DAYS + distance * DAYS_PER_BLOCK));
		return !before && isReady();
	}

	public double distanceTo(double px, double pz) {
		return Math.hypot(px - x, pz - z);
	}

	/** @return whether enemies have been its masters for long enough */
	public boolean hold(boolean enemies, double seconds, double enough) {
		held = enemies ? held + seconds : Math.max(0, held - seconds);
		return held >= enough;
	}

	/** Taken in a war by the people of a town. */
	public void fall(int town, int war) {
		if (this.war != war) {
			this.war = war;
			former = this.town;
		}

		pass(town);
	}

	/**
	 * The war is over.
	 *
	 * @param white whether all goes back to what it was
	 * @return whether it goes back to the town it was taken from
	 */
	public boolean settle(int war, boolean white) {
		if (this.war != war) {
			return false;
		}

		boolean back = white && former != town;
		this.war = 0;

		if (back) {
			pass(former);
		}

		return back;
	}

	private void pass(int town) {
		this.town = town;
		held = 0;
		bannersOutdated = true;
	}

	/** What it sends home in a day. */
	public double yield() {
		return riches == null || !isReady() || unpaid ? 0 : riches.yield();
	}
}
