package dev.janisfox.hudwidgets;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import dev.janisfox.util.TextUtil;

/**
 * Current mayor and minister from the public Hypixel election endpoint (no API key). Fetched lazily with a long cache
 * age; a failed request is retried after five minutes.
 *
 * <p>Read API for other workstreams (all lock-free reads, call {@link #ensureLoaded()} first, e.g. from a tick):
 * {@link #mayor()}, {@link #minister()}, {@link #mayorPerks()}, {@link #ministerPerk()}, {@link #electionOpen()},
 * {@link #loaded()}.
 */
public final class MayorInfo {
	/** A perk with its description (Hypixel color codes removed). */
	public record Perk(String name, String description) {}

	private static final String URL = "https://api.hypixel.net/v2/resources/skyblock/election";
	private static final Duration MAX_AGE = Duration.ofHours(1);
	private static final long RETRY_MS = 5 * 60_000L;

	private static volatile String mayor = "";
	private static volatile String minister = "";
	private static volatile List<Perk> mayorPerks = List.of();
	private static volatile Perk ministerPerk;
	private static volatile boolean electionOpen;
	private static volatile boolean loaded;
	private static volatile boolean loading;
	private static long nextTry;

	private MayorInfo() {}

	/** Name of the current mayor, empty until loaded. */
	public static String mayor() { return mayor; }
	/** Name of the current minister, empty if none or not loaded. */
	public static String minister() { return minister; }
	/** Perks of the current mayor (up to 3 for most, more for Jerry), empty until loaded. */
	public static List<Perk> mayorPerks() { return mayorPerks; }
	/** The minister's single perk, or null. */
	public static Perk ministerPerk() { return ministerPerk; }
	/** True while the API lists a running election (voting open). */
	public static boolean electionOpen() { return electionOpen; }
	public static boolean loaded() { return loaded; }

	/** True if the mayor or the minister has a perk with this name (case-insensitive). False until loaded. */
	public static boolean hasPerk(String name) {
		for (Perk p : mayorPerks) if (p.name().equalsIgnoreCase(name)) return true;
		Perk m = ministerPerk;
		return m != null && m.name().equalsIgnoreCase(name);
	}

	/** True if any mayor / minister perk name or description contains {@code text} (case-insensitive). */
	public static boolean perkMentions(String text) {
		String t = text.toLowerCase(java.util.Locale.ROOT);
		for (Perk p : mayorPerks) if (mentions(p, t)) return true;
		Perk m = ministerPerk;
		return m != null && mentions(m, t);
	}

	private static boolean mentions(Perk p, String lower) {
		return p.name().toLowerCase(java.util.Locale.ROOT).contains(lower)
			|| p.description().toLowerCase(java.util.Locale.ROOT).contains(lower);
	}

	/** Starts a fetch if there is no data yet and none is running. Call from the client thread, cheap when idle. */
	public static void ensureLoaded() {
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
		JsonObject min = m.has("minister") && m.get("minister").isJsonObject() ? m.getAsJsonObject("minister") : null;
		minister = min == null ? "" : str(min, "name");
		ministerPerk = min != null && min.has("perk") && min.get("perk").isJsonObject() ? perk(min.getAsJsonObject("perk")) : null;
		List<Perk> perks = new ArrayList<>();
		if (m.has("perks") && m.get("perks").isJsonArray()) {
			for (JsonElement el : m.getAsJsonArray("perks")) {
				if (el.isJsonObject()) perks.add(perk(el.getAsJsonObject()));
			}
		}
		mayorPerks = List.copyOf(perks);
		electionOpen = root.has("current") && root.get("current").isJsonObject();
		loaded = true;
	}

	private static Perk perk(JsonObject o) {
		return new Perk(str(o, "name"), TextUtil.strip(str(o, "description")));
	}

	private static String str(JsonObject o, String key) {
		return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
	}
}
