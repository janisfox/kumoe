package dev.janisfox.price;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.config.CoreSettings;
import dev.janisfox.feature.Features;
import dev.janisfox.net.Http;
import dev.janisfox.skyblock.SkyBlock;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * Market prices, refreshed in the background while on Hypixel:
 *
 * <ul>
 *   <li>Bazaar: Hypixel {@code /v2/skyblock/bazaar}, every {@link CoreSettings#PRICE_REFRESH_MINUTES}.</li>
 *   <li>Lowest BIN: a community endpoint in NEU key format ({@link CoreSettings#PRICE_BIN_URL}),
 *       same interval.</li>
 *   <li>NPC sell prices: Hypixel {@code /v2/resources/skyblock/items}, every {@value #NPC_REFRESH_HOURS} hours.</li>
 *   <li>Recipes for craft costs: the NEU repo, checked every {@value #NPC_REFRESH_HOURS} hours (see {@link Recipes}).</li>
 * </ul>
 *
 * Lookups are lock-free map reads, safe from the render thread. Missing prices return null.
 */
public final class Prices {
	public static final String BAZAAR_URL = "https://api.hypixel.net/v2/skyblock/bazaar";
	public static final String ITEMS_URL = "https://api.hypixel.net/v2/resources/skyblock/items";
	private static final int NPC_REFRESH_HOURS = 6;
	private static final int CHECK_INTERVAL_TICKS = 20;

	/**
	 * Top of the Bazaar order book. The best buy order equals {@link #instantSell} and the best sell
	 * offer equals {@link #instantBuy}; placing an order means bidding 0.1 coins past them.
	 *
	 * @param instantBuy  what one unit costs to buy now (lowest sell offer)
	 * @param instantSell what one unit sells for now (highest buy order)
	 */
	public record BazaarPrice(double instantBuy, double instantSell) {}

	private static volatile Map<String, BazaarPrice> bazaar = Map.of();
	private static volatile Map<String, Double> lowestBin = Map.of();
	private static volatile Map<String, Double> npc = Map.of();

	private static final Source BAZAAR = new Source("Bazaar");
	private static final Source BIN = new Source("Lowest BIN");
	private static final Source NPC = new Source("NPC");

	private static int ticks;
	private static volatile long stamp;

	private Prices() {}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < CHECK_INTERVAL_TICKS) return;
			ticks = 0;
			if (SkyBlock.onHypixel() && PriceTooltip.anyEnabled()) refresh(false);
		});
	}

	// ---------------------------------------------------------------- lookups

	public static BazaarPrice bazaar(String productId) {
		return productId == null ? null : bazaar.get(productId);
	}

	public static Double lowestBin(String key) {
		return key == null ? null : lowestBin.get(key);
	}

	public static Double npcSell(String id) {
		return id == null ? null : npc.get(id);
	}

	/** Changes whenever any price map is replaced. Use it to invalidate derived caches. */
	public static long stamp() { return stamp; }

	public static int bazaarCount() { return bazaar.size(); }
	public static int lowestBinCount() { return lowestBin.size(); }
	public static int npcCount() { return npc.size(); }

	/** Time since the last successful Bazaar fetch, or null if never. */
	public static Duration bazaarAge() { return Http.age(BAZAAR_URL); }
	public static Duration lowestBinAge() { return Http.age(binUrl()); }
	public static Duration npcAge() { return Http.age(ITEMS_URL); }

	public static String lastError() {
		StringBuilder sb = new StringBuilder();
		for (Source s : new Source[] {BAZAAR, BIN, NPC}) {
			if (s.error != null) sb.append(sb.isEmpty() ? "" : "; ").append(s.name).append(": ").append(s.error);
		}
		return sb.toString();
	}

	// ---------------------------------------------------------------- fetching

	/** Fetches every source that is due. With {@code force}, ignores the interval and cache. */
	public static void refresh(boolean force) {
		Duration interval = Duration.ofMinutes(Math.max(1, CoreSettings.PRICE_REFRESH_MINUTES.get()));
		String binUrl = binUrl();
		if (force) {
			Http.invalidate(BAZAAR_URL);
			Http.invalidate(binUrl);
			Http.invalidate(ITEMS_URL);
		}
		BAZAAR.fetch(BAZAAR_URL, interval, force, Prices::parseBazaar, m -> bazaar = m);
		BIN.fetch(binUrl, interval, force, Prices::parseLowestBin, m -> lowestBin = m);
		NPC.fetch(ITEMS_URL, Duration.ofHours(NPC_REFRESH_HOURS), force, Prices::parseNpc, m -> npc = m);
		if (Features.PRICE_CRAFT.isEnabled()) Recipes.refresh(Duration.ofHours(NPC_REFRESH_HOURS), force);
	}

	private static String binUrl() {
		return CoreSettings.PRICE_BIN_URL.get();
	}

	/** One endpoint: remembers when it was last tried so failures don't retry every second. */
	private static final class Source {
		final String name;
		volatile long lastAttempt;
		volatile boolean inFlight;
		volatile String error;

		Source(String name) {
			this.name = name;
		}

		<T> void fetch(String url, Duration interval, boolean force, Function<JsonElement, Map<String, T>> parse,
				Consumer<Map<String, T>> store) {
			long now = System.currentTimeMillis();
			if (inFlight || (!force && now - lastAttempt < interval.toMillis())) return;
			lastAttempt = now;
			inFlight = true;
			// A little under the interval so a due refresh always hits the network.
			Duration maxAge = interval.minusSeconds(5);
			Http.getJson(url, maxAge)
				.thenApply(parse)
				.whenComplete((map, e) -> {
					inFlight = false;
					if (e != null) {
						error = e.getCause() != null ? e.getCause().getMessage() : e.getMessage();
						Kumoe.LOGGER.warn("{} price fetch failed: {}", name, error);
					} else if (map.isEmpty()) {
						error = "empty response";
					} else {
						error = null;
						store.accept(Map.copyOf(map));
						stamp++;
					}
				});
		}
	}

	// ---------------------------------------------------------------- parsing

	private static Map<String, BazaarPrice> parseBazaar(JsonElement json) {
		JsonObject root = json.getAsJsonObject();
		if (!root.has("success") || !root.get("success").getAsBoolean()) throw new IllegalStateException("success=false");
		JsonObject products = root.getAsJsonObject("products");
		Map<String, BazaarPrice> out = new HashMap<>(products.size() * 2);
		for (Map.Entry<String, JsonElement> e : products.entrySet()) {
			JsonObject p = e.getValue().getAsJsonObject();
			JsonObject quick = p.has("quick_status") ? p.getAsJsonObject("quick_status") : new JsonObject();
			// Hypixel's naming is from the order's side: buy_summary lists sell offers (what instant buy
			// pays), sell_summary lists buy orders (what instant sell gets).
			double buy = top(p, "buy_summary", quick, "buyPrice");
			double sell = top(p, "sell_summary", quick, "sellPrice");
			if (buy > 0 || sell > 0) out.put(e.getKey(), new BazaarPrice(buy, sell));
		}
		return out;
	}

	private static double top(JsonObject product, String summary, JsonObject quick, String fallback) {
		if (product.has(summary)) {
			JsonArray arr = product.getAsJsonArray(summary);
			if (!arr.isEmpty()) return arr.get(0).getAsJsonObject().get("pricePerUnit").getAsDouble();
		}
		return quick.has(fallback) ? quick.get(fallback).getAsDouble() : 0;
	}

	private static Map<String, Double> parseLowestBin(JsonElement json) {
		JsonObject root = json.getAsJsonObject();
		Map<String, Double> out = new HashMap<>(root.size() * 2);
		for (Map.Entry<String, JsonElement> e : root.entrySet()) {
			if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) {
				out.put(e.getKey(), e.getValue().getAsDouble());
			}
		}
		return out;
	}

	private static Map<String, Double> parseNpc(JsonElement json) {
		JsonObject root = json.getAsJsonObject();
		if (!root.has("success") || !root.get("success").getAsBoolean()) throw new IllegalStateException("success=false");
		Map<String, Double> out = new HashMap<>();
		for (JsonElement el : root.getAsJsonArray("items")) {
			JsonObject item = el.getAsJsonObject();
			if (item.has("id") && item.has("npc_sell_price")) {
				out.put(item.get("id").getAsString(), item.get("npc_sell_price").getAsDouble());
			}
		}
		return out;
	}
}
