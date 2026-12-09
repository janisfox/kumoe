package dev.janisfox.progression;

import java.util.HashMap;
import java.util.Map;

import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.storage.StorageCache;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Levels without a Hypixel API key: reads the tab list widgets, the Your Skills menu and the accessory bag about once
 * a second while on SkyBlock and hands them to {@link Progression#recordSeen}. Also tells {@link Progression} when the
 * inventory or a storage menu changed, so an open progress screen updates.
 */
final class InGameStats {
	private static final int CHECK_TICKS = 20;
	private static int ticks;
	private static int inventorySignature;

	private InGameStats() {}

	static void init() {
		StorageCache.onUpdate(key -> Progression.changed());
		Safe.endTick(mc -> {
			if (++ticks < CHECK_TICKS) return;
			ticks = 0;
			if (!SkyBlock.inSkyBlock() || !Progression.profileKnown()) return;

			Map<String, Double> found = new HashMap<>();
			for (String line : SkyBlock.tabLines()) StatText.level(line, found);
			if (mc.gui.screen() instanceof AbstractContainerScreen<?> screen) {
				String title = ContainerHooks.title(screen);
				if (title.equals(StatText.SKILLS_MENU)) {
					for (Slot slot : ContainerHooks.containerSlots(screen)) {
						if (slot.hasItem()) StatText.level(TextUtil.strip(slot.getItem().getHoverName().getString()), found);
					}
				} else if (StatText.BAG_TITLE.matcher(title).matches()) {
					for (Slot slot : ContainerHooks.containerSlots(screen)) {
						int mp = slot.hasItem() ? magicalPower(slot.getItem()) : -1;
						if (mp > 0) found.put("magical_power", (double) mp);
					}
				}
			}
			if (!found.isEmpty()) Progression.recordSeen(found);

			if (mc.player != null) {
				Inventory inv = mc.player.getInventory();
				int sig = 1;
				for (int i = 0; i < inv.getContainerSize(); i++) sig = sig * 31 + SkyBlockItem.idOf(inv.getItem(i)).hashCode();
				if (sig != inventorySignature) {
					inventorySignature = sig;
					Progression.changed();
				}
			}
		});
	}

	private static int magicalPower(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return -1;
		for (Component line : lore.lines()) {
			int mp = StatText.magicalPower(TextUtil.strip(line.getString()));
			if (mp > 0) return mp;
		}
		return -1;
	}
}
