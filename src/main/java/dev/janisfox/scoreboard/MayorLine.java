package dev.janisfox.scoreboard;

import java.time.Duration;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;

/** Current mayor and minister from the public election endpoint, fetched lazily and cached. */
final class MayorLine {
	private static final String URL = "https://api.hypixel.net/v2/resources/skyblock/election";
	private static final Duration MAX_AGE = Duration.ofHours(1);
	private static final long RETRY_MS = 5 * 60_000L;

	private static String text = "";
	private static boolean loaded, loading;
	private static long nextTry;

	private MayorLine() {}

	/** {@code "Foxy (Minister: Diana)"}, or empty while unknown. Starts the fetch on first use. */
	static String text() {
		if (!loaded && !loading && System.currentTimeMillis() >= nextTry) {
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
		return text;
	}

	private static void parse(JsonElement json) {
		JsonObject mayor = json.getAsJsonObject().getAsJsonObject("mayor");
		String name = mayor.get("name").getAsString();
		String minister = mayor.has("minister") && mayor.get("minister").isJsonObject()
			? mayor.getAsJsonObject("minister").get("name").getAsString() : "";
		text = minister.isEmpty() ? name : name + " (Minister: " + minister + ")";
		loaded = true;
	}
}
