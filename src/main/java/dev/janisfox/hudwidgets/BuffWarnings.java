package dev.janisfox.hudwidgets;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;

/**
 * Booster Cookie and God Potion warnings from the tab list: a toast when the time left drops below a threshold and
 * when the buff runs out. Each warning fires once per crossing. The tab list must show the Cookie Buff / Active Effects
 * widgets (Hypixel's /tab settings).
 */
final class BuffWarnings {
	static final Feature FEATURE = Features.register(new Feature("hud.buff_warnings", Category.HUD, "Cookie and God Potion warnings")
		.description("Toast when your Booster Cookie or God Potion is about to run out, and when it has. Reads the tab list."));
	static final IntSetting COOKIE_HOURS = Settings.register(new IntSetting("hud.buff_warnings.cookie", Category.HUD, "Cookie: warn below (hours)", 24, 0, 96)
		.step(6).format(v -> v == 0 ? "off" : v + "h").parent(FEATURE));
	static final IntSetting GOD_MINUTES = Settings.register(new IntSetting("hud.buff_warnings.god", Category.HUD, "God Potion: warn below (minutes)", 60, 0, 600)
		.step(15).format(v -> v == 0 ? "off" : v + "m").parent(FEATURE));

	/** Tab list: {@code "You have a God Potion active! 22:10:15"}. */
	private static final Pattern GOD_POTION = Patterns.compile("hudwidgets.BuffWarnings.GOD_POTION", "^You have a God Potion active! (\\S+)$");
	/** Tab list: {@code "Cookie Buff"} (value on the next line) or {@code "Cookie Buff: 3d 22h"}. */
	private static final Pattern COOKIE = Patterns.compile("hudwidgets.BuffWarnings.COOKIE", "^Cookie Buff:?\\s*(.*)$");
	/** {@code "3d 22h"}, {@code "22h 5m"}, {@code "5m 3s"}: one unit per number. */
	private static final Pattern UNIT = Patterns.compile("hudwidgets.BuffWarnings.UNIT", "(\\d+)\\s*([dhms])");

	private static boolean cookieLow, cookieOut = true, godLow, godSeen;
	private static int ticks;

	private BuffWarnings() {}

	static void init() {
		Safe.endTick(mc -> {
			if (++ticks < 100) return;
			ticks = 0;
			if (FEATURE.isEnabled() && SkyBlock.inSkyBlock()) check(SkyBlock.tabLines());
		});
	}

	private static void check(List<String> tab) {
		String cookie = null;
		long god = -1;
		for (int i = 0; i < tab.size(); i++) {
			String line = tab.get(i);
			Matcher g = GOD_POTION.matcher(line);
			if (g.matches()) god = clock(g.group(1));
			Matcher c = COOKIE.matcher(line);
			if (c.matches() && cookie == null) {
				String value = c.group(1).trim();
				if (value.isEmpty() && i + 1 < tab.size()) value = tab.get(i + 1).trim();
				cookie = value;
			}
		}
		if (cookie != null) cookie(cookie);
		god(god);
	}

	private static void cookie(String value) {
		if (value.toLowerCase(java.util.Locale.ROOT).startsWith("not active")) {
			if (!cookieOut) Notify.toast("Booster Cookie", "has run out", true);
			cookieOut = true;
			cookieLow = true;
			return;
		}
		long secs = units(value);
		if (secs < 0) return;
		cookieOut = false;
		int hours = COOKIE_HOURS.value();
		boolean low = hours > 0 && secs < hours * 3600L;
		if (low && !cookieLow) Notify.toast("Booster Cookie", value + " left", true);
		cookieLow = low;
	}

	private static void god(long secs) {
		if (secs < 0) {
			// Gone from the tab list: either it ran out or the widget is hidden. Only say so if we saw it running low.
			if (godSeen && godLow) Notify.toast("God Potion", "has run out", true);
			godSeen = false;
			godLow = false;
			return;
		}
		godSeen = true;
		int minutes = GOD_MINUTES.value();
		boolean low = minutes > 0 && secs < minutes * 60L;
		if (low && !godLow) Notify.toast("God Potion", (secs / 60) + "m left", true);
		godLow = low;
	}

	/** {@code "22:10:15"} or {@code "1:22:10:15"} (d:h:m:s from the right) in seconds, or -1. */
	private static long clock(String s) {
		String[] parts = s.split(":");
		long[] mult = {1, 60, 3600, 86400};
		long total = 0;
		for (int i = 0; i < parts.length && i < mult.length; i++) {
			try {
				total += Long.parseLong(parts[parts.length - 1 - i]) * mult[i];
			} catch (NumberFormatException e) {
				return -1;
			}
		}
		return total;
	}

	/** {@code "3d 22h"} in seconds, or -1 if there is no number with a unit. */
	private static long units(String s) {
		Matcher m = UNIT.matcher(s);
		long total = 0;
		boolean any = false;
		while (m.find()) {
			any = true;
			long n = Long.parseLong(m.group(1));
			total += switch (m.group(2)) {
				case "d" -> n * 86400;
				case "h" -> n * 3600;
				case "m" -> n * 60;
				default -> n;
			};
		}
		return any ? total : -1;
	}
}
