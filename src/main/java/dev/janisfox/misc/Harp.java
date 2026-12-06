package dev.janisfox.misc;

import dev.janisfox.screen.ContainerHooks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Melody's Harp helper: outlines the bottom-row slot of every column whose note is about to arrive. Highlight only.
 * The layout (notes fall through rows 1-4 towards the bottom row, slots 37-43) is from memory.
 */
final class Harp {
	/** Menu title: {@code "Harp - Hot Cross Buns"}. */
	private static final String TITLE = "Harp";

	private Harp() {}

	static void init() {
		ContainerHooks.slotOverlay(Harp::overlay);
	}

	private static boolean isNote(ItemStack stack) {
		if (stack.isEmpty() || MiscUtil.isPane(stack)) return false;
		String p = MiscUtil.path(stack);
		return !p.contains("quartz") && !p.equals("air") && !p.equals("barrier");
	}

	private static void overlay(AbstractContainerScreen<?> screen, Slot slot, GuiGraphicsExtractor g) {
		if (!MiscModule.HARP.isEnabled() || !ContainerHooks.isContainerSlot(slot)) return;
		int row = slot.index / 9, col = slot.index % 9;
		if (row != 4 && row != 5 || col < 1 || col > 7 || !slot.hasItem() || !isNote(slot.getItem())) return;
		if (!MiscUtil.title(screen).startsWith(TITLE)) return;
		int color = row == 5 ? MiscModule.HARP_NOW.argb() : MiscModule.HARP_SOON.argb();
		int x = slot.x, y = slot.y;
		g.fill(x, y, x + 16, y + 16, (color & 0xFFFFFF) | 0x60000000);
		g.outline(x, y, 16, 16, color);
	}
}
