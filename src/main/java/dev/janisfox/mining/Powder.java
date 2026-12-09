package dev.janisfox.mining;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.RateTracker;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/**
 * Mithril / Gemstone / Glacite powder: current amount, session gain and gain per hour. The tab list "Powders:"
 * section is diffed over time (most reliable); the "You received +N ... Powder" chat line is only used while the tab
 * list does not show powder (so gains are never counted twice).
 */
final class Powder {
	/** Tab list row under "Powders:": {@code "Mithril: 1,234,567"}. */
	private static final Pattern TAB_ROW = Patterns.compile("mining.Powder.TAB_ROW", "^(Mithril|Gemstone|Glacite): ([\\d,]+)$");
	/** Chat: {@code "You received +1,234 Mithril Powder."} (also tolerates trailing text such as multiplier notes). */
	private static final Pattern CHAT_GAIN = Patterns.compile("mining.Powder.CHAT_GAIN", "^You received \\+([\\d,]+) (Mithril|Gemstone|Glacite) Powder.*$");
	/** Chat: {@code "2X POWDER STARTED!"} and {@code "2X POWDER ENDED!"} (sometimes with a prefix such as an event name). */
	private static final Pattern DOUBLE_START = Patterns.compile("mining.Powder.DOUBLE_START", "^.*2X POWDER STARTED.*$");
	private static final Pattern DOUBLE_END = Patterns.compile("mining.Powder.DOUBLE_END", "^.*2X POWDER (?:ENDED|ENDS).*$");

	private static final String[] TYPES = {"Mithril", "Gemstone", "Glacite"};
	private static final RateTracker[] RATES = new RateTracker[3];
	private static final long[] CURRENT = {-1, -1, -1};
	private static long lastTabSeen;
	private static boolean doubleActive;
	private static int ticks;

	private Powder() {}

	static void init() {
		for (int i = 0; i < RATES.length; i++) RATES[i] = new RateTracker(Duration.ofMinutes(2));
		ChatHooks.onChat(CHAT_GAIN, m -> {
			if (!MiningModule.POWDER.isEnabled()) return;
			// Tab list diffs already cover this gain while the widget is visible.
			if (System.currentTimeMillis() - lastTabSeen < 8000) return;
			int i = index(m.group(2));
			double n = TextUtil.parseNumber(m.group(1));
			if (i < 0 || Double.isNaN(n)) return;
			RATES[i].add(n);
			if (CURRENT[i] >= 0) CURRENT[i] += (long) n;
		});
		ChatHooks.onChat(DOUBLE_START, m -> doubleActive = true);
		ChatHooks.onChat(DOUBLE_END, m -> doubleActive = false);
		dev.janisfox.util.Safe.endTick(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			if (MiningModule.POWDER.isEnabled() && MiningModule.inMiningArea()) readTab();
		});
		TextHud.of("mining.powder", "Powder", Powder::lines)
			.title("Powder")
			.refreshTicks(10)
			.minWidth(110)
			.at(0.01f, 0.45f)
			.showWhen(() -> MiningModule.POWDER.isEnabled() && MiningModule.inMiningArea())
			.register();
	}

	/** Current amount of {@code type} ("Mithril", "Gemstone", "Glacite"), or -1 if not known. */
	static long current(String type) {
		int i = index(type);
		return i < 0 ? -1 : CURRENT[i];
	}

	static void reset() {
		for (RateTracker r : RATES) r.reset();
	}

	private static int index(String type) {
		for (int i = 0; i < TYPES.length; i++) if (TYPES[i].equals(type)) return i;
		return -1;
	}

	private static void readTab() {
		List<String> rows = TabSection.read("Powders", s -> TAB_ROW.matcher(s).matches());
		for (String row : rows) {
			Matcher m = TAB_ROW.matcher(row);
			if (!m.matches()) continue;
			int i = index(m.group(1));
			double v = TextUtil.parseNumber(m.group(2));
			if (i < 0 || Double.isNaN(v)) continue;
			CURRENT[i] = (long) v;
			RATES[i].update(v);
			lastTabSeen = System.currentTimeMillis();
		}
	}

	private static List<Component> lines() {
		Theme t = Theme.current;
		List<Component> out = new ArrayList<>(4);
		for (int i = 0; i < TYPES.length; i++) {
			if (CURRENT[i] < 0 && !RATES[i].isStarted()) continue;
			RateTracker r = RATES[i];
			var line = Component.empty().append(Component.literal(TYPES[i] + " ").withColor(t.text()));
			if (CURRENT[i] >= 0) line.append(Component.literal(TextUtil.formatCoins(CURRENT[i]) + " ").withColor(t.accent()));
			if (r.isStarted()) {
				line.append(Component.literal("+" + TextUtil.formatCoinsShort(r.total())
					+ " (" + TextUtil.formatCoinsShort(r.perHour()) + "/h)").withColor(t.textMuted()));
			}
			out.add(line);
		}
		if (!out.isEmpty() && doubleActive) out.add(Component.literal("2x powder active").withColor(t.accent()));
		return out;
	}
}
