package dev.janisfox.waypoint;

import java.util.List;

import dev.janisfox.ui.Notify;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Operations shared by the commands and the manager screen. Each reports to the player through {@link Notify#chat}. */
final class WaypointActions {
	private WaypointActions() {}

	/** Adds a waypoint at the player's feet to the current island's set; null (with a message) outside SkyBlock. */
	static Waypoint addHere(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return null;
		BlockPos p = mc.player.blockPosition();
		return add(Waypoints.currentKey(), name, p.getX(), p.getY(), p.getZ());
	}

	static Waypoint add(String key, String name, int x, int y, int z) {
		if (key == null) {
			Notify.chat("§cJoin a SkyBlock island first.");
			return null;
		}
		String n = name == null || name.isBlank() ? "Waypoint " + (Waypoints.list(key).size() + 1) : name.trim();
		Waypoint w = Waypoints.add(key, new Waypoint(n, x, y, z, WaypointSettings.DEFAULT_COLOR.get()));
		Notify.chat("Added waypoint §f" + n + "§7 at " + x + " " + y + " " + z + ".");
		return w;
	}

	/** Copies the set to the clipboard. Returns the number of waypoints exported. */
	static int exportToClipboard(String key) {
		List<Waypoint> list = Waypoints.list(key);
		String text = WaypointIo.export(list);
		if (text.isEmpty()) {
			Notify.chat("§cNo waypoints to export.");
			return 0;
		}
		Minecraft.getInstance().keyboardHandler.setClipboard(text);
		int n = (int) text.lines().count();
		Notify.chat("Copied §f" + n + "§7 waypoint" + (n == 1 ? "" : "s") + " to the clipboard.");
		return n;
	}

	/** Reads the clipboard into the set. Returns the number imported. */
	static int importFromClipboard(String key) {
		if (key == null) {
			Notify.chat("§cJoin a SkyBlock island first.");
			return 0;
		}
		String text = Minecraft.getInstance().keyboardHandler.getClipboard();
		List<Waypoint> parsed = WaypointIo.parse(text, WaypointSettings.DEFAULT_COLOR.get());
		int added = 0;
		for (Waypoint w : parsed) {
			if (Waypoints.hasAt(key, w.x, w.y, w.z)) continue;
			Waypoints.list(key).add(w);
			added++;
		}
		if (added > 0) Waypoints.changed();
		if (parsed.isEmpty()) Notify.chat("§cNothing to import: the clipboard has no coordinates.");
		else Notify.chat("Imported §f" + added + "§7 waypoint" + (added == 1 ? "" : "s")
			+ (added < parsed.size() ? " (" + (parsed.size() - added) + " already existed)." : "."));
		return added;
	}
}
