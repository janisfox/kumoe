package dev.janisfox.hudwidgets;

import java.time.Duration;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;

/**
 * Current mayor and minister from the public Hypixel election endpoint (no API key). Fetched lazily with a long cache
 * age; a failed request is retried after five minutes.
 */
final class MayorInfo {
	private static final String URL = "https://api.hypixel.net/v2/resources/skyblock/election";
	private static final Duration MAX_AGE = Duration.ofHours(1);
	private static final long RETRY_MS = 5 * 60_000L;

	private static String mayor = "";
	private static String minister = "";
	private static boolean electionOpen;
	private static boolean loaded;
	private static boolean loading;
	private static long nextTry;

	private MayorInfo() {}

	static String mayor() { return mayor; }
	static String minister() { return minister; }
	/** True while the API lists a running election (voting open). */
	static boolean electionOpen() { return electionOpen; }
	static boolean loaded() { return loaded; }

	/** Starts a fetch if there is no data yet and none is running. Call from the client thread, cheap when idle. */
	static void ensureLoaded() {
		if (loaded || loading || System.currentTimeMillis() < nextTry) return;
		loading = true;
		Http.getJson(URL, MAX_AGE).whenCompleteAsync((json, error) -> {
			loading = false;
			if (error != null) {
				nextTry = System.currentTimeMillis() + RETRY_MS;
				Kumoe.LOGGER.warn("Failed to fetch the SkyBlock election: {}", error.toString());
				return;
			}
			try {
				parse(json);
			} catch (RuntimeException e) {
				nextTry = System.currentTimeMillis() + RETRY_MS;
				Kumoe.LOGGER.warn("Unexpected election response", e);
			}
		}, Http.CLIENT_THREAD);
	}

	private static void parse(JsonElement json) {
		JsonObject root = json.getAsJsonObject();
		JsonObject m = root.has("mayor") && root.get("mayor").isJsonObject() ? root.getAsJsonObject("mayor") : null;
		if (m == null) throw new IllegalStateException("no mayor in response");
		mayor = str(m, "name");
		minister = m.has("minister") && m.get("minister").isJsonObject() ? str(m.getAsJsonObject("minister"), "name") : "";
		electionOpen = root.has("current") && root.get("current").isJsonObject();
		loaded = true;
	}

	private static String str(JsonObject o, String key) {
		return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
	}
}
