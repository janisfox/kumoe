package dev.janisfox.market;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import dev.janisfox.market.BazaarData.Product;
import dev.janisfox.price.Prices;
import dev.janisfox.price.Recipes;
import dev.janisfox.repo.Repo;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.repo.RepoRecipes;

/**
 * Money makers: crafts, Forge recipes, NPC shop offers and Kat pet upgrades whose result sells for more than its
 * inputs, and auction items listed below their recent average price ({@link Mode#AUCTION}).
 *
 * <pre>
 * cost      = sum(ingredient instant buy price * amount) + coin fee     (per craft / forge / purchase)
 * revenue   = output sell price * output amount * (1 - tax)
 * profit    = revenue - cost
 * profit/h  = profit / duration                                          (Forge and Kat)
 * </pre>
 *
 * Ingredients are priced at the Bazaar instant buy price, else lowest BIN, else the NPC shop price. The output is
 * valued at the Bazaar sell offer price ({@code instantBuy}) when {@link Mode#CRAFT} or {@link Mode#FORGE}, or the
 * instant sell price for {@link Mode#NPC} (NPC flips are quick turnarounds), else at the auction price. Forge
 * durations ignore Quick Forge. Heuristic only: no queue time, undercutting or daily limits.
 */
public final class RecipeFlips {
	/** Which kind of recipe to evaluate. */
	public enum Mode {
		CRAFT("Craft"), FORGE("Forge"), NPC("NPC shop"), KAT("Kat"), AUCTION("AH");

		public final String label;

		Mode(String label) {
			this.label = label;
		}
	}

	/**
	 * One evaluated recipe.
	 *
	 * @param output     output item id
	 * @param name       display name
	 * @param count      output amount per recipe
	 * @param cost       total input cost
	 * @param revenue    output value after tax
	 * @param seconds    Forge duration, 0 otherwise
	 * @param volume     weekly Bazaar sales of the output (0 for auction items)
	 * @param source     NPC name for shop offers, else empty
	 */
	public record Entry(String output, String name, int count, double cost, double revenue, long seconds, long volume,
			String source) {
		public double profit() { return revenue - cost; }

		public double marginPct() { return cost <= 0 ? 0 : profit() / cost * 100; }

		public double perHour() { return seconds <= 0 ? 0 : profit() / (seconds / 3600.0); }
	}

	public enum Sort {
		PROFIT("Profit", Comparator.comparingDouble(Entry::profit).reversed()),
		MARGIN("Margin %", Comparator.comparingDouble(Entry::marginPct).reversed()),
		PER_HOUR("Profit/h", Comparator.comparingDouble(Entry::perHour).reversed()),
		VOLUME("Volume", Comparator.comparingLong(Entry::volume).reversed());

		public final String label;
		public final Comparator<Entry> order;

		Sort(String label, Comparator<Entry> order) {
			this.label = label;
			this.order = order;
		}
	}

	private static final Map<Mode, List<Entry>> CACHE = new java.util.EnumMap<>(Mode.class);
	private static long cachedStamp = -1, cachedPrices = -1;
	private static int cachedRepo = -1;
	private static double cachedTax = Double.NaN;

	private RecipeFlips() {}

	/** Every profitable entry of {@code mode}, unsorted. Cached until prices, the repo or the tax setting change. */
	public static synchronized List<Entry> all(Mode mode) {
		long stamp = BazaarData.stamp(), prices = Prices.stamp();
		int repo = Repo.version();
		double tax = MarketSettings.TAX.get();
		if (stamp != cachedStamp || prices != cachedPrices || repo != cachedRepo || tax != cachedTax) {
			CACHE.clear();
			cachedStamp = stamp;
			cachedPrices = prices;
			cachedRepo = repo;
			cachedTax = tax;
		}
		return CACHE.computeIfAbsent(mode, RecipeFlips::compute);
	}

	/**
	 * Top entries of {@code mode}. {@code minVolume} is weekly Bazaar volume (sales per day for {@link Mode#AUCTION})
	 * and only filters entries that have a volume; {@code maxCost <= 0} means no limit.
	 */
	public static List<Entry> top(Mode mode, Sort sort, long minVolume, double maxCost, int limit) {
		List<Entry> out = new ArrayList<>();
		for (Entry e : all(mode)) {
			// Auction outputs, Kat pets and averages without sale counts have volume 0 (unknown): only filter known volumes.
			if (minVolume > 0 && e.volume() > 0 && e.volume() < minVolume) continue;
			if (maxCost > 0 && e.cost() > maxCost) continue;
			out.add(e);
		}
		out.sort(sort.order);
		return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
	}

	private static List<Entry> compute(Mode mode) {
		if (mode == Mode.AUCTION) return auctions();
		double tax = MarketSettings.TAX.get() / 100.0;
		RepoRecipes.Type type = switch (mode) {
			case CRAFT -> RepoRecipes.Type.CRAFTING;
			case FORGE -> RepoRecipes.Type.FORGE;
			case NPC -> RepoRecipes.Type.NPC_SHOP;
			case KAT -> RepoRecipes.Type.KAT;
			case AUCTION -> throw new IllegalStateException();
		};
		List<Entry> out = new ArrayList<>();
		for (Map.Entry<String, List<RepoRecipes.Recipe>> e : RepoRecipes.all().entrySet()) {
			Entry best = null;
			for (RepoRecipes.Recipe r : e.getValue()) {
				if (r.type() != type) continue;
				Entry entry = evaluate(mode, r, tax);
				if (entry != null && (best == null || entry.profit() > best.profit())) best = entry;
			}
			if (best != null && best.profit() > 0) out.add(best);
		}
		return List.copyOf(out);
	}

	private static Entry evaluate(Mode mode, RepoRecipes.Recipe r, double tax) {
		double cost = r.coins();
		for (RepoRecipes.Ingredient in : r.inputs()) {
			if (RepoRecipes.COINS.equals(in.id())) {
				cost += in.count();
				continue;
			}
			double unit = buy(in.id());
			if (unit <= 0) return null;
			cost += unit * in.count();
		}
		if (cost <= 0) return null;
		Product p = BazaarData.get(r.output());
		double sellUnit;
		long volume = 0;
		if (p != null) {
			sellUnit = mode == Mode.NPC ? p.instantSell() : p.instantBuy();
			volume = Math.min(p.buyMovingWeek(), p.sellMovingWeek());
		} else {
			// NPC flips need a liquid market; auction outputs are only worth it for crafts and the Forge.
			if (mode == Mode.NPC) return null;
			Double bin = Prices.binPrice(r.output());
			sellUnit = bin == null ? 0 : bin;
		}
		if (sellUnit <= 0) return null;
		double revenue = sellUnit * r.outputCount() * (1 - tax);
		String name = p != null ? BazaarData.displayName(r.output()) : RepoItems.displayName(r.output());
		return new Entry(r.output(), name, r.outputCount(), cost, revenue, r.seconds(), volume, r.source());
	}

	/**
	 * Auction flips: items whose lowest BIN is below their 3-day average sale price. Revenue is the average after the
	 * BIN listing fee (1% under 10M, 2% to 100M, 2.5% above) and the 1% claim tax over 1M. Volume is sales per day.
	 */
	private static List<Entry> auctions() {
		Prices.wantAverages();
		List<Entry> out = new ArrayList<>();
		for (Map.Entry<String, Double> e : Prices.lowestBins().entrySet()) {
			double bin = e.getValue() == null ? 0 : e.getValue();
			if (bin <= 0 || BazaarData.get(e.getKey()) != null) continue;
			Prices.Average avg = Prices.average(e.getKey(), 3);
			if (avg == null || avg.price() <= bin) continue;
			double sell = avg.price();
			double fee = (sell < 10_000_000 ? 0.01 : sell < 100_000_000 ? 0.02 : 0.025) + (sell > 1_000_000 ? 0.01 : 0);
			double revenue = sell * (1 - fee);
			if (revenue <= bin) continue;
			long perDay = Math.round(avg.volume() / 3);
			out.add(new Entry(e.getKey(), RepoItems.displayName(e.getKey()), 1, bin, revenue, 0, perDay, ""));
		}
		return List.copyOf(out);
	}

	/** Instant buy price of one unit: Bazaar, else lowest BIN / NPC shop through {@link Recipes#buyPrice}. */
	private static double buy(String id) {
		Product p = BazaarData.get(id);
		if (p != null && p.instantBuy() > 0) return p.instantBuy();
		Double price = Recipes.buyPrice(id);
		return price == null ? 0 : price;
	}
}
