package dev.janisfox.history;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * Daily snapshots of your own profile, kept locally: networth, purse, bank and levels. One entry per calendar day
 * (the last reading of the day wins), at most {@link #MAX_DAYS}. No Minecraft classes, so it is unit tested.
 *
 * <p>Unknown values are stored as -1 (Gson cannot write NaN) and read back as NaN by {@link Metric#value}.
 */
public final class HistoryData {
	public static final int MAX_DAYS = 730;
	/** Skills that count for the skill average (Hypixel leaves out runecrafting and social). */
	public static final String[] AVERAGE_SKILLS = {"farming", "mining", "combat", "foraging", "fishing", "enchanting",
		"alchemy", "taming", "carpentry"};
	public static final String[] SLAYERS = {"zombie", "spider", "wolf", "enderman", "blaze", "vampire"};

	public static final class Day {
		/** ISO date, e.g. {@code 2026-12-09}. */
		public String date = "";
		public double networth = -1;
		public double purse = -1;
		public double bank = -1;
		/** Progression stat keys ({@code skill.mining}, {@code catacombs}, {@code sb_level}, ...) to values. */
		public Map<String, Double> stats = new HashMap<>();
	}

	public static final class History {
		public List<Day> days = new ArrayList<>();
	}

	/** What the chart can show. */
	public enum Metric {
		NETWORTH("Networth", true, d -> d.networth),
		PURSE_BANK("Purse + bank", true, d -> d.purse < 0 ? -1 : d.purse + Math.max(0, d.bank)),
		SB_LEVEL("SkyBlock level", false, d -> stat(d, "sb_level")),
		SKILL_AVERAGE("Skill average", false, HistoryData::skillAverage),
		CATACOMBS("Catacombs", false, d -> stat(d, "catacombs")),
		SLAYER_LEVELS("Slayer levels", false, HistoryData::slayerTotal),
		MAGICAL_POWER("Magical power", false, d -> stat(d, "magical_power")),
		HOTM("Heart of the Mountain", false, d -> stat(d, "hotm"));

		public final String label;
		/** Coins (shown as 1.2M) or a plain number. */
		public final boolean coins;
		private final ToDoubleFunction<Day> getter;

		Metric(String label, boolean coins, ToDoubleFunction<Day> getter) {
			this.label = label;
			this.coins = coins;
			this.getter = getter;
		}

		/** The value on that day, NaN if it was not known. */
		public double value(Day d) {
			double v = getter.applyAsDouble(d);
			return v < 0 || Double.isNaN(v) ? Double.NaN : v;
		}
	}

	private HistoryData() {}

	/** Adds {@code today} or merges it into the entry of the same date; known values overwrite, unknown ones keep. */
	public static void record(History h, Day today) {
		Day last = h.days.isEmpty() ? null : h.days.getLast();
		if (last != null && last.date.equals(today.date)) {
			if (today.networth >= 0) last.networth = today.networth;
			if (today.purse >= 0) last.purse = today.purse;
			if (today.bank >= 0) last.bank = today.bank;
			last.stats.putAll(today.stats);
		} else {
			h.days.add(today);
			h.days.sort((a, b) -> a.date.compareTo(b.date));
		}
		while (h.days.size() > MAX_DAYS) h.days.removeFirst();
	}

	/** Latest known value of {@code m}, NaN if none. */
	public static double latest(History h, Metric m) {
		for (int i = h.days.size() - 1; i >= 0; i--) {
			double v = m.value(h.days.get(i));
			if (!Double.isNaN(v)) return v;
		}
		return Double.NaN;
	}

	/**
	 * Change of {@code m} from the newest known value on or before {@code today - days} to the latest value; NaN when
	 * there is no reading that old.
	 */
	public static double changeSince(History h, Metric m, LocalDate today, int days) {
		String cutoff = today.minusDays(days).toString();
		double then = Double.NaN;
		for (Day d : h.days) {
			if (d.date.compareTo(cutoff) > 0) break;
			double v = m.value(d);
			if (!Double.isNaN(v)) then = v;
		}
		double now = latest(h, m);
		return Double.isNaN(then) || Double.isNaN(now) ? Double.NaN : now - then;
	}

	private static double stat(Day d, String key) {
		Double v = d.stats.get(key);
		return v == null ? -1 : v;
	}

	static double skillAverage(Day d) {
		double sum = 0;
		int n = 0;
		for (String s : AVERAGE_SKILLS) {
			Double v = d.stats.get("skill." + s);
			if (v == null) continue;
			sum += v;
			n++;
		}
		return n == 0 ? -1 : sum / n;
	}

	static double slayerTotal(Day d) {
		double sum = 0;
		boolean any = false;
		for (String s : SLAYERS) {
			Double v = d.stats.get("slayer." + s);
			if (v == null) continue;
			sum += v;
			any = true;
		}
		return any ? sum : -1;
	}
}
