package dev.janisfox.item;

import java.util.Locale;

/** SkyBlock item rarities, lowest to highest. */
public enum Rarity {
	COMMON, UNCOMMON, RARE, EPIC, LEGENDARY, MYTHIC, DIVINE, SPECIAL, VERY_SPECIAL, ULTIMATE, ADMIN, UNKNOWN;

	// Longest names first so "VERY SPECIAL" wins over "SPECIAL".
	private static final Rarity[] MATCH_ORDER = {VERY_SPECIAL, UNCOMMON, LEGENDARY, ULTIMATE, SPECIAL, COMMON, MYTHIC, DIVINE, ADMIN, RARE, EPIC};

	public String displayName() {
		return name().replace('_', ' ');
	}

	/** Parses the rarity line at the bottom of the lore, e.g. "LEGENDARY SWORD" or "a MYTHIC ACCESSORY a". */
	public static Rarity fromLoreLine(String line) {
		String upper = line.toUpperCase(Locale.ROOT);
		for (Rarity r : MATCH_ORDER) {
			String name = r.displayName();
			int i = upper.indexOf(name);
			// must be a whole word: start of line or after a space, followed by end or a space
			if (i >= 0 && (i == 0 || upper.charAt(i - 1) == ' ')
				&& (i + name.length() == upper.length() || upper.charAt(i + name.length()) == ' ')) {
				return r;
			}
		}
		return UNKNOWN;
	}
}
