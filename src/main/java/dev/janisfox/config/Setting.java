package dev.janisfox.config;

import java.util.Locale;
import java.util.function.Consumer;

import com.google.gson.JsonElement;

import dev.janisfox.Kumoe;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.ui.UIComponent;

/**
 * A persistent option shown in the settings screen under its {@link Category}, optionally as a child of a
 * {@link Feature} (indented below the feature's toggle and dimmed while the feature is off).
 *
 * <p>The value is stored in {@link KumoeConfig#settings} under {@link #id()}; nothing is stored while it equals the
 * default. {@link #get()} is a plain field read, cheap enough for per-frame use.
 *
 * <p>Use a concrete type ({@link BoolSetting}, {@link IntSetting}, {@link DoubleSetting}, {@link EnumSetting},
 * {@link StringSetting}, {@link StringListSetting}, {@link ColorSetting}, {@link ActionSetting}), register it with
 * {@link Settings#register} (usually in a {@code static final} field of your module) and read it with {@code get()}:
 *
 * <pre>{@code
 * public static final IntSetting RANGE = Settings.register(
 *     new IntSetting("mining.range", Category.MINING, "Range", 16, 4, 64)
 *         .description("How far to look for ores.")
 *         .parent(MY_FEATURE));
 *
 * int range = RANGE.get();
 * }</pre>
 *
 * Fluent configuration methods ({@code description}, {@code parent}, {@code onChange}) live on
 * {@link AbstractSetting} and return the concrete type, so chaining keeps {@code IntSetting} etc.
 *
 * @param <T> value type ({@code Void} for {@link ActionSetting})
 */
public abstract class Setting<T> {
	private final String id;
	private final Category category;
	private final String name;
	private final T defaultValue;
	String description = "";
	Feature parent;
	Consumer<T> onChange;
	boolean debugOnly;

	private T value;
	private boolean registered;

	protected Setting(String id, Category category, String name, T defaultValue) {
		this.id = id;
		this.category = category;
		this.name = name;
		this.defaultValue = defaultValue;
		this.value = defaultValue;
	}

	// ---------------------------------------------------------------- identity

	/** Unique id, also the key in the config file, e.g. {@code "mining.range"}. */
	public final String id() { return id; }
	public final Category category() { return category; }
	public final String name() { return name; }
	public final String description() { return description; }
	/** The feature this setting belongs to, or null for a standalone setting. */
	public final Feature parent() { return parent; }
	public final T defaultValue() { return defaultValue; }
	/** True if the settings screen lists this only while {@link CoreSettings#DEBUG_MODE} is on. */
	public final boolean isDebugOnly() { return debugOnly; }

	/** Whether the settings screen lists this setting right now (debug-only settings need Debug mode). */
	public final boolean isVisible() {
		return !debugOnly || CoreSettings.DEBUG_MODE.get();
	}

	/** True if there is no parent feature or the parent (and its own ancestors) are enabled. */
	public final boolean isActive() {
		for (Feature f = parent; f != null; f = f.parent()) {
			if (!f.isEnabled()) return false;
		}
		return true;
	}

	// ---------------------------------------------------------------- value

	/** Current value. Never null (except for {@link ActionSetting}). */
	public final T get() {
		return value;
	}

	/** Sets (after {@link #sanitize}) and persists the value, then calls {@code onChange} if it actually changed. */
	public final void set(T newValue) {
		T clean = sanitize(newValue);
		if (clean == null || clean.equals(value)) return;
		value = clean;
		store();
		fire();
	}

	/** Restores the default value. */
	public final void reset() {
		set(defaultValue);
	}

	public final boolean isDefault() {
		return value == null || value.equals(defaultValue);
	}

	final void fire() {
		if (onChange != null) onChange.accept(value);
	}

	/** Reads the value from the config (called on registration and after a config reload). */
	final void load() {
		if (!persistent()) return;
		JsonElement json = KumoeConfig.get().settings.get(id);
		T loaded = null;
		if (json != null) {
			try {
				loaded = fromJson(json);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.warn("Ignoring malformed value for setting {}", id, e);
			}
		}
		T clean = loaded == null ? null : sanitize(loaded);
		value = clean != null ? clean : defaultValue;
	}

	private void store() {
		if (!persistent()) return;
		if (value.equals(defaultValue)) KumoeConfig.get().settings.remove(id);
		else KumoeConfig.get().settings.put(id, toJson(value));
	}

	final void markRegistered() {
		registered = true;
		load();
		fire();
	}

	final boolean isRegistered() {
		return registered;
	}

	// ---------------------------------------------------------------- subclass hooks

	/** Whether the value is saved to the config. False for {@link ActionSetting}. */
	protected boolean persistent() {
		return true;
	}

	/** Clamps / validates a value. Return null to reject it. */
	protected T sanitize(T v) {
		return v;
	}

	protected abstract JsonElement toJson(T v);

	/** Parses a stored value; may throw on malformed input (the default is used then). */
	protected abstract T fromJson(JsonElement json);

	/**
	 * Builds the widget for the settings screen. Called every time a settings page is built. The widget must read its
	 * initial state from {@link #get()} and write changes with {@link #set}. The screen applies {@code fill()}.
	 */
	public abstract UIComponent<?> createWidget();

	// ---------------------------------------------------------------- search

	/** Case-insensitive match of an already lower-cased query against name, description and category. */
	public boolean matches(String lowerQuery) {
		if (lowerQuery.isEmpty()) return true;
		return name.toLowerCase(Locale.ROOT).contains(lowerQuery)
			|| description.toLowerCase(Locale.ROOT).contains(lowerQuery)
			|| category.displayName.toLowerCase(Locale.ROOT).contains(lowerQuery);
	}
}
