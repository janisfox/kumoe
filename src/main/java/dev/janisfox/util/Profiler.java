package dev.janisfox.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import dev.janisfox.config.CoreSettings;

/**
 * Time spent per Kumoe source (tick handler, HUD widget, tooltip callback, chat hook), measured by {@link Safe}
 * and {@code ChatHooks} while debug mode is on. {@code /kumoe debug perf} lists the most expensive ones.
 *
 * <p>Off (debug mode off) it costs one boolean check per call. On, two {@link System#nanoTime()} calls and a map
 * lookup; the counters are not synchronized beyond the map, which is fine for a debug readout.
 */
public final class Profiler {
	/** Calls, total and worst time of one source since the last {@link #reset()}. */
	public static final class Stat {
		public final String source;
		long calls;
		long totalNanos;
		long maxNanos;

		Stat(String source) {
			this.source = source;
		}

		public long calls() { return calls; }
		public long totalNanos() { return totalNanos; }
		public long maxNanos() { return maxNanos; }
	}

	private static final Map<String, Stat> STATS = new ConcurrentHashMap<>();
	private static volatile long since = System.nanoTime();

	private Profiler() {}

	public static boolean enabled() {
		return CoreSettings.DEBUG_MODE.get();
	}

	/** Start time for {@link #end}, or 0 when profiling is off. */
	public static long start() {
		return enabled() ? System.nanoTime() : 0;
	}

	/** Adds the time since {@code start} to {@code source}; no-op when {@code start} is 0. */
	public static void end(String source, long start) {
		if (start == 0) return;
		add(source, System.nanoTime() - start);
	}

	static void add(String source, long nanos) {
		Stat s = STATS.computeIfAbsent(source, Stat::new);
		s.calls++;
		s.totalNanos += nanos;
		if (nanos > s.maxNanos) s.maxNanos = nanos;
	}

	public static void reset() {
		STATS.clear();
		since = System.nanoTime();
	}

	/** Seconds measured since the last reset. */
	public static double seconds() {
		return Math.max(1e-9, (System.nanoTime() - since) / 1e9);
	}

	/** Sources sorted by total time, most expensive first. */
	public static List<Stat> top(int limit) {
		List<Stat> list = new ArrayList<>(STATS.values());
		list.sort(Comparator.comparingLong((Stat s) -> s.totalNanos).reversed());
		return list.subList(0, Math.min(limit, list.size()));
	}

	/** Report lines: total and per-second cost of each source, plus calls, average and worst call. */
	public static List<String> report(int limit) {
		double secs = seconds();
		long all = 0;
		for (Stat s : STATS.values()) all += s.totalNanos;
		List<String> out = new ArrayList<>();
		out.add(String.format(Locale.ROOT, "%.0f s measured, %.2f ms per second in %d sources (debug mode only)",
			secs, all / 1e6 / secs, STATS.size()));
		for (Stat s : top(limit)) out.add(line(s, secs));
		return out;
	}

	static String line(Stat s, double secs) {
		return String.format(Locale.ROOT, "%.3f ms/s  %s  (%d calls, avg %.1f µs, max %.2f ms)",
			s.totalNanos / 1e6 / secs, s.source, s.calls, s.calls == 0 ? 0 : s.totalNanos / 1e3 / s.calls, s.maxNanos / 1e6);
	}
}
