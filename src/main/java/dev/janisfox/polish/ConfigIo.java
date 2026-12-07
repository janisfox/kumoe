package dev.janisfox.polish;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.janisfox.Kumoe;
import dev.janisfox.config.ConfigMigration;
import dev.janisfox.config.KumoeConfig;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Features;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * Config backup, export and import. Exports are the settings and feature states as JSON (clipboard or a file in
 * {@code config/kumoe/exports/}); an import first backs up the current config, then replaces it.
 */
final class ConfigIo {
	private static final Gson GSON = new GsonBuilder().create();

	private ConfigIo() {}

	static Path exportDir() {
		return FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID).resolve("exports");
	}

	static Path configFile() {
		return FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID).resolve("config.json");
	}

	/** Writes the config to disk and copies it into the backups folder. Returns the copy, or null. */
	static Path backupNow() {
		KumoeConfig.save();
		return ConfigMigration.backup(configFile(), "manual");
	}

	/** The current settings and features as compact JSON. */
	static String toJson() {
		KumoeConfig cfg = KumoeConfig.get();
		JsonObject o = new JsonObject();
		o.addProperty("configVersion", ConfigMigration.CURRENT);
		o.add("settings", GSON.toJsonTree(cfg.settings));
		o.add("features", GSON.toJsonTree(cfg.features));
		return GSON.toJson(o);
	}

	static void exportToClipboard() {
		Minecraft.getInstance().keyboardHandler.setClipboard(toJson());
	}

	static Path exportToFile() throws IOException {
		Files.createDirectories(exportDir());
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path file = exportDir().resolve("kumoe-" + stamp + ".json");
		Files.writeString(file, toJson());
		return file;
	}

	/** Names of the files in the exports folder, for command suggestions. */
	static List<String> exportFiles() {
		List<String> names = new ArrayList<>();
		try (Stream<Path> s = Files.list(exportDir())) {
			s.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> names.add(p.getFileName().toString()));
		} catch (IOException ignored) {
			// no exports yet
		}
		return names;
	}

	/** Imports from the clipboard. Returns the number of stored values, or throws with a readable message. */
	static int importFromClipboard() {
		return importJson(Minecraft.getInstance().keyboardHandler.getClipboard());
	}

	static int importFromFile(String name) throws IOException {
		Path file = exportDir().resolve(name).normalize();
		if (!file.startsWith(exportDir().normalize())) throw new IllegalArgumentException("Not an export file.");
		return importJson(Files.readString(file));
	}

	/**
	 * Puts every setting and feature back to its default after backing up the config. HUD layout, trackers and other
	 * saved data are kept. Returns the backup file, or null if none was written.
	 */
	static Path resetToDefaults() {
		KumoeConfig.save();
		Path backup = ConfigMigration.backup(configFile(), "before-reset");
		KumoeConfig cfg = KumoeConfig.get();
		cfg.settings.clear();
		cfg.features.clear();
		Settings.reloadAll();
		Features.applyAll();
		KumoeConfig.save();
		ThemeManager.apply();
		return backup;
	}

	static int importJson(String text) {
		JsonObject o;
		try {
			JsonElement e = JsonParser.parseString(text == null ? "" : text.trim());
			if (!e.isJsonObject()) throw new IllegalArgumentException();
			o = e.getAsJsonObject();
		} catch (RuntimeException e) {
			throw new IllegalArgumentException("Not a Kumoe config (invalid JSON).");
		}
		if (!o.has("settings") && !o.has("features")) throw new IllegalArgumentException("Not a Kumoe config (no settings found).");
		int version = o.has("configVersion") && o.get("configVersion").isJsonPrimitive() ? o.get("configVersion").getAsInt() : 0;
		if (version > ConfigMigration.CURRENT) throw new IllegalArgumentException("Config is from a newer Kumoe version.");

		var settings = new LinkedHashMap<String, JsonElement>();
		var features = new LinkedHashMap<String, Boolean>();
		if (o.has("settings") && o.get("settings").isJsonObject()) {
			o.getAsJsonObject("settings").entrySet().forEach(en -> settings.put(en.getKey(), en.getValue()));
		}
		if (o.has("features") && o.get("features").isJsonObject()) {
			o.getAsJsonObject("features").entrySet().forEach(en -> {
				if (en.getValue().isJsonPrimitive() && en.getValue().getAsJsonPrimitive().isBoolean()) {
					features.put(en.getKey(), en.getValue().getAsBoolean());
				}
			});
		}

		ConfigMigration.backup(configFile(), "before-import");
		KumoeConfig cfg = KumoeConfig.get();
		cfg.settings.clear();
		cfg.settings.putAll(settings);
		cfg.features.clear();
		cfg.features.putAll(features);
		Settings.reloadAll();
		Features.applyAll();
		KumoeConfig.save();
		ThemeManager.apply();
		return settings.size() + features.size();
	}
}
