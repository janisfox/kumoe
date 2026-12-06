package dev.janisfox.diana;

import dev.janisfox.skyblock.Island;
import dev.janisfox.waypoint.Waypoint;
import dev.janisfox.waypoint.WaypointGroup;
import net.minecraft.core.BlockPos;

/** The waypoint group shared by the spade and arrow guesses, one waypoint per guess. */
final class Guesses {
	static final WaypointGroup GROUP = WaypointGroup.of("diana.guesses", "Diana guesses").islands(Island.HUB);
	/** A guess is dropped after this long (burrows despawn; the guess may have been wrong). */
	private static final long LIFETIME_MS = 90_000;

	private Guesses() {}

	/** Adds a guess at {@code pos} unless one is already within a block of it. Returns the waypoint. */
	static Waypoint add(BlockPos pos, String label) {
		for (Waypoint w : GROUP.list()) {
			if (Math.abs(w.x - pos.getX()) <= 1 && Math.abs(w.z - pos.getZ()) <= 1 && Math.abs(w.y - pos.getY()) <= 1) return w;
		}
		Waypoint w = GROUP.add(label, pos.getX(), pos.getY(), pos.getZ(), DianaModule.COLOR_GUESS.argb());
		w.expiresAt = System.currentTimeMillis() + LIFETIME_MS;
		return w;
	}

	/** Removes guesses within a block of {@code pos} (a real burrow replaces them). */
	static void removeNear(BlockPos pos) {
		for (Waypoint w : GROUP.list()) {
			if (Math.abs(w.x - pos.getX()) <= 1 && Math.abs(w.z - pos.getZ()) <= 1 && Math.abs(w.y - pos.getY()) <= 2) GROUP.remove(w);
		}
	}
}
