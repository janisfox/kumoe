package dev.janisfox.recipes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.janisfox.item.Rarity;
import dev.janisfox.price.PriceKeys;
import dev.janisfox.profile.ItemDecoder;
import dev.janisfox.profile.LegacyItems;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.repo.RepoRecipes;
import dev.janisfox.util.TextUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;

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
		checkModels();
		ItemStack cached = CACHE.get(id);
		if (cached != null) return cached;
		RepoItems.Item item = RepoItems.get(id);
		ItemStack stack;
		if (item == null) {
			stack = new ItemStack(Items.PAPER);
			stack.set(DataComponents.CUSTOM_NAME, Component.literal(id));
		} else {
			stack = new ItemStack(LegacyItems.resolveNamed(item.legacyId(), item.damage()));
			stack.set(DataComponents.CUSTOM_NAME, ItemDecoder.legacy(item.rawName()));
			List<Component> lore = new ArrayList<>(item.lore().size());
			for (String line : item.lore()) lore.add(ItemDecoder.legacy(line));
			if (!lore.isEmpty()) stack.set(DataComponents.LORE, new ItemLore(lore));
			if (item.texture() != null) ItemDecoder.applyTexture(stack, item.texture(), "");
			if (item.color() >= 0) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(item.color()));
			if (item.glint()) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			stack.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT
				.withHidden(DataComponents.ATTRIBUTE_MODIFIERS, true)
				.withHidden(DataComponents.DYED_COLOR, true));
			applyModel(stack, item.itemModel());
		}
		CompoundTag tag = new CompoundTag();
		tag.putString("id", id);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		if (CACHE.size() > 4000) CACHE.clear();
		CACHE.put(id, stack);
		return stack;
	}

	private static final Identifier MISSING = Identifier.fromNamespaceAndPath("kumoe", "missing_probe");
	private static Object modelsSeen;

	/**
	 * Uses the item model Hypixel puts on the live item ({@code hypixel_skyblock:item/...}) when a loaded resource
	 * pack (the Hypixel pack, or the player's own) provides it, so the list looks like the items in game. Without the
	 * model the stack keeps its base item, which also picks up vanilla-item retextures of the player's packs.
	 */
	private static void applyModel(ItemStack stack, String model) {
		if (model == null || model.startsWith("minecraft:")) return;
		Identifier id = Identifier.tryParse(model);
		if (id == null) return;
		ModelManager models = Minecraft.getInstance().getModelManager();
		if (models.getItemModel(id) != models.getItemModel(MISSING)) stack.set(DataComponents.ITEM_MODEL, id);
	}

	/** Packs load and unload (the Hypixel pack only exists while on Hypixel): rebuild the stacks after a reload. */
	private static void checkModels() {
		Object now = Minecraft.getInstance().getModelManager().getItemModel(MISSING);
		if (now != modelsSeen) {
			modelsSeen = now;
			CACHE.clear();
		}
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
