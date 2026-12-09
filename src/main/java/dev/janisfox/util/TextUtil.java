package dev.janisfox.util;

import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** String helpers for Hypixel text. */
public final class TextUtil {
	private static final Pattern FORMATTING = Patterns.compile("util.TextUtil.FORMATTING", "§[0-9a-fk-orA-FK-OR]");
	private static final Pattern DURATION_PART = Patterns.compile("util.TextUtil.DURATION_PART", "(\\d+)\\s*([dhms])", Pattern.CASE_INSENSITIVE);

	private TextUtil() {}

	/** Removes legacy {@code §} formatting codes. */
	public static String strip(String s) {
		return s == null ? "" : FORMATTING.matcher(s).replaceAll("");
	}

	/**
	 * {@link #strip}s and also drops the emoji Hypixel appends to scoreboard lines to keep them
	 * unique (anything outside the Basic Multilingual Plane, plus ⚽). Result is trimmed.
	 */
	public static String clean(String s) {
		if (s == null) return "";
		StringBuilder sb = new StringBuilder(s.length());
		for (int i = 0; i < s.length(); ) {
			int cp = s.codePointAt(i);
			i += Character.charCount(cp);
			if (cp == '§') {
				// any code, valid or not; also when the next character is an emoji (surrogate pair)
				if (i < s.length()) i += Character.charCount(s.codePointAt(i));
				continue;
			}
			if (filler(cp)) continue;
			sb.appendCodePoint(cp);
		}
		return sb.toString().trim();
	}

	/**
	 * Characters Hypixel uses to keep sidebar lines unique (the team's player name sits between the line's prefix and
	 * suffix, often in the middle of a number): emoji, stray surrogates, invisible format / control / private use
	 * characters and ⚽.
	 */
	public static boolean filler(int cp) {
		if (!Character.isBmpCodePoint(cp) || cp == '⚽') return true;
		return switch (Character.getType(cp)) {
			case Character.SURROGATE, Character.FORMAT, Character.CONTROL, Character.PRIVATE_USE, Character.UNASSIGNED -> true;
			default -> false;
		};
	}

	/** {@code 0.5}, {@code 7.3}, {@code 1,234}, {@code 515,000,000}: one decimal below 100, whole coins above. */
	public static String formatCoins(double coins) {
		if (Double.isNaN(coins) || Double.isInfinite(coins)) return "?";
		return Math.abs(coins) < 100
			? String.format(Locale.ROOT, "%,.1f", coins)
			: String.format(Locale.ROOT, "%,.0f", coins);
	}

	/** Like {@link #formatCoins} below a million, then three significant digits: {@code 1.23M}, {@code 45.6M}, {@code 515M}, {@code 2.1B}. */
	public static String formatCoinsShort(double coins) {
		double abs = Math.abs(coins);
		if (Double.isNaN(coins) || abs < 1e6) return formatCoins(coins);
		boolean billions = abs >= 999.5e6;
		double value = billions ? coins / 1e9 : coins / 1e6;
		String unit = billions ? "B" : "M";
		double a = Math.abs(value);
		String pattern = a >= 100 ? "%.0f" : a >= 10 ? "%.1f" : "%.2f";
		String s = String.format(Locale.ROOT, pattern, value);
		if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
		return s + unit;
	}

	/** {@code "<1m"}, {@code "12m"}, {@code "3h 5m"}, {@code "2d 4h"}. */
	public static String formatAge(Duration age) {
		long minutes = Math.max(0, age.toMinutes());
		if (minutes < 1) return "<1m";
		if (minutes < 60) return minutes + "m";
		long hours = minutes / 60;
		if (hours < 24) return hours + "h " + (minutes % 60) + "m";
		return (hours / 24) + "d " + (hours % 24) + "h";
	}

	/** Parses {@code "1,234.5"}, {@code "12k"}, {@code "3.2M"}, {@code "1B"}. Returns NaN if unparseable. */
	public static double parseNumber(String s) {
		if (s == null) return Double.NaN;
		String t = s.replace(",", "").trim();
		if (t.isEmpty()) return Double.NaN;
		double mult = switch (Character.toLowerCase(t.charAt(t.length() - 1))) {
			case 'k' -> 1e3;
			case 'm' -> 1e6;
			case 'b' -> 1e9;
			default -> 1;
		};
		if (mult != 1) t = t.substring(0, t.length() - 1);
		try {
			return Double.parseDouble(t) * mult;
		} catch (NumberFormatException e) {
			return Double.NaN;
		}
	}

	/** Parses {@code 1h30m} / {@code 45m} / {@code 2d 3h} / {@code 90s}; null if it is not a duration. */
	public static Duration parseDuration(String text) {
		if (text == null) return null;
		Matcher m = DURATION_PART.matcher(text);
		long seconds = 0;
		int end = 0;
		while (m.find()) {
			if (!text.substring(end, m.start()).isBlank()) return null;
			end = m.end();
			long n;
			try {
				n = Long.parseLong(m.group(1));
			} catch (NumberFormatException e) {
				return null;
			}
			seconds += n * switch (Character.toLowerCase(m.group(2).charAt(0))) {
				case 'd' -> 86_400L;
				case 'h' -> 3_600L;
				case 'm' -> 60L;
				default -> 1L;
			};
		}
		if (end == 0 || !text.substring(end).isBlank() || seconds <= 0) return null;
		return Duration.ofSeconds(seconds);
	}
}
