package net.kingdomsmod.court;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.ToDoubleFunction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jspecify.annotations.Nullable;

/** The people around one throne. */
public final class Court {
	/** Levels of caution against spies and plots. */
	public static final int MOST_WATCH = 3;

	static final Codec<Court> CODEC = RecordCodecBuilder.create(i -> i.group(
			Kin.CODEC.listOf().optionalFieldOf("family", List.of()).forGetter(court -> List.copyOf(court.family)),
			Codec.INT.optionalFieldOf("heir", 0).forGetter(court -> court.heir),
			Noble.CODEC.listOf().optionalFieldOf("nobles", List.of()).forGetter(court -> List.copyOf(court.nobles)),
			Plot.CODEC.optionalFieldOf("plot").forGetter(court -> Optional.ofNullable(court.plot)),
			Codec.INT.optionalFieldOf("watch", 0).forGetter(court -> court.watch),
			Faith.CODEC.optionalFieldOf("faith", Faith.SUN).forGetter(court -> court.faith),
			Codec.BOOL.optionalFieldOf("tolerant", true).forGetter(court -> court.tolerant)
	).apply(i, Court::new));

	private final List<Kin> family;
	private int heir;
	private final List<Noble> nobles;
	public @Nullable Plot plot;
	private int watch;
	/** What the ruler believes in. */
	public Faith faith;
	/** Whether everybody may pray as they like. */
	public boolean tolerant;

	public Court(Faith faith) {
		this(List.of(), 0, List.of(), Optional.empty(), 0, faith, true);
	}

	private Court(List<Kin> family, int heir, List<Noble> nobles, Optional<Plot> plot, int watch, Faith faith, boolean tolerant) {
		this.family = new ArrayList<>(family);
		this.heir = heir;
		this.nobles = new ArrayList<>(nobles);
		this.plot = plot.orElse(null);
		this.watch = watch;
		this.faith = faith;
		this.tolerant = tolerant;
	}

	// --- family ---------------------------------------------------------------------------------

	public List<Kin> family() {
		return family;
	}

	public @Nullable Kin kin(int id) {
		return family.stream().filter(kin -> kin.id == id).findFirst().orElse(null);
	}

	/** The one named by the ruler, or 0 if custom decides. */
	public int heir() {
		return heir;
	}

	/** Names an heir, of the family or a noble, or leaves it to custom again. */
	public void name(int person) {
		heir = kin(person) == null && noble(person) == null ? 0 : person;
	}

	/** Somebody ascends the throne as the heir: the children of the late ruler are no longer those of the ruler. */
	public void ascend(int person) {
		family.removeIf(kin -> kin.id == person);
		nobles.removeIf(noble -> noble.id == person);
		heir = 0;
		plot = null;
		family.forEach(Kin::moveAside);
	}

	/** Another house rules from now on. */
	public void scatter() {
		family.clear();
		heir = 0;
	}

	public void lose(Kin kin) {
		family.remove(kin);
		heir = heir == kin.id ? 0 : heir;
	}

	// --- nobles ---------------------------------------------------------------------------------

	public List<Noble> nobles() {
		return nobles;
	}

	public @Nullable Noble noble(int id) {
		return nobles.stream().filter(noble -> noble.id == id).findFirst().orElse(null);
	}

	/** A noble is gone, and with him whatever he was up to. */
	public void dismiss(Noble noble) {
		nobles.remove(noble);
		heir = heir == noble.id ? 0 : heir;

		if (plot != null && !plot.soldiers() && plot.leader() == noble.id) {
			plot = null;
		}
	}

	// --- watch ----------------------------------------------------------------------------------

	public int watch() {
		return watch;
	}

	public void setWatch(int level) {
		watch = Math.clamp(level, 0, MOST_WATCH);
	}

	/** Coins a day for people who keep their ears open. */
	public static double price(int watch) {
		return watch * 2.0;
	}

	/** @return those who have grown up today */
	List<Kin> passDay(ToDoubleFunction<Noble> target) {
		nobles.forEach(noble -> noble.passDay(target.applyAsDouble(noble)));
		return family.stream().filter(Kin::passDay).toList();
	}
}
