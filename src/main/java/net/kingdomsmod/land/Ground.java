package net.kingdomsmod.land;

/** Kinds of country a map tells apart. The order is sent to clients: new ones go at the end. */
public enum Ground {
	/** Where nobody has been yet. */
	UNKNOWN(0xDDC79B),
	SEA(0x8FB3B5),
	RIVER(0x9DBDB8),
	BEACH(0xE3D3A0),
	PLAINS(0xC9C283),
	FOREST(0xA3AF6C),
	TAIGA(0x94A67C),
	JUNGLE(0x8FA85A),
	SAVANNA(0xCDB76C),
	DESERT(0xE4CF92),
	BADLANDS(0xCF9463),
	SWAMP(0x9A9F6B),
	SNOW(0xE4E1D2),
	MOUNTAIN(0xB7A88D);

	private final int color;

	Ground(int color) {
		this.color = color;
	}

	/** Faded, as ink on parchment. */
	public int color() {
		return color;
	}

	public boolean isWater() {
		return this == SEA || this == RIVER;
	}

	public static Ground byIndex(int index) {
		return index >= 0 && index < values().length ? values()[index] : UNKNOWN;
	}
}
