package dev.janisfox.farming;

import java.util.List;

import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Named;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;

/** Every feature and setting of the Farming category. Touching this class registers them. */
public final class FarmingConfig {
	private FarmingConfig() {}

	/** How a crop is valued for coins/hour. */
	public enum PriceMode implements Named {
		NPC("NPC sell"), BAZAAR("Bazaar instant sell");

		private final String label;
		PriceMode(String label) { this.label = label; }
		@Override public String displayName() { return label; }
	}

	// ---------------------------------------------------------------- visitors
	public static final Feature VISITORS = Features.register(new Feature("farming.visitors", Category.FARMING, "Visitor helper")
		.description("In a Garden visitor's menu: total cost of the required items, reward value and profit, as a panel and on the Accept Offer tooltip."));
	public static final IntSetting COINS_PER_COPPER = Settings.register(
		new IntSetting("farming.visitors.coins_per_copper", Category.FARMING, "Coins per Copper", 1500, 0, 10000)
			.step(100).format(v -> v + " coins").parent(VISITORS));
	public static final Feature VISITOR_HUD = Features.register(new Feature("farming.visitor_hud", Category.FARMING, "Visitor list HUD")
		.description("Visitors waiting in your Garden (tab list) with the cost of their last known request."));

	// ---------------------------------------------------------------- crops
	public static final Feature CROPS = Features.register(new Feature("farming.crops", Category.FARMING, "Crops per hour HUD")
		.description("Crops/hour, coins/hour and blocks per second while farming in the Garden."));
	public static final EnumSetting<PriceMode> PRICE_MODE = Settings.register(
		new EnumSetting<>("farming.crops.price_mode", Category.FARMING, "Crop value", PriceMode.class, PriceMode.NPC).parent(CROPS));
	public static final IntSetting BPS_WINDOW = Settings.register(
		new IntSetting("farming.crops.bps_window", Category.FARMING, "BPS averaging window", 3, 1, 5)
			.format(v -> v + " s").parent(CROPS));
	public static final ActionSetting CROPS_RESET = Settings.register(
		new ActionSetting("farming.crops.reset", Category.FARMING, "Crop session", "Reset", CropTracker::reset).parent(CROPS));

	// ---------------------------------------------------------------- pests
	public static final Feature PESTS = Features.register(new Feature("farming.pests", Category.FARMING, "Pest tracker HUD")
		.description("Alive pests and infested plots, read from the tab list and chat."));
	public static final Feature PEST_ALERT = Features.register(new Feature("farming.pests.alert", Category.FARMING, "Pest spawn alert")
		.parent(PESTS).description("Title and sound when a pest appears."));
	public static final Feature PEST_PLOTS = Features.register(new Feature("farming.pests.plots", Category.FARMING, "Highlight infested plots")
		.parent(PESTS).description("Outline and label infested plots in the world."));
	public static final BoolSetting PEST_WALLS = Settings.register(
		new BoolSetting("farming.pests.walls", Category.FARMING, "Plots through walls", true).parent(PEST_PLOTS));
	public static final BoolSetting PEST_LINE = Settings.register(
		new BoolSetting("farming.pests.line", Category.FARMING, "Line to nearest infested plot", false).parent(PEST_PLOTS));
	public static final Feature PEST_ENTITIES = Features.register(new Feature("farming.pests.entities", Category.FARMING, "Highlight pest entities")
		.parent(PESTS).defaultEnabled(false).description("Box around nearby entities whose name looks like a pest. Name matching is a guess."));

	// ---------------------------------------------------------------- contests
	public static final Feature CONTEST = Features.register(new Feature("farming.contest", Category.FARMING, "Jacob's contest HUD")
		.description("Countdown to the next Jacob's Farming Contest, its crops and your score."));
	public static final Feature CONTEST_ALERT = Features.register(new Feature("farming.contest.alert", Category.FARMING, "Contest reminder")
		.parent(CONTEST).description("Notification shortly before a contest that includes one of your favorite crops."));
	public static final IntSetting CONTEST_MINUTES = Settings.register(
		new IntSetting("farming.contest.minutes", Category.FARMING, "Remind before", 2, 1, 15)
			.format(v -> v + " min").parent(CONTEST_ALERT));
	public static final StringListSetting FAVORITE_CROPS = Settings.register(
		new StringListSetting("farming.contest.favorites", Category.FARMING, "Favorite crops", List.of())
			.placeholder("e.g. Wheat (empty = any)").parent(CONTEST_ALERT));
}
