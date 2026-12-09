package dev.janisfox.feature;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Settings screen sections, shown in declaration order. A category with no features and no settings is hidden from
 * the settings screen, so declaring one costs nothing.
 */
public enum Category {
	GENERAL("General", "Look and feel of Kumoe, sounds and global options.", Items.COMPARATOR),
	PRICES("Prices", "Market prices and craft costs in item tooltips.", Items.GOLD_INGOT),
	HUD("HUD", "Information widgets on your screen. Move them with the HUD editor.", Items.COMPASS),
	QOL("Quality of Life", "Item protection, search, reminders and small helpers.", Items.CRAFTING_TABLE),
	CHAT("Chat", "Hide, compact and copy chat messages.", Items.WRITABLE_BOOK),
	BAZAAR_AH("Bazaar & Auction House", "Order tracking, flips and auction deal overlays.", Items.EMERALD),
	DUNGEONS("Dungeons", "Score, secrets, rooms and chest profit.", Items.WITHER_SKELETON_SKULL),
	MINING("Mining", "Commissions, powder and forge timers.", Items.DIAMOND_PICKAXE),
	FARMING("Farming", "Garden visitors, crop rates, pests and contests.", Items.GOLDEN_HOE),
	SLAYER("Slayer & Combat", "Slayer quests, boss alerts, profit and mob highlights.", Items.DIAMOND_SWORD),
	FISHING("Fishing", "Bobber timer, catch alerts and creature trackers.", Items.FISHING_ROD),
	WAYPOINTS("Waypoints", "Saved locations, beams and shared coordinates.", Items.FILLED_MAP),
	PROFILE("Profile", "Profile viewer and API access.", Items.PLAYER_HEAD),
	SCOREBOARD("Scoreboard & Tab List", "Custom sidebar and tab list layouts.", Items.OAK_SIGN),
	INVENTORY("Inventory", "Item overlays, storage search, equipment and inventory buttons.", Items.CHEST),
	MENUS("Custom Menus", "Kumoe's own screens for Hypixel menus: Party Finder, Auction House and Bazaar.", Items.ITEM_FRAME),
	RECIPES("Recipes & Item List", "Item list, recipe screen, craft helper and recipe tree.", Items.CRAFTING_TABLE),
	SCAM("Scam Protection", "Warnings about scams, risky trades and suspicious offers.", Items.SHIELD),
	CRIMSON("Kuudra & Crimson Isle", "Kuudra, reputation, miniboss timers and the Dojo.", Items.NETHERRACK),
	FORAGING("Foraging & Hunting", "Trees, galatea and hunting helpers.", Items.OAK_SAPLING),
	DIANA("Diana", "Mythological ritual burrow guesses and trackers.", Items.GOLDEN_SHOVEL),
	RIFT("The Rift", "Rift puzzles, timers and trackers.", Items.ENDER_EYE),
	EVENTS("Events", "Mayors, calendar events, jacob and other timed events.", Items.CLOCK),
	MISC("Misc", "Minions, pets and small helpers.", Items.BUNDLE),
	RENDER("Rendering", "Performance and rendering tweaks.", Items.SPYGLASS),
	KEYBINDS("Keybinds", "Every Kumoe key. Click a key, then press the new one; Backspace unbinds.", Items.TRIPWIRE_HOOK);

	public final String displayName;
	/** One-line summary shown on the category card and at the top of the category page. */
	public final String description;
	/** Item drawn as the category icon. */
	public final Item icon;

	Category(String displayName, String description, Item icon) {
		this.displayName = displayName;
		this.description = description;
		this.icon = icon;
	}
}
