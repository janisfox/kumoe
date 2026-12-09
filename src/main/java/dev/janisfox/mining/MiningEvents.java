package dev.janisfox.mining;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/**
 * Mining events of the current lobby (Goblin Raid, Raffle, Mithril Gourmand, Better Together, ...), read from the
 * chat announcements and the tab list. There is no reliable public API for upcoming events, so only the active ones
 * of the lobby you are in are shown. Event lines are guesses and need an in-game check.
 */
final class MiningEvents {
	/** Chat: {@code "PASSIVE EVENT RAFFLE RUNNING FOR 5:00!"} / {@code "ACTIVE EVENT GOBLIN RAID RUNNING FOR 0:20!"}. */
	private static final Pattern CHAT = Patterns.compile("mining.MiningEvents.CHAT", "^(?:PASSIVE|ACTIVE) EVENT (.+?) RUNNING FOR (\\d+):(\\d+)!?$");
	/** Chat: {@code "2X POWDER STARTED!"}, {@code "MITHRIL GOURMAND ENDED!"} style lines (no duration). */
	private static final Pattern ENDED = Patterns.compile("mining.MiningEvents.ENDED", "^(?:PASSIVE|ACTIVE) EVENT (.+?) (?:ENDED|OVER)!?$");
	/** Tab row: {@code "Event: Gone with the Wind"} (sometimes followed by {@code "Ends in: 12m"} on the next row). */
	private static final Pattern TAB_EVENT = Patterns.compile("mining.MiningEvents.TAB_EVENT", "^Event: (.+)$");
	private static final Pattern TAB_ENDS = Patterns.compile("mining.MiningEvents.TAB_ENDS", "^Ends in: (?:(\\d+)m)?\\s*(?:(\\d+)s)?$");

	/** Event name to end time (epoch millis, 0 = unknown). */
	private static final Map<String, Long> ACTIVE = new LinkedHashMap<>();
	private static List<Component> lines = List.of();
	private static int ticks;

	private MiningEvents() {}

	static void init() {
		ChatHooks.onChat(CHAT, (Matcher m) -> {
			if (!MiningModule.EVENTS.isEnabled()) return;
			long secs = Long.parseLong(m.group(2)) * 60 + Long.parseLong(m.group(3));
			ACTIVE.put(title(m.group(1)), System.currentTimeMillis() + secs * 1000);
		});
		ChatHooks.onChat(ENDED, (Matcher m) -> ACTIVE.remove(title(m.group(1))));
		SkyBlock.onIslandChange(i -> ACTIVE.clear());
		Safe.endTick(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			if (!MiningModule.EVENTS.isEnabled() || !MiningModule.inMiningArea()) return;
			readTab();
			rebuild();
		});
		TextHud.of("mining.events", "Mining events", () -> lines)
			.title("Mining events")
			.refreshTicks(10)
			.minWidth(110)
			.at(0.01f, 0.35f)
			.showWhen(() -> MiningModule.EVENTS.isEnabled() && MiningModule.inMiningArea() && !lines.isEmpty())
			.register();
	}

	private static String title(String upper) {
		StringBuilder sb = new StringBuilder();
		for (String w : upper.toLowerCase(java.util.Locale.ROOT).split(" ")) {
			if (w.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		return sb.toString();
	}

	private static void readTab() {
		List<String> tab = SkyBlock.tabLines();
		for (int i = 0; i < tab.size(); i++) {
			Matcher m = TAB_EVENT.matcher(tab.get(i).trim());
			if (!m.matches()) continue;
			long end = 0;
			if (i + 1 < tab.size()) {
				Matcher e = TAB_ENDS.matcher(tab.get(i + 1).trim());
				if (e.matches() && (e.group(1) != null || e.group(2) != null)) {
					long secs = (e.group(1) == null ? 0 : Long.parseLong(e.group(1)) * 60) + (e.group(2) == null ? 0 : Long.parseLong(e.group(2)));
					end = System.currentTimeMillis() + secs * 1000;
				}
			}
			String name = m.group(1).trim();
			if (end > 0 || !ACTIVE.containsKey(name)) ACTIVE.put(name, end);
		}
	}

	private static void rebuild() {
		long now = System.currentTimeMillis();
		Theme t = Theme.current;
		List<Component> out = new ArrayList<>();
		for (Iterator<Map.Entry<String, Long>> it = ACTIVE.entrySet().iterator(); it.hasNext();) {
			Map.Entry<String, Long> e = it.next();
			long end = e.getValue();
			if (end > 0 && end < now) {
				it.remove();
				continue;
			}
			var line = Component.empty().append(Component.literal(e.getKey() + " ").withColor(t.text()));
			if (end > 0) line.append(Component.literal(TextUtil.formatAge(java.time.Duration.ofMillis(end - now))).withColor(t.accent()));
			out.add(line);
		}
		lines = out;
	}
}
