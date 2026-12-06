package dev.janisfox.combat;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.network.chat.Component;

/**
 * Broodmother state in the Spider's Den, read from the sidebar or tab list, with the time since it last changed. The
 * game itself only shows the state; Arachne and area miniboss spawn timers are not available as text.
 */
public final class SpidersDen {
	// "Broodmother: Soon", "Broodmother: Slain", "Broodmother: Imminent"
	private static final Pattern STATE = Pattern.compile("Broodmother:?\\s*(.+)$");

	private static String state;
	private static long changedAt;
	private static int ticks;

	private SpidersDen() {}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			update();
		});
		TextHud.of("combat.broodmother", "Broodmother", SpidersDen::lines)
			.title("Spider's Den")
			.refreshTicks(10)
			.minWidth(100)
			.at(0.02f, 0.4f)
			.showWhen(() -> CombatSettings.DEN.isEnabled() && SkyBlock.isOn(Island.SPIDERS_DEN) && state != null)
			.register();
	}

	private static void update() {
		if (!SkyBlock.isOn(Island.SPIDERS_DEN)) {
			state = null;
			return;
		}
		String now = find(SkyBlock.scoreboardLines());
		if (now == null) now = find(SkyBlock.tabLines());
		if (now == null) return;
		if (!now.equals(state)) {
			state = now;
			changedAt = System.currentTimeMillis();
		}
	}

	private static String find(List<String> lines) {
		for (String line : lines) {
			Matcher m = STATE.matcher(line.strip());
			if (m.find()) return m.group(1).strip();
		}
		return null;
	}

	private static List<Component> lines() {
		Theme t = Theme.current;
		long secs = (System.currentTimeMillis() - changedAt) / 1000;
		return List.of(
			Component.literal("Broodmother: " + state).withStyle(s -> s.withColor(t.accent() & 0xFFFFFF)),
			Component.literal(String.format("Since change: %d:%02d", secs / 60, secs % 60)).withStyle(s -> s.withColor(t.textMuted() & 0xFFFFFF)));
	}
}
