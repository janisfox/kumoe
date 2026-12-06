package dev.janisfox.dungeons.puzzles;

import java.util.List;

import dev.janisfox.dungeons.map.RoomInfo;
import dev.janisfox.render.WorldRender;
import dev.janisfox.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;

/**
 * Tic Tac Toe: the board is nine item frames holding maps (an X or an O, told apart by the middle pixel of the map).
 * Marks the best move for the player (the side with fewer marks) with a minimax search, shown when it is the player's turn.
 */
final class TicTacToeSolver implements Solver {
	// Middle pixel (64, 64) of the map image: the color index of an X and of an O (from memory, verify in game).
	private static final int MID = 64 * 128 + 64, X_COLOR = 114, O_COLOR = 33;
	private static final int[][] LINES = {{0, 1, 2}, {3, 4, 5}, {6, 7, 8}, {0, 3, 6}, {1, 4, 7}, {2, 5, 8}, {0, 4, 8}, {2, 4, 6}};

	private final int[] board = new int[9]; // 0 empty, 1 X, 2 O
	private AABB best;

	@Override
	public String room() {
		return "Tic Tac Toe";
	}

	@Override
	public boolean enabled() {
		return PuzzleSettings.TIC_TAC_TOE.get();
	}

	@Override
	public void enter(RoomInfo.Located loc, ClientLevel level) {
		tick(loc, level);
	}

	@Override
	public void tick(RoomInfo.Located loc, ClientLevel level) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		AABB search = mc.player.getBoundingBox().inflate(21);
		List<ItemFrame> frames = level.getEntitiesOfClass(ItemFrame.class, search, ItemFrame::hasFramedMap);
		java.util.Arrays.fill(board, 0);
		int xs = 0, os = 0;
		for (ItemFrame f : frames) {
			MapItemSavedData map = level.getMapData(f.getFramedMapId(f.getItem()));
			if (map == null) continue;
			BlockPos rel = loc.toRelative(f.blockPosition());
			int row = 72 - rel.getY(), col = 17 - rel.getZ();
			if (row < 0 || row > 2 || col < 0 || col > 2) continue;
			int color = map.colors[MID] & 0xFF;
			if (color == X_COLOR) {
				board[row * 3 + col] = 1;
				xs++;
			} else if (color == O_COLOR) {
				board[row * 3 + col] = 2;
				os++;
			}
		}
		best = null;
		int placed = xs + os;
		if (placed == 0 || placed >= 9 || xs == os) return; // empty, finished, or not the player's turn
		int me = xs < os ? 1 : 2;
		int bestCell = -1, bestScore = Integer.MIN_VALUE;
		for (int i = 0; i < 9; i++) {
			if (board[i] != 0) continue;
			board[i] = me;
			int s = -negamax(3 - me, me, 1);
			board[i] = 0;
			if (s > bestScore) {
				bestScore = s;
				bestCell = i;
			}
		}
		if (bestCell < 0) return;
		BlockPos p = loc.toWorld(8, 72 - bestCell / 3, 17 - bestCell % 3);
		best = new AABB(p);
	}

	/** Score for {@code turn} to move: positive when {@code me} wins, from the view of the side to move. */
	private int negamax(int turn, int me, int depth) {
		int w = winner();
		if (w != 0) return w == turn ? 10 - depth : depth - 10;
		boolean any = false;
		int bestScore = Integer.MIN_VALUE;
		for (int i = 0; i < 9; i++) {
			if (board[i] != 0) continue;
			any = true;
			board[i] = turn;
			bestScore = Math.max(bestScore, -negamax(3 - turn, me, depth + 1));
			board[i] = 0;
		}
		return any ? bestScore : 0;
	}

	private int winner() {
		for (int[] l : LINES) {
			int a = board[l[0]];
			if (a != 0 && a == board[l[1]] && a == board[l[2]]) return a;
		}
		return 0;
	}

	@Override
	public void render(WorldRender.Ctx ctx, RoomInfo.Located loc) {
		AABB b = best;
		if (b == null) return;
		int c = Theme.current.success();
		ctx.box(b, Puzzles.fill(c), Puzzles.solid(c), 2.5f, true);
	}

	@Override
	public void reset() {
		best = null;
	}
}
