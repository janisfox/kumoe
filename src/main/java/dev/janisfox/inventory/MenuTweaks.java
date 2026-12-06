package dev.janisfox.inventory;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.config.StringSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.lwjgl.glfw.GLFW;

/**
 * Smaller container helpers: hiding filler panes in SkyBlock menus, the middle-click fix, keeping the cursor where it
 * was when a menu is replaced by another one, consumable protection and the reforge helper. Everything here only
 * displays, blocks the player's own click, or sends the one click the player just made.
 */
public final class MenuTweaks {
	private static final Map<ItemStack, Boolean> MATCH_CACHE = new WeakHashMap<>();

	public static final Feature HIDE_FILLER = Features.register(new Feature("inventory.hide_filler", Category.INVENTORY, "Hide non-clickable items")
		.description("Covers the empty glass panes that fill SkyBlock menus, so only real buttons and items stay visible."));

	public static final Feature MIDDLE_CLICK = Features.register(new Feature("inventory.middle_click", Category.INVENTORY, "Middle-click fix")
		.description("Sends a proper middle click for menus that react to it (Minecraft does not outside creative mode). One click, one packet."));

	public static final Feature KEEP_CURSOR = Features.register(new Feature("inventory.keep_cursor", Category.INVENTORY, "Keep cursor between menus")
		.description("Stops the mouse from jumping to the screen center when one menu is replaced by another."));

	public static final Feature CONSUMABLES = Features.register(new Feature("inventory.consumable_protection", Category.INVENTORY, "Consumable protection")
		.description("Asks for a second click before a rare consumable (Kismet Feather, Recombobulator, ...) is used on an item."));
	public static final StringListSetting PROTECTED = Settings.register(new StringListSetting("inventory.consumable_protection.ids", Category.INVENTORY,
		"Protected item ids", List.of("KISMET_FEATHER", "RECOMBOBULATOR_3000", "WOOD_SINGULARITY", "FUMING_POTATO_BOOK", "THE_ART_OF_WAR", "TRANSMISSION_TUNER"))
		.placeholder("SKYBLOCK_ID").parent(CONSUMABLES));

	public static final Feature REFORGE = Features.register(new Feature("inventory.reforge_helper", Category.INVENTORY, "Reforge helper")
		.description("Outlines the entries of reforge menus that mention the reforge you want."));
	public static final StringSetting WANTED = Settings.register(new StringSetting("inventory.reforge_helper.wanted", Category.INVENTORY, "Wanted reforge", "")
		.allowEmpty().placeholder("e.g. Fabled").maxLength(32).parent(REFORGE).onChange(v -> MATCH_CACHE.clear()));

	private static final int FILLER_GRAY = 0xFF8B8B8B; // the vanilla slot color, not a theme color
	private static final long CURSOR_WINDOW_MS = 400;
	private static final long CONFIRM_MS = 4000;

	private static final Map<ItemStack, Boolean> FILLER_CACHE = new WeakHashMap<>();

	private static double savedX, savedY;
	private static long savedAt;
	private static Slot confirmSlot;
	private static long confirmAt;

	private MenuTweaks() {}

	public static void init() {
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!SkyBlock.inSkyBlock() || !slot.hasItem() || !ContainerHooks.isContainerSlot(slot)) return;
			if (HIDE_FILLER.isEnabled() && isFiller(slot.getItem())) {
				g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, FILLER_GRAY);
			} else if (REFORGE.isEnabled() && !WANTED.get().isEmpty() && ContainerHooks.title(screen).toLowerCase(Locale.ROOT).contains("reforge")
				&& matchesWanted(slot.getItem())) {
				Draw.border(g, slot.x - 1, slot.y - 1, 18, 18, Theme.current.accent());
			}
		});

		ContainerHooks.onSlotClick((screen, slot, button, input) -> {
			if (!CONSUMABLES.isEnabled() || !SkyBlock.inSkyBlock() || slot == null || input != ContainerInput.PICKUP || !slot.hasItem()) return false;
			ItemStack carried = screen.getMenu().getCarried();
			if (carried.isEmpty() || !PROTECTED.get().contains(SkyBlockItem.idOf(carried))) return false;
			long now = System.currentTimeMillis();
			if (slot == confirmSlot && now - confirmAt < CONFIRM_MS) {
				confirmSlot = null;
				return false;
			}
			confirmSlot = slot;
			confirmAt = now;
			Notify.toast("Consumable protection", "Click again to use " + TextUtil.strip(carried.getHoverName().getString()) + " on "
				+ TextUtil.strip(slot.getItem().getHoverName().getString()) + ".");
			return true;
		});

		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			if (KEEP_CURSOR.isEnabled() && savedAt != 0 && System.currentTimeMillis() - savedAt < CURSOR_WINDOW_MS) {
				GLFW.glfwSetCursorPos(client.getWindow().handle(), savedX, savedY);
			}
			savedAt = 0;
			ScreenEvents.remove(screen).register(s -> {
				savedX = client.mouseHandler.xpos();
				savedY = client.mouseHandler.ypos();
				savedAt = System.currentTimeMillis();
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (event.button() != 2 || !MIDDLE_CLICK.isEnabled() || !SkyBlock.inSkyBlock()) return true;
				Slot hovered = ContainerHooks.hoveredSlot(container);
				Minecraft mc = Minecraft.getInstance();
				if (hovered == null || mc.gameMode == null || mc.player == null || mc.player.hasInfiniteMaterials()) return true;
				mc.gameMode.handleContainerInput(container.getMenu().containerId, hovered.index, 2, ContainerInput.CLONE, mc.player);
				return false;
			});
		});
	}

	/** An unnamed glass pane (the menu background filler). */
	private static boolean isFiller(ItemStack stack) {
		Boolean cached = FILLER_CACHE.get(stack);
		if (cached != null) return cached;
		boolean filler = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("glass_pane")
			&& TextUtil.strip(stack.getHoverName().getString()).isBlank();
		FILLER_CACHE.put(stack, filler);
		return filler;
	}

	private static boolean matchesWanted(ItemStack stack) {
		Boolean cached = MATCH_CACHE.get(stack);
		if (cached != null) return cached;
		String wanted = WANTED.get().toLowerCase(Locale.ROOT);
		boolean match = TextUtil.strip(stack.getHoverName().getString()).toLowerCase(Locale.ROOT).contains(wanted);
		ItemLore lore = stack.get(DataComponents.LORE);
		if (!match && lore != null) {
			for (var line : lore.lines()) {
				if (TextUtil.strip(line.getString()).toLowerCase(Locale.ROOT).contains(wanted)) {
					match = true;
					break;
				}
			}
		}
		MATCH_CACHE.put(stack, match);
		return match;
	}
}
