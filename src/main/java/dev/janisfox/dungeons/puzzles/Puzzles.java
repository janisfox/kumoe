package dev.janisfox.dungeons.puzzles;

import java.util.List;

import dev.janisfox.dungeons.map.RoomInfo;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

/** Runs the solvers of the room the player is in. Higher or Lower (blaze) lives in the dungeon highlights. */
public final class Puzzles {
	private static final List<Solver> SOLVERS = List.of(new QuizSolver(), new WeirdosSolver(), new BeamsSolver(),
		new BoulderSolver(), new IceFillSolver(), new TpMazeSolver(), new WaterBoardSolver(), new IcePathSolver(),
		new TicTacToeSolver());

	private static RoomInfo.Located active;
	private static Solver activeSolver;

	private Puzzles() {}

	public static void init() {
		PuzzleSettings.init();
		ClientTickEvents.END_CLIENT_TICK.register(Puzzles::tick);
		WorldRender.onRender(Puzzles::render);
	}

	/** Translucent fill version of a theme color. */
	static int fill(int argb) {
		return (argb & 0xFFFFFF) | 0x55000000;
	}

	static int solid(int argb) {
		return argb | 0xFF000000;
	}

	private static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || SkyBlock.island() != Island.CATACOMBS || !PuzzleSettings.PUZZLES.isEnabled()) {
			if (activeSolver != null) leave();
			return;
		}
		if (mc.player.tickCount % 5 != 0) return;
		RoomInfo.Located loc = RoomInfo.current();
		if (loc == null || !loc.equals(active)) {
			if (activeSolver != null) leave();
			active = loc;
			if (loc == null) return;
			for (Solver s : SOLVERS) {
				if (s.room().equals(loc.name()) && s.enabled()) {
					activeSolver = s;
					s.enter(loc, mc.level);
					break;
				}
			}
		}
		if (activeSolver != null) activeSolver.tick(loc, mc.level);
	}

	private static void leave() {
		activeSolver.reset();
		activeSolver = null;
		active = null;
	}

	private static void render(WorldRender.Ctx ctx) {
		Solver s = activeSolver;
		RoomInfo.Located loc = active;
		if (s != null && loc != null && s.enabled() && PuzzleSettings.PUZZLES.isEnabled()) s.render(ctx, loc);
	}
}
