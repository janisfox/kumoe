package dev.janisfox.qol;

import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;

/**
 * Small warnings: a title when the server announces a restart, and a title when your inventory fills up while you
 * gather. Display only.
 */
final class Warnings {
	static final Feature RESTART = Features.register(new Feature("qol.restart_alert", Category.QOL, "Server restart alert")
		.description("Big title when Hypixel announces that your server will restart, so you can finish what you are doing."));
	static final Feature FULL = Features.register(new Feature("qol.inventory_full", Category.QOL, "Inventory full warning")
		.description("Title when your inventory has no free slot left, once each time it fills up.")
		.defaultEnabled(false));
	static final BoolSetting FULL_GATHERING = Settings.register(
		new BoolSetting("qol.inventory_full.gathering", Category.QOL, "Only on gathering islands", true)
			.description("Only warn in the mines (Gold Mine, Deep Caverns, Dwarven Mines, Crystal Hollows, Mineshafts), the Garden, "
				+ "farming islands, Park, Galatea, the End and Crimson Isle.")
			.parent(FULL));

	/** Chat: {@code "[Important] This server will restart soon: Scheduled Reboot"} (also "Game Update"). */
	private static final Pattern RESTART_SOON = Pattern.compile("^\\[Important] This server will restart soon: (.+)$");
	private static final long RESTART_COOLDOWN_MS = 60_000;

	private static long lastRestart;
	private static boolean wasFull;
	private static int ticks;

	private Warnings() {}

	static void init() {
		ChatHooks.onChat(RESTART_SOON, m -> {
			if (!RESTART.isEnabled()) return;
			long now = System.currentTimeMillis();
			if (now - lastRestart < RESTART_COOLDOWN_MS) return;
			lastRestart = now;
			Notify.title("SERVER RESTART", m.group(1), true);
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			checkFull(mc);
		});
	}

	private static void checkFull(Minecraft mc) {
		if (!FULL.isEnabled() || mc.player == null || !SkyBlock.inSkyBlock()) {
			wasFull = false;
			return;
		}
		if (FULL_GATHERING.get() && !SkyBlock.isOn(Island.DWARVEN_MINES, Island.CRYSTAL_HOLLOWS, Island.MINESHAFT,
			Island.DEEP_CAVERNS, Island.GOLD_MINE, Island.GARDEN, Island.THE_PARK, Island.GALATEA, Island.FARMING_ISLANDS,
			Island.THE_END, Island.CRIMSON_ISLE)) {
			wasFull = false;
			return;
		}
		Inventory inv = mc.player.getInventory();
		boolean full = true;
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			if (inv.getItem(i).isEmpty()) {
				full = false;
				break;
			}
		}
		if (full && !wasFull) Notify.title("INVENTORY FULL", "", true);
		wasFull = full;
	}
}
