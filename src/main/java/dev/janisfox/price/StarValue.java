package dev.janisfox.price;

import dev.janisfox.item.Rarity;

/**
 * Rough value of the stars on an item: essence for stars 1-5 (and 1-10 on Crimson Isle gear), master star items for
 * dungeon stars 6-10. The per-item essence costs are not downloaded; a table by rarity is used instead, so this is
 * an estimate, typically within a factor of two for dungeon gear.
 */
final class StarValue {
	private StarValue() {}

	/** Essence needed for star 1..5, by rarity (legendary / mythic style items). */
	private static final int[] HIGH = {20, 40, 80, 160, 300};
	private static final int[] MID = {10, 25, 50, 100, 150};
	private static final int[] LOW = {8, 15, 30, 60, 100};
	/** Crimson Isle stars 1..10. */
	private static final int[] CRIMSON = {10, 20, 30, 50, 80, 120, 170, 230, 300, 400};
	private static final String[] MASTER = {"FIRST", "SECOND", "THIRD", "FOURTH", "FIFTH"};
	private static final String[] CRIMSON_PREFIX = {"CRIMSON_", "AURORA_", "TERROR_", "FERVOR_", "HOLLOW_", "MOLTEN_", "FLAMING_FIST", "FIRE_FURY"};

	static double value(String id, int stars, Rarity rarity) {
		boolean crimson = isCrimson(id);
		double total = 0;
		if (crimson) {
			double essence = price("ESSENCE_CRIMSON");
			for (int i = 0; i < Math.min(stars, CRIMSON.length); i++) total += CRIMSON[i] * essence;
			return total;
		}
		int[] table = switch (rarity) {
			case LEGENDARY, MYTHIC, DIVINE -> HIGH;
			case EPIC -> MID;
			default -> LOW;
		};
		double essence = price("ESSENCE_WITHER");
		for (int i = 0; i < Math.min(stars, 5); i++) total += table[i] * essence;
		for (int i = 5; i < Math.min(stars, 10); i++) total += price(MASTER[i - 5] + "_MASTER_STAR");
		return total;
	}

	private static boolean isCrimson(String id) {
		for (String p : CRIMSON_PREFIX) if (id.startsWith(p)) return true;
		return false;
	}

	private static double price(String id) {
		Prices.BazaarPrice bz = Prices.bazaar(id);
		if (bz == null) return 0;
		return bz.instantBuy() > 0 ? bz.instantBuy() : Math.max(0, bz.instantSell());
	}
}
