package dev.janisfox.util;

/**
 * Caches {@code prefix + n + suffix} strings for small non-negative numbers, so render code that labels things with a
 * distance, index or countdown does not concatenate a new string every frame.
 *
 * <pre>{@code
 * private static final LabelCache SUPPLY = new LabelCache("Supply ", "m", 512);
 * ctx.label(pos, SUPPLY.get((int) ctx.distanceTo(pos)), ...);
 * }</pre>
 */
public final class LabelCache {
	private final String prefix, suffix;
	private final String[] cache;

	/** @param max numbers {@code 0..max-1} are cached; others are built on demand */
	public LabelCache(String prefix, String suffix, int max) {
		this.prefix = prefix;
		this.suffix = suffix;
		this.cache = new String[max];
	}

	public String get(int n) {
		if (n < 0 || n >= cache.length) return prefix + n + suffix;
		String s = cache[n];
		if (s == null) cache[n] = s = prefix + n + suffix;
		return s;
	}
}
