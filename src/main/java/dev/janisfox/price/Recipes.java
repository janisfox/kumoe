package dev.janisfox.price;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Crafting and Forge recipes from the NotEnoughUpdates item repo, used to work out craft costs.
 *
 * <p>The repo archive (~22 MB) is cached at {@code config/kumoe/neu-repo.zip}. On load the cached
 * copy is read first, then GitHub is asked for the latest commit and the archive is downloaded
 * again only if it changed. Item IDs here are in NEU format (see {@link PriceKeys#auction()}).
 */
public final class Recipes {
	private static final String REPO = "NotEnoughUpdates/NotEnoughUpdates-REPO";
	private static final String COMMIT_URL = "https://api.github.com/repos/" + REPO + "/commits/master";
	private static final Pattern ITEM_FILE = Pattern.compile("^[^/]+/items/[^/]+\\.json$");
	private static final String[] GRID = {"A1", "A2", "A3", "B1", "B2", "B3", "C1", "C2", "C3"};
	private static final String COINS = "SKYBLOCK_COIN";
	private static final int MAX_DEPTH = 6;

	public record Ingredient(String id, double count) {}

	/** {@code inputs} make {@code outputCount} of the item. */
	public record Recipe(List<Ingredient> inputs, int outputCount) {}

	private static volatile Map<String, List<Recipe>> recipes = Map.of();
	/** Coins per unit at an NPC shop, for items sold for coins only. */
	private static volatile Map<String, Double> npcShop = Map.of();
	private static volatile String commit = "";
	private static volatile boolean loading;
	private static volatile long lastCheck;
	private static volatile String error;

	/** Craft cost cache, cleared whenever price data changes. NaN = not craftable / unknown. */
	private static final Map<String, Double> COST_CACHE = new ConcurrentHashMap<>();
	private static volatile long cacheStamp = -1;

	private Recipes() {}

	// ---------------------------------------------------------------- queries

	public static int count() { return recipes.size(); }
	public static String commit() { return commit; }
	public static boolean loading() { return loading; }
	public static String error() { return error; }

	/**
	 * Cheapest cost to craft one {@code neuId} from ingredients bought at market price (Bazaar
	 * instant buy, else lowest BIN, else NPC shop). Ingredients without a market price are costed
	 * by their own recipe. Null if the item has no recipe or an ingredient can't be priced.
	 */
	public static Double craftCost(String neuId) {
		if (neuId == null || !recipes.containsKey(neuId)) return null;
		long stamp = Prices.stamp();
		if (stamp != cacheStamp) {
			COST_CACHE.clear();
			cacheStamp = stamp;
		}
		Double cached = COST_CACHE.get(neuId);
		if (cached == null) {
			cached = bestRecipe(neuId, 0, new HashSet<>());
			COST_CACHE.put(neuId, cached);
		}
		return cached.isNaN() ? null : cached;
	}

	/** Price to buy one {@code neuId} right now, or null if it isn't sold anywhere we know of. */
	public static Double buyPrice(String neuId) {
		if (COINS.equals(neuId)) return 1.0;
		Prices.BazaarPrice bz = Prices.bazaar(neuId);
		if (bz == null && neuId.indexOf(';') > 0) {
			// Enchanted books: NEU "SHARPNESS;6" is Bazaar "ENCHANTMENT_SHARPNESS_6".
			bz = Prices.bazaar("ENCHANTMENT_" + neuId.replace(';', '_'));
		}
		if (bz != null && bz.instantBuy() > 0) return bz.instantBuy();
		Double bin = Prices.lowestBin(neuId);
		if (bin != null && bin > 0) return bin;
		return npcShop.get(neuId);
	}

	private static double bestRecipe(String id, int depth, Set<String> visiting) {
		List<Recipe> list = recipes.get(id);
		if (list == null || depth >= MAX_DEPTH || !visiting.add(id)) return Double.NaN;
		double best = Double.NaN;
		for (Recipe r : list) {
			double sum = 0;
			for (Ingredient in : r.inputs()) {
				double unit = unitCost(in.id(), depth + 1, visiting);
				if (Double.isNaN(unit)) {
					sum = Double.NaN;
					break;
				}
				sum += unit * in.count();
			}
			double each = sum / Math.max(1, r.outputCount());
			if (!Double.isNaN(each) && (Double.isNaN(best) || each < best)) best = each;
		}
		visiting.remove(id);
		return best;
	}

	private static double unitCost(String id, int depth, Set<String> visiting) {
		Double market = buyPrice(id);
		return market != null ? market : bestRecipe(id, depth, visiting);
	}

	// ---------------------------------------------------------------- loading

	/** Loads the cached repo, then updates it if GitHub has a newer commit. At most once per {@code interval}. */
	public static void refresh(Duration interval, boolean force) {
		long now = System.currentTimeMillis();
		if (loading || (!force && now - lastCheck < interval.toMillis())) return;
		lastCheck = now;
		loading = true;

		CompletableFuture<Void> local = recipes.isEmpty()
			? CompletableFuture.runAsync(Recipes::loadCached)
			: CompletableFuture.completedFuture(null);
		if (force) Http.invalidate(COMMIT_URL);

		local.thenCompose(v -> Http.getJson(COMMIT_URL, interval.minusSeconds(5)))
			.thenCompose(json -> {
				String sha = json.getAsJsonObject().get("sha").getAsString();
				if (sha.equals(commit) && Files.exists(zip())) return CompletableFuture.completedFuture(null);
				Kumoe.LOGGER.info("Downloading NEU repo {}", sha);
				String url = "https://github.com/" + REPO + "/archive/" + sha + ".zip";
				return Http.download(url, zip()).thenAccept(file -> {
					load(file, sha);
					writeCommit(sha);
				});
			})
			.whenComplete((v, e) -> {
				loading = false;
				if (e != null) {
					error = e.getCause() != null ? e.getCause().toString() : e.toString();
					Kumoe.LOGGER.warn("NEU repo update failed: {}", error);
				} else {
					error = null;
				}
			});
	}

	private static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID);
	}

	private static Path zip() {
		return dir().resolve("neu-repo.zip");
	}

	private static Path commitFile() {
		return dir().resolve("neu-repo.commit");
	}

	private static void loadCached() {
		Path zip = zip();
		if (!Files.exists(zip)) return;
		try {
			String sha = Files.exists(commitFile()) ? Files.readString(commitFile()).trim() : "";
			load(zip, sha);
		} catch (IOException | RuntimeException e) {
			Kumoe.LOGGER.warn("Cached NEU repo unreadable, will download again", e);
		}
	}

	private static void writeCommit(String sha) {
		try {
			Files.writeString(commitFile(), sha);
		} catch (IOException e) {
			Kumoe.LOGGER.warn("Could not save NEU repo commit", e);
		}
	}

	private static void load(Path file, String sha) {
		long start = System.currentTimeMillis();
		Map<String, List<Recipe>> recipeMap = new HashMap<>();
		Map<String, Double> shop = new HashMap<>();
		try (ZipFile zip = new ZipFile(file.toFile())) {
			Enumeration<? extends ZipEntry> entries = zip.entries();
			while (entries.hasMoreElements()) {
				ZipEntry entry = entries.nextElement();
				if (entry.isDirectory() || !ITEM_FILE.matcher(entry.getName()).matches()) continue;
				try (Reader r = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
					readItem(JsonParser.parseReader(r).getAsJsonObject(), recipeMap, shop);
				} catch (RuntimeException e) {
					Kumoe.LOGGER.debug("Skipping {}: {}", entry.getName(), e.toString());
				}
			}
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		recipeMap.replaceAll((k, v) -> List.copyOf(v));
		recipes = Map.copyOf(recipeMap);
		npcShop = Map.copyOf(shop);
		commit = sha;
		COST_CACHE.clear();
		Kumoe.LOGGER.info("Loaded {} NEU recipes in {} ms", recipeMap.size(), System.currentTimeMillis() - start);
	}

	private static void readItem(JsonObject item, Map<String, List<Recipe>> out, Map<String, Double> shop) {
		String id = item.has("internalname") ? item.get("internalname").getAsString() : null;
		if (id == null) return;
		if (item.has("recipe") && item.get("recipe").isJsonObject()) {
			addGrid(id, item.getAsJsonObject("recipe"), out);
		}
		if (!item.has("recipes") || !item.get("recipes").isJsonArray()) return;
		for (JsonElement el : item.getAsJsonArray("recipes")) {
			JsonObject r = el.getAsJsonObject();
			String type = r.has("type") ? r.get("type").getAsString() : "crafting";
			String output = r.has("overrideOutputId") ? r.get("overrideOutputId").getAsString() : id;
			switch (type) {
				case "crafting" -> addGrid(output, r, out);
				case "forge" -> {
					List<Ingredient> inputs = new ArrayList<>();
					for (JsonElement in : r.getAsJsonArray("inputs")) {
						Ingredient ing = ingredient(in.getAsString());
						if (ing != null) inputs.add(ing);
					}
					add(output, inputs, countOf(r), out);
				}
				case "npc_shop" -> readShop(r, shop);
				default -> {}
			}
		}
	}

	private static void addGrid(String output, JsonObject grid, Map<String, List<Recipe>> out) {
		Map<String, Double> merged = new HashMap<>();
		for (String slot : GRID) {
			if (!grid.has(slot)) continue;
			Ingredient ing = ingredient(grid.get(slot).getAsString());
			if (ing != null) merged.merge(ing.id(), ing.count(), Double::sum);
		}
		List<Ingredient> inputs = new ArrayList<>();
		merged.forEach((k, v) -> inputs.add(new Ingredient(k, v)));
		add(output, inputs, countOf(grid), out);
	}

	private static void add(String output, List<Ingredient> inputs, int count, Map<String, List<Recipe>> out) {
		if (inputs.isEmpty()) return;
		// An item that lists itself as an ingredient (e.g. upgrade recipes) isn't a craft cost.
		for (Ingredient in : inputs) if (in.id().equals(output)) return;
		out.computeIfAbsent(output, k -> new ArrayList<>()).add(new Recipe(List.copyOf(inputs), count));
	}

	/** Coins-only NPC shop offers → coins per unit (cheapest offer wins). */
	private static void readShop(JsonObject r, Map<String, Double> shop) {
		if (!r.has("cost") || !r.has("result")) return;
		JsonArray cost = r.getAsJsonArray("cost");
		if (cost.size() != 1) return;
		Ingredient coins = ingredient(cost.get(0).getAsString());
		Ingredient result = ingredient(r.get("result").getAsString());
		if (coins == null || result == null || !COINS.equals(coins.id()) || result.count() <= 0) return;
		shop.merge(result.id(), coins.count() / result.count(), Math::min);
	}

	/** {@code "ENCHANTED_DIAMOND:32"} → ingredient; empty string → null. Count defaults to 1. */
	private static Ingredient ingredient(String s) {
		if (s == null || s.isBlank()) return null;
		int colon = s.lastIndexOf(':');
		if (colon <= 0) return new Ingredient(s, 1);
		try {
			return new Ingredient(s.substring(0, colon), Double.parseDouble(s.substring(colon + 1)));
		} catch (NumberFormatException e) {
			return new Ingredient(s, 1);
		}
	}

	private static int countOf(JsonObject r) {
		return r.has("count") ? Math.max(1, r.get("count").getAsInt()) : 1;
	}
}
