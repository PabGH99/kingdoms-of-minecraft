package net.kingdomsmod.client.gui;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.land.Ground;
import net.kingdomsmod.land.Land;
import net.kingdomsmod.net.MapView;
import net.kingdomsmod.net.Payloads;
import net.kingdomsmod.work.Cartographer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * The drawn part of the map: ground in faded ink, and over it the colours and borders of the realms. A
 * picture somewhat larger than the window is painted on another thread and moved around until the window
 * leaves it.
 */
final class MapCanvas {
	private static final int SIZE = 640;
	private static final Identifier TEXTURE = Kingdoms.id("map");
	private static final int INK = 0x5A4128;
	/** Milliseconds before a missing sheet is asked for again. */
	private static final long PATIENCE = 8000;

	/** Ground the server has told about. Kept while the map is closed. */
	private static final Map<Long, byte[]> SHEETS = new ConcurrentHashMap<>();
	private static final Map<Long, Long> ASKED = new HashMap<>();

	/** Signs strewn over the ground: what the mapmaker uses instead of a legend. */
	private static final Map<Ground, String[]> SIGNS = Map.ofEntries(
			Map.entry(Ground.MOUNTAIN, new String[] {"...#...", "..#.#..", ".#..##.", "#...###"}),
			Map.entry(Ground.FOREST, new String[] {"..#....", ".###.#.", "..#.###", "..#..#."}),
			Map.entry(Ground.TAIGA, new String[] {"..#....", ".###...", "#####..", "..#...."}),
			Map.entry(Ground.JUNGLE, new String[] {"##.##..", "..#....", "..#.##.", "..#..#."}),
			Map.entry(Ground.SAVANNA, new String[] {".....##", "......#", "#.#....", ".#....."}),
			Map.entry(Ground.DESERT, new String[] {".......", "..##...", ".#..#.#", "......."}),
			Map.entry(Ground.BADLANDS, new String[] {".####..", "#....#.", "#....##", "......."}),
			Map.entry(Ground.SWAMP, new String[] {"#.#.#..", ".###...", ".......", "...###."}),
			Map.entry(Ground.SNOW, new String[] {".......", "...#...", "..#.#..", "......."}),
			Map.entry(Ground.SEA, new String[] {".......", ".##..#.", "#..##..", "......."}));
	private static final int SIGN_WIDTH = 15;
	private static final int SIGN_HEIGHT = 10;

	/** A finished picture: its corner in blocks, and the blocks of one of its dots. */
	private record Picture(double x, double z, double scale, int[] dots) {
	}

	/** What a picture is made from. */
	private record Colors(Land land, Map<Integer, Integer> realms, Map<Integer, Integer> holders) {
	}

	private final DynamicTexture texture = new DynamicTexture(() -> "kingdoms map", SIZE, SIZE, false);
	private Colors colors;
	private @Nullable Picture shown;
	private @Nullable CompletableFuture<Picture> painting;
	private boolean outdated = true;
	/** Sheets have come in since the last picture. */
	private static volatile int news;
	private int seen = -1;

	MapCanvas(MapView view) {
		Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
		update(view);
	}

	void close() {
		Minecraft.getInstance().getTextureManager().release(TEXTURE);
	}

	static void forget() {
		SHEETS.clear();
		ASKED.clear();
	}

	/** Asks for everything again: the player may have seen more of the world since. */
	static void refresh() {
		ASKED.clear();
	}

	static void receive(Payloads.MapSheet sheet) {
		if (sheet.ground().length == Cartographer.SIDE * Cartographer.SIDE) {
			SHEETS.put(key(sheet.x(), sheet.z()), sheet.ground());
			news++;
		}
	}

	private static long key(int x, int z) {
		return (long) x << 32 | z & 0xFFFFFFFFL;
	}

	void update(MapView view) {
		Map<Integer, Integer> realms = new HashMap<>();
		Map<Integer, Integer> holders = new HashMap<>();
		view.realms().forEach(realm -> realms.put(realm.id(), realm.color()));
		view.towns().stream().filter(town -> town.holder() != town.realm()).forEach(town -> holders.put(town.id(), town.holder()));
		Land land = view.land();

		if (colors == null || !colors.land.holdings().equals(land.holdings()) || !colors.realms.equals(realms) || !colors.holders.equals(holders)) {
			colors = new Colors(land, realms, holders);
			outdated = true;
		}
	}

	Land land() {
		return colors.land;
	}

	static Ground ground(double x, double z) {
		int squareX = Math.floorDiv((int) Math.floor(x), Cartographer.SQUARE);
		int squareZ = Math.floorDiv((int) Math.floor(z), Cartographer.SQUARE);
		byte[] sheet = SHEETS.get(key(Math.floorDiv(squareX, Cartographer.SIDE), Math.floorDiv(squareZ, Cartographer.SIDE)));
		return sheet == null ? Ground.UNKNOWN : Ground.byIndex(sheet[Math.floorMod(squareX, Cartographer.SIDE) + Math.floorMod(squareZ, Cartographer.SIDE) * Cartographer.SIDE]);
	}

	// --- painting -------------------------------------------------------------------------------

	private static int mix(int under, int over, double part) {
		int red = (int) ((under >> 16 & 0xFF) * (1 - part) + (over >> 16 & 0xFF) * part);
		int green = (int) ((under >> 8 & 0xFF) * (1 - part) + (over >> 8 & 0xFF) * part);
		int blue = (int) ((under & 0xFF) * (1 - part) + (over & 0xFF) * part);
		return red << 16 | green << 8 | blue;
	}

	private static int hash(int x, int z) {
		int value = x * 0x1F1F1F1F ^ z * 0x5F356495;
		value = (value ^ value >>> 15) * 0x2C1B3C6D;
		return (value ^ value >>> 13) & 0x7FFFFFFF;
	}

	private static Ground wavy(double x, double z) {
		// Squares of ground have no business on a map drawn by hand.
		return ground(x + Math.sin(z / 37) * 11 + Math.sin(z / 13 + x / 41) * 6, z + Math.sin(x / 33 + 2) * 11 + Math.sin(x / 11 + z / 47) * 6);
	}

	private static Picture paint(Colors colors, double left, double top, double scale) {
		Ground[] ground = new Ground[SIZE * SIZE];
		Land.Claim[] claims = new Land.Claim[SIZE * SIZE];
		int[] dots = new int[SIZE * SIZE];
		// Counted from the middle of the world, so that nothing shifts from one picture to the next.
		int firstX = (int) Math.round(left / scale);
		int firstZ = (int) Math.round(top / scale);

		for (int z = 0; z < SIZE; z++) {
			for (int x = 0; x < SIZE; x++) {
				double blockX = (firstX + x + 0.5) * scale;
				double blockZ = (firstZ + z + 0.5) * scale;
				ground[x + z * SIZE] = wavy(blockX, blockZ);
				claims[x + z * SIZE] = colors.land.at(blockX, blockZ);
			}
		}

		for (int z = 0; z < SIZE; z++) {
			for (int x = 0; x < SIZE; x++) {
				int i = x + z * SIZE;
				Ground here = ground[i];
				int color = here.color();
				int grain = hash(firstX + x, firstZ + z) % 9 - 4;
				boolean shore = false;

				for (int next : new int[] {x > 0 ? i - 1 : i, x < SIZE - 1 ? i + 1 : i, z > 0 ? i - SIZE : i, z < SIZE - 1 ? i + SIZE : i}) {
					shore |= here.isWater() != ground[next].isWater() && here != Ground.UNKNOWN && ground[next] != Ground.UNKNOWN;
				}

				color = mix(color, 0xFFF4D8, 0.12 + grain * 0.01);

				if (shore) {
					color = mix(color, INK, here.isWater() ? 0.35 : 0.75);
				} else if (isSign(here, firstX + x, firstZ + z, scale)) {
					color = mix(color, INK, here.isWater() ? 0.22 : 0.5);
				}

				dots[i] = 0xFF000000 | (here == Ground.UNKNOWN ? color : dye(colors, claims, color, here, i, x, z, firstX + x, firstZ + z));
			}
		}

		return new Picture(firstX * scale, firstZ * scale, scale, dots);
	}

	private static boolean isSign(Ground ground, int x, int z, double scale) {
		String[] sign = SIGNS.get(ground);

		if (sign == null) {
			return false;
		}

		int cellZ = Math.floorDiv(z, SIGN_HEIGHT);
		int shifted = x + (cellZ & 1) * SIGN_WIDTH / 2;
		int cellX = Math.floorDiv(shifted, SIGN_WIDTH);
		int roll = hash(cellX, cellZ);
		int density = ground == Ground.MOUNTAIN || ground == Ground.JUNGLE ? 75 : ground == Ground.SEA || ground == Ground.DESERT || ground == Ground.SNOW ? 28 : 50;

		if (roll % 100 >= density) {
			return false;
		}

		int dx = Math.floorMod(shifted, SIGN_WIDTH) - (roll >> 8) % (SIGN_WIDTH - 7);
		int dz = Math.floorMod(z, SIGN_HEIGHT) - (roll >> 16) % (SIGN_HEIGHT - 4);
		return dz >= 0 && dz < sign.length && dx >= 0 && dx < sign[dz].length() && sign[dz].charAt(dx) == '#';
	}

	/** The colours of whoever rules a place. */
	private static int dye(Colors colors, Land.Claim[] claims, int color, Ground ground, int i, int x, int z, int worldX, int worldZ) {
		Land.Claim claim = claims[i];

		if (claim == null) {
			return color;
		}

		int realm = colors.realms.getOrDefault(claim.realm(), 0x808080);
		int dye = realm;
		double strength = ground.isWater() ? 0.16 : 0.34;

		if (claim.contested() && Math.floorMod(worldX + worldZ, 8) < 4) {
			dye = colors.realms.getOrDefault(claim.rival(), realm);
		} else if (colors.holders.containsKey(claim.town()) && Math.floorMod(worldX - worldZ, 6) < 2) {
			dye = colors.realms.getOrDefault(colors.holders.get(claim.town()), realm);
			strength += 0.3;
		}

		boolean border = false;
		boolean province = false;

		for (int step = 1; step <= 2; step++) {
			for (int next : new int[] {x >= step ? i - step : i, x < SIZE - step ? i + step : i, z >= step ? i - SIZE * step : i, z < SIZE - step ? i + SIZE * step : i}) {
				Land.Claim other = claims[next];
				border |= other == null || other.realm() != claim.realm();
				province |= step == 1 && other != null && other.town() != claim.town();
			}
		}

		if (border) {
			return mix(color, mix(realm, 0, 0.35), ground.isWater() ? 0.5 : 0.9);
		}

		return province && Math.floorMod(worldX + worldZ, 4) < 2 ? mix(color, mix(realm, 0, 0.45), 0.7) : mix(color, dye, strength);
	}

	// --- showing --------------------------------------------------------------------------------

	private static void ask(double left, double top, double right, double bottom) {
		long now = Util.getMillis();

		for (int x = Math.floorDiv((int) left, Cartographer.SHEET); x <= Math.floorDiv((int) right, Cartographer.SHEET); x++) {
			for (int z = Math.floorDiv((int) top, Cartographer.SHEET); z <= Math.floorDiv((int) bottom, Cartographer.SHEET); z++) {
				Long before = ASKED.get(key(x, z));

				if (before == null || !SHEETS.containsKey(key(x, z)) && now - before > PATIENCE) {
					ASKED.put(key(x, z), now);
					ClientPlayNetworking.send(new Payloads.RequestSheet(x, z));
				}
			}
		}
	}

	/** @param scale blocks for each dot of the window, whose middle is at a place in the world */
	void draw(GuiGraphicsExtractor g, int x, int y, int width, int height, double centerX, double centerZ, double scale) {
		double left = centerX - width * scale / 2;
		double top = centerZ - height * scale / 2;
		ask(left - 64, top - 64, left + width * scale + 64, top + height * scale + 64);

		if (painting != null && painting.isDone()) {
			shown = painting.join();
			painting = null;
			NativeImage image = texture.getPixels();

			for (int i = 0; i < shown.dots.length; i++) {
				image.setPixel(i % SIZE, i / SIZE, shown.dots[i]);
			}

			texture.upload();
		}

		boolean outside = shown == null || shown.scale != scale || left < shown.x || top < shown.z || left + width * scale > shown.x + SIZE * scale || top + height * scale > shown.z + SIZE * scale;

		if (painting == null && (outside || outdated || seen != news)) {
			seen = news;
			outdated = false;
			Colors now = colors;
			double pictureX = centerX - SIZE * scale / 2;
			double pictureZ = centerZ - SIZE * scale / 2;
			painting = CompletableFuture.supplyAsync(() -> paint(now, pictureX, pictureZ, scale), Util.backgroundExecutor());
		}

		g.fill(x, y, x + width, y + height, 0xFF000000 | Ground.UNKNOWN.color());

		if (shown != null) {
			int x0 = (int) Math.round(x + (shown.x - left) / scale);
			int y0 = (int) Math.round(y + (shown.z - top) / scale);
			int side = (int) Math.round(SIZE * shown.scale / scale);
			g.blit(TEXTURE, x0, y0, x0 + side, y0 + side, 0, 1, 0, 1);
		}
	}
}
