package dev.janisfox.mining;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.RateTracker;
import net.minecraft.network.chat.Component;

/**
 * Commission tracker: the "Commissions:" tab list section with progress per commission, plus a per session count of
 * completed commissions and commissions per hour (from the completion chat line).
 */
final class Commissions {
	/** Tab list row: {@code "Goblin Slayer: 45%"}, {@code "Mithril Miner: DONE"} (leading space trimmed). */
	private static final Pattern ROW = Patterns.compile("mining.Commissions.ROW", "^([^:]+): (\\d+(?:\\.\\d+)?%|DONE)$");
	/** Chat: {@code "Goblin Slayer Commission Complete! Visit the King to claim your rewards!"}. */
	private static final Pattern COMPLETE = Patterns.compile("mining.Commissions.COMPLETE", "^(.+?) Commission Complete!.*$");

	private static final RateTracker RATE = new RateTracker(Duration.ofMinutes(15));
	private static int done;

	private Commissions() {}

	static void init() {
		ChatHooks.onChat(COMPLETE, (Matcher m) -> {
			if (!MiningModule.COMMISSIONS.isEnabled()) return;
			done++;
			RATE.add(1);
		});
		TextHud.of("mining.commissions", "Commissions", Commissions::lines)
			.title("Commissions")
			.refreshTicks(10)
			.minWidth(100)
			.at(0.01f, 0.25f)
			.showWhen(() -> MiningModule.COMMISSIONS.isEnabled() && MiningModule.inMiningArea())
			.register();
	}

	static void reset() {
		done = 0;
		RATE.reset();
	}

	private static List<Component> lines() {
		List<String> rows = TabSection.read("Commissions", s -> ROW.matcher(s).matches());
		List<Component> out = new ArrayList<>(rows.size() + 1);
		Theme t = Theme.current;
		for (String row : rows) {
			Matcher m = ROW.matcher(row);
			if (!m.matches()) continue;
			boolean complete = m.group(2).equals("DONE");
			Component progress = Component.literal(complete ? "DONE" : m.group(2))
				.withColor(complete ? t.accent() : t.textMuted());
			out.add(Component.empty().append(Component.literal(m.group(1) + " ").withColor(t.text())).append(progress));
		}
		if (out.isEmpty() && SkyBlock.inSkyBlock() && done == 0) return out;
		if (done > 0) {
			String rate = done >= 2 ? String.format(Locale.ROOT, " (%.1f/h)", RATE.perHour()) : "";
			out.add(Component.literal("Completed: " + done + rate).withColor(t.textMuted()));
		}
		return out;
	}
}
