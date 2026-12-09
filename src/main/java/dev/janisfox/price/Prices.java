package dev.janisfox.price;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.config.CoreSettings;
import dev.janisfox.economy.ValueSettings;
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

	/**
	 * Average auction sale price over a period.
	 *
	 * @param price  average sale price
	 * @param volume number of sales in the period (0 if the source does not say)
	 */
	public record Average(double price, double volume) {}

	private static volatile Map<String, BazaarPrice> bazaar = Map.of();
	private static volatile Map<String, Double> lowestBin = Map.of();
	private static volatile Map<String, Double> npc = Map.of();
	private static volatile long averagesWanted;
	/** Gemstone slot unlock costs per item id and slot key ({@code "JASPER_0"}), from the items endpoint. */
	private static volatile Map<String, Map<String, List<SlotCost>>> gemSlots = Map.of();

	/**
	 * One part of a gemstone slot unlock cost: {@code coins} coins, or {@code amount} of item {@code itemId}.
	 *
	 * @param itemId null for a coin cost
	 */
	public record SlotCost(String itemId, double amount, double coins) {}
	private static volatile Map<String, Average> avg3 = Map.of();
	private static volatile Map<String, Average> avg7 = Map.of();

	private static final Source BAZAAR = new Source("Bazaar");
	private static final Source BIN = new Source("Lowest BIN");
	private static final Source NPC = new Source("NPC");
	private static final Source AVG3 = new Source("3-day average");
	private static final Source AVG7 = new Source("7-day average");
	/** Community endpoint, e.g. {@code {"HYPERION": {"price": 1.2e9, "count": 14.0}}}. */
	private static final String AVG3_URL = "https://moulberry.codes/auction_averages/3day.json";
	private static final String AVG7_URL = "https://moulberry.codes/auction_averages/7day.json";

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

	/** Every lowest BIN price by auction key (read-only). */
	public static Map<String, Double> lowestBins() {
		return lowestBin;
	}

	/** Asks for the 3 / 7-day averages to be downloaded for the next ten minutes even if no value feature needs them. */
	public static void wantAverages() {
		averagesWanted = System.currentTimeMillis();
	}

	public static Double npcSell(String id) {
		return id == null ? null : npc.get(id);
	}

	/** Unlock cost of gemstone slot {@code slotKey} (e.g. {@code "COMBAT_0"}) of item {@code id}; empty if free or unknown. */
	public static List<SlotCost> gemSlotCost(String id, String slotKey) {
		if (id == null || slotKey == null) return List.of();
		Map<String, List<SlotCost>> slots = gemSlots.get(id);
		return slots == null ? List.of() : slots.getOrDefault(slotKey, List.of());
	}

	/** Average sale price of an auction item over 3 or 7 days, or null when unknown or not downloaded. */
	public static Average average(String key, int days) {
		if (key == null) return null;
		return (days >= 7 ? avg7 : avg3).get(key);
	}

	/**
	 * Price of an auction item under the configured basis ({@link ValueSettings#BASIS}): the 3 / 7-day average if
	 * chosen and known, else the lowest BIN. Null when neither is known.
	 */
	public static Double binPrice(String key) {
		if (key == null) return null;
		ValueSettings.Basis basis = ValueSettings.BASIS.get();
		if (basis == ValueSettings.Basis.MEDIAN) {
			Double bin = lowestBin.get(key);
			Average a3 = avg3.get(key), a7 = avg7.get(key);
			double[] v = new double[3];
			int n = 0;
			if (bin != null && bin > 0) v[n++] = bin;
			if (a3 != null && a3.price() > 0) v[n++] = a3.price();
			if (a7 != null && a7.price() > 0) v[n++] = a7.price();
			if (n == 0) return bin;
			if (n == 1) return v[0];
			if (n == 2) return (v[0] + v[1]) / 2;
			return Math.max(Math.min(v[0], v[1]), Math.min(Math.max(v[0], v[1]), v[2]));
		}
		if (basis != ValueSettings.Basis.LOWEST_BIN) {
			Average a = (basis == ValueSettings.Basis.AVG_7D ? avg7 : avg3).get(key);
			if (a != null && a.price() > 0) return a.price();
		}
		return lowestBin.get(key);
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
		if (ValueSettings.needsAverages() || System.currentTimeMillis() - averagesWanted < 600_000) {
			Duration avgInterval = interval.compareTo(Duration.ofMinutes(30)) > 0 ? interval : Duration.ofMinutes(30);
			AVG3.fetch(AVG3_URL, avgInterval, force, Prices::parseAverages, m -> avg3 = m);
			AVG7.fetch(AVG7_URL, avgInterval.multipliedBy(2), force, Prices::parseAverages, m -> avg7 = m);
		}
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

	/** Entries are objects with {@code price} / {@code count}, or plain numbers. */
	private static Map<String, Average> parseAverages(JsonElement json) {
		JsonObject root = json.getAsJsonObject();
		Map<String, Average> out = new HashMap<>(root.size() * 2);
		for (Map.Entry<String, JsonElement> e : root.entrySet()) {
			JsonElement v = e.getValue();
			if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber()) {
				out.put(e.getKey(), new Average(v.getAsDouble(), 0));
			} else if (v.isJsonObject() && v.getAsJsonObject().has("price")) {
				JsonObject o = v.getAsJsonObject();
				double count = o.has("count") ? o.get("count").getAsDouble() : 0;
				out.put(e.getKey(), new Average(o.get("price").getAsDouble(), count));
			}
		}
		return out;
	}

	private static Map<String, Double> parseNpc(JsonElement json) {
		JsonObject root = json.getAsJsonObject();
		if (!root.has("success") || !root.get("success").getAsBoolean()) throw new IllegalStateException("success=false");
		Map<String, Double> out = new HashMap<>();
		Map<String, Map<String, List<SlotCost>>> gems = new HashMap<>();
		for (JsonElement el : root.getAsJsonArray("items")) {
			JsonObject item = el.getAsJsonObject();
			if (item.has("id") && item.has("npc_sell_price")) {
				out.put(item.get("id").getAsString(), item.get("npc_sell_price").getAsDouble());
			}
			if (item.has("id") && item.has("gemstone_slots") && item.get("gemstone_slots").isJsonArray()) {
				Map<String, List<SlotCost>> slots = parseGemSlots(item.getAsJsonArray("gemstone_slots"));
				if (!slots.isEmpty()) gems.put(item.get("id").getAsString(), slots);
			}
		}
		gemSlots = Map.copyOf(gems);
		return out;
	}

	/**
	 * {@code [{"slot_type": "JASPER", "costs": [{"type": "COINS", "coins": 250000},
	 * {"type": "ITEM", "item_id": "FINE_JASPER_GEM", "amount": 20}]}, ...]}: slots are keyed {@code TYPE_n}, n counting
	 * per type. Slots without costs are unlocked from the start and left out.
	 */
	private static Map<String, List<SlotCost>> parseGemSlots(JsonArray array) {
		Map<String, List<SlotCost>> out = new HashMap<>();
		Map<String, Integer> index = new HashMap<>();
		for (JsonElement el : array) {
			if (!el.isJsonObject()) continue;
			JsonObject slot = el.getAsJsonObject();
			if (!slot.has("slot_type")) continue;
			String type = slot.get("slot_type").getAsString();
			int n = index.merge(type, 1, Integer::sum) - 1;
			if (!slot.has("costs") || !slot.get("costs").isJsonArray()) continue;
			List<SlotCost> costs = new ArrayList<>();
			for (JsonElement c : slot.getAsJsonArray("costs")) {
				if (!c.isJsonObject()) continue;
				JsonObject o = c.getAsJsonObject();
				String kind = o.has("type") ? o.get("type").getAsString() : "";
				if (kind.equals("COINS") && o.has("coins")) costs.add(new SlotCost(null, 0, o.get("coins").getAsDouble()));
				else if (kind.equals("ITEM") && o.has("item_id")) {
					costs.add(new SlotCost(o.get("item_id").getAsString(), o.has("amount") ? o.get("amount").getAsDouble() : 1, 0));
				}
			}
			if (!costs.isEmpty()) out.put(type + "_" + n, List.copyOf(costs));
		}
		return out;
	}
}
