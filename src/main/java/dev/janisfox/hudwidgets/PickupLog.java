package dev.janisfox.hudwidgets;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Items added to or removed from your inventory (compared every few ticks) and the sack summary lines, as a short
 * fading list. Nothing is logged while a container screen is open, so moving items around does not count.
 */
final class PickupLog {
	// Example (chat): "[Sacks] +25 items. (Last 5s.)"  or  "[Sacks] +1,200 Gold Ingot, -64 Cobblestone. (Last 3s.)"
	private static final Pattern SACKS = Pattern.compile("^\\[Sacks\\] (.+?)\\. \\(Last \\d+s\\.\\)$");
	private static final int SCAN_TICKS = 5;

	static final Feature FEATURE = Features.register(new Feature("hud.pickup_log", Category.HUD, "Item pickup log")
		.description("Items that entered or left your inventory and sack changes, as a short list that fades out.")
		.defaultEnabled(false));
	static final IntSetting SECONDS = Settings.register(new IntSetting("hud.pickup_log.seconds", Category.HUD, "Show for", 6, 2, 30)
		.format(v -> v + "s").parent(FEATURE));
	static final IntSetting MAX_LINES = Settings.register(new IntSetting("hud.pickup_log.lines", Category.HUD, "Max lines", 6, 1, 15).parent(FEATURE));
	static final BoolSetting SACKS_TOO = Settings.register(new BoolSetting("hud.pickup_log.sacks", Category.HUD, "Include sack messages", true)
		.description("Add the \"[Sacks] ...\" summary lines Hypixel sends.").parent(FEATURE));

	private static final class Entry {
		String key;
		Component name;
		int delta;
		long time;
	}

	private static final List<Entry> ENTRIES = new ArrayList<>();
	private static Map<String, Integer> baseline;
	private static final Map<String, Component> NAMES = new HashMap<>();
	private static int ticks;

	private PickupLog() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks % SCAN_TICKS != 0 || !FEATURE.isEnabled() || !SkyBlock.inSkyBlock() || mc.player == null) {
				return;
			}
			if (mc.gui.screen() != null) {
				baseline = null; // re-baseline after the screen closes
				return;
			}
			scan(mc);
		});
		ChatHooks.onChat(SACKS, m -> {
			if (!FEATURE.isEnabled() || !SACKS_TOO.enabled()) return;
			add("sack:" + m.group(1), Component.literal("§7Sacks: §r" + m.group(1)), 0);
		});
		TextHud.of("hud.pickup_log", "Item pickup log", PickupLog::lines)
			.refreshTicks(5)
			.minWidth(100)
			.at(0.80f, 0.45f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	private static void scan(Minecraft mc) {
		Inventory inv = mc.player.getInventory();
		Map<String, Integer> now = new HashMap<>();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty()) continue;
			String id = SkyBlockItem.idOf(st);
			String key = id.isEmpty() ? TextUtil.strip(st.getHoverName().getString()) : id;
			now.merge(key, st.getCount(), Integer::sum);
			if (!NAMES.containsKey(key)) NAMES.put(key, st.getHoverName());
		}
		if (baseline != null) {
			for (Map.Entry<String, Integer> e : now.entrySet()) {
				int diff = e.getValue() - baseline.getOrDefault(e.getKey(), 0);
				if (diff != 0) add(e.getKey(), NAMES.get(e.getKey()), diff);
			}
			for (Map.Entry<String, Integer> e : baseline.entrySet()) {
				if (!now.containsKey(e.getKey())) add(e.getKey(), NAMES.get(e.getKey()), -e.getValue());
			}
		}
		baseline = now;
	}

	private static void add(String key, Component name, int delta) {
		long t = System.currentTimeMillis();
		for (Entry e : ENTRIES) {
			if (e.key.equals(key) && t - e.time < 3_000) {
				e.delta += delta;
				e.time = t;
				if (e.delta == 0 && delta != 0) ENTRIES.remove(e);
				return;
			}
		}
		Entry e = new Entry();
		e.key = key;
		e.name = name == null ? Component.literal(key) : name;
		e.delta = delta;
		e.time = t;
		ENTRIES.add(e);
	}

	private static List<Component> lines() {
		long now = System.currentTimeMillis();
		long ttl = SECONDS.get() * 1000L;
		ENTRIES.removeIf(e -> now - e.time > ttl);
		if (ENTRIES.isEmpty()) return List.of();
		int from = Math.max(0, ENTRIES.size() - MAX_LINES.get());
		List<Component> out = new ArrayList<>(ENTRIES.size() - from);
		for (int i = from; i < ENTRIES.size(); i++) {
			Entry e = ENTRIES.get(i);
			if (e.delta == 0) {
				out.add(e.name);
				continue;
			}
			String sign = e.delta > 0 ? "§a+" : "§c-";
			out.add(Component.literal(sign + TextUtil.formatCoins(Math.abs(e.delta)) + " ").append(e.name));
		}
		return out;
	}
}
