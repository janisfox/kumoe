package dev.janisfox.dungeons;

import dev.janisfox.module.Module;

/**
 * Entry point of the Dungeons (W9) workstream:
 * <ul><li>party finder overlay ({@link PartyFinderOverlay})</li>
 * <li>score calculator, secret counter and room tracker HUDs ({@link DungeonHuds}, {@link DungeonState})</li>
 * <li>dungeon chest profit ({@link ChestProfit})</li>
 * <li>opt-in, highlight-only terminal, device and puzzle helpers ({@link TerminalSolvers}, {@link Highlights})</li>
 * <li>run events, teammates, splits ({@link RunEvents}), spirit leap overlay ({@link SpiritLeap}), item marks ({@link ItemMarks})</li></ul>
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
		DungeonRoster.init();
		RunEvents.init();
		Highlights.init();
		SpiritLeap.init();
		ItemMarks.init();
		BossHelpers.init();
		BossTimers.init();
		dev.janisfox.dungeons.map.DungeonMap.init();
		dev.janisfox.dungeons.secrets.Secrets.init();
		dev.janisfox.dungeons.puzzles.Puzzles.init();
	}
}
