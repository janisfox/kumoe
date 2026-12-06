package dev.janisfox.waypoint;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.DataStore;

/**
 * The saved waypoints, one list ("set") per island, persisted in {@code config/kumoe/data/waypoints.json}.
 * A set is addressed by a key: the {@link Island} enum name, or {@code UNKNOWN:<raw name>} for islands not in the enum.
 * All access is on the client thread.
 */
public final class Waypoints {
	/** Persisted data. */
	public static final class Data {
		public Map<String, List<Waypoint>> sets = new LinkedHashMap<>();
		/** Ids / names of groups switched off by the player. */
		public List<String> hiddenGroups = new ArrayList<>();
	}

	private static final DataStore<Data> STORE = DataStore.of("waypoints", Data.class, Data::new);
	private static final List<Waypoint> NONE = List.of();

	private Waypoints() {}

	// ---------------------------------------------------------------- keys

	/** Key of the island the player is on, or null outside SkyBlock. */
	public static String currentKey() {
		Island island = SkyBlock.island();
		if (island == Island.NONE) return null;
		if (island == Island.UNKNOWN) return "UNKNOWN:" + SkyBlock.islandName();
		return island.name();
	}

	/** Human readable island name for a key. */
	public static String displayName(String key) {
		if (key.startsWith("UNKNOWN:")) return key.substring(8);
		try {
			return Island.valueOf(key).displayName;
		} catch (IllegalArgumentException e) {
			return key;
		}
	}

	/** Keys that have at least one waypoint, plus the current island's key. */
	public static List<String> keys() {
		List<String> keys = new ArrayList<>();
		String current = currentKey();
		if (current != null) keys.add(current);
		for (Map.Entry<String, List<Waypoint>> e : STORE.get().sets.entrySet()) {
			if (!e.getValue().isEmpty() && !keys.contains(e.getKey())) keys.add(e.getKey());
		}
		keys.sort((a, b) -> displayName(a).compareToIgnoreCase(displayName(b)));
		return keys;
	}

	// ---------------------------------------------------------------- access

	/** The live list of a set (created on demand). Mutate only through the methods below, or call {@link #changed()}. */
	public static List<Waypoint> list(String key) {
		if (key == null) return NONE;
		return STORE.get().sets.computeIfAbsent(key, k -> new ArrayList<>());
	}

	/** The live list of the current island, or an empty immutable list outside SkyBlock. */
	public static List<Waypoint> current() {
		return list(currentKey());
	}

	public static Waypoint add(String key, Waypoint wp) {
		list(key).add(wp);
		changed();
		return wp;
	}

	public static void remove(String key, Waypoint wp) {
		if (list(key).remove(wp)) changed();
	}

	public static int clear(String key) {
		List<Waypoint> l = list(key);
		int n = l.size();
		l.clear();
		if (n > 0) changed();
		return n;
	}

	/** First waypoint with this name (case-insensitive), then the first whose name starts with it. */
	public static Waypoint find(String key, String name) {
		String n = name.trim().toLowerCase(Locale.ROOT);
		for (Waypoint w : list(key)) if (w.name.toLowerCase(Locale.ROOT).equals(n)) return w;
		for (Waypoint w : list(key)) if (w.name.toLowerCase(Locale.ROOT).startsWith(n)) return w;
		return null;
	}

	/** Whether a waypoint with this exact position exists in the set. */
	public static boolean hasAt(String key, int x, int y, int z) {
		for (Waypoint w : list(key)) if (w.at(x, y, z)) return true;
		return false;
	}

	/** Schedules a save after editing a waypoint or list directly. */
	public static void changed() {
		STORE.markDirty();
	}

	/** Drops expired waypoints from every set. */
	public static void purgeExpired() {
		long now = System.currentTimeMillis();
		boolean any = false;
		for (List<Waypoint> l : STORE.get().sets.values()) any |= l.removeIf(w -> w.expired(now));
		if (any) changed();
	}

	// ---------------------------------------------------------------- groups

	/** Whether the group is switched on. An empty name (no group) is always on. */
	public static boolean groupVisible(String group) {
		return group == null || group.isEmpty() || !STORE.get().hiddenGroups.contains(group.toLowerCase(Locale.ROOT));
	}

	/** Switches a whole group on or off (user groups by name, temporary groups by {@code "~" + id}). */
	public static void setGroupVisible(String group, boolean visible) {
		if (group == null || group.isEmpty()) return;
		String g = group.toLowerCase(Locale.ROOT);
		boolean changed = visible ? STORE.get().hiddenGroups.remove(g) : !STORE.get().hiddenGroups.contains(g) && STORE.get().hiddenGroups.add(g);
		if (changed) changed();
	}

	/** Distinct user group names used in a set, in first-use order. */
	public static List<String> groups(String key) {
		List<String> out = new ArrayList<>();
		for (Waypoint w : list(key)) {
			if (w.group != null && !w.group.isEmpty() && out.stream().noneMatch(g -> g.equalsIgnoreCase(w.group))) out.add(w.group);
		}
		return out;
	}
}
