package dev.janisfox.economy;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import com.mojang.brigadier.Command;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.price.ItemValue;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.ProfileState;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import dev.janisfox.module.Module;

/**
 * Entry point of the Economy (W1) workstream:
 * <ul><li>item value estimate ({@link dev.janisfox.price.ItemValue}) with tooltip line ({@link ValueTooltip})</li>
 * <li>container total value overlay ({@link ContainerValueOverlay})</li>
 * <li>purse and bank tracker HUD ({@link PurseTracker}, {@code /kumoe purse reset})</li></ul>
 */
public final class EconomyModule implements Module {
	@Override
	public void init() {
		ValueSettings.init();
		ContainerValueOverlay.init();
		PurseTracker.init();
		SackValue.init();
		Networth.init();
		NpcSellHelper.init();
		ProfileState.onProfileChange(name -> ItemValue.invalidate());
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (!ValueSettings.VALUE_KEY.matches(event)) return true;
				Slot hovered = ContainerHooks.hoveredSlot(container);
				if (hovered == null || !hovered.hasItem()) return true;
				ItemValueScreen.open(container, hovered.getItem());
				return false;
			});
		});
		KumoeCommands.sub(() -> literal("session").executes(ctx -> {
			dev.janisfox.KumoeClient.openScreen(new dev.janisfox.tracker.SessionScreen(null));
			return Command.SINGLE_SUCCESS;
		}));
		KumoeCommands.sub(() -> literal("accessories").executes(ctx -> {
			dev.janisfox.KumoeClient.openScreen(new AccessoryScreen(null));
			return Command.SINGLE_SUCCESS;
		}));
		KumoeCommands.sub(() -> literal("museum").executes(ctx -> {
			dev.janisfox.KumoeClient.openScreen(new MuseumScreen(null));
			return Command.SINGLE_SUCCESS;
		}));
		KumoeCommands.sub(() -> literal("purse")
			.then(literal("reset").executes(ctx -> {
				PurseTracker.reset();
				return Command.SINGLE_SUCCESS;
			})));
	}
}
