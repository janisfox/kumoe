package dev.janisfox.inventory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.item.Rarity;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.repo.Repo;
import dev.janisfox.repo.RepoConstants;
import dev.janisfox.util.TextUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Enchantments an item could still get, from the repo's {@code enchants.json}: {@code enchants} lists the enchantments
 * per item type ({@code SWORD}, {@code BOOTS}, {@code FISHING_ROD}, ...) and {@code enchant_pools} groups enchantments
 * that exclude each other. Ultimate enchantments are left out (only one fits). Formats are read tolerantly; with no
 * data nothing is shown.
 */
final class MissingEnchants {
	private static int builtFor = -1;
	private static Map<String, List<String>> byType = Map.of();
	private static List<Set<String>> pools = List.of();

	private MissingEnchants() {}

	/** Pretty names of missing enchantments, sorted; empty if none or unknown. */
	static List<String> missing(SkyBlockItem sb, ItemStack stack) {
		load();
		if (byType.isEmpty()) return List.of();
		List<String> applicable = applicable(stack);
		if (applicable.isEmpty()) return List.of();
		Set<String> have = new HashSet<>();
		for (String e : sb.enchants().keySet()) have.add(e.toLowerCase(Locale.ROOT));
		List<String> out = new ArrayList<>();
		for (String e : applicable) {
			String id = e.toLowerCase(Locale.ROOT);
			if (id.startsWith("ultimate_") || have.contains(id) || blockedByPool(id, have)) continue;
			out.add(pretty(id));
		}
		out.sort(String::compareTo);
		return out;
	}

	/** Wraps {@code names} into tooltip lines of about {@code width} characters. */
	static List<Component> lines(List<String> names, int color, int width) {
		List<Component> out = new ArrayList<>();
		StringBuilder sb = new StringBuilder(" ");
		for (String n : names) {
			if (sb.length() > 1 && sb.length() + n.length() + 2 > width) {
				out.add(Component.literal(sb.toString()).withColor(color));
				sb = new StringBuilder(" ");
			}
			if (sb.length() > 1) sb.append(", ");
			sb.append(n);
		}
		if (sb.length() > 1) out.add(Component.literal(sb.toString()).withColor(color));
		return out;
	}

	private static boolean blockedByPool(String id, Set<String> have) {
		for (Set<String> pool : pools) {
			if (!pool.contains(id)) continue;
			for (String h : have) if (pool.contains(h)) return true;
		}
		return false;
	}

	/** Enchantments for the item's type, read from the last lore line ({@code "LEGENDARY DUNGEON SWORD"}). */
	private static List<String> applicable(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null || lore.lines().isEmpty()) return List.of();
		String last = TextUtil.strip(lore.lines().getLast().getString()).trim().toUpperCase(Locale.ROOT);
		// Recombobulated items wrap the line in obfuscated "a" characters.
		if (last.startsWith("A ") && last.endsWith(" A")) last = last.substring(2, last.length() - 2);
		Rarity r = Rarity.fromLoreLine(last);
		if (r == Rarity.UNKNOWN) return List.of();
		String type = last.replaceFirst("^.*?\\b" + r.displayName() + "\\b\\s*", "").replace("DUNGEON ", "").trim();
		if (type.isEmpty()) return List.of();
		List<String> list = byType.get(type.replace(' ', '_'));
		if (list == null) {
			String[] words = type.split(" ");
			list = byType.get(words[words.length - 1]);
		}
		return list == null ? List.of() : list;
	}

	private static synchronized void load() {
		int version = Repo.version();
		if (version == builtFor) return;
		builtFor = version;
		JsonElement root = RepoConstants.json("enchants");
		if (!root.isJsonObject()) return;
		JsonObject o = root.getAsJsonObject();
		java.util.HashMap<String, List<String>> types = new java.util.HashMap<>();
		if (o.has("enchants") && o.get("enchants").isJsonObject()) {
			for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("enchants").entrySet()) {
				if (!e.getValue().isJsonArray()) continue;
				List<String> l = new ArrayList<>();
				for (JsonElement x : e.getValue().getAsJsonArray()) if (x.isJsonPrimitive()) l.add(x.getAsString());
				types.put(e.getKey().toUpperCase(Locale.ROOT), List.copyOf(l));
			}
		}
		List<Set<String>> p = new ArrayList<>();
		if (o.has("enchant_pools") && o.get("enchant_pools").isJsonArray()) {
			for (JsonElement pool : o.getAsJsonArray("enchant_pools")) {
				if (!pool.isJsonArray()) continue;
				Set<String> set = new HashSet<>();
				for (JsonElement x : pool.getAsJsonArray()) if (x.isJsonPrimitive()) set.add(x.getAsString().toLowerCase(Locale.ROOT));
				if (set.size() > 1) p.add(set);
			}
		}
		byType = Map.copyOf(types);
		pools = List.copyOf(p);
	}

	private static String pretty(String id) {
		StringBuilder sb = new StringBuilder();
		for (String w : id.split("_")) {
			if (w.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		return sb.toString();
	}
}
