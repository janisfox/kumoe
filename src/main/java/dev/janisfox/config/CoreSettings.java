package dev.janisfox.config;

import dev.janisfox.config.KumoeConfig.ThemeChoice;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Features;
import dev.janisfox.ui.Theme;

/**
 * Settings owned by the platform itself: theme, alert sounds and the price data options. Read them directly,
 * e.g. {@code CoreSettings.ALERT_SOUNDS.get()}. Call {@link #init()} once after {@link Features#init()}.
 */
public final class CoreSettings {
	public static final EnumSetting<ThemeChoice> THEME = Settings.register(
		new EnumSetting<>("general.theme", Category.GENERAL, "Theme", ThemeChoice.class, ThemeChoice.NYXYL)
			.description("Color palette of Kumoe menus and HUD widgets.")
			.onChange(v -> Theme.current = v.theme));

	/** Gates every sound ping played by {@code Notify}. */
	public static final BoolSetting ALERT_SOUNDS = Settings.register(
		new BoolSetting("general.alert_sounds", Category.GENERAL, "Alert sounds", true)
			.description("Play a short sound with toasts and alerts."));

	/** Shows developer tools: the UI showcase, {@code /kumoe debug} and settings marked {@code debugOnly()}. */
	public static final BoolSetting DEBUG_MODE = Settings.register(
		new BoolSetting("general.debug_mode", Category.GENERAL, "Debug mode", false)
			.description("Show developer tools: the UI showcase, /kumoe debug commands and advanced settings."));

	/** Shows {@code OfflineBanner} while a web service Kumoe depends on cannot be reached. */
	public static final BoolSetting OFFLINE_BANNER = Settings.register(
		new BoolSetting("general.offline_banner", Category.GENERAL, "Offline banner", true)
			.description("When the Hypixel API or another data source can't be reached, show a small banner saying so "
				+ "and how old the data in use is, instead of quietly showing stale prices."));

	public static final IntSetting PRICE_REFRESH_MINUTES = Settings.register(
		new IntSetting("prices.refresh_minutes", Category.PRICES, "Refresh interval", 2, 1, 30)
			.format(v -> v + " min")
			.description("Minutes between Bazaar and lowest BIN price updates.")
			.parent(Features.PRICE_TOOLTIP));

	public static final String DEFAULT_BIN_URL = "https://sky.coflnet.com/api/prices/neu";

	/** Lowest BIN source: a JSON object of NEU item key to price, e.g. {@code {"HYPERION": 5.1E8}}. */
	public static final StringSetting PRICE_BIN_URL = Settings.register(
		new StringSetting("prices.bin_url", Category.PRICES, "Lowest BIN URL", DEFAULT_BIN_URL)
			.description("Source of lowest BIN prices: a JSON object of NEU item key to price.")
			.maxLength(300)
			.debugOnly()
			.parent(Features.PRICE_TOOLTIP));

	private CoreSettings() {}

	/** Forces class loading (registers the settings above). */
	public static void init() {}
}
