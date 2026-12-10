package dev.janisfox.misc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.util.Patterns;

/**
 * What one minion produced, measured from its storage: every time you look into the minion, the items added since
 * the last look count as produced over the time in between. No drop rates are needed, so this also works for
 * minions whose output depends on fuel and luck, such as the Inferno minion.
 *
 * <p>An interval is skipped (not counted) when an item count went down (you collected, or a hopper sold) or when the
 * storage had no free slot at either end (the minion may have stopped). Items a hopper sells without the count going
 * down are not seen, so with a hopper the measured value is too low.
 */
final class MinionTrack {
	/** Fuel duration in the fuel's lore, e.g. {@code "... for 24 hours!"} or {@code "... for 3 hours!"} (lore joined with spaces). */
	private static final Pattern FUEL_DURATION = Patterns.compile("misc.MinionTrack.FUEL_DURATION",
		"(?i)\\bfor (\\d+(?:\\.\\d+)?) (minutes?|hours?|days?)\\b");
	/** Fuel that never runs out: {@code "Unlimited Duration!"}. */
	private static final Pattern FUEL_UNLIMITED = Patterns.compile("misc.MinionTrack.FUEL_UNLIMITED", "(?i)\\bunlimited duration\\b");

	/** Hours of production needed before a rate is shown. */
	static final double MIN_HOURS = 1;

	/** Storage at the last look: item id to count. */
	Map<String, Integer> last = new HashMap<>();
	long lastAt;
	boolean lastFull;
	/** Items produced in the counted intervals. */
	Map<String, Long> produced = new HashMap<>();
	/** Length of the counted intervals. */
	long watchedMs;

	/** One look into the minion's storage at {@code now}; {@code full} means no storage slot was free. */
	void observe(Map<String, Integer> counts, boolean full, long now) {
		if (lastAt > 0 && now > lastAt && !full && !lastFull && !decreased(counts)) {
			for (Map.Entry<String, Integer> e : counts.entrySet()) {
				int gained = e.getValue() - last.getOrDefault(e.getKey(), 0);
				if (gained > 0) produced.merge(e.getKey(), (long) gained, Long::sum);
			}
			watchedMs += now - lastAt;
		}
		last = new HashMap<>(counts);
		lastAt = now;
		lastFull = full;
	}

	private boolean decreased(Map<String, Integer> counts) {
		for (Map.Entry<String, Integer> e : last.entrySet()) {
			if (counts.getOrDefault(e.getKey(), 0) < e.getValue()) return true;
		}
		return false;
	}

	double hours() {
		return watchedMs / 3_600_000.0;
	}

	/** Value produced per hour at {@code price} (per item id); 0 before {@link #MIN_HOURS} of production. */
	double valuePerHour(ToDoubleFunction<String> price) {
		if (hours() < MIN_HOURS) return 0;
		double total = 0;
		for (Map.Entry<String, Long> e : produced.entrySet()) total += e.getValue() * Math.max(0, price.applyAsDouble(e.getKey()));
		return total / hours();
	}

	/**
	 * Hours one fuel item lasts, from its lore (formatting stripped): 0 for unlimited fuel, -1 when the lore names no
	 * duration.
	 */
	static double fuelHours(List<String> lore) {
		String text = String.join(" ", lore).replaceAll("\\s+", " ");
		if (FUEL_UNLIMITED.matcher(text).find()) return 0;
		Matcher m = FUEL_DURATION.matcher(text);
		if (!m.find()) return -1;
		double n = Double.parseDouble(m.group(1));
		String unit = m.group(2).toLowerCase(java.util.Locale.ROOT);
		if (unit.startsWith("minute")) return n / 60;
		if (unit.startsWith("day")) return n * 24;
		return n;
	}

	/** Fuel cost per hour: 0 for unlimited fuel, -1 when the duration or price is unknown. */
	static double fuelPerHour(double fuelHours, double fuelPrice) {
		if (fuelHours == 0) return 0;
		if (fuelHours < 0 || fuelPrice <= 0) return -1;
		return fuelPrice / fuelHours;
	}
}
