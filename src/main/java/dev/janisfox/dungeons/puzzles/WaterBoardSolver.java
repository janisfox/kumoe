package dev.janisfox.dungeons.puzzles;

import java.util.ArrayList;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Water Board: which wool gates are open (three of five) and one of four block patterns select a solution in Odin's
 * {@code water-solutions.json}: for every lever the seconds after the first water lever click at which to flip it.
 * Levers you flipped are counted from their state changes, so the labels show what is left.
 */
final class WaterBoardSolver implements Solver {
	private static volatile JsonObject data;

	/** Room relative lever positions; the order matches {@link #KEYS}. */
	private static final int[][] LEVERS = {{20, 61, 10}, {20, 61, 15}, {20, 61, 20}, {10, 61, 20}, {10, 61, 15}, {10, 61, 10}, {15, 60, 5}};
	private static final String[] KEYS = {"coal_block", "gold_block", "quartz_block", "diamond_block", "emerald_block", "hardened_clay", "water"};
	private static final int WATER = 6;
	/** Wool gates, purple to red; a gate that is open (not air) is part of the key. */
	private static final int[][] WOOL = {{15, 56, 19}, {15, 56, 18}, {15, 56, 17}, {15, 56, 16}, {15, 56, 15}};

	private record Label(Vec3 pos, String text, boolean ready) {}

	private double[][] times;
	private final int[] clicked = new int[LEVERS.length];
	private final boolean[] powered = new boolean[LEVERS.length];
	private boolean seeded;
	private long waterAt = -1;
	private BlockPos[] leverPos;
	private AABB[] leverBox;
	private volatile List<Label> labels = List.of();
	private boolean failed;

	WaterBoardSolver() {
		RemoteData.json(RemoteData.Source.ODIN, "src/main/resources/assets/odin/puzzles/water-solutions.json", json -> data = json.getAsJsonObject());
	}

	@Override
	public String room() {
		return "Water Board";
	}

	@Override
	public boolean enabled() {
		return PuzzleSettings.WATER.get();
	}

	@Override
	public void enter(RoomInfo.Located loc, ClientLevel level) {
		leverPos = new BlockPos[LEVERS.length];
		leverBox = new AABB[LEVERS.length];
		for (int i = 0; i < LEVERS.length; i++) {
			leverPos[i] = loc.toWorld(LEVERS[i][0], LEVERS[i][1], LEVERS[i][2]);
			leverBox[i] = new AABB(leverPos[i]);
		}
		tick(loc, level);
	}

	@Override
	public void tick(RoomInfo.Located loc, ClientLevel level) {
		if (times == null) {
			if (!failed) identify(loc, level);
			if (times == null) return;
		}
		for (int i = 0; i < LEVERS.length; i++) {
			BlockState st = level.getBlockState(leverPos[i]);
			if (!st.is(Blocks.LEVER)) continue;
			boolean on = st.getValue(LeverBlock.POWERED);
			if (seeded && on != powered[i]) {
				clicked[i]++;
				if (i == WATER && waterAt < 0) waterAt = level.getGameTime();
			}
			powered[i] = on;
		}
		seeded = true;
		List<Label> out = new ArrayList<>();
		long elapsed = waterAt < 0 ? -1 : level.getGameTime() - waterAt;
		for (int i = 0; i < times.length; i++) {
			double[] t = times[i];
			if (t == null) continue;
			for (int k = clicked[i]; k < t.length; k++) {
				double left = elapsed < 0 ? t[k] : t[k] - elapsed / 20.0;
				boolean ready = elapsed < 0 ? t[k] == 0 : left <= 0;
				String text = ready ? "CLICK" : String.format("%.1fs", Math.max(left, 0));
				out.add(new Label(Vec3.atCenterOf(leverPos[i]).add(0, 0.9 + 0.5 * (k - clicked[i]), 0), text, ready));
			}
		}
		labels = out;
	}

	/** Reads the pattern and open gates, then looks the solution up. Needs the puzzle untouched (blocks still in place). */
	private void identify(RoomInfo.Located loc, ClientLevel level) {
		JsonObject d = data;
		if (d == null) return;
		StringBuilder gates = new StringBuilder();
		for (int i = 0; i < WOOL.length; i++) {
			if (!level.getBlockState(loc.toWorld(WOOL[i][0], WOOL[i][1], WOOL[i][2])).isAir()) gates.append(i);
		}
		if (gates.length() != 3) return; // not loaded yet
		int pattern;
		if (level.getBlockState(loc.toWorld(14, 77, 27)).is(Blocks.TERRACOTTA)) pattern = 0;
		else if (level.getBlockState(loc.toWorld(16, 78, 27)).is(Blocks.EMERALD_BLOCK)) pattern = 1;
		else if (level.getBlockState(loc.toWorld(14, 78, 27)).is(Blocks.DIAMOND_BLOCK)) pattern = 2;
		else if (level.getBlockState(loc.toWorld(14, 78, 27)).is(Blocks.QUARTZ_BLOCK)) pattern = 3;
		else return;
		JsonElement set = d.getAsJsonObject("true").getAsJsonObject(String.valueOf(pattern)).get(gates.toString());
		if (set == null || !set.isJsonObject()) {
			failed = true;
			return;
		}
		double[][] out = new double[LEVERS.length][];
		for (Map.Entry<String, JsonElement> e : set.getAsJsonObject().entrySet()) {
			for (int i = 0; i < KEYS.length; i++) {
				if (!KEYS[i].equals(e.getKey())) continue;
				var arr = e.getValue().getAsJsonArray();
				out[i] = new double[arr.size()];
				for (int k = 0; k < out[i].length; k++) out[i][k] = arr.get(k).getAsDouble();
			}
		}
		times = out;
	}

	@Override
	public void render(WorldRender.Ctx ctx, RoomInfo.Located loc) {
		if (times == null) return;
		Theme t = Theme.current;
		List<Label> l = labels;
		for (Label lab : l) {
			int c = lab.ready() ? t.success() : t.warning();
			ctx.label(lab.pos(), lab.text(), Puzzles.solid(c), 1f, true, true);
		}
		for (int i = 0; i < times.length; i++) {
			if (times[i] == null || clicked[i] >= times[i].length) continue;
			ctx.outlineBox(leverBox[i], Puzzles.solid(times[i][clicked[i]] == 0 || waterAt >= 0 ? t.success() : t.warning()), 2f, true);
		}
	}

	@Override
	public void reset() {
		times = null;
		failed = false;
		seeded = false;
		waterAt = -1;
		java.util.Arrays.fill(clicked, 0);
		labels = List.of();
	}
}
