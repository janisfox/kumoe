package dev.janisfox.dungeons.puzzles;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.dungeons.map.RoomInfo;
import dev.janisfox.render.WorldRender;
import dev.janisfox.repo.RemoteData;
import dev.janisfox.ui.Theme;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Boulder room: the 7 x 6 grid of boulders at y 66 is read as a string of 0 (air) and 1; Odin's
 * {@code boulder-solutions.json} maps that string to the boulders to push (a block to mark and a block to click).
 */
final class BoulderSolver implements Solver {
	private static volatile Map<String, List<int[]>> solutions = Map.of();

	private List<BlockPos[]> steps = List.of();

	BoulderSolver() {
		RemoteData.json(RemoteData.Source.ODIN, "src/main/resources/assets/odin/puzzles/boulder-solutions.json", json -> {
			Map<String, List<int[]>> map = new HashMap<>();
			for (Map.Entry<String, JsonElement> e : ((JsonObject) json).entrySet()) {
				List<int[]> l = new ArrayList<>();
				for (JsonElement s : e.getValue().getAsJsonArray()) {
					var a = s.getAsJsonArray();
					l.add(new int[] {a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt()});
				}
				map.put(e.getKey(), l);
			}
			solutions = map;
		});
	}

	@Override
	public String room() {
		return "Boulder";
	}

	@Override
	public boolean enabled() {
		return PuzzleSettings.BOULDER.get();
	}

	@Override
	public void enter(RoomInfo.Located loc, ClientLevel level) {
		tick(loc, level);
	}

	/** Retries until the layout is known (the room may still be loading, or the data not downloaded). */
	@Override
	public void tick(RoomInfo.Located loc, ClientLevel level) {
		if (!steps.isEmpty() || solutions.isEmpty()) return;
		StringBuilder key = new StringBuilder();
		for (int z = 24; z >= 9; z -= 3) {
			for (int x = 24; x >= 6; x -= 3) key.append(level.getBlockState(loc.toWorld(x, 66, z)).isAir() ? '0' : '1');
		}
		List<int[]> sol = solutions.get(key.toString());
		if (sol == null) return;
		List<BlockPos[]> out = new ArrayList<>();
		for (int[] s : sol) out.add(new BlockPos[] {loc.toWorld(s[0], 65, s[1]), loc.toWorld(s[2], 65, s[3])});
		steps = out;
	}

	@Override
	public void render(WorldRender.Ctx ctx, RoomInfo.Located loc) {
		int c = Theme.current.success(), d = Theme.current.warning();
		for (int i = 0; i < steps.size(); i++) {
			BlockPos[] s = steps.get(i);
			int col = i == 0 ? c : d;
			ctx.box(new AABB(s[0]), Puzzles.fill(col), Puzzles.solid(col), 2f, false);
			ctx.outlineBox(new AABB(s[1]), Puzzles.solid(col), 1.5f, false);
			ctx.label(Vec3.atCenterOf(s[0]).add(0, 0.8, 0), String.valueOf(i + 1), Puzzles.solid(col), 1f, false, false);
		}
	}

	@Override
	public void reset() {
		steps = List.of();
	}
}
