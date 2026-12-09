package dev.janisfox.screen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import dev.janisfox.Kumoe;
import dev.janisfox.mixin.core.AbstractContainerScreenAccessor;
import dev.janisfox.util.CommandSender;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Hooks into every container screen (chests, menus, the player inventory, Bazaar, Auction House, ...) and into the
 * player's own item drops. Register from {@code Module.init()}; every hook is a cheap array walk (and the mixins skip
 * even that) while nothing is registered.
 *
 * <p>These hooks are for displaying information and for <em>blocking the player's own</em> accidental click or drop
 * (item protection). Never use them to click, move or drop items for the player.
 *
 * <pre>{@code
 * // Panel to the right of any container
 * ContainerHooks.onRender((screen, g, mouseX, mouseY) -> {
 *     if (!ContainerHooks.title(screen).startsWith("Your Bazaar Orders")) return;
 *     int x = ContainerHooks.left(screen) + ContainerHooks.imageWidth(screen) + 4;
 *     g.text(font, "hello", x, ContainerHooks.top(screen), 0xFFFFFFFF);
 * });
 *
 * // Draw over a slot: g is already translated to the container origin, the slot is at (slot.x, slot.y), 16x16
 * ContainerHooks.slotOverlay((screen, slot, g) -> {
 *     if (slot.hasItem() && isLocked(slot.getItem())) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x80FF0000);
 * });
 *
 * // Block a click on a locked item (slot is null for clicks outside the window)
 * ContainerHooks.onSlotClick((screen, slot, button, input) -> slot != null && slot.hasItem() && isLocked(slot.getItem()));
 *
 * // Block dropping with Q (in the world and inside containers, including Ctrl+Q and dropping the carried stack)
 * ContainerHooks.onDropItem((stack, all) -> isLocked(stack));
 * }</pre>
 */
public final class ContainerHooks {
	/** Drawn above the container contents (slots) and below the carried item and tooltips, in screen coordinates. */
	@FunctionalInterface
	public interface RenderHook {
		void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY);
	}

	/**
	 * Drawn right after a slot's item. {@code g} is already translated to the container origin
	 * ({@link #left}/{@link #top}), so draw at {@code slot.x, slot.y} with a size of 16x16. Called for every active
	 * slot every frame: keep it allocation-free.
	 */
	@FunctionalInterface
	public interface SlotOverlay {
		void render(AbstractContainerScreen<?> screen, Slot slot, GuiGraphicsExtractor g);
	}

	/**
	 * Called before any slot interaction is sent to the server (left/right/shift click, number-key swap, Q on a slot
	 * ({@link ContainerInput#THROW}), drag, double click, ...). Return true to cancel it.
	 * {@code slot} is null for clicks outside the window and the quick-craft start/end markers.
	 */
	@FunctionalInterface
	public interface SlotClickHook {
		boolean onClick(AbstractContainerScreen<?> screen, Slot slot, int button, ContainerInput input);
	}

	/**
	 * Called when the player drops {@code stack} (in the world with Q / Ctrl+Q, over a container slot with Q, or by
	 * clicking outside a container window while carrying it). {@code all} is true for Ctrl+Q / dropping the whole
	 * carried stack. Return true to cancel. {@code stack} is the live stack: do not modify it.
	 */
	@FunctionalInterface
	public interface DropHook {
		boolean onDrop(ItemStack stack, boolean all);
	}

	private static RenderHook[] renderHooks = new RenderHook[0];
	private static SlotOverlay[] overlays = new SlotOverlay[0];
	private static SlotOverlay[] backgrounds = new SlotOverlay[0];
	private static SlotClickHook[] clickHooks = new SlotClickHook[0];
	private static DropHook[] dropHooks = new DropHook[0];
	private static long lastErrorLog;

	private ContainerHooks() {}

	/** Registers the Fabric screen event; called once from {@code KumoeClient}. */
	public static void init() {
		ScreenEvents.BEFORE_INIT.register((client, screen, w, h) -> {
			if (screen instanceof AbstractContainerScreen<?> container) {
				ScreenEvents.afterForeground(screen).register((s, g, mx, my, tp) -> fireRender(container, g, mx, my));
			}
		});
	}

	// ---------------------------------------------------------------- registration

	public static void onRender(RenderHook hook) {
		renderHooks = append(renderHooks, hook);
	}

	public static void slotOverlay(SlotOverlay overlay) {
		overlays = append(overlays, overlay);
	}

	/** Like {@link #slotOverlay} but drawn before the slot's item, so the item stays on top (slot backgrounds). */
	public static void slotBackground(SlotOverlay background) {
		backgrounds = append(backgrounds, background);
	}

	public static void onSlotClick(SlotClickHook hook) {
		clickHooks = append(clickHooks, hook);
	}

	public static void onDropItem(DropHook hook) {
		dropHooks = append(dropHooks, hook);
	}

	private static <T> T[] append(T[] array, T item) {
		T[] next = Arrays.copyOf(array, array.length + 1);
		next[array.length] = item;
		return next;
	}

	// ---------------------------------------------------------------- helpers

	/** The container's title with formatting codes removed, e.g. {@code "Your Bazaar Orders"}. */
	public static String title(AbstractContainerScreen<?> screen) {
		return TextUtil.strip(screen.getTitle().getString());
	}

	/**
	 * Title (formatting removed) of the open menu, or null when no menu is open. Unlike checking for an
	 * {@link AbstractContainerScreen}, this also covers Kumoe's custom menu screens ({@code menus.CustomMenuScreen}),
	 * which show a Hypixel menu without being a container screen. Use it for tooltip lines that depend on the menu.
	 */
	public static String openMenuTitle() {
		Screen screen = Minecraft.getInstance().gui.screen();
		return screen instanceof MenuAccess<?> ? TextUtil.strip(screen.getTitle().getString()) : null;
	}

	/** Slots that belong to the opened container (chest contents, menu buttons), not the player's inventory. */
	public static List<Slot> containerSlots(AbstractContainerScreen<?> screen) {
		List<Slot> out = new ArrayList<>();
		for (Slot slot : screen.getMenu().slots) {
			if (isContainerSlot(slot)) out.add(slot);
		}
		return out;
	}

	/** Slots of the player's own inventory shown in this screen (main inventory + hotbar). */
	public static List<Slot> playerSlots(AbstractContainerScreen<?> screen) {
		List<Slot> out = new ArrayList<>();
		for (Slot slot : screen.getMenu().slots) {
			if (!isContainerSlot(slot)) out.add(slot);
		}
		return out;
	}

	/** True if the slot is backed by the opened container rather than the player's inventory. */
	public static boolean isContainerSlot(Slot slot) {
		return !(slot.container instanceof Inventory);
	}

	/** The slot under the mouse, or null. Valid while the screen is drawn. */
	public static Slot hoveredSlot(AbstractContainerScreen<?> screen) {
		return ((AbstractContainerScreenAccessor) screen).kumoe$hoveredSlot();
	}

	/** Left edge of the container window in screen coordinates. */
	public static int left(AbstractContainerScreen<?> screen) {
		return ((AbstractContainerScreenAccessor) screen).kumoe$leftPos();
	}

	/** Top edge of the container window in screen coordinates. */
	public static int top(AbstractContainerScreen<?> screen) {
		return ((AbstractContainerScreenAccessor) screen).kumoe$topPos();
	}

	public static int imageWidth(AbstractContainerScreen<?> screen) {
		return ((AbstractContainerScreenAccessor) screen).kumoe$imageWidth();
	}

	public static int imageHeight(AbstractContainerScreen<?> screen) {
		return ((AbstractContainerScreenAccessor) screen).kumoe$imageHeight();
	}

	// ---------------------------------------------------------------- dispatch (called by the core mixins)

	/** @return whether any slot overlay is registered; lets the mixin skip the call entirely. */
	public static boolean hasSlotOverlays() {
		return overlays.length > 0;
	}

	public static boolean hasSlotBackgrounds() {
		return backgrounds.length > 0;
	}

	public static boolean hasClickHooks() {
		return clickHooks.length > 0;
	}

	public static boolean hasDropHooks() {
		return dropHooks.length > 0;
	}

	private static void fireRender(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		for (RenderHook hook : renderHooks) {
			try {
				hook.render(screen, g, mx, my);
			} catch (RuntimeException e) {
				logError("render hook", e);
			}
		}
	}

	public static void fireSlotOverlay(AbstractContainerScreen<?> screen, Slot slot, GuiGraphicsExtractor g) {
		for (SlotOverlay overlay : overlays) {
			try {
				overlay.render(screen, slot, g);
			} catch (RuntimeException e) {
				logError("slot overlay", e);
			}
		}
	}

	public static void fireSlotBackground(AbstractContainerScreen<?> screen, Slot slot, GuiGraphicsExtractor g) {
		for (SlotOverlay background : backgrounds) {
			try {
				background.render(screen, slot, g);
			} catch (RuntimeException e) {
				logError("slot background", e);
			}
		}
	}

	/** @return true if some hook cancelled the click. */
	public static boolean fireSlotClick(AbstractContainerScreen<?> screen, Slot slot, int button, ContainerInput input) {
		boolean[] cancel = new boolean[1];
		// A slot click is a player trigger, so hooks may send one message through CommandSender.
		CommandSender.trigger(() -> {
			for (SlotClickHook hook : clickHooks) {
				try {
					cancel[0] |= hook.onClick(screen, slot, button, input);
				} catch (RuntimeException e) {
					logError("slot click hook", e);
				}
			}
		});
		return cancel[0];
	}

	/** @return true if some hook cancelled the drop. */
	public static boolean fireDrop(ItemStack stack, boolean all) {
		if (stack == null || stack.isEmpty()) return false;
		boolean cancel = false;
		for (DropHook hook : dropHooks) {
			try {
				cancel |= hook.onDrop(stack, all);
			} catch (RuntimeException e) {
				logError("drop hook", e);
			}
		}
		return cancel;
	}

	/** Hooks run every frame; log a failing one at most every 10 seconds instead of flooding the log. */
	private static void logError(String what, RuntimeException e) {
		long now = System.currentTimeMillis();
		if (now - lastErrorLog > 10_000) {
			lastErrorLog = now;
			Kumoe.LOGGER.error("Container {} failed", what, e);
		}
	}
}
