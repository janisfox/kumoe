package dev.janisfox.waypoint;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A saved location. Plain fields so Gson can persist it; the {@code transient} ones are render caches. */
public final class Waypoint {
	public String name = "";
	public int x, y, z;
	/** ARGB, alpha is ignored for drawing. */
	public int color = 0xFFA78BFA;
	public boolean visible = true;
	/** Epoch millis after which the waypoint is removed, 0 for permanent. */
	public long expiresAt;
	/** Crystal Hollows lobby waypoint: dropped when entering a new lobby unless {@link #pinned}. */
	public boolean lobby;
	public boolean pinned;
	/** Name of the user group this waypoint belongs to, empty for none. Groups are toggled as a whole, see {@link Waypoints#setGroupVisible}. */
	public String group = "";

	transient String label;
	transient int labelDist = -1;
	transient AABB box;
	transient Vec3 center;
	transient Vec3 labelPos;

	public Waypoint() {}

	public Waypoint(String name, int x, int y, int z, int color) {
		this.name = name;
		this.x = x;
		this.y = y;
		this.z = z;
		this.color = color | 0xFF000000;
	}

	public BlockPos pos() {
		return new BlockPos(x, y, z);
	}

	public boolean expired(long now) {
		return expiresAt != 0 && now >= expiresAt;
	}

	public boolean at(int x, int y, int z) {
		return this.x == x && this.y == y && this.z == z;
	}

	// Render caches, rebuilt lazily; they depend only on the position so they never go stale unless it is edited.
	AABB box() {
		if (box == null) box = new AABB(x, y, z, x + 1, y + 1, z + 1);
		return box;
	}

	Vec3 center() {
		if (center == null) center = new Vec3(x + 0.5, y + 0.5, z + 0.5);
		return center;
	}

	Vec3 labelPos() {
		if (labelPos == null) labelPos = new Vec3(x + 0.5, y + 1.6, z + 0.5);
		return labelPos;
	}

	/** Cached "name [12m]" text; rebuilt only when the rounded distance changes. */
	String label(int distance) {
		if (label == null || labelDist != distance) {
			labelDist = distance;
			label = name + " §7[" + distance + "m]";
		}
		return label;
	}

	/** Call after changing x/y/z or the name. */
	public void invalidate() {
		box = null;
		center = null;
		labelPos = null;
		label = null;
	}
}
