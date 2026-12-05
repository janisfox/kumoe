package dev.janisfox.market;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import dev.janisfox.market.BazaarData.Product;

/**
 * Bazaar flip maths.
 *
 * <p>A flip means placing a buy order and later a sell offer. With the order book's top prices {@code instantSell}
 * (highest buy order, what you pay per unit when you bid at that price) and {@code instantBuy} (lowest sell offer,
 * what you receive when you ask that price):
 *
 * <pre>
 * margin      = instantBuy * (1 - tax) - instantSell          (coins per unit)
 * margin %    = margin / instantSell
 * units/h     = min(buyMovingWeek, sellMovingWeek) / 168       (the item's tradable volume per hour)
 * captured/h  = units/h * share                                (you compete with everybody else)
 * cap/h       = min(budget / instantSell, 71680)               (one flip cycle per hour; 71,680 is the order size limit)
 * profit/h    = margin * min(captured/h, cap/h)
 * </pre>
 *
 * Heuristic only: it ignores undercutting by 0.1 coins, queue time and price movement.
 */
public final class Flips {
	private static final double HOURS_PER_WEEK = 168;
	private static final double ORDER_LIMIT = 71_680;

	/** One evaluated product. {@code volume} is the weekly units moved (lower of buys and sells). */
	public record Flip(String id, String name, double buyAt, double sellAt, double margin, double marginPct,
			long volume, double profitPerHour) {}

	private static volatile long cachedStamp = -1;
	private static volatile double cachedKey = Double.NaN;
	private static volatile List<Flip> cached = List.of();

	private Flips() {}

	/** Evaluates one product, or null when it can't be flipped (one-sided book). */
	public static Flip evaluate(Product p) {
		if (p == null || !p.hasBoth()) return null;
		double tax = MarketSettings.TAX.get() / 100.0;
		double margin = p.instantBuy() * (1 - tax) - p.instantSell();
		double pct = margin / p.instantSell() * 100;
		long volume = Math.min(p.buyMovingWeek(), p.sellMovingWeek());
		double captured = volume / HOURS_PER_WEEK * (MarketSettings.SHARE.get() / 100.0);
		double cap = Math.min(MarketSettings.BUDGET.get() / p.instantSell(), ORDER_LIMIT);
		double profit = margin * Math.max(0, Math.min(captured, cap));
		return new Flip(p.id(), BazaarData.displayName(p.id()), p.instantSell(), p.instantBuy(), margin, pct, volume, profit);
	}

	/** Every flippable product (positive margin), unsorted. Cached until the data or a relevant setting changes. */
	public static List<Flip> all() {
		double key = MarketSettings.TAX.get() * 1e6 + MarketSettings.SHARE.get() * 1e3 + MarketSettings.BUDGET.get() * 1e-3;
		long stamp = BazaarData.stamp();
		if (stamp == cachedStamp && key == cachedKey) return cached;
		List<Flip> out = new ArrayList<>();
		for (Product p : BazaarData.all().values()) {
			Flip f = evaluate(p);
			if (f != null && f.margin() > 0) out.add(f);
		}
		cached = List.copyOf(out);
		cachedStamp = stamp;
		cachedKey = key;
		return cached;
	}

	public enum Sort {
		PROFIT("Profit/h", Comparator.comparingDouble(Flip::profitPerHour).reversed()),
		MARGIN("Margin %", Comparator.comparingDouble(Flip::marginPct).reversed()),
		VOLUME("Volume", Comparator.comparingLong(Flip::volume).reversed());

		public final String label;
		public final Comparator<Flip> order;

		Sort(String label, Comparator<Flip> order) {
			this.label = label;
			this.order = order;
		}
	}

	/**
	 * Top flips.
	 *
	 * @param minVolume minimum weekly volume
	 * @param maxPrice  maximum buy price per unit, or {@code <= 0} for no limit
	 * @param budget    only items you can afford at least one unit of (buy price at most this), {@code <= 0} for no limit
	 */
	public static List<Flip> top(Sort sort, long minVolume, double maxPrice, double budget, int limit) {
		List<Flip> out = new ArrayList<>();
		for (Flip f : all()) {
			if (f.volume() < minVolume) continue;
			if (maxPrice > 0 && f.buyAt() > maxPrice) continue;
			if (budget > 0 && f.buyAt() > budget) continue;
			out.add(f);
		}
		out.sort(sort.order);
		return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
	}
}
