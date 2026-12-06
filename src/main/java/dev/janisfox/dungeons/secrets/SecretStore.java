package dev.janisfox.dungeons.secrets;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.janisfox.util.DataStore;

/**
 * Secrets and routes the player recorded, per room id ({@link dev.janisfox.dungeons.map.Rooms.Room#id()}). All positions
 * are offsets from the room's anchor cell center in the room's <em>stored</em> rotation; {@link #signature} tells
 * how a room seen later is turned compared to that. Saved in {@code config/kumoe/data/dungeon_secrets.json}.
 */
public final class SecretStore {
	/** One secret: kind ("Chest", "Item", "Bat", "Lever", ...), optional note and offset. */
	public static final class Spot {
		public String type = "Secret";
		public String name = "";
		public int dx, dy, dz;
	}

	/** One route point offset. */
	public static final class Point {
		public int dx, dy, dz;
	}

	/** A named route of a room. */
	public static final class Route {
		public String name = "";
		public List<Point> points = new ArrayList<>();
	}

	/** Everything recorded for one room. */
	public static final class Entry {
		public int[] signature = new int[4];
		public List<Spot> secrets = new ArrayList<>();
		public List<Route> routes = new ArrayList<>();
	}

	/** Persisted data. */
	public static final class Data {
		public Map<String, Entry> rooms = new HashMap<>();
	}

	private static final DataStore<Data> STORE = DataStore.of("dungeon_secrets", Data.class, Data::new);

	/** Bumped on every change so the room display can rebuild. */
	static int version;

	private SecretStore() {}

	static Entry get(String roomId) {
		return STORE.get().rooms.get(roomId);
	}

	static Entry getOrCreate(String roomId, int[] signature) {
		Entry e = STORE.get().rooms.get(roomId);
		if (e == null) {
			e = new Entry();
			e.signature = signature.clone();
			STORE.get().rooms.put(roomId, e);
			changed();
		}
		return e;
	}

	static void remove(String roomId) {
		STORE.get().rooms.remove(roomId);
		changed();
	}

	static void put(String roomId, Entry e) {
		STORE.get().rooms.put(roomId, e);
		changed();
	}

	static void changed() {
		version++;
		STORE.markDirty();
	}

	static int roomCount() {
		return STORE.get().rooms.size();
	}
}
