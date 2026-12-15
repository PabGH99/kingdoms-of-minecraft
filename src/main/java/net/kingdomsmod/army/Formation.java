package net.kingdomsmod.army;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.mojang.serialization.Codec;

/** How a company stands and marches (GDD ch. 11). Whoever fights hand to hand faces the enemy, archers stay behind them. */
public enum Formation {
	/** Rank after rank, riders on the wings. */
	LINE,
	/** Two abreast, for roads and gates. */
	COLUMN,
	/** An arrowhead, riders and guards in front. */
	WEDGE,
	/** A ring around the archers. */
	RING,
	/** Far apart, so that one creeper does not take everybody. */
	LOOSE;

	/** A place in the ranks, in blocks from the banner; {@code forward} is negative behind it. */
	public record Slot(double right, double forward) {
	}

	static final Codec<Formation> CODEC = Codec.STRING.xmap(Formation::byId, Formation::id);
	private static final double GAP = 1.8;
	private static final double RIDER_GAP = 2.6;
	private static final int WIDTH = 6;

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String translationKey() {
		return "formation.kingdoms." + id();
	}

	public static Formation byId(String id) {
		for (Formation formation : values()) {
			if (formation.id().equals(id)) {
				return formation;
			}
		}

		return LINE;
	}

	public static Formation byIndex(int index) {
		return values()[Math.floorMod(index, values().length)];
	}

	/** Assigns everybody a place. The result follows the order of {@code people}. */
	public List<Slot> places(List<Role> people) {
		Slot[] slots = new Slot[people.size()];

		switch (this) {
			case LINE -> line(people, slots);
			case COLUMN -> {
				double gap = people.contains(Role.CAVALRY) ? RIDER_GAP : GAP;
				List<Integer> order = sorted(people, Formation::depth);

				for (int i = 0; i < order.size(); i++) {
					slots[order.get(i)] = new Slot((i % 2 - 0.5) * gap, -(i / 2) * gap);
				}
			}
			case WEDGE -> {
				double gap = people.contains(Role.CAVALRY) ? RIDER_GAP : GAP;
				List<Integer> order = sorted(people, role -> role == Role.CAVALRY ? 0 : role == Role.GUARD ? 1 : role == Role.INFANTRY ? 2 : 3);
				int placed = 0;

				// Full triangle: one, two, three...
				for (int row = 0; placed < order.size(); row++) {
					int wide = Math.min(row + 1, order.size() - placed);

					for (int i = 0; i < wide; i++) {
						slots[order.get(placed++)] = new Slot((i - (wide - 1) / 2.0) * gap, -row * gap);
					}
				}
			}
			case RING -> ring(people, slots);
			case LOOSE -> {
				List<Integer> order = sorted(people, Formation::depth);

				for (int i = 0; i < order.size(); i++) {
					int row = i / 4;
					slots[order.get(i)] = new Slot((i % 4 - 1.5) * 4 + (row % 2) * 2, -row * 3.5);
				}
			}
		}

		return List.of(slots);
	}

	private static int depth(Role role) {
		return role == Role.GUARD ? 0 : role == Role.INFANTRY ? 1 : role == Role.ARCHER ? 2 : 3;
	}

	private static List<Integer> sorted(List<Role> people, java.util.function.ToIntFunction<Role> depth) {
		List<Integer> order = new ArrayList<>();

		for (int i = 0; i < people.size(); i++) {
			order.add(i);
		}

		order.sort(Comparator.comparingInt(i -> depth.applyAsInt(people.get(i))));
		return order;
	}

	private static void line(List<Role> people, Slot[] slots) {
		List<Integer> order = sorted(people, Formation::depth);
		List<Integer> foot = order.stream().filter(i -> people.get(i) != Role.CAVALRY && people.get(i) != Role.ARCHER).toList();
		List<Integer> archers = order.stream().filter(i -> people.get(i) == Role.ARCHER).toList();
		List<Integer> riders = order.stream().filter(i -> people.get(i) == Role.CAVALRY).toList();
		int rows = ranks(foot, slots, 0);
		ranks(archers, slots, rows);
		double wing = (Math.min(WIDTH, Math.max(foot.size(), archers.size())) - 1) / 2.0 * GAP;

		for (int i = 0; i < riders.size(); i++) {
			slots[riders.get(i)] = new Slot((i % 2 == 0 ? 1 : -1) * (wing + RIDER_GAP * (1 + i / 2)), 0);
		}
	}

	/** Returns the first rank still empty. */
	private static int ranks(List<Integer> people, Slot[] slots, int row) {
		for (int i = 0; i < people.size(); i += WIDTH, row++) {
			int wide = Math.min(WIDTH, people.size() - i);

			for (int k = 0; k < wide; k++) {
				slots[people.get(i + k)] = new Slot((k - (wide - 1) / 2.0) * GAP, -row * GAP);
			}
		}

		return row;
	}

	private static void ring(List<Role> people, Slot[] slots) {
		List<Integer> order = sorted(people, Formation::depth);
		List<Integer> outside = order.stream().filter(i -> people.get(i) != Role.ARCHER).toList();
		List<Integer> inside = order.stream().filter(i -> people.get(i) == Role.ARCHER).toList();
		double gap = people.contains(Role.CAVALRY) ? RIDER_GAP : GAP;
		double core = circle(inside, slots, GAP, 0);
		circle(outside, slots, gap, inside.isEmpty() ? 1.5 : core + 2);
	}

	/** Spreads people over a circle just large enough, and returns its radius. */
	private static double circle(List<Integer> people, Slot[] slots, double gap, double least) {
		double radius = people.size() < 2 ? least : Math.max(least, gap / 2 / Math.sin(Math.PI / people.size()));

		for (int i = 0; i < people.size(); i++) {
			double angle = 2 * Math.PI * i / people.size();
			slots[people.get(i)] = new Slot(Math.sin(angle) * radius, Math.cos(angle) * radius);
		}

		return radius;
	}
}
