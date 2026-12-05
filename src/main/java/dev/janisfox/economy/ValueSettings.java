package dev.janisfox.economy;

import java.util.function.Predicate;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.price.ItemValue;
import dev.janisfox.price.ItemValue.Kind;

/**
 * Features and settings of the item value estimate (tooltip line and container overlay). Class loading registers
 * them; {@link EconomyModule#init()} touches this class after the config is loaded.
 */
public final class ValueSettings {
	public static final Feature ITEM_VALUE = Features.register(new Feature("economy.value", Category.PRICES, "Estimated item value")
		.description("Show an estimated total value (base price plus enchants, reforge, stars, ...) in SkyBlock item tooltips. Hold Shift for the breakdown."));

	public static final BoolSetting SHIFT_BREAKDOWN = Settings.register(
		new BoolSetting("economy.value.shift_breakdown", Category.PRICES, "Breakdown only with Shift", true)
			.description("Show the per-component breakdown only while Shift is held. Off: always show it.")
			.parent(ITEM_VALUE));

	public static final IntSetting UPGRADE_PERCENT = Settings.register(
		new IntSetting("economy.value.upgrade_percent", Category.PRICES, "Applied upgrades worth", 85, 0, 100)
			.step(5)
			.format(v -> v + "%")
			.description("Applied upgrades (enchants, stars, books, ...) rarely resell for what they cost. Percentage of their market price that counts toward the value.")
			.onChange(v -> ItemValue.invalidate())
			.parent(ITEM_VALUE));

	public static final BoolSetting ENCHANTS = component("enchants", "Enchantments", "Enchantment books on the item.");
	public static final BoolSetting REFORGE = component("reforge", "Reforge stone", "Price of the reforge stone, for reforges that need one.");
	public static final BoolSetting RECOMB = component("recomb", "Recombobulator", "Recombobulator 3000, if applied.");
	public static final BoolSetting POTATO = component("potato", "Potato books", "Hot and Fuming Potato Books.");
	public static final BoolSetting STARS = component("stars", "Stars", "Dungeon essence (rough estimate) and master stars.");
	public static final BoolSetting GEMS = component("gems", "Gemstones", "Applied gemstones.");
	public static final BoolSetting PETS = component("pets", "Pet extras", "Held pet item and pet skin.");
	public static final BoolSetting EXTRAS = component("extras", "Other upgrades", "Scrolls, art of war, dyes, enrichments and similar.");

	public static final Feature CONTAINER_VALUE = Features.register(new Feature("economy.container_value", Category.PRICES, "Container value overlay")
		.description("Panel beside chests, storage and other containers with the total value of the items inside and the most valuable ones."));

	public static final BoolSetting INCLUDE_INVENTORY = Settings.register(
		new BoolSetting("economy.container_value.inventory", Category.PRICES, "Include your inventory", false)
			.description("Also count the items in your own inventory.")
			.parent(CONTAINER_VALUE));

	public static final IntSetting TOP_ITEMS = Settings.register(
		new IntSetting("economy.container_value.top", Category.PRICES, "Top items listed", 5, 0, 10)
			.description("How many of the most valuable items to list.")
			.parent(CONTAINER_VALUE));

	private ValueSettings() {}

	private static BoolSetting component(String id, String name, String description) {
		return Settings.register(new BoolSetting("economy.value.c_" + id, Category.PRICES, name, true)
			.description(description + " Off: not counted in the tooltip or overlay.")
			.onChange(v -> ItemValue.invalidate())
			.parent(ITEM_VALUE));
	}

	/** Forces class loading (registers everything above). */
	public static void init() {}

	/** Whether prices must be fetched for the value features. */
	public static boolean needsPrices() {
		return ITEM_VALUE.isEnabled() || CONTAINER_VALUE.isEnabled();
	}

	/** Whether the component is switched on in the settings. */
	public static boolean includes(Kind kind) {
		return switch (kind) {
			case BASE -> true;
			case ENCHANTS -> ENCHANTS.get();
			case REFORGE -> REFORGE.get();
			case RECOMBOBULATOR -> RECOMB.get();
			case POTATO -> POTATO.get();
			case STARS -> STARS.get();
			case GEMSTONES -> GEMS.get();
			case PET -> PETS.get();
			case EXTRAS -> EXTRAS.get();
		};
	}

	/** Predicate form of {@link #includes}. */
	public static final Predicate<Kind> ENABLED = ValueSettings::includes;
}
