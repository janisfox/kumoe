package dev.janisfox.slayer;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.ColorSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;

/** Features and options of the boss helpers (health display, own boss, per-slayer helpers). */
public final class BossSettings {
	public static final Feature BOSS_HUD = Features.register(
		new Feature("slayer.boss_health", Category.SLAYER, "Boss health display")
			.description("HP, phase and timer of your slayer boss, and of dungeon and world bosses nearby."));

	public static final Feature META = Features.register(
		new Feature("slayer.meta", Category.SLAYER, "Slayer extras HUD")
			.description("RNG meter and remaining kills until the boss spawns."));

	public static final BoolSetting SOON_ALERT = Settings.register(
		new BoolSetting("slayer.meta.soon_alert", Category.SLAYER, "Boss spawn soon alert", true).parent(META));
	public static final IntSetting SOON_KILLS = Settings.register(
		new IntSetting("slayer.meta.soon_kills", Category.SLAYER, "Alert at remaining kills", 1, 1, 10).parent(META));
	public static final BoolSetting KILL_TIME = Settings.register(
		new BoolSetting("slayer.meta.kill_time", Category.SLAYER, "Kill time message", true)
			.description("Shows how long the boss took in your chat (client side).").parent(META));

	public static final Feature OWN_LINE = Features.register(
		new Feature("slayer.own_line", Category.SLAYER, "Line to own boss")
			.description("Draws a line from your crosshair to your own slayer boss (and slayer minibosses).").defaultEnabled(false));
	public static final ColorSetting OWN_LINE_COLOR = Settings.register(
		new ColorSetting("slayer.own_line.color", Category.SLAYER, "Line color", 0xF87171).parent(OWN_LINE));
	public static final BoolSetting LINE_MINIBOSSES = Settings.register(
		new BoolSetting("slayer.own_line.minibosses", Category.SLAYER, "Also to minibosses", true)
			.description("Slayer minibosses nearby (names from the mob highlighting list).").parent(OWN_LINE));
	public static final ColorSetting LINE_MINIBOSS_COLOR = Settings.register(
		new ColorSetting("slayer.own_line.miniboss_color", Category.SLAYER, "Miniboss line color", 0xE5C07B).parent(OWN_LINE));

	public static final Feature HIDE_OTHERS = Features.register(
		new Feature("slayer.hide_others", Category.SLAYER, "Hide other players' bosses")
			.description("Stops drawing slayer bosses spawned by other players (visual only).").defaultEnabled(false));
	public static final Feature HIDE_IRRELEVANT = Features.register(
		new Feature("slayer.hide_irrelevant", Category.SLAYER, "Hide irrelevant mobs")
			.description("While your boss is alive, stops drawing other mobs nearby (visual only).").defaultEnabled(false));

	public static final Feature HELPERS = Features.register(
		new Feature("slayer.helpers", Category.SLAYER, "Slayer boss helpers")
			.description("Voidgloom beacons, hits and Nukekubi, Blaze attunement and pillars, Vampire and Tarantula alerts."));
	public static final BoolSetting HELPER_ALERTS = Settings.register(
		new BoolSetting("slayer.helpers.alerts", Category.SLAYER, "Phase alerts", true).parent(HELPERS));
	public static final BoolSetting ATTUNE_COLOR = Settings.register(
		new BoolSetting("slayer.helpers.attune_color", Category.SLAYER, "Tint boss by attunement", true)
			.description("Needs the own boss highlight.").parent(HELPERS));
	public static final BoolSetting DAGGER = Settings.register(
		new BoolSetting("slayer.helpers.dagger", Category.SLAYER, "Inferno dagger helper", true)
			.description("Inferno Demonlord: shows which dagger and attunement the boss needs and whether your held dagger matches, with a title when you need to switch.").parent(HELPERS));

	private BossSettings() {}

	/** Forces class loading. */
	public static void init() {}
}
