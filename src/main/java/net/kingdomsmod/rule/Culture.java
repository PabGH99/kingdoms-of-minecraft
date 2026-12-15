package net.kingdomsmod.rule;

import java.util.List;
import java.util.Map;

/**
 * Cultural identity of a settlement or realm (GDD ch. 4). Culture is deliberately independent from
 * {@link Personality}: a nordic realm can be peaceful and a royal one can be warmongering.
 *
 * <p>There is one object for each culture, to be compared with {@code ==}. What it is like comes from
 * datapacks, see {@link CultureType}. Villages name their culture in their structure file.
 */
public final class Culture {
	private static final Catalogue<Culture, CultureType> ALL = new Catalogue<>("culture", CultureType.CODEC,
			List.of("royal", "nordic", "desert", "tropical", "tribal", "swamp", "mining", "sylvan", "maritime"), Culture::new, Culture::id, CultureType::sort);

	public static final Culture ROYAL = byId("royal");
	public static final Culture NORDIC = byId("nordic");
	public static final Culture DESERT = byId("desert");
	public static final Culture TRIBAL = byId("tribal");
	public static final Culture MINING = byId("mining");
	public static final Culture MARITIME = byId("maritime");

	private final String id;

	private Culture(String id) {
		this.id = id;
	}

	/** Just the name for those of the mod, with the namespace in front for any other. */
	public String id() {
		return id;
	}

	public CultureType type() {
		return ALL.data(this);
	}

	/** Whether any datapack says what it is. If not, it makes do with the royal ways. */
	public boolean isKnown() {
		return ALL.isKnown(this);
	}

	public String translationKey() {
		return Catalogue.translationKey("culture", id);
	}

	/** Place in {@link #values()}, which is the same on both sides. */
	public int ordinal() {
		return ALL.all().indexOf(this);
	}

	public static Culture byId(String id) {
		return id.isEmpty() ? ROYAL : ALL.get(id);
	}

	/** Those that are known in the world that is open, in the order of lists. */
	public static List<Culture> values() {
		return ALL.all();
	}

	/** Called when a world is opened or joined. */
	public static void load(Map<String, CultureType> types) {
		ALL.load(types);
	}

	@Override
	public String toString() {
		return id;
	}
}
