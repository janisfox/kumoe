package dev.janisfox.polish;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Set;

import dev.janisfox.util.DataStore;

/** Persistent state of the Polish workstream ({@code config/kumoe/data/polish.json}). */
final class PolishState {
	/** A setting or feature that appeared since the version the player last ran. */
	static final class NewEntry {
		String id;
		String name;
		String category;
		String description = "";
		boolean feature;
	}

	/** Ids of every feature and setting seen so far. Empty on the very first run. */
	Set<String> known = new LinkedHashSet<>();
	/** Entries the player has not looked at yet. */
	List<NewEntry> pending = new ArrayList<>();
	String lastVersion = "";
	boolean setupDone;
	/** Global kill switch: true while every feature is forced off. */
	boolean killed;
	/** Feature id to its state before the kill switch was thrown. */
	Map<String, Boolean> killSnapshot = new LinkedHashMap<>();

	private static DataStore<PolishState> store;

	static DataStore<PolishState> store() {
		if (store == null) store = DataStore.of("polish", PolishState.class, PolishState::new);
		return store;
	}

	static PolishState get() {
		return store().get();
	}

	static void save() {
		store().markDirty();
	}
}
