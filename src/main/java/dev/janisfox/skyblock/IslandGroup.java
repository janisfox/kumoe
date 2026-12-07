package dev.janisfox.skyblock;

import java.util.EnumSet;
import java.util.Set;

/** Islands grouped by activity, used to pick where a HUD widget shows ("farming widgets only in farming areas"). */
public enum IslandGroup {
	HUBS("Hubs", Island.HUB, Island.PRIVATE_ISLAND, Island.DUNGEON_HUB, Island.DARK_AUCTION),
	FARMING("Farming", Island.GARDEN, Island.FARMING_ISLANDS),
	MINING("Mining", Island.GOLD_MINE, Island.DEEP_CAVERNS, Island.DWARVEN_MINES, Island.CRYSTAL_HOLLOWS, Island.MINESHAFT),
	FORAGING("Foraging", Island.THE_PARK, Island.GALATEA),
	COMBAT("Combat", Island.SPIDERS_DEN, Island.THE_END, Island.CRIMSON_ISLE, Island.KUUDRA),
	DUNGEONS("Dungeons", Island.CATACOMBS, Island.DUNGEON_HUB),
	FISHING("Fishing", Island.BACKWATER_BAYOU, Island.CRIMSON_ISLE, Island.JERRYS_WORKSHOP, Island.HUB),
	OTHER("Other", Island.THE_RIFT, Island.JERRYS_WORKSHOP, Island.UNKNOWN);

	public final String label;
	private final Set<Island> islands;

	IslandGroup(String label, Island first, Island... rest) {
		this.label = label;
		this.islands = EnumSet.of(first, rest);
	}

	public Set<Island> islands() {
		return islands;
	}

	/** Every island a player can be on, in a stable display order. */
	public static Island[] selectable() {
		return java.util.Arrays.stream(Island.values()).filter(i -> i != Island.NONE).toArray(Island[]::new);
	}
}
