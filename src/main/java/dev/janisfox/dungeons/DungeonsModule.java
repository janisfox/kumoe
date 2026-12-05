package dev.janisfox.dungeons;

import dev.janisfox.module.Module;

/**
 * Entry point of the Dungeons (W9) workstream:
 * <ul><li>party finder overlay ({@link PartyFinderOverlay})</li>
 * <li>score calculator, secret counter and room tracker HUDs ({@link DungeonHuds}, {@link DungeonState})</li>
 * <li>dungeon chest profit ({@link ChestProfit})</li>
 * <li>opt-in, highlight-only terminal helper ({@link TerminalSolvers})</li></ul>
 * Everything is information display only; nothing clicks or sends packets for the player.
 */
public final class DungeonsModule implements Module {
	@Override
	public void init() {
		DungeonSettings.init();
		PartyFinderOverlay.init();
		DungeonHuds.init();
		ChestProfit.init();
		TerminalSolvers.init();
	}
}
