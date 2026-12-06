package dev.janisfox.combat;

import java.util.Locale;

/** Display name to price id ("Bag of Cash" to {@code BAG_OF_CASH}), the same convention the slayer drops use. */
final class MobNames {
	private MobNames() {}

	static String itemId(String displayName) {
		String s = displayName.strip().replaceAll("^[^A-Za-z0-9]+", "");
		return s.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
	}
}
