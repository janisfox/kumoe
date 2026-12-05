package dev.janisfox.farming;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Geometry of the Garden plot grid: 5x5 plots of 96x96 blocks centered on x=0, z=0 (borders at -240, -144, -48, 48,
 * 144, 240). The middle cell is the barn.
 *
 * <p><b>Numbering table (TO VERIFY in game)</b>, north (negative z) at the top, west (negative x) on the left, as
 * remembered from the Garden plot menu:
 * <pre>
 *  21 13  9 14 22
 *  15  5  1  6 16
 *  10  2  B  3 11
 *  17  7  4  8 18
 *  23 19 12 20 24
 * </pre>
 * If the real layout is mirrored or rotated, only {@link #LAYOUT} has to change.
 */
public final class GardenPlots {
	public static final int PLOT_SIZE = 96;
	private static final int ORIGIN = -240;
	/** Vertical extent of the highlight box: roughly from just below to well above the Garden's floor. */
	public static final double MIN_Y = 60, MAX_Y = 110;

	/** {@code LAYOUT[row][col]}: row 0 is the northern row (lowest z), col 0 the western column. 0 is the barn. */
	private static final int[][] LAYOUT = {
		{21, 13, 9, 14, 22},
		{15, 5, 1, 6, 16},
		{10, 2, 0, 3, 11},
		{17, 7, 4, 8, 18},
		{23, 19, 12, 20, 24},
	};

	private GardenPlots() {}

	/** Plot number at world coordinates, 0 for the barn, -1 outside the grid. */
	public static int plotAt(double x, double z) {
		int col = (int) Math.floor((x - ORIGIN) / PLOT_SIZE);
		int row = (int) Math.floor((z - ORIGIN) / PLOT_SIZE);
		if (col < 0 || col > 4 || row < 0 || row > 4) return -1;
		return LAYOUT[row][col];
	}

	/** Box of a plot (1 to 24), or null for an unknown number. */
	public static AABB bounds(int plot) {
		for (int row = 0; row < 5; row++) {
			for (int col = 0; col < 5; col++) {
				if (LAYOUT[row][col] == plot && plot > 0) {
					double x = ORIGIN + col * PLOT_SIZE, z = ORIGIN + row * PLOT_SIZE;
					return new AABB(x, MIN_Y, z, x + PLOT_SIZE, MAX_Y, z + PLOT_SIZE);
				}
			}
		}
		return null;
	}

	public static Vec3 center(AABB bounds, double y) {
		return new Vec3((bounds.minX + bounds.maxX) / 2, y, (bounds.minZ + bounds.maxZ) / 2);
	}
}
