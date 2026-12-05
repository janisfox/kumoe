package dev.janisfox.farming;

import java.util.Locale;

import dev.janisfox.price.Prices;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

/**
 * The Garden crops: block detection, farming tool detection and per-crop value.
 *
 * <p>Block registry paths are the vanilla ones; the flower crops (sunflower / moonflower / wild rose) are matched by
 * their vanilla double plant blocks and are unverified. NPC prices are the standard NPC sell prices of the raw items
 * (per single item; drop multipliers like melon blocks are ignored).
 */
public enum Crops {
	WHEAT("Wheat", "WHEAT", 6, "wheat"),
	CARROT("Carrot", "CARROT_ITEM", 3, "carrots"),
	POTATO("Potato", "POTATO_ITEM", 3, "potatoes"),
	PUMPKIN("Pumpkin", "PUMPKIN", 10, "pumpkin"),
	MELON("Melon", "MELON", 2, "melon"),
	MUSHROOM("Mushroom", "RED_MUSHROOM", 10, "red_mushroom", "brown_mushroom"),
	COCOA("Cocoa Beans", "INK_SACK:3", 3, "cocoa"),
	CACTUS("Cactus", "CACTUS", 3, "cactus"),
	SUGAR_CANE("Sugar Cane", "SUGAR_CANE", 4, "sugar_cane"),
	NETHER_WART("Nether Wart", "NETHER_STALK", 4, "nether_wart"),
	SUNFLOWER("Sunflower", "DOUBLE_PLANT", 0, "sunflower"),
	MOONFLOWER("Moonflower", "MOONFLOWER", 0, "lilac"),
	WILD_ROSE("Wild Rose", "WILD_ROSE", 0, "rose_bush");

	public final String displayName;
	private final String bazaarId;
	private final double npc;
	private final String[] blocks;

	Crops(String displayName, String bazaarId, double npc, String... blocks) {
		this.displayName = displayName;
		this.bazaarId = bazaarId;
		this.npc = npc;
		this.blocks = blocks;
	}

	/** Coins for one crop item under the chosen price mode (NPC falls back to nothing, Bazaar falls back to NPC). */
	public double value(FarmingConfig.PriceMode mode) {
		if (mode == FarmingConfig.PriceMode.BAZAAR) {
			Prices.BazaarPrice bz = Prices.bazaar(bazaarId);
			if (bz != null && bz.instantSell() > 0) return bz.instantSell();
		}
		Double npcPrice = Prices.npcSell(bazaarId);
		return npcPrice != null && npcPrice > 0 ? npcPrice : npc;
	}

	/** Crop of a block, or null if it isn't a crop. */
	public static Crops ofBlock(Block block) {
		String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
		for (Crops c : values()) {
			for (String b : c.blocks) if (b.equals(path)) return c;
		}
		return null;
	}

	/**
	 * Crop of a farming tool id, e.g. {@code THEORETICAL_HOE_WHEAT_3}, {@code PUMPKIN_DICER}, {@code COCO_CHOPPER},
	 * {@code CACTUS_KNIFE}, {@code FUNGI_CUTTER}, {@code THEORETICAL_HOE_WARTS_1}. Null for unknown tools.
	 */
	public static Crops ofTool(String id) {
		if (id == null) return null;
		String s = id.toUpperCase(Locale.ROOT);
		if (s.contains("WHEAT")) return WHEAT;
		if (s.contains("CARROT")) return CARROT;
		if (s.contains("POTATO")) return POTATO;
		if (s.contains("PUMPKIN")) return PUMPKIN;
		if (s.contains("MELON")) return MELON;
		if (s.contains("COCO")) return COCOA;
		if (s.contains("CACTUS")) return CACTUS;
		if (s.contains("CANE")) return SUGAR_CANE;
		if (s.contains("WARTS") || s.contains("NETHER")) return NETHER_WART;
		if (s.contains("FUNGI") || s.contains("MUSHROOM")) return MUSHROOM;
		return null;
	}

	/** Matches a contest crop name from the API / user input (case insensitive, ignores spaces and underscores). */
	public static Crops byName(String name) {
		if (name == null) return null;
		String n = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
		for (Crops c : values()) {
			String d = c.displayName.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
			if (d.equals(n) || d.equals(n + "s") || (d + "s").equals(n)) return c;
		}
		if (n.equals("cocoa") || n.equals("cocoabean")) return COCOA;
		if (n.equals("mushrooms") || n.equals("redmushroom") || n.equals("brownmushroom")) return MUSHROOM;
		if (n.equals("netherwart") || n.equals("warts")) return NETHER_WART;
		if (n.equals("melonslice") || n.equals("melons")) return MELON;
		if (n.equals("cane")) return SUGAR_CANE;
		return null;
	}
}
