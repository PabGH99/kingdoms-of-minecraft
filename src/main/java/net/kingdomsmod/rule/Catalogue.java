package net.kingdomsmod.rule;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.ToIntFunction;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;

/**
 * Things the world has names for and datapacks say what they are, such as cultures. There is one object
 * for each name, so they can be compared like the values of an enum, and a name nobody knows any more
 * (its datapack is gone) still stands for something.
 *
 * @param <T> what the things are
 * @param <D> what is written about them
 */
public final class Catalogue<T, D> {
	/** The mod's own names go without a namespace: that is how worlds have always remembered them. */
	private static final String OWN = "kingdoms:";

	/** One thing with everything known about it. Replaced as a whole when a world is opened. */
	private record Shelf<T, D>(List<T> order, Map<String, D> data) {
	}

	private final Map<String, T> things = new ConcurrentHashMap<>();
	private final Function<String, T> maker;
	private final Function<T, String> name;
	private final Map<String, D> own = new LinkedHashMap<>();
	private final ToIntFunction<D> sort;
	private volatile Shelf<T, D> shelf;

	/** @param names of those that come with the mod. Their files are read right away, the first stands in for whatever is missing. */
	public Catalogue(String folder, Codec<D> codec, List<String> names, Function<String, T> maker, Function<T, String> name, ToIntFunction<D> sort) {
		this.maker = maker;
		this.name = name;
		this.sort = sort;

		for (String each : names) {
			String path = "/data/kingdoms/kingdoms/" + folder + "/" + each + ".json";

			try (InputStream file = Catalogue.class.getResourceAsStream(path)) {
				if (file == null) {
					throw new IllegalStateException("Missing from the mod: " + path);
				}

				own.put(each, codec.parse(JsonOps.INSTANCE, JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8))).getOrThrow(problem -> new IllegalStateException(path + ": " + problem)));
			} catch (IOException problem) {
				throw new UncheckedIOException(problem);
			}
		}

		this.shelf = arrange(own);
	}

	private Shelf<T, D> arrange(Map<String, D> data) {
		List<String> names = new ArrayList<>(data.keySet());
		names.sort(Comparator.<String>comparingInt(each -> sort.applyAsInt(data.get(each))).thenComparing(Comparator.naturalOrder()));
		return new Shelf<>(names.stream().map(this::get).toList(), Map.copyOf(data));
	}

	private static String plain(String id) {
		return id.startsWith(OWN) ? id.substring(OWN.length()) : id;
	}

	/** The thing of that name, whether or not anybody knows what it is. */
	public T get(String id) {
		return things.computeIfAbsent(plain(id), maker);
	}

	/** Takes over what the datapacks of a world say. */
	public void load(Map<String, D> found) {
		Map<String, D> data = new HashMap<>();
		found.forEach((id, each) -> data.put(plain(id), each));
		// A world without the mod's own files would have nothing to fall back on.
		own.forEach(data::putIfAbsent);
		shelf = arrange(data);
	}

	/** All that are known, in their order. */
	public List<T> all() {
		return shelf.order;
	}

	public boolean isKnown(T thing) {
		return shelf.data.containsKey(name.apply(thing));
	}

	public D data(T thing) {
		D data = shelf.data.get(name.apply(thing));
		return data != null ? data : own.values().iterator().next();
	}

	/** {@code culture.kingdoms.royal}, or {@code culture.example.volcanic}. */
	public static String translationKey(String kind, String id) {
		return kind + "." + (id.indexOf(':') < 0 ? "kingdoms." + id : id.replace(':', '.').replace('/', '.'));
	}
}
