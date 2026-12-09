package dev.janisfox.dungeons;

import java.util.Arrays;
import java.util.regex.Pattern;

import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Slot marks that come from reading lore once every few ticks: sellable / salvageable dungeon gear in the inventory
 * while a sell menu is open, and opened runs in the Croesus menu. Display only.
 */
final class ItemMarks {
	// Titles of menus where selling matters: "Salvage Items", "Trades", "Sell", "Dungeon Shop"
	private static final Pattern SELL_TITLE = Patterns.compile("dungeons.ItemMarks.SELL_TITLE", "Salvage|Trades|Sell|Shop");
	// Titles of Croesus screens: "Croesus", "The Catacombs - Floor VII", "Master Mode The Catacombs - Floor VII"
	private static final Pattern CROESUS = Patterns.compile("dungeons.ItemMarks.CROESUS", "Croesus|Catacombs - Floor");
	// Lore of a Croesus run: "Opened Chest: Gold Chest" (verify wording)
	private static final Pattern OPENED = Patterns.compile("dungeons.ItemMarks.OPENED", "^Opened Chest: .+$");
	// Last lore line of dungeon gear: "EPIC DUNGEON CHESTPLATE"
	private static final Pattern DUNGEON_GEAR = Patterns.compile("dungeons.ItemMarks.DUNGEON_GEAR", "DUNGEON (?:SWORD|BOW|HELMET|CHESTPLATE|LEGGINGS|BOOTS|WAND|LONGSWORD|FISHING ROD|DEPLOYABLE|ITEM)");

	private static AbstractContainerScreen<?> planScreen;
	private static byte[] marks = new byte[0]; // 0 none, 1 sellable, 2 opened

	private ItemMarks() {}

	static void init() {
		Safe.endTick(mc -> {
			if (mc.player != null && mc.player.tickCount % 10 == 0) plan(mc);
		});
		ContainerHooks.slotOverlay(ItemMarks::slot);
	}

	private static void plan(Minecraft mc) {
		planScreen = null;
		if (!SkyBlock.inSkyBlock() || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
		String title = ContainerHooks.title(screen);
		boolean sell = DungeonSettings.SELLABLE.isEnabled() && SELL_TITLE.matcher(title).find();
		boolean croesus = DungeonSettings.CHEST_PROFIT.isEnabled() && DungeonSettings.CROESUS_OPENED.get() && CROESUS.matcher(title).find();
		if (!sell && !croesus) return;
		int n = screen.getMenu().slots.size();
		if (marks.length != n) marks = new byte[n];
		Arrays.fill(marks, (byte) 0);
		int maxRarity = DungeonSettings.SELL_RARITY.get();
		for (Slot s : screen.getMenu().slots) {
			ItemStack st = s.getItem();
			if (st.isEmpty()) continue;
			boolean container = ContainerHooks.isContainerSlot(s);
			if (croesus && container) {
				for (String l : LoreUtil.lore(st)) {
					if (OPENED.matcher(l.trim()).matches()) {
						marks[s.index] = 2;
						break;
					}
				}
			} else if (sell && !container && sellable(st, maxRarity)) {
				marks[s.index] = 1;
			}
		}
		planScreen = screen;
	}

	private static boolean sellable(ItemStack st, int maxRarity) {
		SkyBlockItem item = SkyBlockItem.of(st);
		if (item == null || item.stars() > 0 || item.rarity().ordinal() > maxRarity) return false;
		for (String l : LoreUtil.lore(st)) if (DUNGEON_GEAR.matcher(l).find()) return true;
		return false;
	}

	private static void slot(AbstractContainerScreen<?> screen, Slot slot, GuiGraphicsExtractor g) {
		if (planScreen != screen || slot.index >= marks.length) return;
		byte k = marks[slot.index];
		if (k == 0) return;
		Theme t = Theme.current;
		if (k == 1) {
			Draw.rect(g, slot.x, slot.y, 16, 16, Colors.withAlpha(t.accent(), 0x60));
			Draw.border(g, slot.x, slot.y, 16, 16, t.accent());
		} else {
			Draw.border(g, slot.x, slot.y, 16, 16, t.success());
			g.text(Minecraft.getInstance().font, "✔", slot.x + 10, slot.y + 8, t.success(), true);
		}
	}
}
