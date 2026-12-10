package dev.janisfox.mining;

import com.mojang.brigadier.Command;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.module.Module;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;

/**
 * Entry point of the Mining workstream: commission tracker HUD, powder per hour and forge timers.
 * Display only; nothing here acts for the player.
 */
public final class MiningModule implements Module {
	public static final Feature COMMISSIONS = Features.register(new Feature("mining.commissions", Category.MINING, "Commission tracker")
		.description("Commission progress from the tab list, completed count and commissions per hour."));

	public static final Feature POWDER = Features.register(new Feature("mining.powder", Category.MINING, "Powder tracker")
		.description("Mithril, Gemstone and Glacite powder: current, session gain and per hour."));
	public static final ActionSetting POWDER_RESET = Settings.register(
		new ActionSetting("mining.powder.reset", Category.MINING, "Reset powder session", "Reset", Powder::reset).parent(POWDER));

	public static final Feature FORGE = Features.register(new Feature("mining.forge", Category.MINING, "Forge timers")
		.description("Open The Forge once to record your slots; the HUD then counts down to each completion."));
	public static final BoolSetting FORGE_REMIND = Settings.register(
		new BoolSetting("mining.forge.remind", Category.MINING, "Forge reminders", true)
			.description("Send a reminder when a forge slot finishes.").parent(FORGE));
	public static final BoolSetting FORGE_EVERYWHERE = Settings.register(
		new BoolSetting("mining.forge.everywhere", Category.MINING, "Show forge anywhere in SkyBlock", true)
			.description("Otherwise the forge HUD only shows in the mining islands.").parent(FORGE));

	public static final Feature HOTM = Features.register(new Feature("mining.hotm", Category.MINING, "HOTM tree helper")
		.description("In the Heart of the Mountain menu: perk level as stack size, total progress and next level costs."));
	public static final BoolSetting HOTM_REMIND = Settings.register(
		new BoolSetting("mining.hotm.remind", Category.MINING, "Powder reminders", true)
			.description("Toast when you have enough powder for the cheapest next perk level seen in the menu.").parent(HOTM));

	public static final Feature COMMISSION_HL = Features.register(new Feature("mining.commission_highlight", Category.MINING, "Commission highlights")
		.description("Glow on the mobs of your active commissions, and mark completed commissions in the menu."));

	public static final Feature EVENTS = Features.register(new Feature("mining.events", Category.MINING, "Mining events")
		.description("Active mining events of this lobby (from tab list and chat) with a countdown."));

	public static final Feature MINESHAFT = Features.register(new Feature("mining.mineshaft", Category.MINING, "Glacite Mineshaft")
		.description("Mineshaft counter, corpse waypoints and key count."));

	public static final Feature PROFIT = Features.register(new Feature("mining.profit", Category.MINING, "Mining profit")
		.description("Gemstones, ores and similar mining items picked up, valued per hour."));

	public static final Feature CHESTS = Features.register(new Feature("mining.chests", Category.MINING, "Crystal Hollows chests")
		.description("Highlights chests (powder chests, treasure chests) near you in the Crystal Hollows."));

	public static final Feature COLD = Features.register(new Feature("mining.cold", Category.MINING, "Cold warning")
		.description("Shows your cold in the Glacite Tunnels and warns when it gets high."));
	public static final IntSetting COLD_WARN = Settings.register(
		new IntSetting("mining.cold.warn", Category.MINING, "Warn at cold", 70, 10, 100)
			.description("Show a title when cold reaches this value.").parent(COLD));

	public static final Feature SCATHA = Features.register(new Feature("mining.scatha", Category.MINING, "Scatha helper")
		.description("Worm spawn cooldown HUD and a title for the Scatha pet drop."));
	public static final IntSetting SCATHA_COOLDOWN = Settings.register(
		new IntSetting("mining.scatha.cooldown", Category.MINING, "Worm cooldown (seconds)", 30, 5, 180)
			.description("How long after a worm spawn the next one is not expected.").parent(SCATHA));

	public static final Feature GOBLINS = Features.register(new Feature("mining.goblins", Category.MINING, "Goblin highlights")
		.description("Glow on Golden Goblins and Treasure Hoarders."));

	public static final Feature METAL_DETECTOR = Features.register(new Feature("mining.metal_detector", Category.MINING, "Metal detector solver")
		.description("Mines of Divan: walk around while holding the detector; the estimated chest position is highlighted."));

	public static final BoolSetting COLD_OVERLAY = Settings.register(
		new BoolSetting("mining.cold.overlay", Category.MINING, "Frost overlay", true)
			.description("Icy vignette on the screen edges that grows with your cold.").parent(COLD));

	public static final Feature COMPASS = Features.register(new Feature("mining.compass", Category.MINING, "Wishing compass solver")
		.description("Use the compass from two different spots; the point where the particle lines meet is highlighted."));

	public static final Feature PRECISION = Features.register(new Feature("mining.precision", Category.MINING, "Precision mining highlight")
		.description("Marks the weak spot of the block you mine."));

	public static final Feature NUCLEUS_RUNS = Features.register(new Feature("mining.nucleus", Category.MINING, "Nucleus run counter")
		.description("Counts visits to the Crystal Nucleus and the time spent there."));

	public static final Feature AREA_LABELS = Features.register(new Feature("mining.area_labels", Category.MINING, "Crystal Hollows area label")
		.description("Shows the current hollows area and the distance to the nucleus."));

	public static final Feature COMMISSION_BLOCKS = Features.register(new Feature("mining.commission_blocks", Category.MINING, "Commission block highlights")
		.description("Boxes around the blocks your active Mithril, gemstone, glacite, umber and tungsten commissions need (within 12 blocks)."));

	public static final Feature HOLLOWS_WALLS = Features.register(new Feature("mining.hollows_walls", Category.MINING, "Crystal Hollows area walls")
		.description("Translucent walls near you at the borders of the Hollows areas, the nucleus and the heat line."));

	/** Dwarven Mines (incl. Glacite areas), Crystal Hollows and Mineshaft. */
	static boolean inMiningArea() {
		return SkyBlock.isOn(Island.DWARVEN_MINES, Island.CRYSTAL_HOLLOWS, Island.MINESHAFT);
	}

	@Override
	public void init() {
		Commissions.init();
		Powder.init();
		Forge.init();
		HotmHelper.init();
		CommissionHighlights.init();
		CommissionBlocks.init();
		MiningEvents.init();
		Mineshaft.init();
		MiningProfit.init();
		ColdWarning.init();
		Scatha.init();
		GoblinHighlights.init();
		MetalDetector.init();
		WishingCompass.init();
		PrecisionMining.init();
		CrystalHollowsExtras.init();
		ColdOverlay.init();
		SkyMall.init();
		Fetchur.init();
		BlockStrength.init();
		AbilityReady.init();
		KumoeCommands.sub(() -> ClientCommands.literal("powder")
			.then(ClientCommands.literal("reset").executes(ctx -> {
				Powder.reset();
				Notify.chat("Powder session reset.");
				return Command.SINGLE_SUCCESS;
			})));
	}
}
