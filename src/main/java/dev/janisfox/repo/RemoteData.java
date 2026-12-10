package dev.janisfox.repo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import dev.janisfox.Kumoe;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.net.Http;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Community data files (waypoint lists, room data, quiz answers) that Kumoe does not ship: they are downloaded at
 * runtime from the original public GitHub repos and cached in {@code config/kumoe/remote/<source>/<path>}.
 *
 * <p>Sources (raw files only, the data stays the property of its authors under their licenses):
 * <ul>
 * <li>{@link Source#SKYBLOCKER}: https://github.com/SkyblockerMod/Skyblocker, branch {@code main}, LGPL-3.0</li>
 * <li>{@link Source#ODIN}: https://github.com/odtheking/Odin, branch {@code main}, BSD 3-Clause</li>
 * <li>{@link Source#KUMOE}: Kumoe's own data ({@code data/} in https://github.com/janisfox/kumoe): progression paths,
 * chat pattern fixes, Fetchur, block strengths, George's prices. Load these through {@code KumoeData}, which also
 * reads the copy bundled in the jar.</li>
 * </ul>
 *
 * <p>Behaviour: the cached copy (if any) is delivered first, then GitHub is asked for a newer one, at most once per
 * {@value #REFRESH_HOURS} hours per file (or when {@link #reloadAll()} is called). Downloads and parsing run off the
 * client thread; {@code onLoad} always runs on the client thread, once per successful load, so it may touch world
 * state. On a failed download the cached copy stays in use; with nothing cached, nothing is delivered and a warning
 * is logged. Nothing is fetched while {@link #ENABLED} is off (a cached copy is still used).
 *
 * <pre>{@code
 * RemoteData.json(RemoteData.Source.SKYBLOCKER,
 *     "src/main/resources/assets/skyblocker/crimson/kuudra/pearl_waypoints.json",
 *     json -> parse(json.getAsJsonObject()));
 * }</pre>
 */
public final class RemoteData {
	public enum Source {
		SKYBLOCKER("skyblocker", "SkyblockerMod/Skyblocker", "main"),
		ODIN("odin", "odtheking/Odin", "main"),
		/** Kumoe's own data: the {@code data/} folder of the mod's repo (also bundled in the jar, see {@code KumoeData}). */
		KUMOE("kumoe", "janisfox/kumoe", "main", "data/");

		final String dir, repo, branch, prefix;

		Source(String dir, String repo, String branch) {
			this(dir, repo, branch, "");
		}

		Source(String dir, String repo, String branch, String prefix) {
			this.dir = dir;
			this.repo = repo;
			this.branch = branch;
			this.prefix = prefix;
		}

		String url(String path) {
			return "https://raw.githubusercontent.com/" + repo + "/" + branch + "/" + prefix + path;
		}
	}

	public static final BoolSetting ENABLED = Settings.register(
		new BoolSetting("general.remote_data", Category.GENERAL, "Download community data (Skyblocker, Odin, Kumoe)", true)
			.description("Downloads waypoint lists and similar data files from the public Skyblocker, Odin and Kumoe data GitHub "
				+ "repos when a feature needs them (at most once a day), and keeps a copy in config/kumoe/remote/. "
				+ "Off means features using this data stay empty unless already cached (Kumoe's progression paths fall back "
				+ "to the copy bundled with the mod)."));

	private static final int REFRESH_HOURS = 24;
	private static final List<Entry> ENTRIES = new CopyOnWriteArrayList<>();

	private record Entry(Source source, String path, Consumer<JsonElement> listener) {}

	private RemoteData() {}

	/** Registers the setting; called once from {@code KumoeClient} before the config is applied. */
	public static void init() {}

	/**
	 * Loads {@code path} (relative to the repo root) of {@code source} as JSON and calls {@code onLoad} on the client
	 * thread: with the cached copy right away if there is one, and again if a download brought different content.
	 */
	public static void json(Source source, String path, Consumer<JsonElement> onLoad) {
		Entry entry = new Entry(source, path, onLoad);
		ENTRIES.add(entry);
		load(entry, false);
	}

	/** Downloads every requested file again now (ignores the daily limit). */
	public static void reloadAll() {
		for (Entry e : ENTRIES) load(e, true);
	}

	private static Path cacheFile(Entry e) {
		Path root = FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID).resolve("remote").resolve(e.source.dir);
		Path file = root.resolve(e.path).normalize();
		return file.startsWith(root) ? file : root.resolve("invalid.json");
	}

	private static void load(Entry e, boolean force) {
		CompletableFuture.runAsync(() -> {
			Path file = cacheFile(e);
			String cached = null;
			long age = Long.MAX_VALUE;
			try {
				if (Files.isRegularFile(file)) {
					cached = Files.readString(file, StandardCharsets.UTF_8);
					age = System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis();
					deliver(e, cached);
				}
			} catch (IOException | RuntimeException ex) {
				Kumoe.LOGGER.warn("Reading cached {} failed: {}", file, ex.toString());
				cached = null;
			}
			if (!ENABLED.get()) return;
			if (!force && cached != null && age < Duration.ofHours(REFRESH_HOURS).toMillis()) return;

			String url = e.source.url(e.path);
			String old = cached;
			Http.get(url, Duration.ZERO).whenComplete((body, err) -> {
				if (err != null) {
					Kumoe.LOGGER.warn("Downloading {} failed: {}", url, err.toString());
					return;
				}
				try {
					JsonParser.parseString(body); // never cache something that is not JSON
					Files.createDirectories(file.getParent());
					Files.writeString(file, body, StandardCharsets.UTF_8);
				} catch (IOException | RuntimeException ex) {
					Kumoe.LOGGER.warn("Saving {} failed: {}", url, ex.toString());
					return;
				}
				if (!body.equals(old)) deliver(e, body);
			});
		});
	}

	/** Parses off-thread, then hands the result to every listener on the client thread. */
	private static void deliver(Entry e, String body) {
		JsonElement json;
		try {
			json = JsonParser.parseString(body);
		} catch (RuntimeException ex) {
			Kumoe.LOGGER.warn("Remote data {} is not valid JSON: {}", e.path, ex.toString());
			return;
		}
		Http.CLIENT_THREAD.execute(() -> {
			try {
				e.listener.accept(json);
			} catch (RuntimeException ex) {
				Kumoe.LOGGER.warn("Remote data {} could not be used: {}", e.path, ex.toString());
			}
		});
	}
}
