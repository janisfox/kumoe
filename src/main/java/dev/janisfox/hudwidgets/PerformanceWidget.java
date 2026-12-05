package dev.janisfox.hudwidgets;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.ui.hud.TextHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.debugchart.LocalSampleLogger;

/**
 * FPS, ping and estimated TPS.
 *
 * <p>Ping: the client only measures a real round trip while the network debug charts are open (F3 + 3), because that
 * is when vanilla sends its ping request; Kumoe never sends packets of its own. While the charts are on, the latest
 * sample is shown; otherwise the tab list latency is used (marked with {@code ~}, Hypixel often reports 0 there which
 * is shown as {@code ?}).
 */
final class PerformanceWidget {
	static final Feature FEATURE = Features.register(new Feature("hud.performance", Category.HUD, "FPS, ping and TPS")
		.description("Frames per second, ping and the server tick rate (estimated from world time packets).")
		.defaultEnabled(false));
	static final BoolSetting SHOW_FPS = Settings.register(new BoolSetting("hud.performance.fps", Category.HUD, "Show FPS", true).parent(FEATURE));
	static final BoolSetting SHOW_PING = Settings.register(new BoolSetting("hud.performance.ping", Category.HUD, "Show ping", true)
		.description("Measured while the F3+3 network charts are open, tab list latency otherwise.").parent(FEATURE));
	static final BoolSetting SHOW_TPS = Settings.register(new BoolSetting("hud.performance.tps", Category.HUD, "Show TPS", true)
		.description("Estimate from the interval of world time packets, not an exact value.").parent(FEATURE));

	private PerformanceWidget() {}

	static void init() {
		TextHud.of("hud.performance", "FPS / Ping / TPS", PerformanceWidget::lines)
			.refreshTicks(10)
			.minWidth(60)
			.at(0.01f, 0.10f)
			.showWhen(() -> FEATURE.isEnabled() && Minecraft.getInstance().level != null)
			.register();
	}

	private static List<Component> lines() {
		Minecraft mc = Minecraft.getInstance();
		List<Component> out = new ArrayList<>(3);
		if (SHOW_FPS.enabled()) out.add(Component.literal(HudFormat.line("FPS", String.valueOf(mc.getFps()))));
		if (SHOW_PING.enabled()) out.add(Component.literal(ping(mc)));
		if (SHOW_TPS.enabled()) {
			double tps = TpsTracker.tps();
			String color = tps >= 19 ? "§a" : tps >= 15 ? "§e" : "§c";
			out.add(Component.literal(HudFormat.line("TPS ~", Double.isNaN(tps) ? "?" : color + String.format("%.1f", tps))));
		}
		return out;
	}

	private static String ping(Minecraft mc) {
		if (mc.getDebugOverlay().showNetworkCharts()) {
			LocalSampleLogger log = mc.getDebugOverlay().getPingLogger();
			if (log.size() > 0) return HudFormat.line("Ping", colored(log.get(log.size() - 1)) + "ms");
		}
		ClientPacketListener conn = mc.getConnection();
		PlayerInfo info = conn == null || mc.player == null ? null : conn.getPlayerInfo(mc.player.getUUID());
		int latency = info == null ? 0 : info.getLatency();
		return HudFormat.line("Ping ~", latency <= 0 ? "?" : colored(latency) + "ms");
	}

	private static String colored(long ms) {
		return (ms < 100 ? "§a" : ms < 200 ? "§e" : "§c") + ms;
	}
}
