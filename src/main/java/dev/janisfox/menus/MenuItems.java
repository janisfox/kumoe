package dev.janisfox.menus;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.util.TextUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Reading Hypixel menu items: name, lore, filler detection and the selected option of a cycle button. */
public final class MenuItems {
	/** Lore line of the selected option in Hypixel's cycle buttons, e.g. {@code "▶ Highest Bid"}. */
	private static final Pattern SELECTED = Pattern.compile("^\\s*[▶►»] ?(.+)$");
	/** Lore of page arrows, e.g. {@code "Page 3"} or {@code "Page 3/12"}. */
	private static final Pattern PAGE = Pattern.compile("(?i)^\\s*Page (\\d+)(?:\\s*/\\s*(\\d+))?\\s*$");

	private MenuItems() {}

	/** Hover name without formatting, trimmed. */
	public static String name(ItemStack stack) {
		return TextUtil.strip(stack.getHoverName().getString()).trim();
	}

	/** Lore lines without formatting (not trimmed); empty when none. */
	public static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return List.of();
		List<String> out = new ArrayList<>(lore.lines().size());
		for (var line : lore.lines()) out.add(TextUtil.strip(line.getString()));
		return out;
	}

	/** Glass panes and blank-named items Hypixel uses to frame its menus. */
	public static boolean isFiller(ItemStack stack) {
		if (stack.isEmpty()) return true;
		String name = name(stack);
		if (name.isEmpty()) return true;
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		return path.endsWith("glass_pane") && lore(stack).isEmpty();
	}

	/** The option marked with {@code ▶} in a cycle button's lore ({@code "Highest Bid"}), or null. */
	public static String selectedOption(List<String> lore) {
		for (String line : lore) {
			Matcher m = SELECTED.matcher(line);
			if (m.matches()) return m.group(1).trim();
		}
		return null;
	}

	/** {@code {page, total}} from a page arrow's lore ({@code total} 0 when unknown), or null. */
	public static int[] page(List<String> lore) {
		for (String line : lore) {
			Matcher m = PAGE.matcher(line);
			if (m.matches()) return new int[] {Integer.parseInt(m.group(1)), m.group(2) == null ? 0 : Integer.parseInt(m.group(2))};
		}
		return null;
	}

	/** First lore line that starts with {@code prefix} (after trimming), with the prefix removed and trimmed; or null. */
	public static String after(List<String> lore, String prefix) {
		for (String line : lore) {
			String t = line.trim();
			if (t.regionMatches(true, 0, prefix, 0, prefix.length())) return t.substring(prefix.length()).trim();
		}
		return null;
	}

	/** Whether any lore line contains {@code text}, ignoring case. */
	public static boolean contains(List<String> lore, String text) {
		for (String line : lore) {
			if (line.toLowerCase(java.util.Locale.ROOT).contains(text.toLowerCase(java.util.Locale.ROOT))) return true;
		}
		return false;
	}
}
