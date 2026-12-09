package dev.janisfox.crimson;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.ColorSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.input.KeybindSetting;
import dev.janisfox.module.Module;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;

/**
 * Entry point of the Kuudra & Crimson Isle workstream: Kuudra phases and supplies, Kuudra chest profit, the reputation
 * helper, miniboss timers, Ashfang / Matriarch / Vanquisher helpers, Dojo score and volcano explosivity. Display only:
 * waypoints and highlights show things; the one chat message (Vanquisher share) is sent on a key press.
 */
public final class CrimsonModule implements Module {
	// ---------------------------------------------------------------- Kuudra
	public static final Feature KUUDRA = Features.register(new Feature("crimson.kuudra", Category.CRIMSON, "Kuudra helper")
		.description("Phase tracker with phase times, supply count, build progress and Kuudra health while in Kuudra's Hollow."));
	public static final BoolSetting SUPPLY_MARKERS = Settings.register(
		new BoolSetting("crimson.kuudra.supplies", Category.CRIMSON, "Supply markers", true)
			.description("Labels and draws a line to the supply piles (giants) during the supply phase.").parent(KUUDRA));
	public static final ColorSetting SUPPLY_COLOR = Settings.register(
		new ColorSetting("crimson.kuudra.supply_color", Category.CRIMSON, "Supply color", 0xFFFFAA00).parent(KUUDRA));
	public static final BoolSetting PEARL_SPOTS = Settings.register(
		new BoolSetting("crimson.kuudra.pearls", Category.CRIMSON, "Pearl waypoints", true)
			.description("Shows ender pearl landing spots during the supply phase. The list is downloaded from the Skyblocker repo (see the community data setting).")
			.parent(KUUDRA));
	public static final ColorSetting PEARL_COLOR = Settings.register(
		new ColorSetting("crimson.kuudra.pearl_color", Category.CRIMSON, "Pearl waypoint color", 0xFF55FFFF).parent(KUUDRA));
	public static final IntSetting HP_WARN = Settings.register(
		new IntSetting("crimson.kuudra.hp_warn", Category.CRIMSON, "Kuudra health warning (%)", 25, 0, 100)
			.description("Title when Kuudra falls below this health. 0 turns it off.").parent(KUUDRA));
	public static final BoolSetting PHASE_ALERT = Settings.register(
		new BoolSetting("crimson.kuudra.phase_alert", Category.CRIMSON, "Phase change alert", true)
			.description("Title when the run moves to the next phase.").parent(KUUDRA));
	public static final IntSetting POISON_MIN = Settings.register(
		new IntSetting("crimson.kuudra.poison", Category.CRIMSON, "Arrow poison warning", 1, 0, 64)
			.description("Title at the start of a run if you carry fewer than this many Toxic / Twilight Arrow Poison. 0 turns it off.")
			.parent(KUUDRA));

	public static final Feature KUUDRA_PROFIT = Features.register(new Feature("crimson.kuudra_profit", Category.CRIMSON, "Kuudra chest profit")
		.description("Valued rewards of the chests you open, minus their cost, with runs and profit per hour."));
	public static final IntSetting KEY_COST = Settings.register(
		new IntSetting("crimson.kuudra_profit.key_cost", Category.CRIMSON, "Key cost per run (coins)", 0, 0, 50_000_000)
			.description("Added to the chest cost of every run (what the Kuudra key costs you).").parent(KUUDRA_PROFIT));

	// ---------------------------------------------------------------- Crimson Isle
	public static final Feature REPUTATION = Features.register(new Feature("crimson.reputation", Category.CRIMSON, "Reputation helper")
		.description("Remembers the daily faction quests from the quest menu: progress, items needed and where to go."));

	public static final Feature MINIBOSS = Features.register(new Feature("crimson.miniboss", Category.CRIMSON, "Miniboss respawn timers")
		.description("Starts a timer when a miniboss you were near disappears."));
	public static final IntSetting MINIBOSS_RESPAWN = Settings.register(
		new IntSetting("crimson.miniboss.respawn", Category.CRIMSON, "Respawn time (seconds)", 120, 10, 900)
			.parent(MINIBOSS));
	public static final BoolSetting MINIBOSS_READY = Settings.register(
		new BoolSetting("crimson.miniboss.ready", Category.CRIMSON, "Ready alert", true)
			.description("Title when a timer you started runs out.").parent(MINIBOSS));

	public static final Feature BOSS_GLOW = Features.register(new Feature("crimson.glow", Category.CRIMSON, "Boss highlight")
		.description("Outlines Ashfang and his Blazing Souls, the Matriarch, Vanquishers and minibosses."));
	public static final ColorSetting GLOW_COLOR = Settings.register(
		new ColorSetting("crimson.glow.color", Category.CRIMSON, "Boss outline color", 0xFFFF5555).parent(BOSS_GLOW));
	public static final ColorSetting SOUL_COLOR = Settings.register(
		new ColorSetting("crimson.glow.soul_color", Category.CRIMSON, "Blazing Soul outline color", 0xFFFFAA00).parent(BOSS_GLOW));
	public static final Feature BOSS_HUD = Features.register(new Feature("crimson.boss_hud", Category.CRIMSON, "Boss health display")
		.description("Health of a nearby Ashfang, Matriarch, Vanquisher or miniboss."));
	public static final BoolSetting SPAWN_ALERT = Settings.register(
		new BoolSetting("crimson.boss_hud.alert", Category.CRIMSON, "Spawn alert", true)
			.description("Title when one of these bosses appears near you.").parent(BOSS_HUD));

	public static final Feature VANQUISHER = Features.register(new Feature("crimson.vanquisher", Category.CRIMSON, "Vanquisher alert")
		.description("Title when a Vanquisher spawns near you, and a waypoint for Vanquishers your party shares."));
	public static final KeybindSetting SHARE_KEY = Settings.register(
		new KeybindSetting("share_vanquisher", "Share Vanquisher", InputConstants.UNKNOWN.getValue())
			.description("Sends your Vanquisher's coordinates to party chat. One key press sends one message."));
	public static final BoolSetting AUTO_SHARE = Settings.register(
		new BoolSetting("crimson.vanquisher.auto_share", Category.CRIMSON, "Share automatically", false)
			.description("Opt-in: send the coordinates to party chat the moment a Vanquisher spawns, without a key press.")
			.parent(VANQUISHER));
	public static final ColorSetting VANQ_COLOR = Settings.register(
		new ColorSetting("crimson.vanquisher.color", Category.CRIMSON, "Waypoint color", 0xFFAA55FF).parent(VANQUISHER));

	public static final Feature DOJO = Features.register(new Feature("crimson.dojo", Category.CRIMSON, "Dojo score")
		.description("Challenge, score and rank during Dojo, with the points to the next rank."));
	public static final Feature VOLCANO = Features.register(new Feature("crimson.volcano", Category.CRIMSON, "Volcano explosivity")
		.description("Shows the volcano's explosivity read from the tab list."));
	public static final BoolSetting VOLCANO_CHAT = Settings.register(
		new BoolSetting("crimson.volcano.chat", Category.CRIMSON, "Chat line on change", false).parent(VOLCANO));

	/** True on the Crimson Isle or in Kuudra's Hollow. */
	static boolean active() {
		return SkyBlock.inSkyBlock() && SkyBlock.isOn(Island.CRIMSON_ISLE, Island.KUUDRA);
	}

	@Override
	public void init() {
		Tags.init();
		Kuudra.init();
		KuudraProfit.init();
		Reputation.init();
		Minibosses.init();
		Bosses.init();
		Dojo.init();
	}
}
