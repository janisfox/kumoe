package dev.janisfox.price;

import java.util.Locale;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.janisfox.item.SkyBlockItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * The IDs an item is listed under on each market. Most items use their plain SkyBlock ID
 * everywhere, but a few are keyed by their contents:
 *
 * <ul>
 *   <li>Enchanted books with one enchant: Bazaar {@code ENCHANTMENT_ULTIMATE_WISE_5},
 *       auction {@code ULTIMATE_WISE;5}.</li>
 *   <li>Pets: auction {@code ENDER_DRAGON;4} (type; rarity index, COMMON = 0).</li>
 *   <li>Runes: auction {@code RUNE_GEM_1}.</li>
 * </ul>
 *
 * @param id      plain SkyBlock ID (used for NPC prices)
 * @param bazaar  Bazaar product ID
 * @param auction lowest BIN key (NEU format)
 */
public record PriceKeys(String id, String bazaar, String auction) {
	private static final String[] PET_TIERS = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};

	/** Keys for {@code stack}, or null if it isn't a SkyBlock item. */
	public static PriceKeys of(ItemStack stack) {
		CompoundTag tag = SkyBlockItem.attributes(stack);
		if (tag == null) return null;
		String id = tag.getStringOr("id", "");
		if (id.isEmpty()) return null;

		switch (id) {
			case "ENCHANTED_BOOK" -> {
				CompoundTag ench = tag.getCompoundOrEmpty("enchantments");
				if (ench.size() == 1) {
					String name = ench.keySet().iterator().next();
					String upper = name.toUpperCase(Locale.ROOT);
					int level = ench.getIntOr(name, 0);
					return new PriceKeys(id, "ENCHANTMENT_" + upper + "_" + level, upper + ";" + level);
				}
			}
			case "PET" -> {
				String key = petKey(tag);
				if (key != null) return new PriceKeys(id, key, key);
			}
			case "RUNE", "UNIQUE_RUNE" -> {
				CompoundTag runes = tag.getCompoundOrEmpty("runes");
				if (runes.size() == 1) {
					String type = runes.keySet().iterator().next();
					String key = "RUNE_" + type.toUpperCase(Locale.ROOT) + "_" + runes.getIntOr(type, 0);
					return new PriceKeys(id, key, key);
				}
			}
			default -> {}
		}
		return new PriceKeys(id, id, id);
	}

	/** {@code TYPE;tierIndex} from {@code petInfo}, which Hypixel stores as a JSON string. */
	private static String petKey(CompoundTag tag) {
		String type, tier;
		var nested = tag.getCompound("petInfo");
		if (nested.isPresent()) {
			type = nested.get().getStringOr("type", "");
			tier = nested.get().getStringOr("tier", "");
		} else {
			String json = tag.getStringOr("petInfo", "");
			if (json.isEmpty()) return null;
			try {
				JsonObject info = JsonParser.parseString(json).getAsJsonObject();
				type = info.has("type") ? info.get("type").getAsString() : "";
				tier = info.has("tier") ? info.get("tier").getAsString() : "";
			} catch (RuntimeException e) {
				return null;
			}
		}
		if (type.isEmpty()) return null;
		for (int i = 0; i < PET_TIERS.length; i++) {
			if (PET_TIERS[i].equalsIgnoreCase(tier)) return type.toUpperCase(Locale.ROOT) + ";" + i;
		}
		return null;
	}
}
