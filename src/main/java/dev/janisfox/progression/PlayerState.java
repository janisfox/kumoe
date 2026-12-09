package dev.janisfox.progression;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the player has, as far as Kumoe knows: stat values (levels, clears, magical power), owned item ids with where
 * they were seen, and pets. Built by {@link Progression} from the Hypixel API and Kumoe's in-game caches. Plain data,
 * also persisted per profile.
 */
public final class PlayerState {
	/** A pet; {@code tier} indexes {@link ProgressionData#PET_TIERS}. */
	public record Pet(String type, int tier, int level) {}

	/** Stat key (see {@link ProgressionData#STAT_KEY}) to value. Missing means unknown. */
	public Map<String, Double> stats = new HashMap<>();
	/** Normalized item id ({@link #normalize}) to the first place it was seen, e.g. {@code Wardrobe}. */
	public Map<String, String> items = new HashMap<>();
	public List<Pet> pets = new ArrayList<>();

	/**
	 * Index into {@link ProgressionData#PET_TIERS} for a pet's rarity name; a held Tier Boost counts as one rarity up.
	 * Unknown names count as common.
	 */
	public static int petTier(String tier, String heldItem) {
		int t = Math.max(0, ProgressionData.PET_TIERS.indexOf(tier.toUpperCase(Locale.ROOT)));
		if ("PET_ITEM_TIER_BOOST".equals(heldItem)) t = Math.min(t + 1, ProgressionData.PET_TIERS.size() - 1);
		return t;
	}

	/** Fragged dungeon items ({@code STARRED_X}) count as {@code X}. */
	public static String normalize(String id) {
		String up = id.toUpperCase(Locale.ROOT);
		return up.startsWith("STARRED_") ? up.substring("STARRED_".length()) : up;
	}

	public void addItem(String id, String where) {
		if (id == null || id.isEmpty()) return;
		items.putIfAbsent(normalize(id), where);
	}

	public boolean owns(String id) {
		return items.containsKey(normalize(id));
	}

	public String where(String id) {
		return items.get(normalize(id));
	}

	/** Adds everything from {@code other}; stats and places already known here are kept. */
	public void merge(PlayerState other) {
		if (other == null) return;
		other.stats.forEach(stats::putIfAbsent);
		other.items.forEach(items::putIfAbsent);
		for (Pet p : other.pets) if (!pets.contains(p)) pets.add(p);
	}

	public PlayerState copy() {
		PlayerState s = new PlayerState();
		s.merge(this);
		return s;
	}
}
