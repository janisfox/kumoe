package dev.janisfox.fishing;

import java.util.List;

import com.mojang.brigadier.Command;

import dev.janisfox.KumoeClient;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.ColorSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.config.StringSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.module.Module;
import dev.janisfox.ui.Notify;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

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
			FishingProfit.reset();
		}).parent(CREATURES));

	public static final Feature TROPHY = Features.register(new Feature("fishing.trophy", Category.FISHING, "Trophy fish tracker")
		.description("Counts trophy fish per tier. HUD on the Crimson Isle; /kumoe trophy shows the full table."));

	public static final Feature PROFIT = Features.register(new Feature("fishing.profit", Category.FISHING, "Fishing profit tracker")
		.description("Items gained while fishing and sea creature catches, valued in coins with a per hour rate."));

	public static final Feature HOTSPOT = Features.register(new Feature("fishing.hotspot", Category.FISHING, "Hotspot highlight")
		.description("Boxes and labels the fishing hotspot markers you can see."));
	public static final BoolSetting HOTSPOT_GONE = Settings.register(
		new BoolSetting("fishing.hotspot.gone", Category.FISHING, "Hotspot gone warning", true)
			.description("Title when a hotspot you were next to disappears.").parent(HOTSPOT));
	public static final ColorSetting HOTSPOT_COLOR = Settings.register(
		new ColorSetting("fishing.hotspot.color", Category.FISHING, "Hotspot color", 0xFF55FFFF).parent(HOTSPOT));

	public static final Feature BAIT = Features.register(new Feature("fishing.bait", Category.FISHING, "Bait display")
		.description("Shows the bait in your inventory while holding a rod."));
	public static final BoolSetting BAIT_WARN = Settings.register(
		new BoolSetting("fishing.bait.warn", Category.FISHING, "Low bait warning", true)
			.description("Title when you cast with little or no bait.").parent(BAIT));
	public static final IntSetting BAIT_LOW = Settings.register(
		new IntSetting("fishing.bait.low", Category.FISHING, "Low bait threshold", 8, 0, 64).parent(BAIT));

	public static final Feature CREATURE_INFO = Features.register(new Feature("fishing.creature_info", Category.FISHING, "Sea creature health and timer")
		.description("Health and time alive of nearby sea creatures."));
	public static final Feature LOOT_SPHERE = Features.register(new Feature("fishing.loot_sphere", Category.FISHING, "Loot share range")
		.description("Draws the 30 block loot share ring around sea creatures.").parent(CREATURE_INFO));
	public static final ColorSetting SPHERE_COLOR = Settings.register(
		new ColorSetting("fishing.loot_sphere.color", Category.FISHING, "Ring color", 0xFFFF5555).parent(LOOT_SPHERE));
	public static final Feature BARN = Features.register(new Feature("fishing.barn", Category.FISHING, "Barn fishing timer")
		.description("Sea creatures alive in the barn and how long since the first appeared."));

	public static final Feature TROPHY_NUMBERS = Features.register(new Feature("fishing.trophy_numbers", Category.FISHING, "Trophy fish numbers")
		.description("After a trophy fish catch, prints how many of that tier and fish you have caught.").parent(TROPHY));
	public static final Feature ODGER = Features.register(new Feature("fishing.odger", Category.FISHING, "Odger total caught")
		.description("Shows your total trophy fish caught (tracked by Kumoe) in Odger's menu.").parent(TROPHY));

	public static final Feature GOLDEN = Features.register(new Feature("fishing.golden", Category.FISHING, "Golden fish timer")
		.description("Time of uninterrupted lava fishing until the golden fish can appear."));
	public static final Feature TOTEM = Features.register(new Feature("fishing.totem", Category.FISHING, "Totem of Corruption display")
		.description("Shows the text of a nearby Totem of Corruption (owner, time left) as a HUD."));
	public static final Feature SPARKS = Features.register(new Feature("fishing.sparks", Category.FISHING, "Thunder spark highlight")
		.description("Highlights thunder sparks through walls while a Thunder is nearby."));
	public static final ColorSetting SPARK_COLOR = Settings.register(
		new ColorSetting("fishing.sparks.color", Category.FISHING, "Spark color", 0xFFFFFF55).parent(SPARKS));

	public static final Feature HIDE_BOBBERS = Features.register(new Feature("fishing.hide_bobbers", Category.FISHING, "Hide other bobbers")
		.description("Does not draw other players' bobbers and lines."));
	public static final Feature LAVA_WATER = Features.register(new Feature("fishing.lava_water", Category.FISHING, "Lava as water")
		.description("Crimson Isle only: draws lava like water. Visual only, lava still burns.").defaultEnabled(false));

	@Override
	public void init() {
		FishingActivity.init();
		FishingProfit.init();
		Hotspots.init();
		Bait.init();
		CreatureWatch.init();
		FishingExtras.init();
		ClientTickEvents.END_CLIENT_TICK.register(FishingHooks::tick);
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
