package dev.janisfox.price;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import dev.janisfox.repo.Repo;
import dev.janisfox.repo.RepoRecipes;

/**
 * Craft costs worked out from the crafting and Forge recipes of the NEU item repo. The data itself is downloaded and
 * kept by {@link Repo} (see {@link RepoRecipes} for all recipe types); this class only prices it. Item IDs here are in
 * NEU format (see {@link PriceKeys#auction()}).
 */
public final class Recipes {
	private static final String COINS = RepoRecipes.COINS;
	private static final int MAX_DEPTH = 6;

	public record Ingredient(String id, double count) {}

	/** {@code inputs} make {@code outputCount} of the item. */
	public record Recipe(List<Ingredient> inputs, int outputCount) {}

	/** Crafting and Forge recipes in the shape used for costing, rebuilt when the repo is reloaded. */
	private static volatile Map<String, List<Recipe>> recipes = Map.of();
	/** Coin-only NPC shop offers, coins per unit. */
	private static volatile Map<String, Double> npcShop = Map.of();
	private static volatile int builtFor = -1;

	/** Craft cost cache, cleared whenever price data or the repo changes. NaN = not craftable / unknown. */
	private static final Map<String, Double> COST_CACHE = new ConcurrentHashMap<>();
	private static volatile long cacheStamp = -1;

	private Recipes() {}

	// ---------------------------------------------------------------- queries

	public static int count() { sync(); return recipes.size(); }
	public static String commit() { return Repo.commit(); }
	public static boolean loading() { return Repo.loading(); }
	public static String error() { return Repo.error(); }

	/**
	 * Cheapest cost to craft one {@code neuId} from ingredients bought at market price (Bazaar
	 * instant buy, else lowest BIN, else NPC shop). Ingredients without a market price are costed
	 * by their own recipe. Null if the item has no recipe or an ingredient can't be priced.
	 */
	public static Double craftCost(String neuId) {
		sync();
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
		sync();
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

	// ---------------------------------------------------------------- repo data

	/** Rebuilds the costing view when {@link Repo} loaded new data. */
	private static synchronized void sync() {
		int version = Repo.version();
		if (version == builtFor) return;
		Map<String, List<Recipe>> map = new HashMap<>();
		Map<String, Double> shop = new HashMap<>();
		for (Map.Entry<String, List<RepoRecipes.Recipe>> e : RepoRecipes.all().entrySet()) {
			for (RepoRecipes.Recipe r : e.getValue()) {
				switch (r.type()) {
					case CRAFTING, FORGE -> {
						List<Ingredient> inputs = new ArrayList<>();
						for (RepoRecipes.Ingredient in : r.inputs()) inputs.add(new Ingredient(in.id(), in.count()));
						map.computeIfAbsent(r.output(), k -> new ArrayList<>()).add(new Recipe(List.copyOf(inputs), r.outputCount()));
					}
					case NPC_SHOP -> {
						if (r.inputs().isEmpty() && r.coins() > 0) shop.merge(r.output(), r.coins() / r.outputCount(), Math::min);
					}
					default -> {}
				}
			}
		}
		map.replaceAll((k, v) -> List.copyOf(v));
		recipes = Map.copyOf(map);
		npcShop = Map.copyOf(shop);
		COST_CACHE.clear();
		builtFor = version;
	}

	/** Loads the repo and updates it if GitHub has a newer commit (checked at most every 6 hours unless forced). */
	public static void refresh(Duration interval, boolean force) {
		Repo.refresh(force);
	}
}
