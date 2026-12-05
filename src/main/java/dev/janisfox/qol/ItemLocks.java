package dev.janisfox.qol;

import java.util.HashSet;
import java.util.Set;

import org.lwjgl.glfw.GLFW;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Item protection: a key (default L) locks the hovered item. Locked items can't be dropped (Q, Ctrl+Q, clicking
 * outside), and while a sell / salvage / trade / auction-create container is open, clicks on them (and moving them
 * into it) are cancelled. Items with a SkyBlock UUID are locked by UUID (they stay locked wherever they go); other
 * items are locked by player inventory slot index. Only the player's own action is blocked.
 */
public final class ItemLocks {
	/** Persisted lock state. */
	public static final class Locks {
		public Set<String> uuids = new HashSet<>();
		public Set<Integer> slots = new HashSet<>();
	}

	public static final Feature PROTECTION = Features.register(new Feature("qol.item_lock", Category.QOL, "Item protection")
		.description("Press the lock key over an item to protect it from accidental drops and from being sold, salvaged or traded."));

	public static final BoolSetting BLOCK_SELL = Settings.register(
		new BoolSetting("qol.item_lock.block_sell", Category.QOL, "Block selling / salvaging / trading", true)
			.description("Cancel clicks on locked items inside NPC shops, salvage, trade and auction creation menus.")
			.parent(PROTECTION));

	public static final BoolSetting BLOCK_DROP = Settings.register(
		new BoolSetting("qol.item_lock.block_drop", Category.QOL, "Block dropping", true)
			.description("Cancel Q / Ctrl+Q and clicks outside the window while carrying a locked item.")
			.parent(PROTECTION));

	private static DataStore<Locks> store;
	private static KeyMapping lockKey;
	private static boolean[] lockedSlots = new boolean[0];
	private static long lastToast;

	private ItemLocks() {}

	public static void init() {
		store = DataStore.of("item_locks", Locks.class, Locks::new);
		lockKey = Keys.register("key.kumoe.item_lock", GLFW.GLFW_KEY_L);

		ContainerHooks.onSlotClick((screen, slot, button, input) -> PROTECTION.isEnabled() && blockClick(screen, slot, button, input));
		ContainerHooks.onDropItem((stack, all) -> PROTECTION.isEnabled() && BLOCK_DROP.get() && blockDrop(stack));
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (slot.index >= 0 && slot.index < lockedSlots.length && lockedSlots[slot.index]) drawLock(g, slot.x, slot.y);
		});

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.gui.screen() instanceof AbstractContainerScreen<?> screen && PROTECTION.isEnabled()) refresh(screen);
			else if (lockedSlots.length > 0) lockedSlots = new boolean[0];
			while (lockKey.consumeClick()) {
				if (mc.gui.screen() == null && mc.player != null && PROTECTION.isEnabled()) {
					Inventory inv = mc.player.getInventory();
					toggle(inv.getSelectedItem(), inv.getSelectedSlot());
				}
			}
		});

		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (!PROTECTION.isEnabled() || !Keys.matches(lockKey, event) || ItemSearch.isTyping()) return true;
				Slot hovered = ContainerHooks.hoveredSlot(container);
				if (hovered == null || !hovered.hasItem()) return true;
				toggle(hovered.getItem(), hovered.container instanceof Inventory ? hovered.getContainerSlot() : -1);
				return false;
			});
		});
	}

	// ---------------------------------------------------------------- state

	/** The SkyBlock UUID of {@code stack}, or null (stackable / non-SkyBlock items have none). */
	static String uuidOf(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return null;
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || data.isEmpty()) return null;
		CompoundTag tag = data.copyTag();
		return tag.getCompound("ExtraAttributes").orElse(tag).getString("uuid").orElse(null);
	}

	public static boolean isLocked(ItemStack stack) {
		String uuid = uuidOf(stack);
		return uuid != null && store.get().uuids.contains(uuid);
	}

	private static boolean isLockedSlot(Slot slot) {
		if (slot.container instanceof Inventory && store.get().slots.contains(slot.getContainerSlot())) return true;
		return slot.hasItem() && isLocked(slot.getItem());
	}

	private static void refresh(AbstractContainerScreen<?> screen) {
		var slots = screen.getMenu().slots;
		if (lockedSlots.length != slots.size()) lockedSlots = new boolean[slots.size()];
		for (int i = 0; i < lockedSlots.length; i++) {
			Slot slot = slots.get(i);
			lockedSlots[i] = slot.hasItem() && isLockedSlot(slot);
		}
	}

	private static void toggle(ItemStack stack, int inventorySlot) {
		if (stack == null || stack.isEmpty()) return;
		Locks locks = store.get();
		String uuid = uuidOf(stack);
		boolean nowLocked;
		if (uuid != null) {
			nowLocked = locks.uuids.add(uuid);
			if (!nowLocked) locks.uuids.remove(uuid);
		} else if (inventorySlot >= 0) {
			nowLocked = locks.slots.add(inventorySlot);
			if (!nowLocked) locks.slots.remove(inventorySlot);
		} else {
			Notify.toast("Item protection", "This item can't be locked here. Lock it from your inventory.");
			return;
		}
		store.markDirty();
		Notify.toast("Item protection", (nowLocked ? "Locked " : "Unlocked ") + TextUtil.strip(stack.getHoverName().getString()));
	}

	// ---------------------------------------------------------------- blocking

	private static void blocked(String what) {
		long now = System.currentTimeMillis();
		if (now - lastToast < 600) return;
		lastToast = now;
		Notify.toast("Item protection", "Blocked: " + what + " (locked item)", true);
	}

	private static boolean blockDrop(ItemStack stack) {
		Minecraft mc = Minecraft.getInstance();
		boolean locked = isLocked(stack);
		if (!locked && mc.player != null) {
			Inventory inv = mc.player.getInventory();
			locked = stack == inv.getSelectedItem() && store.get().slots.contains(inv.getSelectedSlot());
		}
		if (locked) blocked("drop");
		return locked;
	}

	private static boolean blockClick(AbstractContainerScreen<?> screen, Slot slot, int button, ContainerInput input) {
		boolean sell = BLOCK_SELL.get() && isSellContext(screen);
		ItemStack carried = screen.getMenu().getCarried();

		if (slot != null && slot.hasItem() && isLockedSlot(slot)) {
			if (input == ContainerInput.THROW) {
				if (!BLOCK_DROP.get()) return false;
				blocked("drop");
				return true;
			}
			if (sell && input != ContainerInput.QUICK_CRAFT) {
				blocked("sell / trade");
				return true;
			}
		}
		if (sell && slot != null && ContainerHooks.isContainerSlot(slot)) {
			// Moving a locked item into the shop / trade / auction slots.
			if (!carried.isEmpty() && isLocked(carried)) {
				blocked("sell / trade");
				return true;
			}
			if (input == ContainerInput.SWAP) {
				Minecraft mc = Minecraft.getInstance();
				if (mc.player != null) {
					Inventory inv = mc.player.getInventory();
					int index = button == 40 ? 40 : button;
					if (index >= 0 && index <= 40 && (store.get().slots.contains(index) || isLocked(inv.getItem(index)))) {
						blocked("sell / trade");
						return true;
					}
				}
			}
		}
		return false;
	}

	// ---------------------------------------------------------------- sell context detection

	// Titles (stripped, lower case) that mean "items put here can leave the player's hands for good".
	// Examples: "Salvage Items", "Create BIN Auction", "Create Auction", "Trades", "You                  Steve".
	private static boolean titleIsSellLike(String title) {
		String t = title.toLowerCase(java.util.Locale.ROOT);
		return t.contains("salvage") || t.contains("create bin auction") || t.contains("create auction")
			|| t.startsWith("trades") || t.matches("^you\\s{2,}\\S.*");
	}

	/** NPC shops have a "Sell Item" slot and a "Click to buy back" entry; their titles are just the NPC's name. */
	private static boolean isSellContext(AbstractContainerScreen<?> screen) {
		if (titleIsSellLike(ContainerHooks.title(screen))) return true;
		for (Slot slot : ContainerHooks.containerSlots(screen)) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String name = TextUtil.strip(stack.getHoverName().getString());
			if (name.equals("Sell Item") || name.equals("Sell Items")) return true;
			var lore = stack.get(DataComponents.LORE);
			if (lore != null) {
				for (var line : lore.lines()) {
					if (TextUtil.strip(line.getString()).contains("Click to buy back")) return true;
				}
			}
		}
		return false;
	}

	// ---------------------------------------------------------------- icon

	/** A small padlock in the top-right corner of the 16x16 slot item area. */
	private static void drawLock(GuiGraphicsExtractor g, int x, int y) {
		Theme t = Theme.current;
		int bx = x + 10, by = y;
		Draw.rect(g, bx - 1, by - 1, 7, 10, t.background());
		Draw.rect(g, bx + 1, by, 3, 1, t.accent());
		Draw.rect(g, bx + 1, by + 1, 1, 2, t.accent());
		Draw.rect(g, bx + 3, by + 1, 1, 2, t.accent());
		Draw.rect(g, bx, by + 3, 5, 5, t.accent());
		Draw.rect(g, bx + 2, by + 5, 1, 2, t.background());
	}

}
