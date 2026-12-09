package dev.janisfox.economy;

import java.util.function.Predicate;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Named;
import dev.janisfox.input.KeybindSetting;
import dev.janisfox.skyblock.ProfileState;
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

	/** Which market number stands for "what an auction item is worth". */
	public enum Basis implements Named {
		LOWEST_BIN("Lowest BIN"), AVG_3D("3-day average"), AVG_7D("7-day average"), MEDIAN("Median of BIN, 3d, 7d");

		private final String label;

		Basis(String label) {
			this.label = label;
		}

		@Override
		public String displayName() {
			return label;
		}
	}

	public static final EnumSetting<Basis> BASIS = Settings.register(
		new EnumSetting<>("economy.value.basis", Category.PRICES, "Auction price basis", Basis.class, Basis.LOWEST_BIN)
			.description("Auction items are valued at the lowest BIN, the average sale price of the last 3 / 7 days, or the median of lowest BIN, 3-day and 7-day average (resists outliers). Falls back to the lowest BIN when an item has no average.")
			.onChange(v -> ItemValue.invalidate())
			.parent(ITEM_VALUE));

	public static final BoolSetting NPC_ONLY = Settings.register(
		new BoolSetting("economy.value.npc_only", Category.PRICES, "NPC prices on Ironman / Stranded", true)
			.description("On an Ironman or Stranded profile, value items at their NPC sell price only, since the markets are not available.")
			.onChange(v -> ItemValue.invalidate())
			.parent(ITEM_VALUE));

	public static final BoolSetting AVG_LINE = Settings.register(
		new BoolSetting("economy.value.avg_line", Category.PRICES, "Average BIN and volume line", true)
			.description("Tooltip line with the 3-day average price and how often the item sold. Needs the average sales data.")
			.parent(ITEM_VALUE));

	public static final KeybindSetting VALUE_KEY = Settings.register(
		new KeybindSetting("item_value", "Open item value breakdown", InputConstants.UNKNOWN.getValue())
			.description("Hover an item in a container and press this key for the full value breakdown."));

	public static final Feature SACK_VALUE = Features.register(new Feature("economy.sack_value", Category.PRICES, "Sack value")
		.description("In sack menus: value of the stored amount in each item's tooltip and a panel with the total."));

	public static final BoolSetting SACK_HIDE_WORTHLESS = Settings.register(
		new BoolSetting("economy.sack_value.hide_worthless", Category.PRICES, "Hide worthless items", false)
			.description("Dim sack items worth less than 1 coin in total so the valuable ones stand out.")
			.parent(SACK_VALUE));

	public static final Feature NETWORTH = Features.register(new Feature("economy.networth", Category.PRICES, "Networth HUD")
		.description("Your own networth: inventory and armor, saved storage (ender chest, backpacks, wardrobe, sacks, ...), purse and bank."));

	public static final BoolSetting NETWORTH_STORAGE = Settings.register(
		new BoolSetting("economy.networth.storage", Category.PRICES, "Count saved storage", true)
			.description("Include the contents of storage menus you opened before (see the storage cache). Stale if you changed them elsewhere.")
			.parent(NETWORTH));

	public static final BoolSetting NETWORTH_BREAKDOWN = Settings.register(
		new BoolSetting("economy.networth.breakdown", Category.PRICES, "Show breakdown", true)
			.description("One line per source instead of only the total.")
			.parent(NETWORTH));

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

	public static final Feature NPC_SELL = Features.register(new Feature("economy.npc_sell", Category.PRICES, "NPC sell helper")
		.description("While an NPC shop is open, outlines items in your inventory that sell for clearly more on the Bazaar or Auction House than to the NPC. Display only; off on Ironman / Stranded."));

	public static final IntSetting NPC_SELL_PERCENT = Settings.register(
		new IntSetting("economy.npc_sell.percent", Category.PRICES, "Market must pay more by", 25, 0, 200)
			.step(5)
			.format(v -> v + "%")
			.description("An item is marked when the market price beats the NPC price by at least this much (covers taxes and the effort of listing).")
			.parent(NPC_SELL));

	public static final BoolSetting NPC_SELL_MARK_NPC = Settings.register(
		new BoolSetting("economy.npc_sell.mark_npc", Category.PRICES, "Also mark NPC-safe items", false)
			.description("Outline items where the NPC pays as much as the market, so they are safe to sell here.")
			.parent(NPC_SELL));

	public static final BoolSetting NPC_SELL_TOOLTIP = Settings.register(
		new BoolSetting("economy.npc_sell.tooltip", Category.PRICES, "NPC vs market tooltip line", true)
			.description("In NPC shops, a tooltip line comparing the NPC price of the stack with its market price.")
			.parent(NPC_SELL));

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
		return ITEM_VALUE.isEnabled() || CONTAINER_VALUE.isEnabled() || SACK_VALUE.isEnabled() || NETWORTH.isEnabled()
			|| NPC_SELL.isEnabled();
	}

	/** Whether the average sales data must be downloaded. */
	public static boolean needsAverages() {
		return (ITEM_VALUE.isEnabled() && (BASIS.get() != Basis.LOWEST_BIN || AVG_LINE.get()))
			|| CONTAINER_VALUE.isEnabled() || NETWORTH.isEnabled();
	}

	/** True on Ironman / Stranded profiles when {@link #NPC_ONLY} is on: only NPC prices count. */
	public static boolean npcOnly() {
		return NPC_ONLY.get() && (ProfileState.isIronman() || ProfileState.isStranded());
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
