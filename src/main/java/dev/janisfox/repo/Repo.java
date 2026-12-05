package dev.janisfox.repo;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import net.fabricmc.loader.api.FabricLoader;

/**
 * The NotEnoughUpdates item repo, downloaded once and shared by every feature that needs item names, recipes or
 * constants ({@link RepoItems}, {@link RepoRecipes}, {@link RepoConstants}).
 *
 * <p>The repo archive (~20 MB) is unpacked to {@code config/kumoe/repo/} (only {@code items/} and {@code constants/}).
 * On startup the unpacked copy is loaded, then GitHub is asked for the latest commit, at most every
 * {@value #CHECK_HOURS} hours (the time of the last check is remembered in {@code repo/meta.json}); the archive is
 * downloaded again only if the commit changed. Loading and downloading run off the client thread; the data objects
 * are replaced wholesale when loading is done, so readers never see a half-built state.
 */
public final class Repo {
	private static final String REPO = "NotEnoughUpdates/NotEnoughUpdates-REPO";
	private static final String COMMIT_URL = "https://api.github.com/repos/" + REPO + "/commits/master";
	private static final int CHECK_HOURS = 6;

	private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

	private static volatile String commit = "";
	private static volatile long checkedAt;
	private static volatile boolean loading;
	private static volatile boolean ready;
	private static volatile String error;
	private static volatile int version;
	private static boolean initialized;

	private Repo() {}

	/** Loads the unpacked copy (if any) and checks for a newer commit when due. Called once from {@code KumoeClient}. */
	public static void init() {
		if (initialized) return;
		initialized = true;
		refresh(false);
	}

	// ---------------------------------------------------------------- status

	/** True once a copy of the repo is loaded into {@link RepoItems}, {@link RepoRecipes} and {@link RepoConstants}. */
	public static boolean ready() { return ready; }
	public static boolean loading() { return loading; }
	/** Commit sha of the loaded copy, empty if none. */
	public static String commit() { return commit; }
	/** Last error message of an update attempt, or null. */
	public static String error() { return error; }
	/** Increases whenever new data was loaded; lets caches know when to rebuild. */
	public static int version() { return version; }

	/** Called on the loading thread whenever new data finished loading (also for the first load). */
	public static void onLoaded(Runnable listener) {
		LISTENERS.add(listener);
		if (ready) listener.run();
	}

	public static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID).resolve("repo");
	}

	// ---------------------------------------------------------------- refresh

	/**
	 * Loads the unpacked repo if nothing is loaded yet, then updates it if GitHub has a newer commit. Without
	 * {@code force} the commit is checked at most every {@value #CHECK_HOURS} hours.
	 */
	public static synchronized void refresh(boolean force) {
		if (loading) return;
		loading = true;

		CompletableFuture<Void> local = ready ? CompletableFuture.completedFuture(null) : CompletableFuture.runAsync(Repo::loadLocal);
		local.thenCompose(v -> {
			long now = System.currentTimeMillis();
			if (!force && ready && now - checkedAt < Duration.ofHours(CHECK_HOURS).toMillis()) {
				return CompletableFuture.completedFuture(null);
			}
			if (force) Http.invalidate(COMMIT_URL);
			return Http.getJson(COMMIT_URL, Duration.ofMinutes(1)).thenCompose(json -> {
				String sha = json.getAsJsonObject().get("sha").getAsString();
				checkedAt = System.currentTimeMillis();
				if (sha.equals(commit) && ready) {
					writeMeta(dir(), sha);
					return CompletableFuture.completedFuture(null);
				}
				Kumoe.LOGGER.info("Downloading NEU repo {}", sha);
				Path zip = dir().resolveSibling("repo.zip");
				String url = "https://github.com/" + REPO + "/archive/" + sha + ".zip";
				return Http.download(url, zip).thenAcceptAsync(file -> {
					unpack(file, sha);
					loadLocal();
				}).whenComplete((v2, e) -> {
					try {
						Files.deleteIfExists(zip);
					} catch (IOException ignored) {}
				});
			});
		}).whenComplete((v, e) -> {
			loading = false;
			if (e != null) {
				error = e.getCause() != null ? e.getCause().toString() : e.toString();
				Kumoe.LOGGER.warn("NEU repo update failed: {}", error);
			} else {
				error = null;
			}
		});
	}

	// ---------------------------------------------------------------- unpack

	/** Extracts {@code items/} and {@code constants/} of the archive into a fresh directory and swaps it in. */
	private static void unpack(Path zipFile, String sha) {
		Path target = dir();
		Path tmp = target.resolveSibling("repo.tmp");
		try {
			deleteTree(tmp);
			Files.createDirectories(tmp);
			try (ZipFile zip = new ZipFile(zipFile.toFile())) {
				Enumeration<? extends ZipEntry> entries = zip.entries();
				while (entries.hasMoreElements()) {
					ZipEntry entry = entries.nextElement();
					String name = entry.getName();
					int slash = name.indexOf('/'); // first segment is "NotEnoughUpdates-REPO-<sha>"
					if (entry.isDirectory() || slash < 0) continue;
					String rel = name.substring(slash + 1);
					if (!rel.endsWith(".json") || !(rel.startsWith("items/") || rel.startsWith("constants/"))) continue;
					Path out = tmp.resolve(rel).normalize();
					if (!out.startsWith(tmp)) continue; // zip slip guard
					Files.createDirectories(out.getParent());
					try (InputStream in = zip.getInputStream(entry)) {
						Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
					}
				}
			}
			writeMeta(tmp, sha);
			deleteTree(target);
			Files.move(tmp, target);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	private static void writeMeta(Path dir, String sha) {
		try {
			Files.createDirectories(dir);
			JsonObject meta = new JsonObject();
			meta.addProperty("commit", sha);
			meta.addProperty("checkedAt", checkedAt);
			Files.writeString(dir.resolve("meta.json"), meta.toString());
		} catch (IOException e) {
			Kumoe.LOGGER.warn("Could not save NEU repo metadata", e);
		}
	}

	private static void deleteTree(Path root) throws IOException {
		if (!Files.exists(root)) return;
		try (Stream<Path> walk = Files.walk(root)) {
			for (Path p : walk.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(p);
		}
	}

	// ---------------------------------------------------------------- load

	private static void loadLocal() {
		Path dir = dir();
		Path items = dir.resolve("items");
		if (!Files.isDirectory(items)) return;
		long start = System.currentTimeMillis();
		RepoItems.Builder itemBuilder = new RepoItems.Builder();
		RepoRecipes.Builder recipeBuilder = new RepoRecipes.Builder();
		try (Stream<Path> files = Files.list(items)) {
			for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".json")).toList()) {
				try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
					JsonElement el = JsonParser.parseReader(r);
					if (!el.isJsonObject()) continue;
					JsonObject item = el.getAsJsonObject();
					itemBuilder.read(item);
					recipeBuilder.read(item);
				} catch (RuntimeException | IOException e) {
					Kumoe.LOGGER.debug("Skipping {}: {}", file.getFileName(), e.toString());
				}
			}
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}

		String sha = "";
		Path meta = dir.resolve("meta.json");
		try {
			if (Files.exists(meta)) {
				JsonObject o = JsonParser.parseString(Files.readString(meta)).getAsJsonObject();
				if (o.has("commit")) sha = o.get("commit").getAsString();
				if (o.has("checkedAt")) checkedAt = o.get("checkedAt").getAsLong();
			}
		} catch (IOException | RuntimeException e) {
			Kumoe.LOGGER.debug("NEU repo metadata unreadable", e);
		}

		RepoItems.install(itemBuilder);
		RepoRecipes.install(recipeBuilder);
		RepoConstants.install(dir.resolve("constants"));
		commit = sha;
		ready = true;
		version++;
		Kumoe.LOGGER.info("Loaded NEU repo ({} items) in {} ms", RepoItems.count(), System.currentTimeMillis() - start);
		// The pre-repo/ cache of the old Recipes class is no longer used.
		try {
			Files.deleteIfExists(dir.resolveSibling("neu-repo.zip"));
			Files.deleteIfExists(dir.resolveSibling("neu-repo.commit"));
		} catch (IOException ignored) {}
		for (Runnable l : LISTENERS) {
			try {
				l.run();
			} catch (RuntimeException e) {
				Kumoe.LOGGER.error("Repo listener failed", e);
			}
		}
	}
}
