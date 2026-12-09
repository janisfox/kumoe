package dev.janisfox.inventory;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.input.KeybindSetting;
import dev.janisfox.module.Module;
import dev.janisfox.util.CommandSender;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;

/**
 * Entry point of the Inventory (W13) workstream: slot text and rarity backgrounds, storage overlay and global item
 * search, storage preview, inventory buttons, command / menu / slot-binding keys and small menu helpers. Mixins live in
 * {@code dev.janisfox.mixin.inventory} ({@code kumoe.inventory.mixins.json}).
 */
public final class InventoryModule implements Module {
	public static final Feature STORAGE = Features.register(new Feature("inventory.storage_screen", Category.INVENTORY, "Storage overlay and item search")
		.description("One screen with every remembered backpack, ender chest page, sack, wardrobe, accessory bag, pets menu, vault and museum page, with search. /kumoe storage [text]."));

	private static final KeybindSetting STORAGE_KEY = Settings.register(
		new KeybindSetting("storage_screen", "Open storage overlay", InputConstants.UNKNOWN.getValue()));

	@Override
	public void init() {
		SlotDecor.init();
		StoragePreview.init();
		ExtraTooltips.init();
		InventoryButtons.init();
		CommandKeys.init();
		MenuKeys.init();
		SlotBinding.init();
		MenuTweaks.init();
		AnvilHelper.init();

		STORAGE_KEY.onPress(() -> {
			if (STORAGE.isEnabled()) StorageScreen.open("");
		});
		Settings.register(new ActionSetting("inventory.buttons.edit", Category.INVENTORY, "Inventory buttons", "Edit buttons",
			InventoryButtons::openEditor).parent(InventoryButtons.BUTTONS));

		KumoeCommands.sub(() -> ClientCommands.literal("storage")
			.executes(ctx -> {
				StorageScreen.open("");
				return 1;
			})
			.then(ClientCommands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
				StorageScreen.open(StringArgumentType.getString(ctx, "text"));
				return 1;
			})));
		KumoeCommands.sub(() -> ClientCommands.literal("find")
			.then(ClientCommands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
				StorageScreen.open(StringArgumentType.getString(ctx, "text"));
				return 1;
			})));
		KumoeCommands.sub(() -> ClientCommands.literal("buttons").executes(ctx -> {
			InventoryButtons.openEditor();
			return 1;
		}));
	}
}
