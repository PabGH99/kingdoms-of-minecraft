package net.kingdomsmod.court;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.IntPredicate;

/** Who comes next when a throne is empty (GDD 5.3). */
public final class Succession {
	/** A rival with at least this part of the winner's backing does not simply go home. */
	private static final double CLOSE = 0.7;

	/** @param kin whether of the ruling house, otherwise a noble */
	public record Claimant(boolean kin, int id, String name, double backing) {
	}

	/** @param rival somebody who will not accept it, if the quarrel was close */
	public record Outcome(Claimant winner, Optional<Claimant> rival) {
	}

	private Succession() {
	}

	private static Claimant of(Kin kin) {
		return new Claimant(true, kin.id, kin.fullName(), kin.tie() == Kin.Tie.CHILD ? 3 : 2);
	}

	/** Those who stood by the old ruler are trusted by more people than those who did not. */
	private static Claimant of(Noble noble) {
		return new Claimant(false, noble.id, noble.fullName(), noble.title().weight() * (0.6 + noble.loyalty() / 150));
	}

	/**
	 * The heir everybody expects: the one the ruler has named, or his eldest child who has grown up.
	 *
	 * @param absent whether somebody is in a place from which nobody can rule
	 */
	public static Optional<Claimant> heir(Court court, IntPredicate absent) {
		if (court.heir() != 0 && !absent.test(court.heir())) {
			Kin kin = court.kin(court.heir());
			Noble noble = court.noble(court.heir());

			if (kin != null && kin.isAdult()) {
				return Optional.of(of(kin));
			}

			if (noble != null) {
				return Optional.of(of(noble));
			}
		}

		return court.family().stream().filter(kin -> kin.isAdult() && kin.tie() == Kin.Tie.CHILD && !absent.test(kin.id)).max(Comparator.comparingInt(Kin::age)).map(Succession::of);
	}

	/** Everybody who has something to say for himself when there is no heir. */
	public static List<Claimant> claimants(Court court, IntPredicate absent) {
		List<Claimant> claimants = new ArrayList<>();
		court.family().stream().filter(kin -> kin.isAdult() && !absent.test(kin.id)).map(Succession::of).forEach(claimants::add);
		court.nobles().stream().filter(noble -> !absent.test(noble.id)).map(Succession::of).forEach(claimants::add);
		claimants.sort(Comparator.comparingDouble(Claimant::backing).reversed());
		return claimants;
	}

	/** Settles a crisis. @param roll from 0 to 1 for every claimant, in the order they come in: nobody knows beforehand whom the crowd will cheer */
	public static Optional<Outcome> decide(List<Claimant> claimants, double[] roll) {
		List<Claimant> result = new ArrayList<>();

		for (int i = 0; i < claimants.size(); i++) {
			Claimant each = claimants.get(i);
			result.add(new Claimant(each.kin, each.id, each.name, each.backing * (0.7 + roll[i] * 0.6)));
		}

		result.sort(Comparator.comparingDouble(Claimant::backing).reversed());
		return result.isEmpty() ? Optional.empty()
				: Optional.of(new Outcome(result.getFirst(), result.size() > 1 && result.get(1).backing >= result.getFirst().backing * CLOSE ? Optional.of(result.get(1)) : Optional.empty()));
	}
}
