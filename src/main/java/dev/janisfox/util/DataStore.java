package dev.janisfox.util;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import dev.janisfox.Kumoe;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;

/**
 * A Gson-serialized object persisted to {@code config/kumoe/data/<name>.json}. Loaded once on creation (a missing or
 * broken file gives the defaults), saved a couple of seconds after the last {@link #markDirty()} and again when the
 * client stops. Use it for state that is not a user option: locked items, reminders, trackers, waypoints.
 *
 * <pre>{@code
 * public static final class Locks { public Set<String> uuids = new HashSet<>(); }
 * private static final DataStore<Locks> STORE = DataStore.of("item_locks", Locks.class, Locks::new);
 *
 * STORE.get().uuids.add(uuid);
 * STORE.markDirty();                    // or: STORE.edit(l -> l.uuids.add(uuid));
 *
 * // generic types
 * DataStore<List<Reminder>> r = DataStore.of("reminders", new TypeToken<List<Reminder>>() {}.getType(), ArrayList::new);
 *
 * // per SkyBlock profile: config/kumoe/data/<uuid>/<profile>/<name>.json, switches when the profile changes
 * DataStore<Stash> s = DataStore.ofProfile("stash", Stash.class, Stash::new);
 * }</pre>
 *
 * A per-profile store holds the defaults (and does not save) while the profile is unknown.
 *
 * Create stores as {@code static final} fields or in {@code Module.init()}, on the client thread.
 */
public final class DataStore<T> {
	private static final long DEBOUNCE_MS = 2000;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final List<DataStore<?>> STORES = new ArrayList<>();
	private static boolean initialized;
	/** {@code <uuid>/<profile>} of the current SkyBlock profile, or null while unknown. */
	private static String profileKey;

	private final String name;
	private final Type type;
	private final Supplier<T> defaults;
	private final boolean perProfile;
	private T value;
	private long saveAt; // 0 = clean

	private DataStore(String name, Type type, Supplier<T> defaults, boolean perProfile) {
		this.name = name;
		this.type = type;
		this.defaults = defaults;
		this.perProfile = perProfile;
		this.value = load();
	}

	/** Registers the tick / shutdown hooks; called once from {@code KumoeClient}. */
	public static void init() {
		if (initialized) return;
		initialized = true;
		Safe.endTick(mc -> {
			if (STORES.isEmpty()) return;
			long now = System.currentTimeMillis();
			for (DataStore<?> s : STORES) {
				if (s.saveAt != 0 && now >= s.saveAt) s.save();
			}
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> saveAll());
	}

	/** Store for a plain class. {@code name}: lower-case letters, digits, {@code _} and {@code -}. */
	public static <T> DataStore<T> of(String name, Class<T> type, Supplier<T> defaults) {
		return of(name, (Type) type, defaults);
	}

	/** Store for a generic type, pass {@code new TypeToken<...>() {}.getType()}. */
	public static <T> DataStore<T> of(String name, Type type, Supplier<T> defaults) {
		return create(name, type, defaults, false);
	}

	/** Like {@link #of(String, Class, Supplier)}, but stored per player and SkyBlock profile (see class docs). */
	public static <T> DataStore<T> ofProfile(String name, Class<T> type, Supplier<T> defaults) {
		return create(name, type, defaults, true);
	}

	/** Per-profile store for a generic type. */
	public static <T> DataStore<T> ofProfile(String name, Type type, Supplier<T> defaults) {
		return create(name, type, defaults, true);
	}

	private static <T> DataStore<T> create(String name, Type type, Supplier<T> defaults, boolean perProfile) {
		if (!name.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("Invalid data store name: " + name);
		for (DataStore<?> s : STORES) {
			if (s.name.equals(name)) throw new IllegalArgumentException("Duplicate data store: " + name);
		}
		DataStore<T> store = new DataStore<>(name, type, defaults, perProfile);
		STORES.add(store);
		return store;
	}

	/**
	 * Switches every per-profile store to {@code key} ({@code <uuid>/<profile>}, or null when the profile is unknown):
	 * unsaved changes are written to the old profile first. Called by {@code ProfileState}.
	 */
	public static void setProfile(String key) {
		if (java.util.Objects.equals(key, profileKey)) return;
		for (DataStore<?> s : STORES) {
			if (s.perProfile && s.saveAt != 0) s.save();
		}
		profileKey = key;
		for (DataStore<?> s : STORES) {
			if (s.perProfile) s.reload();
		}
	}

	/** {@code <uuid>/<profile>} the per-profile stores belong to right now, or null while the profile is unknown. */
	public static String profileKey() {
		return profileKey;
	}

	/** Writes every store that has unsaved changes. */
	public static void saveAll() {
		for (DataStore<?> s : STORES) {
			if (s.saveAt != 0) s.save();
		}
	}

	/** The live data object. Mutate it, then call {@link #markDirty()}. */
	public T get() {
		return value;
	}

	/** Replaces the data object and schedules a save. */
	public void set(T newValue) {
		value = newValue;
		markDirty();
	}

	/** Runs {@code change} on the data and schedules a save. */
	public void edit(Consumer<T> change) {
		change.accept(value);
		markDirty();
	}

	/** Schedules a save a couple of seconds from now (repeated calls keep the first deadline). */
	public void markDirty() {
		if (saveAt == 0) saveAt = System.currentTimeMillis() + DEBOUNCE_MS;
	}

	/** Discards the in-memory data and re-reads the file. */
	public void reload() {
		value = load();
		saveAt = 0;
	}

	/** The file of this store, or null for a per-profile store while the profile is unknown. */
	private Path file() {
		Path base = FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID).resolve("data");
		if (!perProfile) return base.resolve(name + ".json");
		return profileKey == null ? null : base.resolve(profileKey).resolve(name + ".json");
	}

	private T load() {
		Path file = file();
		if (file != null && Files.exists(file)) {
			try (Reader r = Files.newBufferedReader(file)) {
				T loaded = GSON.fromJson(r, type);
				if (loaded != null) return loaded;
			} catch (Exception e) {
				Kumoe.LOGGER.error("Failed to load data store {}, using defaults", file, e);
				SafeFiles.keepBroken(file);
			}
		}
		return defaults.get();
	}

	/** Writes the file now (atomically via a temp file). */
	public void save() {
		saveAt = 0;
		Path file = file();
		if (file == null) return;
		Path tmp = file.resolveSibling(name + ".json.tmp");
		try {
			Files.createDirectories(file.getParent());
			try (Writer w = Files.newBufferedWriter(tmp)) {
				GSON.toJson(value, type, w);
			}
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException | RuntimeException e) {
			Kumoe.LOGGER.error("Failed to save data store {}", file, e);
		}
	}
}
