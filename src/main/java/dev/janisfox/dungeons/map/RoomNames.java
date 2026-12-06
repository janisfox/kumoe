package dev.janisfox.dungeons.map;

import java.util.HashMap;
import java.util.Map;

import dev.janisfox.util.DataStore;

/** Names the player gave to rooms (by room id), saved in {@code config/kumoe/data/dungeon_room_names.json}. */
public final class RoomNames {
	/** Persisted data. */
	public static final class Data {
		public Map<String, String> names = new HashMap<>();
	}

	private static final DataStore<Data> STORE = DataStore.of("dungeon_room_names", Data.class, Data::new);

	private RoomNames() {}

	/** Name of the room, or null when none was given. */
	public static String get(String roomId) {
		return STORE.get().names.get(roomId);
	}

	public static void set(String roomId, String name) {
		if (name == null || name.isBlank()) STORE.get().names.remove(roomId);
		else STORE.get().names.put(roomId, name.trim());
		STORE.markDirty();
	}
}
