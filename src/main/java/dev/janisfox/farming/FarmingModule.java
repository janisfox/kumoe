package dev.janisfox.farming;

import dev.janisfox.module.Module;

/**
 * Entry point of the Farming (W7) workstream: garden visitor helper ({@link VisitorHelper}), crop per hour / BPS
 * ({@link CropTracker}), pest tracker and plot highlighting ({@link PestTracker}, {@link GardenPlots}) and Jacob's
 * contest timer ({@link ContestTracker}). Features and settings live in {@link FarmingConfig}.
 */
public final class FarmingModule implements Module {
	@Override
	public void init() {
		FarmingConfig.VISITORS.isEnabled(); // forces registration of every feature and setting
		VisitorHelper.init();
		CropTracker.init();
		PestTracker.init();
		ContestTracker.init();
		GardenInfo.init();
		FarmingTools.init();
		PestExtras.init();
		GardenShops.init();
		Composter.init();
		EliteWeight.init();
		Repellent.init();
	}
}
