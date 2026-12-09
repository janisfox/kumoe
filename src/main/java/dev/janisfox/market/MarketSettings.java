package dev.janisfox.market;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.DoubleSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.util.TextUtil;

/**
 * Features and settings of the Bazaar and auction house workstream. Class loading registers them;
 * {@link MarketModule#init()} touches this class after the config is loaded.
 */
public final class MarketSettings {
	// ---------------------------------------------------------------- order tracker

	public static final Feature ORDERS = Features.register(new Feature("market.orders", Category.BAZAAR_AH, "Bazaar order tracker")
		.description("Remembers your Bazaar orders (read when you open Your Bazaar Orders) and alerts you when one is outbid, filled or claimed."));

	public static final BoolSetting ORDER_CHAT = Settings.register(
		new BoolSetting("market.orders.chat", Category.BAZAAR_AH, "Also alert in chat", true)
			.description("Send a chat line next to the toast for outbid and filled orders.")
			.parent(ORDERS));

	public static final Feature ORDER_HUD = Features.register(new Feature("market.orders.hud", Category.BAZAAR_AH, "Bazaar orders HUD")
		.description("Small list of your tracked Bazaar orders with their status. Move it with the HUD editor.")
		.defaultEnabled(false)
		.parent(ORDERS));

	// ---------------------------------------------------------------- flips

	public static final Feature FLIPS = Features.register(new Feature("market.flips", Category.BAZAAR_AH, "Bazaar flip helper")
		.description("Margin and estimated profit per hour for Bazaar items, in tooltips and in /kumoe flips."));

	public static final DoubleSetting TAX = Settings.register(
		new DoubleSetting("market.flips.tax", Category.BAZAAR_AH, "Bazaar tax", 1.25, 0, 5, 0.05)
			.format(v -> String.format("%.2f%%", v))
			.description("Share of the sell price Hypixel keeps. 1.25% by default, lower with Bazaar Flipper perks.")
			.parent(FLIPS));

	public static final DoubleSetting BUDGET = Settings.register(
		new DoubleSetting("market.flips.budget", Category.BAZAAR_AH, "Max coins per flip", 50_000_000, 100_000, 1_000_000_000, 100_000)
			.format(v -> TextUtil.formatCoinsShort(v))
			.description("Coins you are willing to tie up in one flip. Caps the profit per hour estimate (units = budget / buy price).")
			.parent(FLIPS));

	public static final IntSetting SHARE = Settings.register(
		new IntSetting("market.flips.share", Category.BAZAAR_AH, "Market share you capture", 10, 1, 100)
			.format(v -> v + "%")
			.description("Profit/h assumes you fill this share of the item's hourly trade volume (other players compete for the same orders).")
			.parent(FLIPS));

	public static final BoolSetting TOOLTIP_ALL = Settings.register(
		new BoolSetting("market.flips.tooltip_all", Category.BAZAAR_AH, "Flip info on every item", false)
			.description("Show the flip line on any item with a Bazaar price. Off: only inside Bazaar menus.")
			.parent(FLIPS));

	public static final IntSetting TOP_N = Settings.register(
		new IntSetting("market.flips.top", Category.BAZAAR_AH, "Flips listed", 25, 5, 100)
			.step(5)
			.description("How many flips /kumoe flips shows.")
			.parent(FLIPS));

	public static final IntSetting MIN_VOLUME = Settings.register(
		new IntSetting("market.flips.min_volume", Category.BAZAAR_AH, "Minimum weekly volume", 100_000, 0, 5_000_000)
			.step(10_000)
			.format(v -> TextUtil.formatCoinsShort(v))
			.description("Default filter in /kumoe flips: hide items that trade fewer units than this per week (the lower of buys and sells).")
			.parent(FLIPS));

	// ---------------------------------------------------------------- auction house

	public static final Feature AH = Features.register(new Feature("market.ah", Category.BAZAAR_AH, "Auction deal helper")
		.description("In auction house menus: lowest BIN, estimated value and deal percentage in listing tooltips, plus a slot tint for good and bad deals."));

	public static final BoolSetting AH_TOOLTIP = Settings.register(
		new BoolSetting("market.ah.tooltip", Category.BAZAAR_AH, "Listing tooltip lines", true)
			.parent(AH));

	public static final BoolSetting AH_TINT = Settings.register(
		new BoolSetting("market.ah.tint", Category.BAZAAR_AH, "Tint slots", true)
			.description("Tint listings green (good deal) or red (bad deal) compared with the lowest BIN.")
			.parent(AH));

	public static final IntSetting GOOD_PERCENT = Settings.register(
		new IntSetting("market.ah.good", Category.BAZAAR_AH, "Good deal below", 10, 1, 90)
			.format(v -> "-" + v + "% vs lowest BIN")
			.parent(AH));

	public static final IntSetting BAD_PERCENT = Settings.register(
		new IntSetting("market.ah.bad", Category.BAZAAR_AH, "Bad deal above", 30, 5, 500)
			.step(5)
			.format(v -> "+" + v + "% vs lowest BIN")
			.parent(AH));

	private MarketSettings() {}

	/** Forces class loading (registers everything above). */
	public static void init() {}

	/** Whether the Bazaar feed must be fetched. */
	public static boolean needsBazaar() {
		return ORDERS.isEnabled() || FLIPS.isEnabled() || PriceWatch.active();
	}
}
