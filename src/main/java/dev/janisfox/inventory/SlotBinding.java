package dev.janisfox.inventory;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.input.KeybindSetting;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.DataStore;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

/**
 * Slot binding: bind a hotbar slot to a slot of the main inventory, then shift-click either of them to swap the two
 * items. To bind, hover a slot and press the bind key, then hover the partner slot and press it again (pressing it on a
 * bound slot removes the binding). A shift-click is one swap, sent as the normal hotbar swap click.
 */
public final class SlotBinding {
	public static final Feature BINDING = Features.register(new Feature("inventory.slot_binding", Category.INVENTORY, "Slot binding")
		.description("Bind a hotbar slot to an inventory slot with the bind key, then shift-click either to swap them."));

	private static final KeybindSetting BIND = Settings.register(
		new KeybindSetting("slot_bind", "Bind slot", InputConstants.UNKNOWN.getValue()).description("Press over a slot, then over its partner."));

	public static final class Binds {
		/** Hotbar index (0 to 8) to main inventory index (9 to 35). */
		public Map<Integer, Integer> map = new HashMap<>();
	}

	private static DataStore<Binds> store;
	private static int pending = -1;

	private SlotBinding() {}

	public static void init() {
		store = DataStore.of("slot_bindings", Binds.class, Binds::new);

		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			pending = -1;
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (!BINDING.isEnabled() || !BIND.matches(event)) return true;
				Slot hovered = ContainerHooks.hoveredSlot(container);
				if (hovered == null || !(hovered.container instanceof Inventory) || hovered.getContainerSlot() > 35) return true;
				press(hovered.getContainerSlot());
				return false;
			});
		});

		ContainerHooks.onSlotClick((screen, slot, button, input) -> {
			if (!BINDING.isEnabled() || !SkyBlock.inSkyBlock() || input != ContainerInput.QUICK_MOVE) return false;
			if (slot == null || !(slot.container instanceof Inventory)) return false;
			return swap(screen, slot.getContainerSlot());
		});

		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!BINDING.isEnabled() || !(slot.container instanceof Inventory)) return;
			int idx = slot.getContainerSlot();
			if (idx == pending || isBound(idx)) {
				Draw.border(g, slot.x, slot.y, 16, 16, idx == pending ? Theme.current.text() : Theme.current.accent());
			}
		});
	}

	private static boolean isBound(int idx) {
		Map<Integer, Integer> map = store.get().map;
		return idx <= 8 ? map.containsKey(idx) : map.containsValue(idx);
	}

	private static void press(int idx) {
		Map<Integer, Integer> map = store.get().map;
		if (isBound(idx)) {
			if (idx <= 8) map.remove(idx);
			else map.values().remove(idx);
			store.markDirty();
			Notify.toast("Slot binding", "Binding removed.");
			pending = -1;
			return;
		}
		if (pending < 0) {
			pending = idx;
			Notify.toast("Slot binding", "Now press the bind key over the partner slot.");
			return;
		}
		boolean ok = (pending <= 8) != (idx <= 8) && pending != idx;
		if (ok) {
			int hotbar = Math.min(pending, idx), main = Math.max(pending, idx);
			map.put(hotbar, main);
			store.markDirty();
			Notify.toast("Slot binding", "Bound hotbar slot " + (hotbar + 1) + " to inventory slot " + main + ".");
		} else {
			Notify.toast("Slot binding", "Pick one hotbar slot and one inventory slot.");
		}
		pending = -1;
	}

	/** Swaps the bound pair of {@code idx}; true if the shift-click was consumed. */
	private static boolean swap(AbstractContainerScreen<?> screen, int idx) {
		Map<Integer, Integer> map = store.get().map;
		int hotbar = -1, main = -1;
		if (idx <= 8 && map.containsKey(idx)) {
			hotbar = idx;
			main = map.get(idx);
		} else if (idx > 8) {
			for (Map.Entry<Integer, Integer> e : map.entrySet()) {
				if (e.getValue() == idx) {
					hotbar = e.getKey();
					main = idx;
				}
			}
		}
		if (hotbar < 0) return false;
		Slot mainSlot = null;
		for (Slot s : screen.getMenu().slots) {
			if (s.container instanceof Inventory && s.getContainerSlot() == main) mainSlot = s;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mainSlot == null || mc.gameMode == null || mc.player == null) return false;
		mc.gameMode.handleContainerInput(screen.getMenu().containerId, mainSlot.index, hotbar, ContainerInput.SWAP, mc.player);
		return true;
	}
}
