package dev.janisfox.dungeons.map;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Runtime room identification without any shipped room table. The "core" of a room cell is a hash of the blocks in
 * the column through its middle, which every rotation of the same room shares. A room made of several cells is
 * identified by the sorted core hashes of all of them. To know how a known room is turned, a four value signature of
 * columns around the room's anchor cell is compared cyclically against the signature stored when the room was recorded.
 */
public final class Rooms {
	/**
	 * A room the player is in.
	 *
	 * @param id           stable id (rotation independent)
	 * @param cells        cell indices ({@code cz * 6 + cx}) of the room
	 * @param anchor       cell used as origin of room relative coordinates
	 * @param signature    four column hashes around the anchor, clockwise starting north-ish
	 * @param type         map room type name (Normal, Puzzle, Trap, ...), "Unknown" without a map
	 */
	public record Room(String id, int[] cells, int anchor, int[] signature, String type) {
		public int anchorX() {
			return DungeonGrid.centerOf(anchor % 6);
		}

		public int anchorZ() {
			return DungeonGrid.centerOf(anchor / 6);
		}

		/**
		 * Number of clockwise quarter turns this room is rotated by compared to {@code stored} signature, or -1 when
		 * it does not match any rotation.
		 */
		public int rotationFrom(int[] stored) {
			if (stored == null || stored.length != 4) return -1;
			for (int k = 0; k < 4; k++) {
				boolean ok = true;
				for (int i = 0; i < 4 && ok; i++) ok = signature[(i + k) & 3] == stored[i];
				if (ok) return k;
			}
			return -1;
		}
	}

	private static final int TOP = 140, BOTTOM = 12;
	/** Column offsets from the anchor center sampled for the signature, turned by one quarter per entry. */
	private static final int SIG_X = 6, SIG_Z = -12;

	private static final Map<Block, Integer> KEYS = new IdentityHashMap<>();
	private static final int[] CORES = new int[36];
	/** Core hashes in the scheme of the community room list (see {@link #odinCore}), 0 = not scanned yet. */
	private static final int[] ODIN = new int[36];
	private static final Map<Block, String> BLOCK_STR = new IdentityHashMap<>();

	private static Room current;

	private Rooms() {}

	/** The room the player stands in, or null when unknown (not loaded yet, outside the grid, not in a dungeon). */
	public static Room current() {
		return current;
	}

	static void reset() {
		current = null;
		Arrays.fill(CORES, 0);
		Arrays.fill(ODIN, 0);
	}

	/** Recomputes the current room. {@code layout} may be null (then only the player's own cell is used). */
	static void update(ClientLevel level, double px, double pz, MapLayout layout) {
		int cx = DungeonGrid.cellOf(px), cz = DungeonGrid.cellOf(pz);
		if (cx < 0 || cz < 0) {
			current = null;
			return;
		}
		int cell = cz * 6 + cx;
		int[] cells = layout != null && layout.valid ? layout.roomCells(cell) : new int[] {cell};
		int[] hashes = new int[cells.length];
		for (int i = 0; i < cells.length; i++) {
			int c = cells[i];
			if (CORES[c] == 0) CORES[c] = scanColumn(level, DungeonGrid.centerOf(c % 6), DungeonGrid.centerOf(c / 6));
			if (CORES[c] == 0) {
				current = null;
				return;
			}
			hashes[i] = CORES[c];
		}
		int[] sorted = hashes.clone();
		Arrays.sort(sorted);
		StringBuilder sb = new StringBuilder();
		for (int h : sorted) sb.append(Integer.toHexString(h)).append('.');
		sb.setLength(sb.length() - 1);
		String id = sb.toString();

		int anchor = cells[0], min = hashes[0];
		for (int i = 1; i < cells.length; i++) {
			if (hashes[i] < min || (hashes[i] == min && cells[i] < anchor)) {
				min = hashes[i];
				anchor = cells[i];
			}
		}
		Room old = current;
		if (old != null && old.id().equals(id) && old.anchor() == anchor && Arrays.equals(old.cells(), cells)) return;

		int ax = DungeonGrid.centerOf(anchor % 6), az = DungeonGrid.centerOf(anchor / 6);
		int[] sig = new int[4];
		for (int i = 0; i < 4; i++) {
			int sx = DungeonGrid.rotX(SIG_X, SIG_Z, i), sz = DungeonGrid.rotZ(SIG_X, SIG_Z, i);
			sig[i] = scanColumn(level, ax + sx, az + sz);
			if (sig[i] == 0) {
				current = null;
				return;
			}
		}
		String type = layout != null && layout.valid ? layout.type[cell].name() : "UNKNOWN";
		type = type.charAt(0) + type.substring(1).toLowerCase(java.util.Locale.ROOT);
		current = new Room(id, cells, anchor, sig, type);
	}

	/** Hash of the non-trivial blocks in a column, 0 when the chunk is not loaded or the column is empty. */
	private static int scanColumn(ClientLevel level, int x, int z) {
		if (!level.hasChunkAt(x, z)) return 0;
		int h = 7;
		boolean any = false;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = TOP; y >= BOTTOM; y--) {
			BlockState state = level.getBlockState(pos.set(x, y, z));
			if (state.isAir()) continue;
			int key = keyOf(state.getBlock());
			if (key == 0) continue;
			h = h * 31 + (key ^ (y * 1000003));
			any = true;
		}
		return any ? (h == 0 ? 1 : h) : 0;
	}

	/** Stable hash of a block id; 0 for blocks that change during a run (chests, skulls, barriers, ...). */
	private static int keyOf(Block block) {
		Integer cached = KEYS.get(block);
		if (cached != null) return cached;
		String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
		boolean skip = path.contains("chest") || path.contains("skull") || path.contains("head") || path.equals("barrier")
			|| path.equals("light") || path.equals("structure_void") || path.contains("sign") || path.contains("button")
			|| path.contains("lever") || path.contains("torch");
		int key = skip ? 0 : Math.max(1, path.hashCode());
		KEYS.put(block, key);
		return key;
	}

	/** Community-list core hash of a cell, 0 when not scanned yet. */
	static int odinCore(int cell) {
		return ODIN[cell];
	}

	/** Scans the cells that have no community-list core yet (chunk loaded); cheap once everything is known. */
	static void scanOdin(ClientLevel level) {
		for (int c = 0; c < 36; c++) {
			if (ODIN[c] != 0) continue;
			int x = DungeonGrid.centerOf(c % 6), z = DungeonGrid.centerOf(c / 6);
			if (level.hasChunkAt(x, z)) ODIN[c] = odinCore(level, x, z);
		}
	}

	/**
	 * Hash of the text built from the column through a cell middle, top down: one '0' per block of air (or gold block)
	 * above the highest solid block, then the block names from there down, planks and chests left out, until air
	 * follows two bedrock blocks below y 69 (then '0' for every remaining level down to y 12). The room list's cores
	 * were made this way, so this must stay exactly like that. 0 when the column is empty.
	 */
	private static int odinCore(ClientLevel level, int x, int z) {
		int h = 0, bedrock = 0;
		boolean found = false;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = 140; y >= 12; y--) {
			BlockState state = level.getBlockState(pos.set(x, y, z));
			Block block = state.getBlock();
			if (!found) {
				if (!state.isAir() && block != Blocks.GOLD_BLOCK) found = true;
				else {
					h = h * 31 + '0';
					continue;
				}
			}
			if (state.isAir() && bedrock >= 2 && y < 69) {
				for (int i = y - 11; i > 0; i--) h = h * 31 + '0';
				break;
			}
			if (block == Blocks.BEDROCK) bedrock++;
			else {
				bedrock = 0;
				if (block == Blocks.OAK_PLANKS || block == Blocks.TRAPPED_CHEST || block == Blocks.CHEST) continue;
			}
			String str = BLOCK_STR.computeIfAbsent(block, Block::toString);
			for (int i = 0; i < str.length(); i++) h = h * 31 + str.charAt(i);
		}
		return found ? (h == 0 ? 1 : h) : 0;
	}

	/** True when {@code level} has a loaded block column at the cell middle. */
	static boolean loaded(ClientLevel level, int cell) {
		return level.hasChunkAt(DungeonGrid.centerOf(cell % 6), DungeonGrid.centerOf(cell / 6));
	}
}
