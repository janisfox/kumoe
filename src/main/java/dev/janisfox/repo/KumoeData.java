package dev.janisfox.repo;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.janisfox.Kumoe;

/**
 * Kumoe's own data files: {@code data/<path>} in the mod's GitHub repo. The jar ships the version it was built with
 * ({@code /assets/kumoe/data/<path>}); {@link RemoteData} fetches the current one from GitHub, so fixes reach players
 * without a mod release. Every file has a top-level integer {@code "revision"}: a download is only used when its
 * revision is higher than the one already delivered (so an older cached download never replaces a newer jar).
 *
 * <p>{@code onLoad} runs on the client thread: once with the bundled copy during {@link #json}, then again for each
 * newer revision. Files without a {@code revision} count as revision 0.
 */
public final class KumoeData {
	private KumoeData() {}

	public static void json(String path, Consumer<JsonElement> onLoad) {
		int[] delivered = {Integer.MIN_VALUE};
		JsonElement bundled = bundled(path);
		if (bundled != null) {
			delivered[0] = revision(bundled);
			accept(path, bundled, onLoad);
		}
		RemoteData.json(RemoteData.Source.KUMOE, path, json -> {
			int rev = revision(json);
			if (rev <= delivered[0]) return;
			delivered[0] = rev;
			accept(path, json, onLoad);
		});
	}

	/** The copy inside the jar, or null if the jar has none. */
	public static JsonElement bundled(String path) {
		try (InputStream in = KumoeData.class.getResourceAsStream("/assets/kumoe/data/" + path)) {
			if (in == null) return null;
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
		} catch (Exception e) {
			Kumoe.LOGGER.warn("Bundled data {} is not readable: {}", path, e.toString());
			return null;
		}
	}

	public static int revision(JsonElement json) {
		if (!json.isJsonObject()) return 0;
		JsonObject o = json.getAsJsonObject();
		return o.has("revision") && o.get("revision").isJsonPrimitive() ? o.get("revision").getAsInt() : 0;
	}

	private static void accept(String path, JsonElement json, Consumer<JsonElement> onLoad) {
		try {
			onLoad.accept(json);
		} catch (RuntimeException e) {
			Kumoe.LOGGER.warn("Data {} (revision {}) could not be used: {}", path, revision(json), e.toString());
		}
	}
}
