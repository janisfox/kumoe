package dev.janisfox.dungeons.map;

import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * The 6 x 6 room layout read from the colors of the dungeon map item. The pixel layout (room size 16 or 18 px, 4 px
 * between rooms, origin found from the entrance room and the player's marker) and the color codes are from memory:
 * see the constants, they are the first thing to check in game.
 */
final class MapLayout {
	enum Type { NONE, UNEXPLORED, ENTRANCE, NORMAL, PUZZLE, TRAP, FAIRY, MINIBOSS, BLOOD }

	enum Mark { NONE, CLEARED, SECRETS, FAILED }

	// Raw map color bytes (base color * 4 + shade) the game uses for rooms and check marks.
	private static final int C_ENTRANCE = 30, C_NORMAL = 63, C_PUZZLE = 66, C_MINIBOSS = 74, C_FAIRY = 82, C_TRAP = 62,
		C_BLOOD = 18, C_UNEXPLORED = 85, C_UNKNOWN = 119;
	private static final int C_CHECK_WHITE = 34, C_CHECK_GREEN = 30, C_CROSS = 18;
	private static final int C_DOOR_WITHER = 119, C_DOOR_BLOOD = 18;

	static final int DOOR_NONE = 0, DOOR_NORMAL = 1, DOOR_WITHER = 2, DOOR_BLOOD = 3;

	final Type[] type = new Type[36];
	final Mark[] mark = new Mark[36];
	/** Cell is part of the same room as the cell to its right / below it. */
	final boolean[] mergedRight = new boolean[36], mergedDown = new boolean[36];
	/** Door kind between the cell and the one to its right / below (only when not merged). */
	final int[] doorRight = new int[36], doorDown = new int[36];
	int size = 16;
	int pitch = 20;
	boolean valid;

	private MapLayout() {
		for (int i = 0; i < 36; i++) {
			type[i] = Type.NONE;
			mark[i] = Mark.NONE;
		}
	}

	/** Reads the layout; {@code px / pz} is the local player's world position (used to find the grid origin). Never null. */
	static MapLayout read(MapItemSavedData data, double px, double pz) {
		MapLayout l = new MapLayout();
		byte[] c = data.colors;

		// Entrance room: the biggest solid green block.
		int bx = -1, by = -1, best = 0;
		for (int y = 0; y < 128; y++) {
			for (int x = 0; x < 128; x++) {
				if (at(c, x, y) != C_ENTRANCE || (x > 0 && at(c, x - 1, y) == C_ENTRANCE) || (y > 0 && at(c, x, y - 1) == C_ENTRANCE)) continue;
				int w = 0, h = 0;
				while (x + w < 128 && at(c, x + w, y) == C_ENTRANCE) w++;
				while (y + h < 128 && at(c, x, y + h) == C_ENTRANCE) h++;
				int m = Math.min(w, h);
				if (m > best) {
					best = m;
					bx = x;
					by = y;
				}
			}
		}
		if (best < 10) return l;
		l.size = best >= 17 ? 18 : 16;
		l.pitch = l.size + 4;

		// Which grid column / row the entrance is in: compare against the map markers of the players.
		double k = l.pitch / (double) DungeonGrid.PITCH;
		int baseOx = bx % l.pitch, baseOy = by % l.pitch;
		int bestN = bx / l.pitch, bestM = by / l.pitch;
		double bestErr = Double.MAX_VALUE;
		for (MapDecoration d : data.getDecorations()) {
			double estX = d.x() / 2.0 + 64 - (px - DungeonGrid.ORIGIN) * k;
			double estY = d.y() / 2.0 + 64 - (pz - DungeonGrid.ORIGIN) * k;
			int n = (int) Math.round((bx - estX - baseOx) / l.pitch);
			int m = (int) Math.round((by - estY - baseOy) / l.pitch);
			double err = Math.abs(bx - n * l.pitch - estX) + Math.abs(by - m * l.pitch - estY);
			if (err < bestErr && n >= 0 && n < 6 && m >= 0 && m < 6) {
				bestErr = err;
				bestN = n;
				bestM = m;
			}
		}
		int ox = bx - bestN * l.pitch, oy = by - bestM * l.pitch;

		for (int cz = 0; cz < 6; cz++) {
			for (int cx = 0; cx < 6; cx++) {
				int x0 = ox + cx * l.pitch, y0 = oy + cz * l.pitch;
				if (x0 < 0 || y0 < 0 || x0 + l.size > 128 || y0 + l.size > 128) continue;
				int i = cz * 6 + cx;
				int base = at(c, x0 + 2, y0 + 2);
				l.type[i] = typeOf(base);
				if (l.type[i] == Type.NONE || l.type[i] == Type.UNEXPLORED) continue;
				l.mark[i] = markOf(c, x0 + l.size / 2, y0 + l.size / 2, base, l.type[i]);
			}
		}
		for (int cz = 0; cz < 6; cz++) {
			for (int cx = 0; cx < 6; cx++) {
				int i = cz * 6 + cx;
				if (l.type[i] == Type.NONE) continue;
				int x0 = ox + cx * l.pitch, y0 = oy + cz * l.pitch;
				int base = at(c, x0 + 2, y0 + 2), mid = l.size / 2;
				if (cx < 5 && l.type[i + 1] != Type.NONE) {
					int gx = x0 + l.size + 2;
					if (at(c, gx, y0 + 2) == base && at(c, gx, y0 + l.size - 3) == base) l.mergedRight[i] = true;
					else l.doorRight[i] = doorOf(at(c, gx, y0 + mid));
				}
				if (cz < 5 && l.type[i + 6] != Type.NONE) {
					int gy = y0 + l.size + 2;
					if (at(c, x0 + 2, gy) == base && at(c, x0 + l.size - 3, gy) == base) l.mergedDown[i] = true;
					else l.doorDown[i] = doorOf(at(c, x0 + mid, gy));
				}
			}
		}
		l.valid = true;
		return l;
	}

	/** Cells of the room containing {@code cell}; falls back to just that cell. */
	int[] roomCells(int cell) {
		int[] out = new int[36];
		int n = 0;
		boolean[] seen = new boolean[36];
		int[] stack = new int[36];
		int sp = 0;
		stack[sp++] = cell;
		seen[cell] = true;
		while (sp > 0) {
			int i = stack[--sp];
			out[n++] = i;
			int cx = i % 6;
			int[] next = {
				cx < 5 && mergedRight[i] ? i + 1 : -1,
				cx > 0 && mergedRight[i - 1] ? i - 1 : -1,
				i < 30 && mergedDown[i] ? i + 6 : -1,
				i >= 6 && mergedDown[i - 6] ? i - 6 : -1};
			for (int j : next) {
				if (j >= 0 && !seen[j]) {
					seen[j] = true;
					stack[sp++] = j;
				}
			}
		}
		return java.util.Arrays.copyOf(out, n);
	}

	private static int at(byte[] c, int x, int y) {
		return x < 0 || y < 0 || x >= 128 || y >= 128 ? 0 : c[x + y * 128] & 0xFF;
	}

	private static Type typeOf(int color) {
		return switch (color) {
			case 0 -> Type.NONE;
			case C_ENTRANCE -> Type.ENTRANCE;
			case C_NORMAL -> Type.NORMAL;
			case C_PUZZLE -> Type.PUZZLE;
			case C_MINIBOSS -> Type.MINIBOSS;
			case C_FAIRY -> Type.FAIRY;
			case C_TRAP -> Type.TRAP;
			case C_BLOOD -> Type.BLOOD;
			case C_UNEXPLORED, C_UNKNOWN -> Type.UNEXPLORED;
			default -> Type.NORMAL;
		};
	}

	private static Mark markOf(byte[] c, int cx, int cy, int base, Type type) {
		Mark m = Mark.NONE;
		for (int dy = -2; dy <= 2; dy++) {
			for (int dx = -2; dx <= 2; dx++) {
				int v = at(c, cx + dx, cy + dy);
				if (v == base || v == 0) continue;
				if (v == C_CHECK_WHITE) return Mark.CLEARED;
				if (v == C_CHECK_GREEN && type != Type.ENTRANCE) m = Mark.SECRETS;
				else if (v == C_CROSS && type != Type.BLOOD && m == Mark.NONE) m = Mark.FAILED;
			}
		}
		return m;
	}

	private static int doorOf(int color) {
		return switch (color) {
			case 0 -> DOOR_NONE;
			case C_DOOR_WITHER -> DOOR_WITHER;
			case C_DOOR_BLOOD -> DOOR_BLOOD;
			default -> DOOR_NORMAL;
		};
	}
}
