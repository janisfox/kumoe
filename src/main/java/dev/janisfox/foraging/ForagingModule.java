package dev.janisfox.foraging;

import java.util.List;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.ColorSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.module.Module;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;

/**
 * Entry point of the Foraging and hunting workstream: tree progress and profit, Heart of the Forest helper, Galatea
 * helpers and hunting helpers. Display, highlight and warn only.
 */
public final class ForagingModule implements Module {
	public static final Feature TREES = Features.register(new Feature("foraging.trees", Category.FORAGING, "Foraging progress and profit")
		.description("Foraging XP, logs gained and a profit tracker while on the Park or Galatea."));
	public static final Feature HOTF = Features.register(new Feature("foraging.hotf", Category.FORAGING, "Heart of the Forest helper")
		.description("Perk levels as stack size, whisper costs, whispers per hour and an affordability reminder."));
	public static final BoolSetting HOTF_REMIND = Settings.register(
		new BoolSetting("foraging.hotf.remind", Category.FORAGING, "Affordable reminder", true).parent(HOTF));

	public static final Feature MUTE_PHANTOMS = Features.register(new Feature("foraging.mute_phantoms", Category.FORAGING, "Mute phantoms")
		.description("Silences phantom sounds on Galatea.").defaultEnabled(false)
		.onChange(on -> ForagingHooks.setMutePhantoms(on && SkyBlock.isOn(Island.GALATEA))));
	public static final Feature SHULKERS = Features.register(new Feature("foraging.shulkers", Category.FORAGING, "Shulker highlight")
		.description("Outlines shulkers on Galatea in one color (client side recolor).").defaultEnabled(false));
	public static final ColorSetting SHULKER_COLOR = Settings.register(
		new ColorSetting("foraging.shulkers.color", Category.FORAGING, "Shulker color", 0xFFA78BFA).parent(SHULKERS));

	public static final Feature TREE_PROGRESS = Features.register(new Feature("foraging.tree_progress", Category.FORAGING, "Tree growth display")
		.description("Shows the growth percentage of the nearest Galatea tree while you hold an axe."));
	public static final Feature STARLYN = Features.register(new Feature("foraging.starlyn", Category.FORAGING, "Starlyn sisters profit")
		.description("In Agatha's and Miria's shops: profit per coupon (item sell value minus the cost) on each item's tooltip."));

	public static final Feature SHARDS = Features.register(new Feature("foraging.shards", Category.FORAGING, "Hunting shard tracker")
		.description("Counts and values the shards you catch."));
	public static final Feature LASSO = Features.register(new Feature("foraging.lasso", Category.FORAGING, "Lasso display")
		.description("Shows the cooldown and charge lines of a lasso you hold."));
	public static final Feature ATTRIBUTES = Features.register(new Feature("foraging.attributes", Category.FORAGING, "Attribute shard levels")
		.description("Shard levels as stack size in the hunting box and attribute menus."));
	public static final Feature BOX_VALUE = Features.register(new Feature("foraging.box_value", Category.FORAGING, "Hunting box value")
		.description("Total value of the shards in the hunting box."));
	public static final Feature HIGHLIGHT = Features.register(new Feature("foraging.highlight", Category.FORAGING, "Hunting mob highlight")
		.description("Outlines the listed hunting mobs."));
	public static final StringListSetting HIGHLIGHT_NAMES = Settings.register(
		new StringListSetting("foraging.highlight.names", Category.FORAGING, "Mobs to highlight",
			List.of("Hideonleaf", "Invisibug", "Birries")).placeholder("mob name...").parent(HIGHLIGHT));
	public static final ColorSetting HIGHLIGHT_COLOR = Settings.register(
		new ColorSetting("foraging.highlight.color", Category.FORAGING, "Highlight color", 0xFF55FF55).parent(HIGHLIGHT));
	public static final Feature SAFARI = Features.register(new Feature("foraging.safari", Category.FORAGING, "Safari shard checklist")
		.description("Checks your wanted shards against the ones seen in the hunting box."));
	public static final StringListSetting SAFARI_TARGETS = Settings.register(
		new StringListSetting("foraging.safari.targets", Category.FORAGING, "Wanted shards", List.of())
			.placeholder("shard name...").parent(SAFARI));

	@Override
	public void init() {
		ForagingProfit.init();
		Hotf.init();
		Galatea.init();
		TreeProgress.init();
		Starlyn.init();
		Hunting.init();
		FusionHelper.init();
	}
}
