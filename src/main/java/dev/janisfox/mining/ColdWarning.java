package dev.janisfox.mining;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import net.minecraft.network.chat.Component;

/** Cold in the Glacite Tunnels: a small HUD and a title when cold reaches the configured value. */
final class ColdWarning {
	/** Scoreboard line: {@code "Cold: -25❄"}. */
	private static final Pattern COLD = Patterns.compile("mining.ColdWarning.COLD", "Cold: -?(\\d+)");

	private static int cold;
	private static boolean warned;
	private static int ticks;

	private ColdWarning() {}

	static int cold() {
		return cold;
	}

	static void init() {
		Safe.endTick(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			if (!MiningModule.COLD.isEnabled() || !MiningModule.inMiningArea()) return;
			int found = 0;
			for (String line : SkyBlock.scoreboardLines()) {
				Matcher m = COLD.matcher(line);
				if (m.find()) found = Integer.parseInt(m.group(1));
			}
			cold = found;
			if (cold >= MiningModule.COLD_WARN.get()) {
				if (!warned) Notify.title("Cold: " + cold, "Warm up soon", true);
				warned = true;
			} else if (cold < MiningModule.COLD_WARN.get() - 10) warned = false;
		});
		TextHud.of("mining.cold", "Cold", () -> List.<Component>of(
				Component.literal("Cold -" + cold).withColor(cold >= MiningModule.COLD_WARN.get() ? Theme.current.danger() : Theme.current.textMuted())))
			.refreshTicks(10)
			.minWidth(60)
			.at(0.01f, 0.2f)
			.showWhen(() -> MiningModule.COLD.isEnabled() && MiningModule.inMiningArea() && cold > 0)
			.register();
	}
}
