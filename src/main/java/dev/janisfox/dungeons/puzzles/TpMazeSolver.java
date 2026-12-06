package dev.janisfox.dungeons.puzzles;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.janisfox.dungeons.map.RoomInfo;
import dev.janisfox.render.WorldRender;
import dev.janisfox.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Teleport Maze: the pads are end portal frames found in the world; stepping on a pad throws you to another pad and
 * you then face the way of the next one. The pads of the current group are classified by the direction you face after
 * a teleport (a pad in your line of sight is the likely one) and the pads you already stood on are greyed.
 */
final class TpMazeSolver implements Solver {
	private List<BlockPos> pads = List.of();
	private List<AABB> padBoxes = List.of();
	private final Set<BlockPos> visited = new HashSet<>();
	private final List<BlockPos> likely = new ArrayList<>();
	private Vec3 last;

	@Override
	public String room() {
		return "Teleport Maze";
	}

	@Override
	public boolean enabled() {
		return PuzzleSettings.TP_MAZE.get();
	}

	@Override
	public void enter(RoomInfo.Located loc, ClientLevel level) {
		last = null;
		scanPads(loc, level);
	}

	/** A jump of the player of more than a few blocks is a teleport; look at where they now face. */
	@Override
	public void tick(RoomInfo.Located loc, ClientLevel level) {
		Minecraft mc = Minecraft.getInstance();
		if (pads.isEmpty()) scanPads(loc, level);
		if (mc.player == null || pads.isEmpty()) return;
		Vec3 now = mc.player.position();
		boolean jumped = last != null && now.distanceToSqr(last) > 16;
		last = now;
		if (!jumped) return;
		AABB near = new AABB(now.x - 1.5, 68, now.z - 1.5, now.x + 1.5, 71, now.z + 1.5);
		int cur = -1;
		for (int i = 0; i < pads.size(); i++) {
			if (near.intersects(new AABB(pads.get(i)))) {
				visited.add(pads.get(i));
				cur = i;
			}
		}
		likely.clear();
		if (cur < 0) return;
		double yaw = Math.toRadians(mc.player.getYRot());
		double dx = -Math.sin(yaw), dz = Math.cos(yaw);
		BlockPos best = null;
		double bestDiff = Double.MAX_VALUE;
		for (int i = 0; i < pads.size(); i++) {
			BlockPos p = pads.get(i);
			if (i == cur || visited.contains(p)) continue;
			double tx = p.getX() + 0.5 - now.x, tz = p.getZ() + 0.5 - now.z;
			double dist = Math.sqrt(tx * tx + tz * tz);
			double diff = Math.abs(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-tx, tz)) - mc.player.getYRot()));
			// inside the line of sight when the pad (a block wide) crosses the view direction
			double across = Math.abs(tx * dz - tz * dx);
			if (across <= 1.25 && tx * dx + tz * dz > 0 && dist <= 32) likely.add(p);
			if (diff < bestDiff) {
				bestDiff = diff;
				best = p;
			}
		}
		if (likely.isEmpty() && best != null) likely.add(best);
	}

	/** The pads are the end portal frames of the room's floor level, found in the world. */
	private void scanPads(RoomInfo.Located loc, ClientLevel level) {
		List<BlockPos> l = new ArrayList<>();
		for (int x = 0; x <= 30; x++) {
			for (int z = 0; z <= 30; z++) {
				BlockPos p = loc.toWorld(x, 69, z);
				if (level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.END_PORTAL_FRAME)) l.add(p);
			}
		}
		List<AABB> boxes = new ArrayList<>(l.size());
		for (BlockPos p : l) boxes.add(new AABB(p));
		padBoxes = boxes;
		pads = l;
	}

	@Override
	public void render(WorldRender.Ctx ctx, RoomInfo.Located loc) {
		Theme t = Theme.current;
		for (int i = 0; i < pads.size(); i++) {
			BlockPos p = pads.get(i);
			int c = likely.contains(p) ? t.success() : visited.contains(p) ? t.textDisabled() : t.warning();
			boolean hot = likely.contains(p);
			ctx.box(padBoxes.get(i),
				hot ? Puzzles.fill(c) : 0x30000000 | (c & 0xFFFFFF), Puzzles.solid(c), hot ? 2.5f : 1f, hot);
		}
	}

	@Override
	public void reset() {
		pads = List.of();
		padBoxes = List.of();
		visited.clear();
		likely.clear();
		last = null;
	}
}
