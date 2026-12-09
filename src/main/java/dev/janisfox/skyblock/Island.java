package dev.janisfox.skyblock;

import java.util.HashMap;
import java.util.Map;

/**
 * SkyBlock islands, keyed by the name in the tab list's {@code Area:} / {@code Dungeon:} line and by the server
 * {@code mode} that Hypixel's Mod API (and {@code /locraw}) reports.
 */
public enum Island {
	PRIVATE_ISLAND("Private Island", "dynamic"),
	GARDEN("Garden", "garden"),
	HUB("Hub", "hub"),
	DUNGEON_HUB("Dungeon Hub", "dungeon_hub"),
	CATACOMBS("Catacombs", "dungeon"),
	FARMING_ISLANDS("The Farming Islands", "farming_1"),
	THE_PARK("The Park", "foraging_1"),
	GALATEA("Galatea", "foraging_2"),
	GOLD_MINE("Gold Mine", "mining_1"),
	DEEP_CAVERNS("Deep Caverns", "mining_2"),
	DWARVEN_MINES("Dwarven Mines", "mining_3"),
	CRYSTAL_HOLLOWS("Crystal Hollows", "crystal_hollows"),
	MINESHAFT("Mineshaft", "mineshaft"),
	SPIDERS_DEN("Spider's Den", "combat_1"),
	THE_END("The End", "combat_3"),
	CRIMSON_ISLE("Crimson Isle", "crimson_isle"),
	KUUDRA("Kuudra", "kuudra"),
	JERRYS_WORKSHOP("Jerry's Workshop", "winter"),
	THE_RIFT("The Rift", "rift"),
	BACKWATER_BAYOU("Backwater Bayou", "fishing_1"),
	DARK_AUCTION("Dark Auction", "dark_auction"),
	/** In SkyBlock, but the island name isn't known to this enum; see {@link SkyBlock#islandName()}. */
	UNKNOWN("Unknown", null),
	/** Not in SkyBlock. */
	NONE("None", null);

	private static final Map<String, Island> BY_NAME = new HashMap<>();
	private static final Map<String, Island> BY_MODE = new HashMap<>();

	static {
		for (Island i : values()) {
			BY_NAME.put(i.displayName, i);
			if (i.mode != null) BY_MODE.put(i.mode, i);
		}
	}

	public final String displayName;
	/** Server mode in the Mod API location packet, e.g. {@code "mining_3"}; null for the two pseudo islands. */
	public final String mode;

	Island(String displayName, String mode) {
		this.displayName = displayName;
		this.mode = mode;
	}

	/** Island for a Mod API / {@code /locraw} mode, {@link #UNKNOWN} for null or modes not in the enum. */
	public static Island fromMode(String mode) {
		if (mode == null) return UNKNOWN;
		return BY_MODE.getOrDefault(mode.toLowerCase(java.util.Locale.ROOT), UNKNOWN);
	}

	public static Island fromName(String name) {
		if (name == null || name.isEmpty()) return UNKNOWN;
		return BY_NAME.getOrDefault(name, UNKNOWN);
	}
}
