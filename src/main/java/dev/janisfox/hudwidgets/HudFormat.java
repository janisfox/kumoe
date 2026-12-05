package dev.janisfox.hudwidgets;

/** Small text helpers shared by the HUD widgets. */
final class HudFormat {
	private HudFormat() {}

	/** {@code 45s}, {@code 3m 05s}, {@code 2h 10m}, {@code 3d 4h}. */
	static String duration(long seconds) {
		seconds = Math.max(0, seconds);
		if (seconds >= 86_400) return seconds / 86_400 + "d " + seconds % 86_400 / 3600 + "h";
		if (seconds >= 3600) return seconds / 3600 + "h " + seconds % 3600 / 60 + "m";
		if (seconds >= 60) return seconds / 60 + "m " + (seconds % 60 < 10 ? "0" : "") + seconds % 60 + "s";
		return seconds + "s";
	}

	/** Same, from milliseconds, rounding up so a countdown never shows 0s while running. */
	static String durationMs(long ms) {
		return duration((Math.max(0, ms) + 999) / 1000);
	}

	/** Gray label followed by a value. */
	static String line(String label, String value) {
		return "§7" + label + " §r" + value;
	}
}
