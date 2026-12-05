package dev.janisfox.feature;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.janisfox.ui.Sounds;

/** Registry of every {@link Feature}. Register after the config is loaded. */
public final class Features {
	private static final Map<String, Feature> FEATURES = new LinkedHashMap<>();

	public static final Feature UI_SOUNDS = register(new Feature("general.ui_sounds", Category.GENERAL, "UI sounds")
		.description("Click sounds in Kumoe menus.")
		.onChange(v -> Sounds.enabled = v));

	public static final Feature PRICE_TOOLTIP = register(new Feature("prices.tooltip", Category.PRICES, "Tooltip prices")
		.description("Show market prices in SkyBlock item tooltips, multiplied by the stack size."));
	public static final Feature PRICE_BAZAAR = register(new Feature("prices.tooltip.bazaar", Category.PRICES, "Bazaar prices")
		.parent(PRICE_TOOLTIP)
		.description("Instant buy and instant sell price. Equal to the best sell offer and buy order."));
	public static final Feature PRICE_BIN = register(new Feature("prices.tooltip.bin", Category.PRICES, "Lowest BIN")
		.parent(PRICE_TOOLTIP)
		.description("Cheapest Buy It Now auction, for items not on the Bazaar."));
	public static final Feature PRICE_NPC = register(new Feature("prices.tooltip.npc", Category.PRICES, "NPC sell price")
		.parent(PRICE_TOOLTIP)
		.description("What an NPC merchant pays for the item."));
	public static final Feature PRICE_CRAFT = register(new Feature("prices.tooltip.craft", Category.PRICES, "Craft cost")
		.parent(PRICE_TOOLTIP)
		.description("Cost to craft the item from bought ingredients, compared with its market price. Downloads the NEU item repo (~22 MB) once."));
	public static final Feature PRICE_AGE = register(new Feature("prices.tooltip.age", Category.PRICES, "Price age")
		.parent(PRICE_TOOLTIP)
		.description("Show how old the price data is next to the header. Turns red when stale."));

	private Features() {}

	public static Feature register(Feature feature) {
		if (FEATURES.putIfAbsent(feature.id(), feature) != null) {
			throw new IllegalArgumentException("Duplicate feature id: " + feature.id());
		}
		feature.fireChange();
		return feature;
	}

	/** Forces class loading of the built-in features above. */
	public static void init() {}

	/** Re-sends every feature's current value to its {@code onChange} hook, e.g. after a config reload. */
	public static void applyAll() {
		FEATURES.values().forEach(Feature::fireChange);
	}

	public static Feature get(String id) {
		return FEATURES.get(id);
	}

	public static List<Feature> all() {
		return Collections.unmodifiableList(new ArrayList<>(FEATURES.values()));
	}

	/** Features whose parent is exactly {@code parent}. */
	public static List<Feature> childrenOf(Feature parent) {
		return FEATURES.values().stream().filter(f -> f.parent() == parent).toList();
	}

	public static List<Feature> in(Category category) {
		return FEATURES.values().stream().filter(f -> f.category() == category).toList();
	}
}
