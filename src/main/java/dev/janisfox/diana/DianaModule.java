package dev.janisfox.diana;

import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.ColorSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.input.KeybindSetting;
import dev.janisfox.module.Module;

/**
 * Entry point of the Diana (W24) workstream: burrow guesses and detection, warp suggestion, trackers, rare mob
 * helpers, the Sphinx solver (highlight only) and small warnings. Nothing here digs, aims or moves for the player;
 * the warp and share keys send one message per key press through {@code CommandSender}.
 */
public final class DianaModule implements Module {
	public static final Feature BURROWS = Features.register(new Feature("diana.burrows", Category.DIANA, "Burrow detection")
		.description("Waypoints for burrows seen through their particles (start, mob, treasure), with the chain step."));
	public static final ColorSetting COLOR_START = Settings.register(
		new ColorSetting("diana.color.start", Category.DIANA, "Start burrow color", 0xFF55FF55).parent(BURROWS));
	public static final ColorSetting COLOR_MOB = Settings.register(
		new ColorSetting("diana.color.mob", Category.DIANA, "Mob burrow color", 0xFFFF5555).parent(BURROWS));
	public static final ColorSetting COLOR_TREASURE = Settings.register(
		new ColorSetting("diana.color.treasure", Category.DIANA, "Treasure burrow color", 0xFFFFAA00).parent(BURROWS));
	public static final ColorSetting COLOR_EMPTY = Settings.register(
		new ColorSetting("diana.color.empty", Category.DIANA, "Plain burrow color", 0xFFAAAAAA).parent(BURROWS));

	public static final Feature SPADE_GUESS = Features.register(new Feature("diana.spade_guess", Category.DIANA, "Spade burrow guess")
		.description("Fits the spade's particle trail and marks the burrow it points at."));
	public static final Feature ARROW_GUESS = Features.register(new Feature("diana.arrow_guess", Category.DIANA, "Arrow burrow guess")
		.description("After digging a burrow, follows the arrow of particles to the next one."));
	public static final ColorSetting COLOR_GUESS = Settings.register(
		new ColorSetting("diana.color.guess", Category.DIANA, "Guess color", 0xFFA78BFA).parent(SPADE_GUESS));

	public static final Feature WARP = Features.register(new Feature("diana.warp", Category.DIANA, "Nearest warp suggestion")
		.description("Suggests the hub warp closest to the burrow you are heading for. The key sends one /warp."));
	public static final StringListSetting UNLOCKED_WARPS = Settings.register(
		new StringListSetting("diana.warp.unlocked", Category.DIANA, "Unlocked warps", List.of("hub", "da", "castle", "museum"))
			.description("Warp names you can use: hub, da, castle, museum, crypt, wizard.")
			.placeholder("warp name...").parent(WARP));
	public static final IntSetting WARP_MIN_SAVING = Settings.register(
		new IntSetting("diana.warp.saving", Category.DIANA, "Minimum saving (blocks)", 40, 10, 300).parent(WARP));
	public static final KeybindSetting WARP_KEY = Settings.register(
		new KeybindSetting("diana_warp", "Diana: warp to nearest", InputConstants.UNKNOWN.getValue()));

	public static final Feature TRACKER = Features.register(new Feature("diana.tracker", Category.DIANA, "Diana loot tracker")
		.description("Drops, coins and mobs from burrows with their value, per hour and total."));
	public static final Feature STATS = Features.register(new Feature("diana.stats", Category.DIANA, "Diana stats")
		.description("Mobs since the last Inquisitor, burrows dug, Magic Find and the past events."));

	public static final Feature RARE_MOBS = Features.register(new Feature("diana.rare_mobs", Category.DIANA, "Rare mob highlight")
		.description("Outlines Minos Inquisitors, King Minos, Manticores and Sphinxes."));
	public static final ColorSetting COLOR_RARE = Settings.register(
		new ColorSetting("diana.color.rare", Category.DIANA, "Rare mob color", 0xFFFF55FF).parent(RARE_MOBS));
	public static final KeybindSetting SHARE_KEY = Settings.register(
		new KeybindSetting("diana_share", "Diana: share rare mob", InputConstants.UNKNOWN.getValue()));
	public static final BoolSetting ANNOUNCE = Settings.register(
		new BoolSetting("diana.announce", Category.DIANA, "Announce rare mobs in party chat", false)
			.description("Sends your party the coordinates when a rare mob spawns, without you pressing a key.").parent(RARE_MOBS));
	public static final Feature RECEIVE = Features.register(new Feature("diana.receive", Category.DIANA, "Receive shared rare mobs")
		.description("Marks rare mob coordinates a party member shared.").parent(RARE_MOBS));
	public static final Feature HP_ALERT = Features.register(new Feature("diana.hp_alert", Category.DIANA, "Rare mob health alert")
		.description("Title when a rare mob drops below the health percentage.").parent(RARE_MOBS));
	public static final IntSetting HP_PERCENT = Settings.register(
		new IntSetting("diana.hp_alert.percent", Category.DIANA, "Alert at health %", 20, 1, 90).parent(HP_ALERT));
	public static final Feature LOOTSHARE = Features.register(new Feature("diana.lootshare", Category.DIANA, "Lootshare indicator")
		.description("Shows whether the nearest rare mob is inside the 30 block loot share range.").parent(RARE_MOBS));

	public static final Feature SPHINX = Features.register(new Feature("diana.sphinx", Category.DIANA, "Sphinx question solver")
		.description("Shows which answer of the Sphinx question is right. You still click it yourself."));
	public static final Feature GRIFFIN = Features.register(new Feature("diana.griffin", Category.DIANA, "Griffin pet warning")
		.description("Title when you hold a spade in the Hub with another pet out."));
	public static final Feature MUTE = Features.register(new Feature("diana.mute", Category.DIANA, "Mute bugged spade sounds")
		.description("Silences the stray music sounds that play while a spade is in your hand in the Hub.").defaultEnabled(false));

	@Override
	public void init() {
		DianaTrackers.init();
		Burrows.init();
		SpadeGuess.init();
		ArrowGuess.init();
		Warps.init();
		RareMobs.init();
		Sphinx.init();
		DianaExtras.init();
	}
}
