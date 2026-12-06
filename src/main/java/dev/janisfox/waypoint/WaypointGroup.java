package dev.janisfox.waypoint;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;

/**
 * A temporary set of waypoints owned by a module (Diana burrows, enigma souls, supply piles, ...). Not saved, drawn with
 * the normal waypoint look on the islands it is limited to, and the player can switch the whole group off with
 * {@code /kumoe wp group}.
 *
 * <pre>{@code
 * static final WaypointGroup BURROWS = WaypointGroup.of("diana.burrows", "Diana burrows").islands(Island.HUB);
 * BURROWS.add("Burrow", x, y, z, 0xFF55FF55);   // shows up immediately
 * BURROWS.remove(wp);                            // or BURROWS.clear()
 * }</pre>
 *
 * Waypoints with {@link Waypoint#expiresAt} set disappear by themselves. Use from the client thread.
 */
public final class WaypointGroup {
	private static final Map<String, WaypointGroup> GROUPS = new ConcurrentHashMap<>();

	private final String id;
	private final String name;
	private final List<Waypoint> points = new CopyOnWriteArrayList<>();
	private Island[] islands = new Island[0];
	boolean beam = true;
	boolean tracer;

	private WaypointGroup(String id, String name) {
		this.id = id;
		this.name = name;
	}

	/** Gets the group with this id, creating it on first use. {@code name} is what the player sees. */
	public static WaypointGroup of(String id, String name) {
		return GROUPS.computeIfAbsent(id, k -> new WaypointGroup(id, name));
	}

	public static WaypointGroup get(String id) {
		return GROUPS.get(id);
	}

	public static Collection<WaypointGroup> all() {
		return GROUPS.values();
	}

	public String id() {
		return id;
	}

	public String name() {
		return name;
	}

	/** Only draw on these islands (default: everywhere in SkyBlock). */
	public WaypointGroup islands(Island... islands) {
		this.islands = islands;
		return this;
	}

	/** Whether the tall beam is drawn for this group's waypoints (default yes). */
	public WaypointGroup beam(boolean beam) {
		this.beam = beam;
		return this;
	}

	/** Always draws a line from the crosshair to each waypoint of this group, whatever the global tracer setting is. */
	public WaypointGroup tracer(boolean tracer) {
		this.tracer = tracer;
		return this;
	}

	public Waypoint add(String name, int x, int y, int z, int argb) {
		return add(new Waypoint(name, x, y, z, argb));
	}

	public Waypoint add(Waypoint w) {
		points.add(w);
		return w;
	}

	public boolean remove(Waypoint w) {
		return points.remove(w);
	}

	public void clear() {
		points.clear();
	}

	/** Live, thread-safe view of the waypoints. */
	public List<Waypoint> list() {
		return points;
	}

	/** Whether the player has this group switched on. */
	public boolean visible() {
		return Waypoints.groupVisible(key());
	}

	public void setVisible(boolean visible) {
		Waypoints.setGroupVisible(key(), visible);
	}

	/** Key used in the player's hidden-groups list. */
	String key() {
		return "~" + id;
	}

	boolean activeHere() {
		if (islands.length == 0) return SkyBlock.inSkyBlock();
		return SkyBlock.isOn(islands);
	}
}
