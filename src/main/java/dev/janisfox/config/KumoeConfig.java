package dev.janisfox.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import dev.janisfox.Kumoe;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.SafeFiles;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Mod settings file, persisted to {@code config/kumoe/config.json}. Do not add fields for new options: declare a
 * {@link Setting} or {@link dev.janisfox.feature.Feature} instead, their values live in {@link #settings} /
 * {@link #features}. The {@code theme} and {@code prices} fields are legacy and only read once to migrate.
 */
public final class KumoeConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static KumoeConfig instance = new KumoeConfig();

	public enum ThemeChoice implements Named {
		NYXYL(Theme.NYXYL, "Nyxyl"),
		DARK(Theme.DARK, "Dark"),
		SKYBLOCK(Theme.SKYBLOCK, "SkyBlock");

		public final Theme theme;
		public final String displayName;

		ThemeChoice(Theme theme, String displayName) {
			this.theme = theme;
			this.displayName = displayName;
		}

		@Override
		public String displayName() {
			return displayName;
		}
	}

	/** Legacy (pre-settings) theme, migrated into {@code general.theme} on load and then cleared. */
	public ThemeChoice theme;

	/** Legacy (pre-settings) price options, migrated into {@code prices.*} settings on load and then cleared. */
	public static final class PriceSettings {
		public int refreshMinutes = 2;
		public String lowestBinUrl;
	}

	public PriceSettings prices;

	/** Values of every registered {@link Setting} that differs from its default, by setting id. */
	public Map<String, JsonElement> settings = new LinkedHashMap<>();

	/** Feature on/off state by feature id. Missing entries fall back to the feature's default. */
	public Map<String, Boolean> features = new LinkedHashMap<>();

	/** Format version of this file, see {@link ConfigMigration}. 0 for files written before versioning. */
	public int configVersion;

	public static KumoeConfig get() {
		return instance;
	}

	/** Repairs missing collections after loading. */
	public void apply() {
		if (features == null) features = new LinkedHashMap<>();
		if (settings == null) settings = new LinkedHashMap<>();
	}

	/** Moves the legacy theme / price fields into {@link #settings} unless those are already set. */
	private void migrateLegacy() {
		if (theme != null) {
			settings.putIfAbsent("general.theme", new JsonPrimitive(theme.name()));
			theme = null;
		}
		if (prices != null) {
			settings.putIfAbsent("prices.refresh_minutes", new JsonPrimitive(prices.refreshMinutes));
			if (prices.lowestBinUrl != null && !prices.lowestBinUrl.isBlank()) {
				settings.putIfAbsent("prices.bin_url", new JsonPrimitive(prices.lowestBinUrl));
			}
			prices = null;
		}
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID).resolve("config.json");
	}

	public static void load() {
		Path file = file();
		boolean existed = Files.exists(file);
		if (existed) {
			try (Reader r = Files.newBufferedReader(file)) {
				KumoeConfig loaded = GSON.fromJson(r, KumoeConfig.class);
				if (loaded != null) instance = loaded;
			} catch (Exception e) {
				Kumoe.LOGGER.error("Failed to load config from {}", file, e);
				// keep it: the next save would otherwise replace every setting with its default
				SafeFiles.keepBroken(file);
				existed = false;
			}
		}
		instance.apply();
		instance.migrateLegacy();
		ConfigMigration.run(instance, file, existed);
	}

	public static void save() {
		instance.apply();
		Path file = file();
		try {
			SafeFiles.write(file, w -> GSON.toJson(instance, w));
		} catch (IOException | RuntimeException e) {
			Kumoe.LOGGER.error("Failed to save config to {}", file, e);
		}
	}
}
