package dev.janisfox.recipes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.janisfox.item.Rarity;
import dev.janisfox.price.PriceKeys;
import dev.janisfox.profile.ItemDecoder;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.repo.RepoRecipes;
import dev.janisfox.util.TextUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/**
 * Display stacks for repo items (name, lore and a SkyBlock id, so the price tooltip works on them), item lookup by
 * name or id, and the search syntax of the item list.
 *
 * <p>Search syntax: plain words must all appear in the name or id; {@code @legendary} filters by rarity;
 * {@code #sword} filters by the type line ({@code LEGENDARY DUNGEON SWORD}); {@code ~word} filters by lore text.
 */
public final class RecipeItems {
	private static final Map<String, ItemStack> CACHE = new HashMap<>();
	private static List<RepoItems.Item> sorted = List.of();
	private static int sortedFor = -1;

	private RecipeItems() {}

	/** A display stack (count 1) for a repo item id, or a plain paper named after the id when unknown. */
	public static ItemStack stack(String id) {
		ItemStack cached = CACHE.get(id);
		if (cached != null) return cached;
		RepoItems.Item item = RepoItems.get(id);
		ItemStack stack;
		if (item == null) {
			stack = new ItemStack(Items.PAPER);
			stack.set(DataComponents.CUSTOM_NAME, Component.literal(id));
		} else {
			stack = new ItemStack(resolve(item.legacyId()));
			stack.set(DataComponents.CUSTOM_NAME, ItemDecoder.legacy(item.rawName()));
			List<Component> lore = new ArrayList<>(item.lore().size());
			for (String line : item.lore()) lore.add(ItemDecoder.legacy(line));
			if (!lore.isEmpty()) stack.set(DataComponents.LORE, new ItemLore(lore));
		}
		CompoundTag tag = new CompoundTag();
		tag.putString("id", id);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		if (CACHE.size() > 4000) CACHE.clear();
		CACHE.put(id, stack);
		return stack;
	}

	/** Same, with a count shown on the stack (capped to 99 for rendering). */
	public static ItemStack stack(String id, double count) {
		if (RepoRecipes.COINS.equals(id)) {
			ItemStack coins = new ItemStack(Items.GOLD_INGOT, 1);
			coins.set(DataComponents.CUSTOM_NAME, Component.literal("§6" + TextUtil.formatCoins(count) + " coins"));
			return coins;
		}
		ItemStack copy = stack(id).copy();
		copy.setCount((int) Math.max(1, Math.min(99, Math.round(count))));
		return copy;
	}

	/** Maps a legacy 1.8 item id as written in the repo ({@code minecraft:skull}) to a current item. */
	private static Item resolve(String legacy) {
		if (legacy == null || legacy.isEmpty()) return Items.PAPER;
		String path = legacy.startsWith("minecraft:") ? legacy.substring(10) : legacy;
		path = switch (path) {
			case "skull" -> "player_head";
			case "stained_glass" -> "white_stained_glass";
			case "stained_glass_pane" -> "white_stained_glass_pane";
			case "wool" -> "white_wool";
			case "log", "log2" -> "oak_log";
			case "planks" -> "oak_planks";
			case "dye" -> "red_dye";
			case "golden_rail" -> "powered_rail";
			case "speckled_melon" -> "glistering_melon_slice";
			case "fish" -> "cod";
			case "cooked_fish" -> "cooked_cod";
			case "reeds" -> "sugar_cane";
			case "netherbrick" -> "nether_brick";
			case "sign" -> "oak_sign";
			case "wooden_door" -> "oak_door";
			case "snowball" -> "snowball";
			case "melon_block" -> "melon";
			case "mob_spawner" -> "spawner";
			case "monster_egg" -> "zombie_spawn_egg";
			case "tallgrass" -> "short_grass";
			case "yellow_flower" -> "dandelion";
			case "red_flower" -> "poppy";
			case "waterlily" -> "lily_pad";
			case "carpet" -> "white_carpet";
			case "stained_hardened_clay" -> "white_terracotta";
			case "hardened_clay" -> "terracotta";
			case "wooden_sword" -> "wooden_sword";
			case "golden_sword" -> "golden_sword";
			case "golden_pickaxe" -> "golden_pickaxe";
			case "golden_axe" -> "golden_axe";
			case "golden_shovel" -> "golden_shovel";
			case "golden_hoe" -> "golden_hoe";
			case "golden_helmet" -> "golden_helmet";
			case "golden_chestplate" -> "golden_chestplate";
			case "golden_leggings" -> "golden_leggings";
			case "golden_boots" -> "golden_boots";
			default -> path;
		};
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(path));
		return item == null || item == Items.AIR ? Items.PAPER : item;
	}

	/** NEU id of {@code stack} (pets, enchanted books resolved), or empty. */
	public static String idOf(ItemStack stack) {
		PriceKeys keys = PriceKeys.of(stack);
		if (keys == null) return "";
		return RepoItems.get(keys.auction()) != null ? keys.auction() : keys.id();
	}

	/**
	 * Item for a command argument or typed name: exact id, exact display name, else the best search hit. Null if
	 * nothing matches (or the repo is not loaded yet).
	 */
	public static RepoItems.Item find(String text) {
		if (text == null || text.isBlank()) return null;
		String t = text.strip();
		RepoItems.Item item = RepoItems.get(t.toUpperCase(Locale.ROOT).replace(' ', '_'));
		if (item != null) return item;
		item = RepoItems.byName(t);
		if (item != null) return item;
		List<RepoItems.Item> hits = RepoItems.search(t, 1);
		return hits.isEmpty() ? null : hits.get(0);
	}

	/** Every item sorted by name (cached until the repo changes). */
	private static List<RepoItems.Item> allSorted() {
		int count = RepoItems.count();
		if (count != sortedFor) {
			List<RepoItems.Item> list = new ArrayList<>(RepoItems.all());
			list.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
			sorted = list;
			sortedFor = count;
		}
		return sorted;
	}

	/** Items matching {@code query} (see class doc), at most {@code limit}. */
	public static List<RepoItems.Item> search(String query, int limit) {
		StringBuilder words = new StringBuilder();
		List<String> rarity = new ArrayList<>(), type = new ArrayList<>(), lore = new ArrayList<>();
		for (String part : (query == null ? "" : query).strip().toLowerCase(Locale.ROOT).split("\\s+")) {
			if (part.length() > 1 && part.charAt(0) == '@') rarity.add(part.substring(1));
			else if (part.length() > 1 && part.charAt(0) == '#') type.add(part.substring(1));
			else if (part.length() > 1 && part.charAt(0) == '~') lore.add(part.substring(1));
			else if (!part.isEmpty()) words.append(part).append(' ');
		}
		List<RepoItems.Item> base = words.isEmpty() ? allSorted() : RepoItems.search(words.toString(), 100000);
		if (rarity.isEmpty() && type.isEmpty() && lore.isEmpty()) {
			return base.size() > limit ? base.subList(0, limit) : base;
		}
		List<RepoItems.Item> out = new ArrayList<>();
		for (RepoItems.Item item : base) {
			if (out.size() >= limit) break;
			if (!rarityMatches(item.rarity(), rarity)) continue;
			String typeLine = item.typeLine().toLowerCase(Locale.ROOT);
			boolean ok = true;
			for (String s : type) ok &= typeLine.contains(s);
			if (ok && !lore.isEmpty()) {
				String all = TextUtil.strip(String.join(" ", item.lore())).toLowerCase(Locale.ROOT);
				for (String s : lore) ok &= all.contains(s);
			}
			if (ok) out.add(item);
		}
		return out;
	}

	private static boolean rarityMatches(Rarity r, List<String> wanted) {
		for (String w : wanted) if (!r.name().toLowerCase(Locale.ROOT).startsWith(w)) return false;
		return true;
	}
}
