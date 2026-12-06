package dev.janisfox.events;

import java.util.List;

import dev.janisfox.util.TextUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Small helpers shared by the event features. */
final class EventsUtil {
	private EventsUtil() {}

	/** Lore lines without formatting codes, trimmed. */
	static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return List.of();
		return lore.lines().stream().map(c -> TextUtil.strip(c.getString()).trim()).toList();
	}

	/** Item name without formatting codes. */
	static String name(ItemStack stack) {
		return TextUtil.strip(stack.getHoverName().getString()).trim();
	}

	/** {@code 5:07} or {@code 1:02:03}. */
	static String clock(long ms) {
		long s = Math.max(0, ms / 1000);
		long h = s / 3600, m = s % 3600 / 60;
		return h > 0 ? String.format("%d:%02d:%02d", h, m, s % 60) : String.format("%d:%02d", m, s % 60);
	}
}
