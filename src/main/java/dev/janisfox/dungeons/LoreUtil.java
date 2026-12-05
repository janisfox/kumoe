package dev.janisfox.dungeons;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.janisfox.util.TextUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Small helpers for reading item stacks. */
final class LoreUtil {
	private LoreUtil() {}

	/** Lore lines with formatting removed (not trimmed); empty list when none. */
	static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return List.of();
		List<String> out = new ArrayList<>(lore.lines().size());
		for (var line : lore.lines()) out.add(TextUtil.strip(line.getString()));
		return out;
	}

	static String name(ItemStack stack) {
		return TextUtil.strip(stack.getHoverName().getString()).trim();
	}

	/** Registry path, e.g. {@code red_stained_glass_pane}. */
	static String path(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
	}

	static String upper(String s) {
		return s.toUpperCase(Locale.ROOT);
	}

	static int roman(String s) {
		if (s.matches("\\d+")) return Integer.parseInt(s);
		int total = 0, prev = 0;
		for (int i = s.length() - 1; i >= 0; i--) {
			int v = switch (s.charAt(i)) {
				case 'I' -> 1; case 'V' -> 5; case 'X' -> 10; case 'L' -> 50; case 'C' -> 100;
				default -> 0;
			};
			total += v < prev ? -v : v;
			prev = Math.max(prev, v);
		}
		return total;
	}
}
