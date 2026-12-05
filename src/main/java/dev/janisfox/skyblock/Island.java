package dev.janisfox.skyblock;

import java.util.HashMap;
import java.util.Map;

/** SkyBlock islands, keyed by the name in the tab list's {@code Area:} / {@code Dungeon:} line. */
public enum Island {
	PRIVATE_ISLAND("Private Island"),
	GARDEN("Garden"),
	HUB("Hub"),
	DUNGEON_HUB("Dungeon Hub"),
	CATACOMBS("Catacombs"),
	FARMING_ISLANDS("The Farming Islands"),
	THE_PARK("The Park"),
	GALATEA("Galatea"),
	GOLD_MINE("Gold Mine"),
	DEEP_CAVERNS("Deep Caverns"),
	DWARVEN_MINES("Dwarven Mines"),
	CRYSTAL_HOLLOWS("Crystal Hollows"),
	MINESHAFT("Mineshaft"),
	SPIDERS_DEN("Spider's Den"),
	THE_END("The End"),
	CRIMSON_ISLE("Crimson Isle"),
	KUUDRA("Kuudra"),
	JERRYS_WORKSHOP("Jerry's Workshop"),
	THE_RIFT("The Rift"),
	BACKWATER_BAYOU("Backwater Bayou"),
	DARK_AUCTION("Dark Auction"),
	/** In SkyBlock, but the island name isn't known to this enum; see {@link SkyBlock#islandName()}. */
	UNKNOWN("Unknown"),
	/** Not in SkyBlock. */
	NONE("None");

	private static final Map<String, Island> BY_NAME = new HashMap<>();

	static {
		for (Island i : values()) BY_NAME.put(i.displayName, i);
	}

	public final String displayName;

	Island(String displayName) {
		this.displayName = displayName;
	}

	public static Island fromName(String name) {
		if (name == null || name.isEmpty()) return UNKNOWN;
		return BY_NAME.getOrDefault(name, UNKNOWN);
	}
}
