package net.kingdomsmod.army;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

/**
 * A band of mercenaries looking for work near a settlement.
 *
 * @param season number of the period the band is around; nobody can hire it twice
 * @param pay    coins a day for each of them
 * @param days   length of the contract
 */
public record Offer(int season, String name, String unit, int people, double pay, int days) {
	/** Days a band waits for an answer before it moves on. */
	private static final int SEASON = 4;
	/** Days of pay wanted in advance. */
	private static final double ADVANCE = 2;

	private static final String[] NAMES = {"Corvi Neri", "Asce Grigie", "Lupi di Cenere", "Balestre Rosse", "Figli della Brughiera", "Mani Mozze", "Teschi di Ferro", "Senza Bandiera",
			"Cani della Notte", "Occhi Gialli", "Spine Nere", "Ultimi di Karg"};

	public double advance() {
		return Math.ceil(people * pay * ADVANCE);
	}

	public double daily() {
		return people * pay;
	}

	/** Who is around a settlement on a given day. The same question always gets the same answer. */
	public static Optional<Offer> on(long seed, int settlement, int day, int level, double ordinaryWage, Map<String, Unit> units) {
		List<Map.Entry<String, Unit>> trades = units.entrySet().stream().filter(entry -> entry.getValue().hired() && entry.getValue().minLevel() <= level).toList();

		if (trades.isEmpty()) {
			return Optional.empty();
		}

		// Not every town hears from them on the same morning.
		int season = Math.floorDiv(day + settlement, SEASON);
		Random random = new Random(seed * 31 + settlement * 7919L + season * 104729L);
		random.nextInt();

		// Small places are sometimes too far out of the way.
		if (random.nextInt(10) < 3 - level) {
			return Optional.empty();
		}

		Map.Entry<String, Unit> trade = trades.get(random.nextInt(trades.size()));
		int people = 3 + random.nextInt(3) + level;
		double pay = Math.round(trade.getValue().wage() * ordinaryWage * (0.85 + random.nextDouble() * 0.4) * 10) / 10.0;
		return Optional.of(new Offer(season, NAMES[random.nextInt(NAMES.length)], trade.getKey(), people, Math.max(0.1, pay), 6 + random.nextInt(7)));
	}
}
