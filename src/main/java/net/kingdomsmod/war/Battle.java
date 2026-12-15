package net.kingdomsmod.war;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Fights nobody is there to see, as arithmetic. Where a player is close enough the soldiers themselves
 * settle it, blow by blow.
 */
public final class Battle {
	/** Part of the blows that land, and the time between them, in one number. */
	private static final double TEMPO = 0.06;

	/** @param range blows that can be dealt over a wall */
	public record Fighter(int id, double health, double damage, boolean range) {
		public double power() {
			return Math.sqrt(health * damage);
		}
	}

	private Battle() {
	}

	/** Worth of a group; an ordinary swordsman counts for about one. */
	public static double power(List<Fighter> fighters) {
		return fighters.stream().mapToDouble(Fighter::power).sum() / 7.2;
	}

	/**
	 * Who falls on one side in the next few seconds.
	 *
	 * @param cover   how much harder walls make it to hurt them, 0.5 for half as hard again
	 * @param archers whether only those who can shoot reach them
	 */
	public static List<Fighter> fallen(List<Fighter> victims, List<Fighter> enemies, double seconds, double cover, boolean archers, RandomGenerator random) {
		double blows = enemies.stream().filter(enemy -> !archers || enemy.range).mapToDouble(Fighter::damage).sum();
		double health = victims.stream().mapToDouble(Fighter::health).sum();

		if (blows <= 0 || health <= 0) {
			return List.of();
		}

		// Everybody is hit as often as the next man; those who can take more last longer.
		double hit = blows * TEMPO * seconds / (1 + cover) / victims.size();
		List<Fighter> fallen = new ArrayList<>();

		for (Fighter victim : victims) {
			if (random.nextDouble() < hit / victim.health) {
				fallen.add(victim);
			}
		}

		return fallen;
	}

	/** Whether people have had enough: most of their friends are dead and the enemy is clearly stronger. */
	public static boolean isRouted(int left, int before, double own, double enemy) {
		return before >= 3 && left <= before * 0.4 && enemy > own * 1.4;
	}
}
