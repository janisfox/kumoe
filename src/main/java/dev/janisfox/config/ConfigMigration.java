package dev.janisfox.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Consumer;

import com.google.gson.JsonElement;

import dev.janisfox.Kumoe;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Brings an older {@code config.json} up to date. The file carries a {@link KumoeConfig#configVersion}; every
 * migrator in {@link #MIGRATORS} runs once, in order, for the versions above the stored one. Before anything is
 * changed the old file is copied to {@code config/kumoe/backups/}.
 *
 * <p>To rename a setting or feature in a later release, append a migrator that calls {@link #renameSetting} /
 * {@link #renameFeature}; never edit or reorder the existing entries.
 */
public final class ConfigMigration {
	/** Index 0 migrates version 0 to 1, index 1 migrates 1 to 2, and so on. */
	private static final List<Consumer<KumoeConfig>> MIGRATORS = List.of(
		// 0 -> 1: stamp the version; the pre-settings theme / price fields are handled by KumoeConfig itself.
		cfg -> {}
	);

	/** Version written by this build. */
	public static final int CURRENT = MIGRATORS.size();

	private static boolean fresh;

	private ConfigMigration() {}

	/** True if this run started without any config file (a first launch). */
	public static boolean wasFresh() {
		return fresh;
	}

	/**
	 * Called by {@link KumoeConfig#load()} after reading the file.
	 *
	 * @param existed whether a config file was present on disk
	 */
	static void run(KumoeConfig cfg, Path file, boolean existed) {
		fresh = !existed;
		int from = Math.max(0, cfg.configVersion);
		if (from > CURRENT) {
			Kumoe.LOGGER.warn("Config version {} is newer than this build ({}); leaving it untouched", from, CURRENT);
			return;
		}
		if (from == CURRENT) return;
		if (existed) backup(file, "v" + from);
		for (int v = from; v < CURRENT; v++) {
			try {
				MIGRATORS.get(v).accept(cfg);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.error("Config migration {} -> {} failed", v, v + 1, e);
			}
		}
		cfg.configVersion = CURRENT;
		if (existed) KumoeConfig.save();
	}

	/** Copies {@code file} into the backups folder as {@code config-<tag>-<timestamp>.json}. Returns the copy or null. */
	public static Path backup(Path file, String tag) {
		if (!Files.isRegularFile(file)) return null;
		try {
			Path dir = backupDir();
			Files.createDirectories(dir);
			String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
			Path target = dir.resolve("config-" + tag + "-" + stamp + ".json");
			Files.copy(file, target);
			return target;
		} catch (IOException e) {
			Kumoe.LOGGER.warn("Could not back up {}", file, e);
			return null;
		}
	}

	public static Path backupDir() {
		return FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID).resolve("backups");
	}

	/** Moves the stored value of setting {@code from} to {@code to} (unless {@code to} is already set). */
	public static void renameSetting(KumoeConfig cfg, String from, String to) {
		JsonElement value = cfg.settings.remove(from);
		if (value != null) cfg.settings.putIfAbsent(to, value);
	}

	/** Moves the stored state of feature {@code from} to {@code to} (unless {@code to} is already set). */
	public static void renameFeature(KumoeConfig cfg, String from, String to) {
		Boolean value = cfg.features.remove(from);
		if (value != null) cfg.features.putIfAbsent(to, value);
	}
}
