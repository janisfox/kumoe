package dev.janisfox.economy;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import com.mojang.brigadier.Command;

import dev.janisfox.command.KumoeCommands;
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
		KumoeCommands.sub(() -> literal("purse")
			.then(literal("reset").executes(ctx -> {
				PurseTracker.reset();
				return Command.SINGLE_SUCCESS;
			})));
	}
}
