package dev.janisfox.rift;

import java.util.List;

import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Rift timer: the Rift shows the time left as the player's experience level (in seconds), which is what this reads.
 * Shows it as a HUD and warns once when it drops below the configured limit.
 */
final class RiftTimer {
	private static int left = -1, max;
	private static boolean warned;
	private static String text = "";

	private RiftTimer() {}

	static void init() {
		SkyBlock.onIslandChange(i -> {
			left = -1;
			max = 0;
			warned = false;
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> tick(mc));
		TextHud.of("rift.timer", "Rift timer", RiftTimer::lines)
			.title("Rift")
			.refreshTicks(10)
			.minWidth(70)
			.at(0.45f, 0.02f)
			.showWhen(() -> RiftModule.TIMER.isEnabled() && SkyBlock.isOn(Island.THE_RIFT))
			.register();
	}

	private static void tick(Minecraft mc) {
		if (!RiftModule.TIMER.isEnabled() || mc.player == null || !SkyBlock.isOn(Island.THE_RIFT)) {
			left = -1;
			return;
		}
		int now = mc.player.experienceLevel;
		if (now > max) {
			max = now;
			warned = false;
		}
		left = now;
		int warn = RiftModule.TIMER_WARN.get();
		if (warn > 0 && left > 0 && left <= warn && !warned) {
			warned = true;
			Notify.title("Rift time low", format(left) + " left", true);
		}
		if (left > warn) warned = false;
	}

	private static List<Component> lines() {
		if (left < 0) return List.of();
		String color = left <= 60 ? "§c" : left <= 300 ? "§e" : "§b";
		text = color + format(left) + (max > 0 ? " §8/ " + format(max) : "");
		return List.of(Component.literal(text));
	}

	static String format(int seconds) {
		int h = seconds / 3600, m = seconds % 3600 / 60, s = seconds % 60;
		if (h > 0) return h + "h " + m + "m";
		if (m > 0) return m + "m " + s + "s";
		return s + "s";
	}
}
