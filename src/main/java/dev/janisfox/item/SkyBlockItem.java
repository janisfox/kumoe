package dev.janisfox.item;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.janisfox.util.TextUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/**
 * SkyBlock data read from an item's {@code minecraft:custom_data} component (Hypixel's former
 * {@code ExtraAttributes}).
 *
 * <pre>{@code
 * SkyBlockItem item = SkyBlockItem.of(stack);
 * if (item != null && item.recombobulated()) { ... }
 * }</pre>
 *
 * @param id             SkyBlock item ID, e.g. {@code HYPERION}
 * @param uuid           unique item UUID, or null for stackable items
 * @param reforge        reforge id (lower case, e.g. {@code withered}), or null
 * @param enchants       enchant id → level, e.g. {@code ultimate_wise → 5}; empty if none
 * @param stars          dungeon / upgrade stars, including master stars (0–10)
 * @param recombobulated whether a Recombobulator 3000 was applied
 * @param hotPotatoBooks Hot + Fuming Potato Books applied
 * @param rarity         rarity from the last lore line, {@link Rarity#UNKNOWN} if not found
 * @param data           the full attribute tag, for anything not covered above (a copy; safe to keep)
 */
public record SkyBlockItem(
	String id,
	String uuid,
	String reforge,
	Map<String, Integer> enchants,
	int stars,
	boolean recombobulated,
	int hotPotatoBooks,
	Rarity rarity,
	CompoundTag data
) {
	/** Parses {@code stack}, or returns null if it isn't a SkyBlock item. */
	public static SkyBlockItem of(ItemStack stack) {
		CompoundTag tag = attributes(stack);
		if (tag == null) return null;
		String id = tag.getStringOr("id", "");
		if (id.isEmpty()) return null;

		Map<String, Integer> enchants = new LinkedHashMap<>();
		CompoundTag ench = tag.getCompoundOrEmpty("enchantments");
		for (String key : ench.keySet()) enchants.put(key, ench.getIntOr(key, 0));

		return new SkyBlockItem(
			id,
			tag.getString("uuid").orElse(null),
			tag.getString("modifier").orElse(null),
			Collections.unmodifiableMap(enchants),
			tag.getIntOr("upgrade_level", tag.getIntOr("dungeon_item_level", 0)),
			tag.getIntOr("rarity_upgrades", 0) > 0,
			tag.getIntOr("hot_potato_count", 0),
			rarityOf(stack),
			tag);
	}

	/** Just the SkyBlock ID, or an empty string. */
	public static String idOf(ItemStack stack) {
		CompoundTag tag = attributes(stack);
		return tag == null ? "" : tag.getStringOr("id", "");
	}

	/**
	 * The SkyBlock attribute tag of {@code stack} (a copy), or null. Handles both the current flat
	 * layout and the older nested {@code ExtraAttributes} compound.
	 */
	public static CompoundTag attributes(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return null;
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || data.isEmpty()) return null;
		CompoundTag tag = data.copyTag();
		return tag.getCompound("ExtraAttributes").orElse(tag);
	}

	/** Rarity from the lore, searching from the bottom up. */
	public static Rarity rarityOf(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return Rarity.UNKNOWN;
		List<Component> lines = lore.lines();
		for (int i = lines.size() - 1; i >= 0; i--) {
			String line = TextUtil.clean(lines.get(i).getString());
			if (line.isEmpty()) continue;
			Rarity r = Rarity.fromLoreLine(line);
			if (r != Rarity.UNKNOWN) return r;
		}
		return Rarity.UNKNOWN;
	}

	public int enchantLevel(String enchant) {
		return enchants.getOrDefault(enchant, 0);
	}

	public boolean hasReforge() {
		return reforge != null && !reforge.isEmpty();
	}
}
