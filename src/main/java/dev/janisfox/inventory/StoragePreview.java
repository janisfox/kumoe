package dev.janisfox.inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.storage.StorageCache;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/**
 * Backpack / ender chest preview in the tooltip of the page buttons of the storage menu, from {@link StorageCache}. Shows
 * the most numerous items and how long ago the page was last seen.
 */
public final class StoragePreview {
	public static final Feature PREVIEW = Features.register(new Feature("inventory.storage_preview", Category.INVENTORY, "Storage preview")
		.description("Hover an ender chest page or backpack in the storage menu to see what is inside, from the last time you opened it."));

	// Example: "Ender Chest Page 3"
	private static final Pattern ENDER = Patterns.compile("inventory.StoragePreview.ENDER", "^Ender Chest Page (\\d+)$");
	// Example: "Backpack Slot 2" (the button name, with a rank prefix in some cases)
	private static final Pattern BACKPACK = Patterns.compile("inventory.StoragePreview.BACKPACK", "^.*Backpack Slot (\\d+)$");
	private static final int MAX_LINES = 8;

	private StoragePreview() {}

	public static void init() {
		Safe.tooltip((stack, context, flag, lines) -> {
			if (!PREVIEW.isEnabled() || !SkyBlock.inSkyBlock()) return;
			String name = TextUtil.strip(stack.getHoverName().getString()).strip();
			String key = keyOf(name);
			if (key == null) return;
			StorageCache.Snapshot snap = StorageCache.menus().get(key);
			if (snap == null || snap.items.isEmpty()) return;
			lines.addAll(preview(snap));
		});
	}

	/** Storage menu key for a page button name, or null. */
	static String keyOf(String name) {
		Matcher m = ENDER.matcher(name);
		if (m.matches()) return "enderchest:" + m.group(1);
		m = BACKPACK.matcher(name);
		if (m.matches()) return "backpack:" + m.group(1);
		return null;
	}

	private static List<Component> preview(StorageCache.Snapshot snap) {
		Theme t = Theme.current;
		Map<String, Long> totals = new java.util.LinkedHashMap<>();
		for (StorageCache.Entry e : snap.items) totals.merge(e.name, (long) e.count, Long::sum);
		List<Map.Entry<String, Long>> sorted = new ArrayList<>(totals.entrySet());
		sorted.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
		List<Component> out = new ArrayList<>();
		out.add(Component.empty());
		out.add(Component.literal("Contents (" + snap.items.size() + " stacks, seen "
			+ TextUtil.formatAge(java.time.Duration.ofMillis(Math.max(0, System.currentTimeMillis() - snap.time))) + " ago)").withColor(t.accent()));
		int shown = Math.min(MAX_LINES, sorted.size());
		for (int i = 0; i < shown; i++) {
			Map.Entry<String, Long> e = sorted.get(i);
			out.add(Component.literal(e.getValue() + "x " + e.getKey()).withColor(t.textMuted()));
		}
		if (sorted.size() > shown) out.add(Component.literal("and " + (sorted.size() - shown) + " more").withColor(t.textMuted()));
		return out;
	}
}
