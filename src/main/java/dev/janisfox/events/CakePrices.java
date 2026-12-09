package dev.janisfox.events;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cheapest Buy It Now price seen per New Year Cake year in Auction House listings. A price older than
 * {@link #MAX_AGE_MS} is replaced by the next one seen, cheaper or not, since the listing is likely gone. No
 * Minecraft classes, so it is unit tested.
 */
final class CakePrices {
	static final long MAX_AGE_MS = 72L * 3600 * 1000;

	/** Stored as JSON by {@code DataStore}. */
	static final class Book {
		Map<Integer, Seen> years = new HashMap<>();
	}

	static final class Seen {
		double price;
		long time;

		Seen() {}

		Seen(double price, long time) {
			this.price = price;
			this.time = time;
		}
	}

	record Offer(int year, double price, long time) {}

	private CakePrices() {}

	/** Remembers a listing; returns whether the book changed. */
	static boolean record(Book book, int year, double price, long now) {
		if (year <= 0 || price <= 0) return false;
		Seen old = book.years.get(year);
		if (old != null && now - old.time < MAX_AGE_MS && old.price <= price) {
			if (old.price == price) old.time = now;
			return old.price == price;
		}
		book.years.put(year, new Seen(price, now));
		return true;
	}

	/** Fresh offers for years not in {@code owned}, cheapest first. */
	static List<Offer> cheapestMissing(Book book, Set<Integer> owned, long now) {
		List<Offer> out = new ArrayList<>();
		for (Map.Entry<Integer, Seen> e : book.years.entrySet()) {
			if (owned.contains(e.getKey()) || now - e.getValue().time >= MAX_AGE_MS) continue;
			out.add(new Offer(e.getKey(), e.getValue().price, e.getValue().time));
		}
		out.sort(Comparator.comparingDouble(Offer::price).thenComparingInt(Offer::year));
		return out;
	}
}
