package dev.janisfox.slayer;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import dev.janisfox.price.Prices;
import dev.janisfox.util.Patterns;

/**
 * Values a drop by its display name. No name index exists, so the id is derived: strip decoration, upper-case,
 * non-alphanumerics to {@code _} ("Foul Flesh" becomes {@code FOUL_FLESH}), then look in Bazaar, lowest BIN and NPC
 * prices in that order. Enchanted books like "Smite VII" are tried as {@code ENCHANTMENT_SMITE_7} and
 * {@code ENCHANTMENT_ULTIMATE_...}. Names that do not follow the pattern go into {@link #ALIASES}.
 */
final class SlayerDrops {
	/** Display name (upper case, as normalised) to price id for names that differ from their id. */
	private static final Map<String, String> ALIASES = Map.of(
		"SCYTHE_BLADE", "SCYTHE_BLADE",
		"TARANTULA_SILK", "TARANTULA_WEB",
		"ENCHANTED_BOOK_BUNDLE_THE_ONE", "ENCHANTED_BOOK_BUNDLE_THE_ONE");

	private static final Pattern ENCHANT = Patterns.compile("slayer.SlayerDrops.ENCHANT", "^(.+) (I|II|III|IV|V|VI|VII|VIII|IX|X)$");
	private static final Pattern DECOR = Patterns.compile("slayer.SlayerDrops.DECOR", "^[^A-Za-z0-9\\[]+");

	private SlayerDrops() {}

	/** Value of one unit, or NaN when no price is known. */
	static double value(String displayName) {
		String name = DECOR.matcher(displayName.strip()).replaceFirst("");
		if (name.startsWith("Enchanted Book (") && name.endsWith(")")) name = name.substring(16, name.length() - 1);
		String id = norm(name);
		id = ALIASES.getOrDefault(id, id);
		double v = price(id);
		if (!Double.isNaN(v)) return v;
		var m = ENCHANT.matcher(name);
		if (m.matches()) {
			String base = norm(m.group(1));
			int lvl = SlayerQuest.roman(m.group(2));
			if (lvl == 0) lvl = switch (m.group(2)) {
				case "VI" -> 6; case "VII" -> 7; case "VIII" -> 8; case "IX" -> 9; default -> 10;
			};
			v = price("ENCHANTMENT_" + base + "_" + lvl);
			if (Double.isNaN(v)) v = price("ENCHANTMENT_ULTIMATE_" + base + "_" + lvl);
		}
		return v;
	}

	private static double price(String id) {
		Prices.BazaarPrice bz = Prices.bazaar(id);
		if (bz != null) {
			double p = SlayerSettings.VALUE_MODE.get() == SlayerSettings.ValueMode.INSTANT_SELL ? bz.instantSell() : bz.instantBuy();
			if (p > 0) return p;
		}
		Double bin = Prices.lowestBin(id);
		if (bin != null) return bin;
		Double npc = Prices.npcSell(id);
		return npc != null ? npc : Double.NaN;
	}

	private static String norm(String s) {
		return s.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
	}
}
