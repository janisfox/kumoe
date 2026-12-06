package dev.janisfox.waypoint;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.janisfox.ui.Notify;
import dev.janisfox.util.DataStore;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/**
 * Ordered waypoint routes: record points while walking, follow them one at a time. Only the <em>displayed</em> target
 * is ever advanced (automatically when you get close, or by {@link #advance()}); nothing aims or moves the player.
 *
 * <pre>{@code
 * Routes.Route r = Routes.create("Nucleus run", Waypoints.currentKey(), points);   // or Routes.startRecording(..)
 * Routes.follow(r, 0);
 * Waypoint next = Routes.next();           // null when nothing is followed
 * Routes.advance();                        // show the following point
 * Routes.stop();
 * }</pre>
 *
 * Routes belong to one island set (the {@link Waypoints#currentKey()} key) and are saved in
 * {@code config/kumoe/data/routes.json}. Use from the client thread.
 */
public final class Routes {
	/** A named, ordered list of points on one island. */
	public static final class Route {
		public String name = "";
		/** Island set key, see {@link Waypoints#currentKey()}. */
		public String island = "";
		public boolean loop;
		public List<Waypoint> points = new ArrayList<>();
	}

	/** Persisted data. */
	public static final class Data {
		public List<Route> routes = new ArrayList<>();
		public String activeName = "";
		public int activeIndex;
	}

	private static final DataStore<Data> STORE = DataStore.of("routes", Data.class, Data::new);

	private static Route active;
	private static int index;
	private static Route recording;
	private static boolean loaded;

	private Routes() {}

	// ---------------------------------------------------------------- management

	public static List<Route> all() {
		return STORE.get().routes;
	}

	/** Routes of one island set. */
	public static List<Route> forIsland(String key) {
		List<Route> out = new ArrayList<>();
		for (Route r : all()) if (r.island.equals(key)) out.add(r);
		return out;
	}

	/** Route with this name (case-insensitive) on the island, or null. */
	public static Route find(String key, String name) {
		String n = name.trim().toLowerCase(Locale.ROOT);
		for (Route r : all()) if (r.island.equals(key) && r.name.toLowerCase(Locale.ROOT).equals(n)) return r;
		for (Route r : all()) if (r.island.equals(key) && r.name.toLowerCase(Locale.ROOT).startsWith(n)) return r;
		return null;
	}

	/** Saves a new route (replacing one of the same name on that island). */
	public static Route create(String name, String islandKey, List<Waypoint> points) {
		Route old = find(islandKey, name);
		if (old != null && old.name.equalsIgnoreCase(name.trim())) delete(old);
		Route r = new Route();
		r.name = name.trim();
		r.island = islandKey;
		r.points = new ArrayList<>(points);
		all().add(r);
		STORE.markDirty();
		return r;
	}

	public static void delete(Route r) {
		if (active == r) stop();
		all().remove(r);
		STORE.markDirty();
	}

	public static void changed() {
		STORE.markDirty();
	}

	// ---------------------------------------------------------------- recording

	public static boolean recording() {
		return recording != null;
	}

	public static Route recordingRoute() {
		return recording;
	}

	/** Starts a recording; points are added with {@link #recordPoint} and the route is saved by {@link #stopRecording}. */
	public static boolean startRecording(String name) {
		String key = Waypoints.currentKey();
		if (key == null) return false;
		recording = new Route();
		recording.name = name.isBlank() ? "Route " + (forIsland(key).size() + 1) : name.trim();
		recording.island = key;
		return true;
	}

	/** Adds the block the player stands on to the recording. */
	public static Waypoint recordPoint() {
		Minecraft mc = Minecraft.getInstance();
		if (recording == null || mc.player == null) return null;
		BlockPos p = mc.player.blockPosition();
		return recordPoint(p.getX(), p.getY(), p.getZ());
	}

	public static Waypoint recordPoint(int x, int y, int z) {
		if (recording == null) return null;
		Waypoint w = new Waypoint(Integer.toString(recording.points.size() + 1), x, y, z, WaypointSettings.DEFAULT_COLOR.get());
		recording.points.add(w);
		return w;
	}

	/** Removes the last recorded point. */
	public static boolean undoPoint() {
		if (recording == null || recording.points.isEmpty()) return false;
		recording.points.removeLast();
		return true;
	}

	/** Saves the recording; null when it has no points. */
	public static Route stopRecording() {
		Route r = recording;
		recording = null;
		if (r == null || r.points.isEmpty()) return null;
		return create(r.name, r.island, r.points);
	}

	public static void cancelRecording() {
		recording = null;
	}

	// ---------------------------------------------------------------- following

	/** Follows {@code route} starting at point {@code startIndex}. */
	public static void follow(Route route, int startIndex) {
		loaded = true;
		active = route;
		index = Math.clamp(startIndex, 0, Math.max(0, route.points.size() - 1));
		save();
	}

	public static void stop() {
		loaded = true;
		active = null;
		index = 0;
		save();
	}

	/** The route being followed, or null (also null while on another island than the route's). */
	public static Route active() {
		restore();
		if (active == null || !active.island.equals(Waypoints.currentKey())) return null;
		return active;
	}

	public static int index() {
		return index;
	}

	/** The point to go to now, or null. */
	public static Waypoint next() {
		Route r = active();
		if (r == null || index >= r.points.size()) return null;
		return r.points.get(index);
	}

	/** Point {@code offset} places after the current one (looping if the route loops), or null. */
	public static Waypoint after(int offset) {
		Route r = active();
		if (r == null) return null;
		int i = index + offset;
		if (i >= r.points.size()) {
			if (!r.loop || r.points.isEmpty()) return null;
			i %= r.points.size();
		}
		return r.points.get(i);
	}

	/** Moves the displayed target to the next point; at the end, loops or stops the route. */
	public static boolean advance() {
		Route r = active();
		if (r == null) return false;
		if (index + 1 < r.points.size()) {
			index++;
		} else if (r.loop && !r.points.isEmpty()) {
			index = 0;
		} else {
			Notify.chat("Route §f" + r.name + "§7 finished.");
			stop();
			return true;
		}
		save();
		return true;
	}

	/** Moves the displayed target back one point. */
	public static boolean back() {
		Route r = active();
		if (r == null || index == 0) return false;
		index--;
		save();
		return true;
	}

	/** Index of the point closest to the given position (used to pick up a route in the middle). */
	public static int nearest(Route r, double x, double y, double z) {
		int best = 0;
		double bestD = Double.MAX_VALUE;
		for (int i = 0; i < r.points.size(); i++) {
			Waypoint w = r.points.get(i);
			double d = (w.x + 0.5 - x) * (w.x + 0.5 - x) + (w.y - y) * (w.y - y) + (w.z + 0.5 - z) * (w.z + 0.5 - z);
			if (d < bestD) {
				bestD = d;
				best = i;
			}
		}
		return best;
	}

	/** Called every few ticks: advances the displayed target when the player is within the configured radius. */
	static void tick(Minecraft mc) {
		if (mc.player == null) return;
		Waypoint w = next();
		if (w == null || !WaypointSettings.ROUTE_AUTO.get()) return;
		double r = WaypointSettings.ROUTE_RADIUS.get();
		if (mc.player.distanceToSqr(w.x + 0.5, w.y + 0.5, w.z + 0.5) <= r * r) advance();
	}

	private static void save() {
		Data d = STORE.get();
		d.activeName = active == null ? "" : active.name + "\n" + active.island;
		d.activeIndex = index;
		STORE.markDirty();
	}

	private static void restore() {
		if (loaded) return;
		loaded = true;
		Data d = STORE.get();
		if (d.activeName.isEmpty()) return;
		String[] parts = d.activeName.split("\n", 2);
		if (parts.length < 2) return;
		Route r = null;
		for (Route c : d.routes) if (c.name.equals(parts[0]) && c.island.equals(parts[1])) r = c;
		if (r == null) return;
		active = r;
		index = Math.clamp(d.activeIndex, 0, Math.max(0, r.points.size() - 1));
	}

	// ---------------------------------------------------------------- sharing as text

	/**
	 * Route as text: a {@code #route <name>} header (plus {@code #loop} when it loops) and one waypoint line per point
	 * in the {@link WaypointIo} format. {@link #parse} reads it back.
	 */
	public static String export(Route r) {
		StringBuilder sb = new StringBuilder("#route ").append(r.name.replace('\n', ' '));
		if (r.loop) sb.append(" #loop");
		for (Waypoint w : r.points) {
			sb.append('\n').append(w.name.replace('|', '/').replace('\n', ' ')).append('|').append(w.x).append('|').append(w.y)
				.append('|').append(w.z).append('|').append(String.format("%06X", w.color & 0xFFFFFF));
		}
		return sb.toString();
	}

	/**
	 * Reads shared route text or any format {@link WaypointIo#parse} accepts (Skytils, ColeWeight, Soopy JSON, coordinate
	 * lines) in file order. {@code fallbackName} is used when there is no {@code #route} header. Returns null when no
	 * points were found. The result is not saved.
	 */
	public static Route parse(String text, String fallbackName, String islandKey) {
		if (text == null) return null;
		String body = text.trim();
		String name = fallbackName;
		boolean loop = false;
		if (body.startsWith("#route")) {
			int nl = body.indexOf('\n');
			String header = (nl < 0 ? body : body.substring(0, nl)).substring(6).trim();
			body = nl < 0 ? "" : body.substring(nl + 1);
			if (header.endsWith("#loop")) {
				loop = true;
				header = header.substring(0, header.length() - 5).trim();
			}
			if (!header.isEmpty()) name = header;
		}
		List<Waypoint> points = WaypointIo.parse(body, WaypointSettings.DEFAULT_COLOR.get());
		if (points.isEmpty()) return null;
		Route r = new Route();
		r.name = name == null || name.isBlank() ? "Imported route" : name.trim();
		r.island = islandKey;
		r.loop = loop;
		r.points = points;
		return r;
	}
}
