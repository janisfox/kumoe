package dev.janisfox.menus;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.KumoeClient;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * {@code /kumoe menus preview <pf|ah|bazaar>}: opens a custom menu filled with made-up items, to look at a layout
 * without being on Hypixel. The menu is local only: clicks just show what they would click ({@link
 * CustomMenuScreen#isPreview}), nothing is sent.
 */
final class MenuPreview {
	private MenuPreview() {}

	static boolean open(String kind) {
		Minecraft mc = Minecraft.getInstance();
		Inventory inventory = mc.player != null ? mc.player.getInventory() : new Inventory(null, new EntityEquipment());
		ChestMenu menu = ChestMenu.sixRows(-1, inventory);
		CustomMenuScreen screen;
		switch (kind) {
			case "pf" -> {
				partyFinder(menu);
				screen = new PartyFinderMenu(menu, Component.literal("Party Finder"));
			}
			case "ah" -> {
				auctions(menu);
				screen = new AuctionsMenu(menu, Component.literal("Auctions Browser"));
			}
			case "bazaar" -> {
				bazaar(menu);
				screen = new BazaarMenu(menu, Component.literal("Bazaar ➜ Farming"));
			}
			default -> {
				return false;
			}
		}
		screen.preview = true;
		KumoeClient.openScreen(screen);
		return true;
	}

	private static void put(ChestMenu menu, int slot, Item item, String name, String... lore) {
		ItemStack stack = new ItemStack(item);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
		List<Component> lines = new ArrayList<>(lore.length);
		for (String l : lore) lines.add(Component.literal(l));
		if (!lines.isEmpty()) stack.set(DataComponents.LORE, new ItemLore(lines));
		menu.getSlot(slot).set(stack);
	}

	private static void frame(ChestMenu menu) {
		for (int i = 0; i < 54; i++) put(menu, i, Items.STAINED_GLASS_PANE.black(), " ");
	}

	private static void partyFinder(ChestMenu menu) {
		frame(menu);
		String[][] parties = {
			{"Janis", "VII", "s+ fast, need healer", "40", "Janis:Mage:48", "Bob:Archer:45"},
			{"Steve", "VII", "", "35", "Steve:Tank:39", "Alex:Healer:41", "Kai:Berserk:44", "Mia:Archer:46"},
			{"Notch", "VI", "carry 1/3", "", "Notch:Mage:50"},
			{"Herobrine", "VII", "m7 prep, all classes", "45", "Herobrine:Berserk:47", "Dinnerbone:Mage:49", "Grumm:Healer:44", "Jeb:Archer:48", "Kat:Tank:43"},
			{"Pixel", "V", "chill", "20", "Pixel:Archer:22", "Byte:Mage:25"},
			{"Ivy", "VII", "s runs, no leech", "42", "Ivy:Healer:42", "Rose:Mage:45", "Lily:Archer:41"},
		};
		int[] slots = {10, 11, 12, 13, 14, 15};
		for (int i = 0; i < parties.length; i++) {
			String[] p = parties[i];
			List<String> lore = new ArrayList<>();
			lore.add("§7Dungeon: §bThe Catacombs");
			lore.add("§7Floor: §bFloor " + p[1]);
			if (!p[2].isEmpty()) lore.add("§7Note: §f" + p[2]);
			if (!p[3].isEmpty()) lore.add("§7Dungeon Level Required: §b" + p[3]);
			lore.add("");
			lore.add("§7Members:");
			int members = p.length - 4;
			for (int m = 4; m < p.length; m++) {
				String[] mem = p[m].split(":");
				lore.add(" §b" + mem[0] + "§f: §e" + mem[1] + "§b (§e" + mem[2] + "§b)");
			}
			for (int e = members; e < 5; e++) lore.add(" §7Empty");
			lore.add("");
			lore.add(members >= 5 ? "§cThis party is full!" : "§eClick to join!");
			put(menu, slots[i], Items.PLAYER_HEAD, "§a" + p[0] + "'s Party", lore.toArray(String[]::new));
		}
		put(menu, 46, Items.EMERALD_BLOCK, "§aRefresh", "§7Refresh the list of parties.");
		put(menu, 48, Items.ARROW, "§aGo Back", "§7To Catacombs Gate");
		put(menu, 49, Items.BARRIER, "§cClose");
		put(menu, 50, Items.NETHER_STAR, "§aCreate Party", "§7List your party in the finder.");
		put(menu, 51, Items.COMPARATOR, "§aSearch Settings", "§7Dungeon: §bThe Catacombs", "§7Floor: §bFloor VII");
		put(menu, 53, Items.ARROW, "§aNext Page", "§ePage 2");
	}

	private static void auctions(ChestMenu menu) {
		frame(menu);
		String[] cats = {"§6Weapons", "§bArmor", "§2Accessories", "§cConsumables", "§eBlocks", "§dTools & Misc"};
		Item[] icons = {Items.GOLDEN_SWORD, Items.DIAMOND_CHESTPLATE, Items.APPLE, Items.POTION, Items.COBBLESTONE, Items.STICK};
		for (int i = 0; i < cats.length; i++) put(menu, i * 9, icons[i], cats[i], i == 0 ? "§aCurrently browsing!" : "§eClick to view!");
		String[][] items = {
			{"§6Hyperion", "§b[MVP§c+§b] Janis", "BIN", "812,500,000", "3h 2m 4s"},
			{"§5Juju Shortbow", "§a[VIP] Bob", "BIN", "4,950,000", "12h 1m 5s"},
			{"§6Aspect of the Dragons", "§7Steve", "Top", "1,250,000", "4m 9s"},
			{"§9Hot Potato Book", "§b[MVP] Alex", "BIN", "79,000", "1d 2h"},
			{"§dNecron's Chestplate §6✪✪✪✪✪", "§b[MVP§c+§b] Kai", "BIN", "212,000,000", "2d 4h"},
			{"§fEnchanted Cobblestone", "§7Mia", "Start", "120", "Ending Soon"},
			{"§5Terminator", "§6[MVP§c++§6] Notch", "BIN", "1,350,000,000", "6h 33m 1s"},
			{"§aSpeed Talisman", "§7Ivy", "BIN", "12,500", "20h 4m 2s"},
		};
		int[] slots = {11, 12, 13, 14, 15, 16, 20, 21};
		Item[] itemIcons = {Items.IRON_SWORD, Items.BOW, Items.DIAMOND_SWORD, Items.BOOK, Items.LEATHER_CHESTPLATE, Items.COBBLESTONE, Items.BOW, Items.PLAYER_HEAD};
		for (int i = 0; i < items.length; i++) {
			String[] a = items[i];
			String price = switch (a[2]) {
				case "BIN" -> "§7Buy it now: §6" + a[3] + " coins";
				case "Top" -> "§7Top bid: §6" + a[3] + " coins";
				default -> "§7Starting bid: §6" + a[3] + " coins";
			};
			List<String> lore = new ArrayList<>(List.of("§8-----------------", "§7Seller: " + a[1], price));
			if (!a[2].equals("BIN")) lore.add("§7Bids: §a" + (a[2].equals("Top") ? "3 bids" : "No bids"));
			lore.add("");
			lore.add("§7Ends in: §e" + a[4]);
			lore.add("");
			lore.add("§eClick to inspect!");
			put(menu, slots[i], itemIcons[i], a[0], lore.toArray(String[]::new));
		}
		put(menu, 47, Items.OAK_SIGN, "§aSearch", "§7Find items by name.");
		put(menu, 49, Items.ARROW, "§aGo Back", "§7To Auction House");
		put(menu, 50, Items.HOPPER, "§aSort", "§8Highest Bid", "§b▶ Lowest Price", "§8Ending soon", "§8Most Bids");
		put(menu, 51, Items.ENDER_EYE, "§aItem Tier", "§b▶ No filter", "§fCommon", "§aUncommon");
		put(menu, 52, Items.GOLD_BLOCK, "§aBIN Filter", "§b▶ Show All", "§8BIN Only", "§8Auctions Only");
		put(menu, 53, Items.ARROW, "§aNext Page", "§ePage 2");
	}

	private static void bazaar(ChestMenu menu) {
		frame(menu);
		String[] cats = {"§eFarming", "§bMining", "§cCombat", "§6Woods & Fishes", "§dOddities"};
		Item[] icons = {Items.GOLDEN_HOE, Items.DIAMOND_PICKAXE, Items.IRON_SWORD, Items.FISHING_ROD, Items.ENCHANTING_TABLE};
		for (int i = 0; i < cats.length; i++) put(menu, i * 9, icons[i], cats[i], i == 0 ? "§aCurrently viewing!" : "§eClick to view!");
		String[] groups = {"Wheat & Seeds", "Carrot", "Potato", "Pumpkin", "Melon", "Mushrooms", "Cocoa Beans", "Cactus", "Sugar Cane",
			"Leather & Beef", "Pork", "Chicken & Feathers", "Mutton", "Rabbit", "Nether Warts"};
		Item[] groupIcons = {Items.WHEAT, Items.CARROT, Items.POTATO, Items.PUMPKIN, Items.MELON, Items.RED_MUSHROOM, Items.COCOA_BEANS,
			Items.CACTUS, Items.SUGAR_CANE, Items.LEATHER, Items.PORKCHOP, Items.CHICKEN, Items.MUTTON, Items.RABBIT, Items.NETHER_WART};
		int[] slots = {11, 12, 13, 14, 15, 16, 20, 21, 22, 23, 24, 25, 29, 30, 31};
		for (int i = 0; i < groups.length; i++) {
			put(menu, slots[i], groupIcons[i], "§a" + groups[i], "§83 products", "", "§7Buy price: §6" + (i * 3 + 2) + ".4 coins", "",
				"§eClick to view products!");
		}
		put(menu, 45, Items.OAK_SIGN, "§aSearch", "§7Find products by name.");
		put(menu, 47, Items.CHEST, "§aSell Inventory Now", "§7Instantly sell your items.");
		put(menu, 48, Items.CAULDRON, "§aSell Sacks Now");
		put(menu, 49, Items.BARRIER, "§cClose");
		put(menu, 50, Items.BOOK, "§aManage Orders", "§7You have §e3 §7orders.");
	}
}
