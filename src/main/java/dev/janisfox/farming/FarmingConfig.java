package dev.janisfox.farming;

import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Named;
import dev.janisfox.config.Settings;
import dev.janisfox.config.DoubleSetting;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.input.KeybindSetting;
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
	// ---------------------------------------------------------------- contest extras
	public static final Feature CONTEST_MEDALS = Features.register(new Feature("farming.contest.medals", Category.FARMING, "Medal thresholds")
		.parent(CONTEST).description("Medal brackets of the current contest's crops (elitebot.dev), the farming fortune needed for each medal and how far your score is from the next one."));
	public static final IntSetting ASSUMED_BPS = Settings.register(
		new IntSetting("farming.contest.bps", Category.FARMING, "Assumed blocks per second", 18, 5, 20)
			.format(v -> v + " BPS").parent(CONTEST_MEDALS));
	public static final Feature CONTEST_SUMMARY = Features.register(new Feature("farming.contest.summary", Category.FARMING, "Contest summary")
		.parent(CONTEST).description("After a contest: your score, medal, gain over your personal best and the medal brackets."));

	// ---------------------------------------------------------------- garden info
	public static final Feature GARDEN_INFO = Features.register(new Feature("farming.garden_info", Category.FARMING, "Garden info HUD")
		.description("Garden level, farming fortune, crop milestone (tab list) and the best crops/hour per crop."));
	public static final Feature SPEED_ANGLES = Features.register(new Feature("farming.speed", Category.FARMING, "Optimal speed and angles")
		.description("Shows the speed stat and yaw/pitch next to the commonly recommended values for the crop you farm. Reference values only."));
	public static final Feature LANE_NOTIFY = Features.register(new Feature("farming.lane", Category.FARMING, "Lane switch notice")
		.defaultEnabled(false).description("Short notice when crops stop breaking for a moment while farming, e.g. at the end of a lane."));
	public static final IntSetting LANE_SECONDS = Settings.register(
		new IntSetting("farming.lane.seconds", Category.FARMING, "Idle time", 2, 1, 10).format(v -> v + " s").parent(LANE_NOTIFY));
	public static final DoubleSetting SENS_FACTOR = Settings.register(
		new DoubleSetting("farming.sens.factor", Category.FARMING, "Lowered sensitivity", 0.25, 0.05, 1.0, 0.05)
			.format(v -> Math.round(v * 100) + "% of normal"));
	public static final KeybindSetting SENS_KEY = Settings.register(
		new KeybindSetting("lower_sensitivity", "Lower mouse sensitivity (hold)", InputConstants.UNKNOWN.getValue())
			.description("While held, mouse sensitivity is multiplied by the lowered value. Nothing else changes."));
	public static final Feature PLOT_BORDERS = Features.register(new Feature("farming.plot_borders", Category.FARMING, "Plot borders")
		.defaultEnabled(false).description("Outline of the Garden plot you stand in."));
	public static final BoolSetting PLOT_ALL = Settings.register(
		new BoolSetting("farming.plot_borders.all", Category.FARMING, "Show every plot", false).parent(PLOT_BORDERS));

	// ---------------------------------------------------------------- visitor extras
	public static final Feature VISITOR_SHOPPING = Features.register(new Feature("farming.visitor_shopping", Category.FARMING, "Shopping list HUD")
		.description("Total of every item the waiting visitors asked for last time, from your cached visitor requests."));
	public static final Feature VISITOR_TIMER = Features.register(new Feature("farming.visitor_timer", Category.FARMING, "Visitor timer")
		.description("Time until the next visitor arrives (tab list)."));
	public static final Feature VISITOR_WARN = Features.register(new Feature("farming.visitor_warn", Category.FARMING, "Reward warning")
		.description("Warns in the visitor menu when the reward is rare or worth a lot of Copper."));
	public static final IntSetting WARN_COPPER = Settings.register(
		new IntSetting("farming.visitor_warn.copper", Category.FARMING, "Copper to warn at", 100, 0, 1000).parent(VISITOR_WARN));
	public static final IntSetting WARN_COINS = Settings.register(
		new IntSetting("farming.visitor_warn.coins", Category.FARMING, "Reward item value to warn at", 500000, 0, 20000000)
			.step(50000).format(v -> dev.janisfox.util.TextUtil.formatCoinsShort(v)).parent(VISITOR_WARN));
	public static final Feature VISITOR_HIGHLIGHT = Features.register(new Feature("farming.visitor_highlight", Category.FARMING, "Highlight visitors")
		.description("Box around waiting visitors in the Garden."));
	public static final Feature VISITOR_COMPACT = Features.register(new Feature("farming.visitor_compact", Category.FARMING, "Compact visitor chat")
		.defaultEnabled(false).description("Hides visitor dialogue lines in the Garden, keeps the arrival message."));

	// ---------------------------------------------------------------- pest extras
	public static final Feature PEST_FINDER = Features.register(new Feature("farming.pests.finder", Category.FARMING, "Pest finder")
		.parent(PESTS).description("Waypoint at the middle of every infested plot (group \"Pests\")."));
	public static final Feature PEST_PROFIT = Features.register(new Feature("farming.pests.profit", Category.FARMING, "Pest profit tracker")
		.parent(PESTS).description("Tracks pest drops and their value."));
	public static final Feature PEST_SPRAY = Features.register(new Feature("farming.pests.spray", Category.FARMING, "Spray timers")
		.parent(PESTS).description("Remaining time of Sprayonator sprays per plot."));
	public static final Feature PEST_WARN = Features.register(new Feature("farming.pests.warn", Category.FARMING, "Pest count warning")
		.parent(PESTS).description("Title when this many pests are alive (pests stop your crops from growing at 4 or more)."));
	public static final IntSetting PEST_WARN_AT = Settings.register(
		new IntSetting("farming.pests.warn_at", Category.FARMING, "Warn at", 4, 1, 8).parent(PEST_WARN));
	public static final Feature PEST_BAIT = Features.register(new Feature("farming.pests.bait", Category.FARMING, "Bait price")
		.parent(PESTS).description("Adds the Bazaar buy price to pest bait tooltips."));

	// ---------------------------------------------------------------- composter, greenhouse, shops, elite
	public static final Feature COMPOSTER = Features.register(new Feature("farming.composter", Category.FARMING, "Composter overlay")
		.description("In the Composter menu: organic matter and fuel levels, time left and the cheapest refill."));
	public static final Feature GREENHOUSE = Features.register(new Feature("farming.greenhouse", Category.FARMING, "Greenhouse helper")
		.description("In the Greenhouse: the mutation and crop lines of the tab list as a HUD."));
	public static final Feature ANITA = Features.register(new Feature("farming.anita", Category.FARMING, "Anita medal profit")
		.description("Coins per medal on Anita's shop tooltips."));
	public static final Feature SKYMART = Features.register(new Feature("farming.skymart", Category.FARMING, "SkyMart copper prices")
		.description("Coins per Copper on SkyMart tooltips."));
	public static final Feature ELITE = Features.register(new Feature("farming.elite", Category.FARMING, "Elite farming weight")
		.defaultEnabled(false)
		.description("Your farming weight and leaderboard rank from elitebot.dev."));
}
