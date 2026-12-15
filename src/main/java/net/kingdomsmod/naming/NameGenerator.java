package net.kingdomsmod.naming;

import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

import net.kingdomsmod.rule.Culture;
import net.kingdomsmod.rule.CultureType;

/** Procedural names for settlements, rulers and dynasties, flavoured by culture. */
public final class NameGenerator {
	/** Illagers on hire go by what others call them. */
	private static final List<String> MERCENARIES = List.of("Grusk", "Morda", "Karg", "Vesk", "Orlok", "Drusa", "Skarn", "Ulga", "Brannok", "Tavra", "Zorik", "Ghelda", "Rusk", "Maug", "Irkan", "Sdenta");

	private NameGenerator() {
	}

	/** Returns a settlement name that is not in {@code taken}, adding an ordinal as a last resort. */
	public static String settlement(Culture culture, RandomGenerator random, Set<String> taken) {
		CultureType.Names style = culture.type().names();
		String name = "";

		for (int attempt = 0; attempt < 40; attempt++) {
			name = compose(style, random);

			if (!taken.contains(name)) {
				return name;
			}
		}

		for (int ordinal = 2; ; ordinal++) {
			String numbered = name + " " + roman(ordinal);

			if (!taken.contains(numbered)) {
				return numbered;
			}
		}
	}

	public static String person(Culture culture, RandomGenerator random) {
		return pick(culture.type().names().people(), random);
	}

	public static String mercenary(RandomGenerator random) {
		return pick(MERCENARIES, random);
	}

	public static String dynasty(Culture culture, RandomGenerator random) {
		return pick(culture.type().names().dynasties(), random);
	}

	private static String compose(CultureType.Names style, RandomGenerator random) {
		StringBuilder name = new StringBuilder(pick(style.start(), random));

		if (random.nextInt(3) > 0) {
			name.append(pick(style.middle(), random));
		}

		String end = pick(style.end(), random);

		// Avoid triple letters such as "Grannna" where the syllables meet.
		if (name.charAt(name.length() - 1) == end.charAt(0) && name.length() > 2) {
			name.setLength(name.length() - 1);
		}

		return name.append(end).toString();
	}

	private static String pick(List<String> values, RandomGenerator random) {
		return values.get(random.nextInt(values.size()));
	}

	/** Regnal numerals, also used for "Federico II". */
	public static String roman(int number) {
		int[] values = {100, 90, 50, 40, 10, 9, 5, 4, 1};
		String[] numerals = {"C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
		StringBuilder result = new StringBuilder();

		for (int i = 0; i < values.length; i++) {
			while (number >= values[i]) {
				result.append(numerals[i]);
				number -= values[i];
			}
		}

		return result.toString();
	}
}
