package dev.janisfox.dungeons.puzzles;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import dev.janisfox.dungeons.map.RoomInfo;
import dev.janisfox.render.WorldRender;
import dev.janisfox.repo.RemoteData;
import dev.janisfox.ui.Theme;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Creeper Beams: pairs of sea lanterns (room relative, from Odin's {@code creeper-beams-solutions.json}) to link. */
final class BeamsSolver implements Solver {
	private record Pair(int[] a, int[] b) {}

	private static volatile List<Pair> pairs = List.of();

	private record Link(BlockPos a, BlockPos b, int color) {}

	private List<Link> links = List.of();

	BeamsSolver() {
		RemoteData.json(RemoteData.Source.ODIN, "src/main/resources/assets/odin/puzzles/creeper-beams-solutions.json", json -> {
			List<Pair> l = new ArrayList<>();
			for (JsonElement e : json.getAsJsonArray()) {
				JsonArray a = e.getAsJsonArray();
				if (a.size() < 6) continue;
				l.add(new Pair(new int[] {a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()},
					new int[] {a.get(3).getAsInt(), a.get(4).getAsInt(), a.get(5).getAsInt()}));
			}
			pairs = l;
		});
	}

	@Override
	public String room() {
		return "Creeper Beams";
	}

	@Override
	public boolean enabled() {
		return PuzzleSettings.BEAMS.get();
	}

	@Override
	public void enter(RoomInfo.Located loc, ClientLevel level) {
		scan(loc, level);
	}

	@Override
	public void tick(RoomInfo.Located loc, ClientLevel level) {
		scan(loc, level);
	}

	private void scan(RoomInfo.Located loc, ClientLevel level) {
		Theme t = Theme.current;
		int[] colors = {t.accent(), t.success(), t.danger(), t.warning(), t.text(), t.frost()};
		List<Link> out = new ArrayList<>();
		int i = 0;
		for (Pair p : pairs) {
			BlockPos a = loc.toWorld(p.a[0], p.a[1], p.a[2]), b = loc.toWorld(p.b[0], p.b[1], p.b[2]);
			if (level.getBlockState(a).is(Blocks.SEA_LANTERN) && level.getBlockState(b).is(Blocks.SEA_LANTERN)) {
				out.add(new Link(a, b, colors[i % colors.length]));
			}
			i++;
		}
		links = out;
	}

	@Override
	public void render(WorldRender.Ctx ctx, RoomInfo.Located loc) {
		for (Link l : links) {
			ctx.box(new AABB(l.a), Puzzles.fill(l.color), Puzzles.solid(l.color), 2f, false);
			ctx.box(new AABB(l.b), Puzzles.fill(l.color), Puzzles.solid(l.color), 2f, false);
			ctx.line(Vec3.atCenterOf(l.a), Vec3.atCenterOf(l.b), Puzzles.solid(l.color), 2f, true);
		}
	}

	@Override
	public void reset() {
		links = List.of();
	}
}
