package dev.janisfox.misc;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.ColorSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.module.Module;

/**
 * Entry point of the Minions, pets and misc workstream: minion helpers, experimentation table solvers (highlight
 * only), harp helper, pet menu extras, fairy souls and Trevor. Nothing here clicks, aims or sends anything.
 */
public final class MiscModule implements Module {
	public static final Feature MINION_COLLECTED = Features.register(new Feature("misc.minion_collected", Category.MISC, "Minion last collected")
		.description("Shows how long ago you last collected from each minion on your island (remembered per profile)."));
	public static final Feature MINION_PROFIT = Features.register(new Feature("misc.minion_profit", Category.MISC, "Measured minion profit")
		.description("In a minion's menu, shows coins per hour from what it actually produced between your looks, minus fuel. "
			+ "Works for Inferno minions (no drop rates needed). Needs an hour of production; a hopper selling items makes it read low."));

	public static final Feature CHRONOMATRON = Features.register(new Feature("misc.chronomatron", Category.MISC, "Chronomatron helper")
		.description("Outlines the next slot of the pattern. Highlight only, you click yourself."));
	public static final Feature ULTRASEQUENCER = Features.register(new Feature("misc.ultrasequencer", Category.MISC, "Ultrasequencer helper")
		.description("Outlines the next slot of the sequence. Highlight only, you click yourself."));
	public static final Feature SUPERPAIRS = Features.register(new Feature("misc.superpairs", Category.MISC, "Superpairs helper")
		.description("Outlines hidden slots whose partner you already saw. Highlight only, you click yourself."));
	public static final ColorSetting EXPERIMENT_NEXT = Settings.register(
		new ColorSetting("misc.experiments.next", Category.MISC, "Next slot color", 0xFF55FF55));
	public static final ColorSetting EXPERIMENT_PAIR = Settings.register(
		new ColorSetting("misc.experiments.pair", Category.MISC, "Known pair color", 0xFFFFAA00));

	public static final Feature DRY_STREAK = Features.register(new Feature("misc.experiment_streak", Category.MISC, "Experiment dry streak")
		.description("Counts claimed Superpairs and Enchanting XP since your last ultra-rare book."));

	public static final Feature HARP = Features.register(new Feature("misc.harp", Category.MISC, "Harp helper")
		.description("Marks the column of the next note in Melody's Harp. Highlight only, you click yourself."));
	public static final ColorSetting HARP_NOW = Settings.register(
		new ColorSetting("misc.harp.now", Category.MISC, "Click now color", 0xFF55FF55).parent(HARP));
	public static final ColorSetting HARP_SOON = Settings.register(
		new ColorSetting("misc.harp.soon", Category.MISC, "Coming up color", 0xFFFFAA00).parent(HARP));

	public static final Feature CURRENT_PET = Features.register(new Feature("misc.current_pet", Category.MISC, "Highlight current pet")
		.description("Outlines the pet you have summoned in the pets menu."));
	public static final ColorSetting CURRENT_PET_COLOR = Settings.register(
		new ColorSetting("misc.current_pet.color", Category.MISC, "Current pet color", 0xFF55FF55).parent(CURRENT_PET));
	public static final Feature PET_XP = Features.register(new Feature("misc.pet_xp", Category.MISC, "Pet XP left")
		.description("Adds the XP missing to the next level to pet tooltips."));
	public static final Feature PET_CANDY = Features.register(new Feature("misc.pet_candy", Category.MISC, "Pet candy count")
		.description("Shows the pet candy used on each pet in the pets menu."));
	public static final Feature GEORGE = Features.register(new Feature("misc.george", Category.MISC, "George pet offer check")
		.description("In George's menu, compares the coins he offers for your pet with its lowest BIN on the Auction House."));
	public static final Feature AUTOPET = Features.register(new Feature("misc.autopet", Category.MISC, "Autopet toast")
		.description("Shows a toast when an autopet rule swaps your pet."));

	public static final Feature FAIRY_SOULS = Features.register(new Feature("misc.fairy_souls", Category.MISC, "Fairy souls")
		.description("Waypoints to the fairy souls you have not found yet on this island, with a counter."));
	public static final BoolSetting FAIRY_RESET_ON_ALREADY = Settings.register(
		new BoolSetting("misc.fairy_souls.sync", Category.MISC, "Mark as found on 'already found'", true).parent(FAIRY_SOULS));

	public static final Feature TREVOR = Features.register(new Feature("misc.trevor", Category.MISC, "Trevor the Trapper")
		.description("Shows the animal and area Trevor gave you and how long you have been hunting it."));

	public static final BoolSetting TREVOR_GLOW = Settings.register(
		new BoolSetting("misc.trevor.glow", Category.MISC, "Glow the animal", true).parent(TREVOR));
	public static final ColorSetting TREVOR_GLOW_COLOR = Settings.register(
		new ColorSetting("misc.trevor.glow_color", Category.MISC, "Glow color", 0xFF55FF55).parent(TREVOR));

	@Override
	public void init() {
		Minions.init();
		MinionProfit.init();
		MinionUpgrade.init();
		Experiments.init();
		Harp.init();
		Pets.init();
		GeorgeOffer.init();
		FairySouls.init();
		Trevor.init();
	}
}
