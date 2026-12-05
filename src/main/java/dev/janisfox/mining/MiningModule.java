package dev.janisfox.mining;

import com.mojang.brigadier.Command;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.module.Module;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;

/**
 * Entry point of the Mining workstream: commission tracker HUD, powder per hour and forge timers.
 * Display only; nothing here acts for the player.
 */
public final class MiningModule implements Module {
	public static final Feature COMMISSIONS = Features.register(new Feature("mining.commissions", Category.MINING, "Commission tracker")
		.description("Commission progress from the tab list, completed count and commissions per hour."));

	public static final Feature POWDER = Features.register(new Feature("mining.powder", Category.MINING, "Powder tracker")
		.description("Mithril, Gemstone and Glacite powder: current, session gain and per hour."));
	public static final ActionSetting POWDER_RESET = Settings.register(
		new ActionSetting("mining.powder.reset", Category.MINING, "Reset powder session", "Reset", Powder::reset).parent(POWDER));

	public static final Feature FORGE = Features.register(new Feature("mining.forge", Category.MINING, "Forge timers")
		.description("Open The Forge once to record your slots; the HUD then counts down to each completion."));
	public static final BoolSetting FORGE_REMIND = Settings.register(
		new BoolSetting("mining.forge.remind", Category.MINING, "Forge reminders", true)
			.description("Send a reminder when a forge slot finishes.").parent(FORGE));
	public static final BoolSetting FORGE_EVERYWHERE = Settings.register(
		new BoolSetting("mining.forge.everywhere", Category.MINING, "Show forge anywhere in SkyBlock", true)
			.description("Otherwise the forge HUD only shows in the mining islands.").parent(FORGE));

	/** Dwarven Mines (incl. Glacite areas), Crystal Hollows and Mineshaft. */
	static boolean inMiningArea() {
		return SkyBlock.isOn(Island.DWARVEN_MINES, Island.CRYSTAL_HOLLOWS, Island.MINESHAFT);
	}

	@Override
	public void init() {
		Commissions.init();
		Powder.init();
		Forge.init();
		KumoeCommands.sub(() -> ClientCommands.literal("powder")
			.then(ClientCommands.literal("reset").executes(ctx -> {
				Powder.reset();
				Notify.chat("Powder session reset.");
				return Command.SINGLE_SUCCESS;
			})));
	}
}
