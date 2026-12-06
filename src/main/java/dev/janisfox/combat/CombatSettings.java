package dev.janisfox.combat;

import dev.janisfox.config.Settings;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;

/** Features and options of the combat helpers. */
public final class CombatSettings {
	public static final Feature DEPLOYABLES = Features.register(
		new Feature("combat.deployables", Category.SLAYER, "Deployables display")
			.description("Flares and power orbs nearby with their remaining time."));

	public static final Feature GHOSTS = Features.register(
		new Feature("combat.ghosts", Category.SLAYER, "Ghost tracker")
			.description("Ghost kills and rare drops in the Dwarven Mines, valued per hour."));

	public static final Feature BESTIARY = Features.register(
		new Feature("combat.bestiary", Category.SLAYER, "Bestiary progress")
			.description("Kills and progress of the mob you are fighting. Open the Bestiary menu once to load your data."));

	public static final Feature END = Features.register(
		new Feature("combat.end", Category.SLAYER, "The End trackers")
			.description("Dragon fight profit and ender node loot."));
	public static final BoolSetting END_NODES = Settings.register(
		new BoolSetting("combat.end.nodes", Category.SLAYER, "Ender node tracker", true).parent(END));
	public static final BoolSetting END_DRAGONS = Settings.register(
		new BoolSetting("combat.end.dragons", Category.SLAYER, "Dragon fight tracker", true).parent(END));

	public static final Feature DEN = Features.register(
		new Feature("combat.spiders_den", Category.SLAYER, "Spider's Den timers")
			.description("Broodmother state with the time since it last changed."));

	private CombatSettings() {}

	/** Forces class loading. */
	public static void init() {}
}
