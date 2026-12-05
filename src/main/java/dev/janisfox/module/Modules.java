package dev.janisfox.module;

import java.util.List;

import dev.janisfox.Kumoe;
import dev.janisfox.dungeons.DungeonsModule;
import dev.janisfox.economy.EconomyModule;
import dev.janisfox.farming.FarmingModule;
import dev.janisfox.fishing.FishingModule;
import dev.janisfox.hudwidgets.HudWidgetsModule;
import dev.janisfox.market.MarketModule;
import dev.janisfox.mining.MiningModule;
import dev.janisfox.polish.PolishModule;
import dev.janisfox.profile.ProfileModule;
import dev.janisfox.qol.QolModule;
import dev.janisfox.slayer.SlayerModule;
import dev.janisfox.waypoint.WaypointModule;

/** Lists and initializes every {@link Module}. */
public final class Modules {
	private static final List<Module> ALL = List.of(
		new EconomyModule(),
		new HudWidgetsModule(),
		new QolModule(),
		new WaypointModule(),
		new MarketModule(),
		new MiningModule(),
		new FishingModule(),
		new FarmingModule(),
		new SlayerModule(),
		new DungeonsModule(),
		new ProfileModule(),
		new PolishModule());

	private Modules() {}

	/** Calls {@link Module#init()} on every module; a failing module is logged and skipped. */
	public static void init() {
		for (Module module : ALL) {
			try {
				module.init();
			} catch (Throwable t) {
				Kumoe.LOGGER.error("Module {} failed to initialize", module.getClass().getSimpleName(), t);
			}
		}
	}
}
