package dev.janisfox.dungeons.puzzles;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.dungeons.map.RoomInfo;
import dev.janisfox.render.WorldRender;
import dev.janisfox.repo.RemoteData;
import dev.janisfox.ui.Theme;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Ice Fill: three floors, each has a few possible layouts. A layout is recognised by two marker blocks (first is air,
 * second is not) and has a path to walk over every ice block. Data: Odin's {@code ice-fill-floors.json}.
 */
final class IceFillSolver implements Solver {
	private static volatile JsonObject data;

	private List<Vec3[]> floors = List.of();

	IceFillSolver() {
		RemoteData.json(RemoteData.Source.ODIN, "src/main/resources/assets/odin/puzzles/ice-fill-floors.json", json -> data = json.getAsJsonObject());
	}

	@Override
	public String room() {
		return "Ice Fill";
	}

	@Override
	public boolean enabled() {
		return PuzzleSettings.ICE_FILL.get();
	}

	@Override
	public void enter(RoomInfo.Located loc, ClientLevel level) {
		tick(loc, level);
	}

	/** Retries until all three floors are recognised. */
	@Override
	public void tick(RoomInfo.Located loc, ClientLevel level) {
		JsonObject d = data;
		if (d == null || !floors.isEmpty()) return;
		JsonArray ids = d.getAsJsonArray("identifier"), paths = d.getAsJsonArray("easy");
		List<Vec3[]> out = new ArrayList<>();
		for (int f = 0; f < ids.size(); f++) {
			JsonArray variants = ids.get(f).getAsJsonArray();
			Vec3[] path = null;
			for (int v = 0; v < variants.size() && path == null; v++) {
				JsonArray pair = variants.get(v).getAsJsonArray();
				if (level.getBlockState(world(loc, pair.get(0))).isAir() && !level.getBlockState(world(loc, pair.get(1))).isAir()) {
					JsonArray pts = paths.get(f).getAsJsonArray().get(v).getAsJsonArray();
					path = new Vec3[pts.size()];
					for (int i = 0; i < path.length; i++) {
						BlockPos p = world(loc, pts.get(i));
						path[i] = new Vec3(p.getX() + 0.5, p.getY() + 0.1, p.getZ() + 0.5);
					}
				}
			}
			if (path == null) return; // not all floors readable yet
			out.add(path);
		}
		floors = out;
	}

	private static BlockPos world(RoomInfo.Located loc, JsonElement pos) {
		JsonObject o = pos.getAsJsonObject();
		return loc.toWorld(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt());
	}

	@Override
	public void render(WorldRender.Ctx ctx, RoomInfo.Located loc) {
		int c = Puzzles.solid(Theme.current.accent());
		for (Vec3[] path : floors) {
			for (int i = 0; i + 1 < path.length; i++) ctx.line(path[i], path[i + 1], c, 2.5f, true);
		}
	}

	@Override
	public void reset() {
		floors = List.of();
	}
}
