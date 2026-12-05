package dev.janisfox.farming;

import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import dev.janisfox.price.Prices;
import dev.janisfox.util.TextUtil;

/**
 * Display name to SkyBlock item id index, built from the Hypixel items resource ({@link Prices#ITEMS_URL}, the same
 * cached response the NPC prices use). Item names in visitor lore ("Enchanted Hay Bale") are mapped through it; when
 * the index isn't loaded yet, or a name is missing, the name is guessed as {@code UPPER_SNAKE_CASE} and accepted only
 * if the Bazaar knows that id.
 */
public final class ItemNames {
	private static volatile Map<String, String> byName = Map.of();
	private static volatile boolean loading;
	private static volatile long lastTry;

	private ItemNames() {}

	/** Starts (or retries after a minute) loading the index; cheap to call often. */
	public static void ensureLoaded() {
		if (!byName.isEmpty() || loading || System.currentTimeMillis() - lastTry < 60_000) return;
		loading = true;
		lastTry = System.currentTimeMillis();
		Http.getJson(Prices.ITEMS_URL, Duration.ofHours(6)).whenComplete((json, err) -> {
			loading = false;
			if (err != null) {
				Kumoe.LOGGER.warn("Farming: item name index unavailable: {}", err.toString());
				return;
			}
			try {
				byName = parse(json);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.warn("Farming: bad items response: {}", e.toString());
			}
		});
	}

	private static Map<String, String> parse(JsonElement json) {
		Map<String, String> out = new HashMap<>();
		for (JsonElement el : json.getAsJsonObject().getAsJsonArray("items")) {
			JsonObject item = el.getAsJsonObject();
			if (!item.has("id") || !item.has("name")) continue;
			out.putIfAbsent(key(item.get("name").getAsString()), item.get("id").getAsString());
		}
		return out;
	}

	private static String key(String name) {
		return TextUtil.clean(name).toLowerCase(Locale.ROOT);
	}

	/** Item id for a display name, or null if unknown. */
	public static String idOf(String displayName) {
		String id = byName.get(key(displayName));
		if (id != null) return id;
		String guess = TextUtil.clean(displayName).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");
		return Prices.bazaar(guess) != null || Prices.lowestBin(guess) != null ? guess : null;
	}
}
