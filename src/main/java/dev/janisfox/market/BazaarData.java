package dev.janisfox.market;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.config.CoreSettings;
import dev.janisfox.net.Http;
import dev.janisfox.price.Prices;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * The Bazaar feed with the extra fields {@link Prices} doesn't keep (weekly moved volume, order counts), plus item
 * display names and the lowest BIN key list (for tab completion).
 *
 * <p>Fetches {@link Prices#BAZAAR_URL} itself. {@link Http} caches by URL, so when {@link Prices} fetched it recently
 * this costs no request. Lookups are lock-free reads of an immutable map.
 */
public final class BazaarData {
	/**
	 * One Bazaar product.
	 *
	 * @param instantBuy    lowest sell offer: what buying now costs per unit
	 * @param instantSell   highest buy order: what selling now yields per unit
	 * @param buyMovingWeek units bought instantly in the last 7 days (fills sell offers)
	 * @param sellMovingWeek units sold instantly in the last 7 days (fills buy orders)
	 * @param buyOrders     number of buy orders
	 * @param sellOrders    number of sell offers
	 */
	public record Product(String id, double instantBuy, double instantSell, long buyMovingWeek, long sellMovingWeek,
			int buyOrders, int sellOrders) {
		public boolean hasBoth() {
			return instantBuy > 0 && instantSell > 0;
		}
	}

	private static final int CHECK_INTERVAL_TICKS = 40;

	private static volatile Map<String, Product> products = Map.of();
	private static volatile String[] productIds = new String[0];
	private static volatile Map<String, String> names = Map.of();
	private static volatile Map<String, String> idsByName = Map.of();
	private static volatile String[] binKeys = new String[0];
	private static volatile long stamp;
	private static volatile String error;
	private static volatile boolean loaded;

	private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
	private static long lastAttempt, lastNamesAttempt, lastBinAttempt;
	private static boolean inFlight;
	private static int ticks;

	private BazaarData() {}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < CHECK_INTERVAL_TICKS) return;
			ticks = 0;
			if (SkyBlock.onHypixel() && MarketSettings.needsBazaar()) refresh(false);
		});
	}

	// ---------------------------------------------------------------- lookups

	public static Product get(String id) {
		return id == null ? null : products.get(id);
	}

	public static Map<String, Product> all() {
		return products;
	}

	public static boolean isLoaded() {
		return loaded;
	}

	/** Changes whenever the Bazaar data is replaced. */
	public static long stamp() {
		return stamp;
	}

	public static String error() {
		return error;
	}

	/** Called on the client thread after every successful Bazaar refresh. */
	public static void onRefresh(Runnable listener) {
		LISTENERS.add(listener);
	}

	/** Sorted Bazaar product ids and lowest BIN keys (the latter once loaded). */
	public static String[] completionKeys() {
		ensureBinKeys();
		String[] a = productIds, b = binKeys;
		String[] out = Arrays.copyOf(a, a.length + b.length);
		System.arraycopy(b, 0, out, a.length, b.length);
		return out;
	}

	/** Whether {@code key} looks like a lowest BIN key we know. */
	public static boolean isBinKey(String key) {
		return Arrays.binarySearch(binKeys, key) >= 0;
	}

	/** In-game name of a Bazaar product ({@code "Enchanted Diamond"}), derived from the id when unknown. */
	public static String displayName(String id) {
		String n = names.get(id);
		return n != null ? n : prettify(id);
	}

	/** Bazaar product id for an in-game item name, or null. */
	public static String idForName(String name) {
		String key = normalize(name);
		String id = idsByName.get(key);
		if (id != null) return id;
		// Fallback: ids that are the name with underscores.
		String guess = key.toUpperCase(Locale.ROOT).replace(' ', '_');
		return products.containsKey(guess) ? guess : null;
	}

	public static String prettify(String id) {
		StringBuilder sb = new StringBuilder(id.length());
		boolean up = true;
		for (char c : id.toCharArray()) {
			if (c == '_') {
				sb.append(' ');
				up = true;
			} else {
				sb.append(up ? Character.toUpperCase(c) : Character.toLowerCase(c));
				up = false;
			}
		}
		return sb.toString();
	}

	private static String normalize(String name) {
		return TextUtil.strip(name).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
	}

	// ---------------------------------------------------------------- fetching

	/** Fetches if due (or {@code force}). Client thread. */
	public static void refresh(boolean force) {
		long now = System.currentTimeMillis();
		Duration interval = Duration.ofMinutes(Math.max(1, CoreSettings.PRICE_REFRESH_MINUTES.get()));
		ensureNames();
		if (inFlight || (!force && now - lastAttempt < interval.toMillis())) return;
		lastAttempt = now;
		inFlight = true;
		if (force) Http.invalidate(Prices.BAZAAR_URL);
		Http.getJson(Prices.BAZAAR_URL, interval.minusSeconds(5))
			.thenApply(BazaarData::parse)
			.whenCompleteAsync((map, e) -> {
				inFlight = false;
				if (e != null) {
					error = e.getCause() != null ? e.getCause().getMessage() : e.getMessage();
					Kumoe.LOGGER.warn("Bazaar market data fetch failed: {}", error);
					return;
				}
				error = null;
				products = map;
				String[] ids = map.keySet().toArray(new String[0]);
				Arrays.sort(ids);
				productIds = ids;
				loaded = true;
				stamp++;
				for (Runnable l : LISTENERS) {
					try {
						l.run();
					} catch (RuntimeException ex) {
						Kumoe.LOGGER.error("Bazaar refresh listener failed", ex);
					}
				}
			}, Http.CLIENT_THREAD);
	}

	private static void ensureNames() {
		long now = System.currentTimeMillis();
		if (!names.isEmpty() || now - lastNamesAttempt < 60_000) return;
		lastNamesAttempt = now;
		Http.getJson(Prices.ITEMS_URL, Duration.ofHours(6)).thenApply(json -> {
			Map<String, String> byId = new HashMap<>();
			Map<String, String> byName = new HashMap<>();
			if (json.isJsonObject() && json.getAsJsonObject().has("items")) {
				for (JsonElement el : json.getAsJsonObject().getAsJsonArray("items")) {
					JsonObject o = el.getAsJsonObject();
					if (!o.has("id") || !o.has("name")) continue;
					String id = o.get("id").getAsString(), name = TextUtil.strip(o.get("name").getAsString());
					byId.put(id, name);
					byName.putIfAbsent(normalize(name), id);
				}
			}
			return List.of(byId, byName);
		}).whenCompleteAsync((r, e) -> {
			if (e != null) {
				Kumoe.LOGGER.warn("Item name fetch failed: {}", e.getMessage());
				return;
			}
			names = Map.copyOf(r.get(0));
			idsByName = Map.copyOf(r.get(1));
			stamp++;
		}, Http.CLIENT_THREAD);
	}

	private static void ensureBinKeys() {
		long now = System.currentTimeMillis();
		if (binKeys.length > 0 || now - lastBinAttempt < 60_000) return;
		lastBinAttempt = now;
		Http.getJson(CoreSettings.PRICE_BIN_URL.get(), Duration.ofMinutes(30)).thenApply(json -> {
			List<String> keys = new ArrayList<>();
			if (json.isJsonObject()) keys.addAll(json.getAsJsonObject().keySet());
			String[] arr = keys.toArray(new String[0]);
			Arrays.sort(arr);
			return arr;
		}).whenComplete((arr, e) -> {
			if (e != null) Kumoe.LOGGER.warn("BIN key list fetch failed: {}", e.getMessage());
			else binKeys = arr;
		});
	}

	/** Preloads the BIN key list (tab completion). */
	public static void preload() {
		ensureBinKeys();
	}

	// ---------------------------------------------------------------- parsing

	private static Map<String, Product> parse(JsonElement json) {
		JsonObject root = json.getAsJsonObject();
		if (!root.has("success") || !root.get("success").getAsBoolean()) throw new IllegalStateException("success=false");
		JsonObject items = root.getAsJsonObject("products");
		Map<String, Product> out = new HashMap<>(items.size() * 2);
		for (Map.Entry<String, JsonElement> e : items.entrySet()) {
			JsonObject p = e.getValue().getAsJsonObject();
			JsonObject quick = p.has("quick_status") ? p.getAsJsonObject("quick_status") : new JsonObject();
			// Same naming trap as Prices: buy_summary lists sell offers, sell_summary lists buy orders.
			double buy = top(p, "buy_summary", quick, "buyPrice");
			double sell = top(p, "sell_summary", quick, "sellPrice");
			if (buy <= 0 && sell <= 0) continue;
			out.put(e.getKey(), new Product(e.getKey(), buy, sell,
				(long) num(quick, "buyMovingWeek"), (long) num(quick, "sellMovingWeek"),
				(int) num(quick, "buyOrders"), (int) num(quick, "sellOrders")));
		}
		return Map.copyOf(out);
	}

	private static double num(JsonObject o, String key) {
		return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsDouble() : 0;
	}

	private static double top(JsonObject product, String summary, JsonObject quick, String fallback) {
		if (product.has(summary)) {
			JsonArray arr = product.getAsJsonArray(summary);
			if (!arr.isEmpty()) return arr.get(0).getAsJsonObject().get("pricePerUnit").getAsDouble();
		}
		return num(quick, fallback);
	}
}
