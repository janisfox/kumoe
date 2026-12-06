package dev.janisfox.inventory;

import java.util.Locale;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Anvil combine helper: while the Anvil menu holds an item, the inventory slots that can be combined with it (same
 * item, or an enchanted book with the same enchantments) get an outline. Only highlights, you still click yourself.
 */
public final class AnvilHelper {
	public static final Feature ANVIL = Features.register(new Feature("inventory.anvil_helper", Category.INVENTORY, "Anvil combine helper")
		.description("In the Anvil menu, outlines the items in your inventory that can be combined with the item on the anvil (same item, or the same enchanted book)."));

	private static AbstractContainerScreen<?> cachedScreen;
	private static ItemStack cachedTarget = ItemStack.EMPTY;
	private static SkyBlockItem target;

	private AnvilHelper() {}

	static void init() {
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!ANVIL.isEnabled() || !SkyBlock.inSkyBlock() || ContainerHooks.isContainerSlot(slot) || !slot.hasItem()) return;
			if (!ContainerHooks.title(screen).toLowerCase(Locale.ROOT).startsWith("anvil")) return;
			SkyBlockItem t = target(screen);
			if (t == null) return;
			SkyBlockItem other = SkyBlockItem.of(slot.getItem());
			if (other != null && combinable(t, other)) Draw.border(g, slot.x - 1, slot.y - 1, 18, 18, Theme.current.success());
		});
	}

	/** The item currently placed on the anvil: the first container slot that holds a SkyBlock item. */
	private static SkyBlockItem target(AbstractContainerScreen<?> screen) {
		ItemStack found = ItemStack.EMPTY;
		for (Slot s : screen.getMenu().slots) {
			if (ContainerHooks.isContainerSlot(s) && s.hasItem() && SkyBlockItem.idOf(s.getItem()).length() > 0) {
				found = s.getItem();
				break;
			}
		}
		if (screen != cachedScreen || found != cachedTarget) {
			cachedScreen = screen;
			cachedTarget = found;
			target = found.isEmpty() ? null : SkyBlockItem.of(found);
		}
		return target;
	}

	private static boolean combinable(SkyBlockItem a, SkyBlockItem b) {
		if (!a.id().equals(b.id())) return false;
		if (a.id().equals("ENCHANTED_BOOK")) return !a.enchants().isEmpty() && a.enchants().equals(b.enchants());
		return true;
	}
}
