package net.kingdomsmod.court;

import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.rule.Catalogue;
import net.kingdomsmod.rule.Culture;

/**
 * What people believe in (GDD ch. 18). Who prays like us is a little less of a stranger. Comes from datapacks like
 * cultures do: {@code data/<namespace>/kingdoms/faith/<name>.json}.
 */
public final class Faith {
	/**
	 * @param sort  place in lists, lowest first
	 * @param color of its emblem, written as {@code #E0A526}
	 */
	public record Type(int sort, int color) {
		private static final Codec<Integer> COLOR = Codec.STRING.comapFlatMap(text -> {
			try {
				return DataResult.success(Integer.decode(text));
			} catch (NumberFormatException problem) {
				return DataResult.error(() -> "Not a colour: " + text);
			}
		}, color -> String.format("#%06X", color));

		public static final Codec<Type> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.optionalFieldOf("sort", 1000).forGetter(Type::sort),
				COLOR.fieldOf("color").forGetter(Type::color)
		).apply(i, Type::new));
	}

	private static final Catalogue<Faith, Type> ALL = new Catalogue<>("faith", Type.CODEC, List.of("sun", "moon", "root", "tide", "ember"), Faith::new, Faith::id, Type::sort);

	public static final Faith SUN = byId("sun");
	public static final Faith MOON = byId("moon");
	public static final Faith TIDE = byId("tide");
	public static final Faith EMBER = byId("ember");

	public static final Codec<Faith> CODEC = Codec.STRING.xmap(Faith::byId, Faith::id);

	private final String id;

	private Faith(String id) {
		this.id = id;
	}

	public int color() {
		return ALL.data(this).color;
	}

	public String id() {
		return id;
	}

	public static Faith byId(String id) {
		return id.isEmpty() ? SUN : ALL.get(id);
	}

	public static List<Faith> values() {
		return ALL.all();
	}

	/** Place in {@link #values()}, which is the same on both sides. */
	public int ordinal() {
		return ALL.all().indexOf(this);
	}

	/** Called when a world is opened or joined. */
	public static void load(Map<String, Type> types) {
		ALL.load(types);
	}

	public String translationKey() {
		return Catalogue.translationKey("faith", id);
	}

	/** What the land suggests, most of the time. @param roll from 0 to 1 */
	public static Faith of(Culture culture, double roll) {
		return roll < 0.3 ? values().get((int) (roll / 0.3 * values().size())) : byId(culture.type().faith());
	}

	@Override
	public String toString() {
		return id;
	}
}
