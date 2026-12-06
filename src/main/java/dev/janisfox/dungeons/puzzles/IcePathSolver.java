package dev.janisfox.dungeons.puzzles;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import dev.janisfox.dungeons.map.RoomInfo;
import dev.janisfox.render.WorldRender;
import dev.janisfox.ui.Theme;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Ice Path: a silverfish slides over a 17 x 17 ice floor until something blocks it and has to reach the gap at one end.
 * The floor is read as a grid (solid or not) and the shortest sequence of slides is found with a breadth first search.
 * The line shows where the fish has to stop after every push.
 */
final class IcePathSolver implements Solver {
	private static final int N = 17, Y = 67;

	private final boolean[][] solid = new boolean[N][N];
	private int fishRow = -1, fishCol = -1;
	private int lastHash;
	private Vec3[] path = new Vec3[0];

	@Override
	public String room() {
		return "Ice Path";
	}

	@Override
	public boolean enabled() {
		return PuzzleSettings.ICE_PATH.get();
	}

	@Override
	public void enter(RoomInfo.Located loc, ClientLevel level) {
		tick(loc, level);
	}

	/** Cell (row, col) is the block at room x = 23 - col, z = 24 - row. */
	private static BlockPos cell(RoomInfo.Located loc, int row, int col) {
		return loc.toWorld(23 - col, Y, 24 - row);
	}

	@Override
	public void tick(RoomInfo.Located loc, ClientLevel level) {
		int hash = 1;
		for (int r = 0; r < N; r++) {
			for (int c = 0; c < N; c++) {
				boolean b = !level.getBlockState(cell(loc, r, c)).isAir();
				solid[r][c] = b;
				hash = hash * 31 + (b ? 1 : 0);
			}
		}
		BlockPos center = loc.toWorld(15, 66, 16);
		List<Silverfish> fish = level.getEntitiesOfClass(Silverfish.class, AABB.ofSize(Vec3.atCenterOf(center), 16, 16, 16));
		if (fish.isEmpty()) return;
		BlockPos rel = loc.toRelative(fish.get(0).blockPosition());
		int row = 24 - rel.getZ(), col = 23 - rel.getX();
		if (row < 0 || row >= N || col < 0 || col >= N) return;
		hash = hash * 31 + row * N + col;
		if (hash == lastHash) return;
		lastHash = hash;
		fishRow = row;
		fishCol = col;
		solve(loc);
	}

	private void solve(RoomInfo.Located loc) {
		int[] prev = new int[N * N];
		java.util.Arrays.fill(prev, -2);
		ArrayDeque<Integer> queue = new ArrayDeque<>();
		int start = fishRow * N + fishCol;
		prev[start] = -1;
		queue.add(start);
		int goal = -1;
		int[] dr = {1, -1, 0, 0}, dc = {0, 0, 1, -1};
		while (!queue.isEmpty() && goal < 0) {
			int cur = queue.poll();
			int r = cur / N, c = cur % N;
			if (r == 0 && c >= 7 && c <= 9) {
				goal = cur;
				break;
			}
			for (int d = 0; d < 4; d++) {
				int nr = r, nc = c;
				while (nr + dr[d] >= 0 && nr + dr[d] < N && nc + dc[d] >= 0 && nc + dc[d] < N && !solid[nr + dr[d]][nc + dc[d]]) {
					nr += dr[d];
					nc += dc[d];
				}
				int n = nr * N + nc;
				if (prev[n] == -2) {
					prev[n] = cur;
					queue.add(n);
				}
			}
		}
		if (goal < 0) {
			path = new Vec3[0];
			return;
		}
		List<Vec3> pts = new ArrayList<>();
		for (int cur = goal; cur >= 0; cur = prev[cur]) {
			BlockPos p = cell(loc, cur / N, cur % N);
			pts.add(new Vec3(p.getX() + 0.5, p.getY() + 0.1, p.getZ() + 0.5));
		}
		java.util.Collections.reverse(pts);
		path = pts.toArray(new Vec3[0]);
	}

	@Override
	public void render(WorldRender.Ctx ctx, RoomInfo.Located loc) {
		int c = Puzzles.solid(Theme.current.danger());
		for (int i = 0; i + 1 < path.length; i++) ctx.line(path[i], path[i + 1], c, 2.5f, true);
	}

	@Override
	public void reset() {
		path = new Vec3[0];
		lastHash = 0;
		fishRow = fishCol = -1;
	}
}
