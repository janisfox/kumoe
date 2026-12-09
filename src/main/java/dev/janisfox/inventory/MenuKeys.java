package dev.janisfox.inventory;

import java.util.regex.Pattern;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.input.KeybindSetting;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.storage.StorageCache;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.CommandSender;
import dev.janisfox.util.Patterns;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

/**
 * Number keys inside the Wardrobe and Pets menus (key 1 to 9 presses the matching slot: one key = one click) and the
 * "open last storage" key and command ({@code /kumoe laststorage}), which sends the command of the ender chest page or
 * backpack you opened last.
 */
public final class MenuKeys {
	public static final Feature NUMBER_KEYS = Features.register(new Feature("inventory.menu_numbers", Category.INVENTORY, "Number keys in menus")
		.description("In the Wardrobe and Pets menus, keys 1 to 9 click the matching entry. One key press is one click."));
	public static final Feature LAST_STORAGE = Features.register(new Feature("inventory.last_storage", Category.INVENTORY, "Open last storage")
		.description("A key (and /kumoe laststorage) that opens the ender chest page or backpack you used last."));

	// Example: "Wardrobe (2/2)"
	private static final Pattern WARDROBE = Patterns.compile("inventory.MenuKeys.WARDROBE", "^Wardrobe \\(\\d+/\\d+\\)$");
	// Example: "Pets (1/4)"
	private static final Pattern PETS = Patterns.compile("inventory.MenuKeys.PETS", "^Pets(?: \\(\\d+/\\d+\\))?$");
	/** Wardrobe: the bottom row holds the equip buttons of the nine sets. */
	private static final int[] WARDROBE_SLOTS = {36, 37, 38, 39, 40, 41, 42, 43, 44};
	/** Pets: the nine first pets of the page, row by row. */
	private static final int[] PET_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20};

	private static final KeybindSetting LAST_KEY = Settings.register(
		new KeybindSetting("last_storage", "Open last storage", InputConstants.UNKNOWN.getValue()).description("Opens the last ender chest page or backpack."));

	private static final Identifier LATE = dev.janisfox.Kumoe.id("menu_keys_late");

	private static String lastStorage = "";
	/** True after a click until the key is released, so holding a key (auto-repeat) never clicks twice. */
	private static boolean keyHeld;

	private MenuKeys() {}

	public static void init() {
		StorageCache.onUpdate(key -> {
			if (key.startsWith("enderchest:") || key.startsWith("backpack:")) lastStorage = key;
		});
		LAST_KEY.onPress(MenuKeys::openLast);
		KumoeCommands.sub(() -> ClientCommands.literal("laststorage").executes(CommandSender.command(ctx -> {
			openLast();
			return 1;
		})));

		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			// Late phase: text fields (ItemSearch) that swallow keys run in the default phase first and cancel the event.
			var event0 = ScreenKeyboardEvents.allowKeyPress(screen);
			event0.addPhaseOrdering(Event.DEFAULT_PHASE, LATE);
			event0.register(LATE, (s, event) -> {
				if (container.getFocused() instanceof EditBox || dev.janisfox.qol.ItemSearch.isTyping()) return true;
				if (!NUMBER_KEYS.isEnabled() || !SkyBlock.inSkyBlock()) return true;
				int n = event.key() - InputConstants.KEY_1;
				if (n < 0 || n > 8 || event.modifiers() != 0) return true;
				if (keyHeld) return false;
				String title = ContainerHooks.title(container);
				int[] table = WARDROBE.matcher(title).matches() ? WARDROBE_SLOTS : PETS.matcher(title).matches() ? PET_SLOTS : null;
				if (table == null || table[n] >= container.getMenu().slots.size()) return true;
				Slot slot = container.getMenu().slots.get(table[n]);
				if (!slot.hasItem()) return true;
				keyHeld = true;
				click(container, slot);
				return false;
			});
			ScreenKeyboardEvents.afterKeyRelease(screen).register((s, event) -> keyHeld = false);
		});
	}

	private static void click(AbstractContainerScreen<?> screen, Slot slot) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gameMode == null || mc.player == null) return;
		mc.gameMode.handleContainerInput(screen.getMenu().containerId, slot.index, 0, ContainerInput.PICKUP, mc.player);
	}

	private static void openLast() {
		if (!LAST_STORAGE.isEnabled()) return;
		String command = StorageScreen.commandFor(lastStorage);
		if (command == null) {
			Notify.toast("Open last storage", "Open an ender chest page or backpack first.");
			return;
		}
		CommandSender.send(command);
	}
}
