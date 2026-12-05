package dev.janisfox.fishing;

import java.util.List;

import com.mojang.brigadier.Command;

import dev.janisfox.KumoeClient;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.config.StringSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.module.Module;
import dev.janisfox.ui.Notify;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;

/**
 * Entry point of the Fishing workstream: bobber timer and fish-on alert, sea creature tracker and trophy fish
 * tracker. Display only: nothing here reels in, casts or clicks for the player.
 */
public final class FishingModule implements Module {
	public static final Feature BOBBER = Features.register(new Feature("fishing.bobber", Category.FISHING, "Bobber timer")
		.description("Seconds since the cast near the crosshair, and an alert when the !!! bite marker appears."));
	public static final BoolSetting ALERT = Settings.register(
		new BoolSetting("fishing.bobber.alert", Category.FISHING, "Fish on alert", true)
			.description("Show a title alert on a bite. Never reels in for you.").parent(BOBBER));
	public static final StringSetting ALERT_TEXT = Settings.register(
		new StringSetting("fishing.bobber.alert_text", Category.FISHING, "Alert text", "FISH ON!")
			.maxLength(24).parent(BOBBER));
	public static final BoolSetting ALERT_SOUND = Settings.register(
		new BoolSetting("fishing.alert_sound", Category.FISHING, "Alert sound", true)
			.description("Play a ping with fishing alerts (also needs the global Alert sounds option).").parent(BOBBER));

	public static final Feature CREATURES = Features.register(new Feature("fishing.creatures", Category.FISHING, "Sea creature tracker")
		.description("Counts catches per creature, catches per hour and catches since your last rare."));
	public static final BoolSetting RARE_ALERT = Settings.register(
		new BoolSetting("fishing.creatures.rare_alert", Category.FISHING, "Rare catch alert", true)
			.description("Title alert and a chat line with the catch count when a rare creature is caught.").parent(CREATURES));
	public static final StringListSetting RARES = Settings.register(
		new StringListSetting("fishing.creatures.rares", Category.FISHING, "Rare creatures", List.of(
			"Thunder", "Lord Jawbus", "Yeti", "Great White Shark", "Water Hydra", "Sea Emperor", "Phantom Fisher",
			"Grim Reaper", "The Loch Emperor", "Plhlegblast", "Abyssal Miner", "Titanoboa", "Carrot King", "Reindrake"))
			.placeholder("creature name...").parent(CREATURES));
	public static final ActionSetting RESET = Settings.register(
		new ActionSetting("fishing.creatures.reset", Category.FISHING, "Reset fishing session", "Reset", () -> {
			SeaCreatures.resetSession();
			TrophyFish.resetSession();
		}).parent(CREATURES));

	public static final Feature TROPHY = Features.register(new Feature("fishing.trophy", Category.FISHING, "Trophy fish tracker")
		.description("Counts trophy fish per tier. HUD on the Crimson Isle; /kumoe trophy shows the full table."));

	@Override
	public void init() {
		Bobber.init();
		SeaCreatures.init();
		TrophyFish.init();
		KumoeCommands.sub(() -> ClientCommands.literal("trophy").executes(ctx -> {
			KumoeClient.openScreen(new TrophyScreen());
			return Command.SINGLE_SUCCESS;
		}));
		KumoeCommands.sub(() -> ClientCommands.literal("fishing")
			.then(ClientCommands.literal("reset").executes(ctx -> {
				SeaCreatures.resetSession();
				TrophyFish.resetSession();
				Notify.chat("Fishing session reset.");
				return Command.SINGLE_SUCCESS;
			})));
	}
}
