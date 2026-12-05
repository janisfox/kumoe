package dev.janisfox.price;

import java.util.Map;

/**
 * Reforge name (as stored in the item's {@code modifier}, lower case) to the SkyBlock id of the reforge stone it
 * needs. Reforges that are free (blacksmith reforges like Sharp or Fast) are not listed. Hand written from memory:
 * entries whose id does not exist on the Bazaar / auction house are simply priced at 0.
 */
final class ReforgeStones {
	private ReforgeStones() {}

	private static final Map<String, String> STONES = Map.ofEntries(
		Map.entry("ancient", "PRECURSOR_GEAR"),
		Map.entry("fabled", "DRAGON_CLAW"),
		Map.entry("withered", "WITHER_BLOOD"),
		Map.entry("giant", "GIANT_TOOTH"),
		Map.entry("necrotic", "NECROMANCER_BROOCH"),
		Map.entry("loving", "SADAN_BROOCH"),
		Map.entry("renowned", "DRAGON_HORN"),
		Map.entry("spiked", "DRAGON_SCALE"),
		Map.entry("warped", "AOTE_STONE"),
		Map.entry("dirty", "DIRT_BOTTLE"),
		Map.entry("candied", "CANDY_CORN"),
		Map.entry("submerged", "DEEP_SEA_ORB"),
		Map.entry("perfect", "DIAMOND_ATOM"),
		Map.entry("reinforced", "RARE_DIAMOND"),
		Map.entry("cubic", "MOLTEN_CUBE"),
		Map.entry("hyper", "ENDSTONE_GEODE"),
		Map.entry("jaded", "JADERALD"),
		Map.entry("bustling", "SKYMART_BROCHURE"),
		Map.entry("mossy", "OVERGROWN_GRASS"),
		Map.entry("blooming", "FLOWERING_BOUQUET"),
		Map.entry("rooted", "BURROWING_SPORES"),
		Map.entry("headstrong", "SALMON_OPAL"),
		Map.entry("precise", "OPTICAL_LENS"),
		Map.entry("spiritual", "SPIRIT_DECOY"),
		Map.entry("fortified", "METEOR_SHARD"),
		Map.entry("gilded", "MIDAS_JEWEL"),
		Map.entry("ridiculous", "RED_NOSE"),
		Map.entry("pitchin", "PITCHIN_KOI"),
		Map.entry("glistening", "SHINY_PRISM"),
		Map.entry("strengthened", "SEARING_STONE"),
		Map.entry("waxed", "BLAZE_WAX"),
		Map.entry("fleet", "DIAMONITE"),
		Map.entry("heated", "HOT_STUFF"),
		Map.entry("ambered", "AMBER_MATERIAL"),
		Map.entry("auspicious", "ROCK_GEMSTONE"),
		Map.entry("stellar", "PETRIFIED_STARFALL"),
		Map.entry("mithraic", "PURE_MITHRIL"),
		Map.entry("earthy", "LARGE_WALNUT"),
		Map.entry("bulky", "BULKY_STONE"),
		Map.entry("sweet", "ROCK_CANDY"));

	/** Stone id for {@code reforge} (any case), or null if it needs none / is unknown. */
	static String stoneFor(String reforge) {
		return reforge == null || reforge.isEmpty() ? null : STONES.get(reforge.toLowerCase(java.util.Locale.ROOT));
	}
}
