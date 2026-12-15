package net.kingdomsmod.labour;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Decides how many people each trade should have: the ruler's wishes first, common sense for the rest. */
public final class Staffing {
	/** Even in a famine somebody has to keep the rest of the place going. */
	private static final double FAMINE_SHARE = 0.85;
	/** Pull of a food trade once everybody is fed: more food is welcome, but not instead of everything else. */
	private static final double PLENTY = 0.3;

	/**
	 * @param weight  pull of the trade on people nobody gave orders to
	 * @param wanted  number asked for by the ruler, or -1 to leave it to the people
	 * @param places  how many can work usefully
	 * @param food    food one worker brings in a day
	 */
	public record Post(String trade, double weight, int wanted, Priority priority, int places, double food) {
		boolean free() {
			return wanted < 0;
		}
	}

	private Staffing() {
	}

	public static Map<String, Integer> targets(List<Post> posts, int workers, double foodNeeded, boolean famine) {
		Map<String, Integer> result = new LinkedHashMap<>();
		posts.forEach(post -> result.put(post.trade, 0));
		int left = workers;
		double food = 0;

		if (famine) {
			// Wishes are goals, not limits: hunger comes before them (GDD 6.1).
			List<Post> fields = posts.stream().filter(post -> post.food > 0).toList();
			int limit = workers - (int) Math.ceil(workers * FAMINE_SHARE);

			while (left > limit && food < foodNeeded) {
				Post post = next(fields, result, false);

				if (post == null) {
					break;
				}

				result.merge(post.trade, 1, Integer::sum);
				food += post.food;
				left--;
			}
		}

		List<Post> ordered = new ArrayList<>(posts.stream().filter(post -> !post.free()).toList());
		ordered.sort(Comparator.comparing(Post::priority).reversed());

		for (Post post : ordered) {
			int more = Math.clamp(post.wanted - result.get(post.trade), 0, left);
			result.merge(post.trade, more, Integer::sum);
			left -= more;
		}

		food = posts.stream().mapToDouble(post -> post.food * Math.min(result.get(post.trade), post.places)).sum();
		List<Post> fields = posts.stream().filter(post -> post.free() && post.food > 0).toList();

		while (left > 0 && food < foodNeeded) {
			Post post = next(fields, result, true);

			if (post == null) {
				break;
			}

			result.merge(post.trade, 1, Integer::sum);
			food += post.food;
			left--;
		}

		// Food trades only compete for the rest when the ruler pushes them.
		List<Post> others = posts.stream().filter(post -> post.free() && (post.food <= 0 || post.priority.compareTo(Priority.HIGH) >= 0)).toList();

		others = others.stream().map(post -> post.food > 0 ? new Post(post.trade, post.weight * PLENTY, post.wanted, post.priority, post.places, post.food) : post).toList();

		while (left > 0) {
			Post post = next(others, result, true);

			if (post == null) {
				break;
			}

			result.merge(post.trade, 1, Integer::sum);
			left--;
		}

		return result;
	}

	/** The trade with the strongest claim on one more worker, or null if none has room. */
	private static Post next(List<Post> posts, Map<String, Integer> result, boolean byWeight) {
		Post best = null;
		double bestClaim = 0;

		for (Post post : posts) {
			int have = result.get(post.trade);
			double claim = (byWeight ? post.weight : post.food * (1 + post.weight)) / (have + 1);

			if (have < post.places && claim > bestClaim) {
				best = post;
				bestClaim = claim;
			}
		}

		return best;
	}
}
