package dev.janisfox.dungeons.map;

/**
 * Geometry of the dungeon in world coordinates: a 6 x 6 grid of room cells, 31 blocks wide with a one block gap, the
 * first cell starting at (-200, -200). Cell index is {@code cz * 6 + cx}.
 */
public final class DungeonGrid {
	public static final int CELLS = 6;
	public static final int ORIGIN = -200;
	public static final int PITCH = 32;

	private DungeonGrid() {}

	/** Cell column / row of a world coordinate, or -1 when outside the grid. */
	public static int cellOf(double world) {
		int c = (int) Math.floor((world - ORIGIN) / PITCH);
		return c < 0 || c >= CELLS ? -1 : c;
	}

	/** World coordinate of the middle of a cell. */
	public static int centerOf(int cell) {
		return ORIGIN + 15 + PITCH * cell;
	}

	/** Rotates an offset clockwise (seen from above, +x east, +z south) by {@code quarters} quarter turns. */
	public static int rotX(int dx, int dz, int quarters) {
		return switch (quarters & 3) {
			case 1 -> -dz;
			case 2 -> -dx;
			case 3 -> dz;
			default -> dx;
		};
	}

	public static int rotZ(int dx, int dz, int quarters) {
		return switch (quarters & 3) {
			case 1 -> dx;
			case 2 -> -dz;
			case 3 -> -dx;
			default -> dz;
		};
	}
}
