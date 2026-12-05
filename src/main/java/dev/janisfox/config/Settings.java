package dev.janisfox.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;

/**
 * Registry of every {@link Setting}. Register once (static field of a module class or in {@code Module.init()}),
 * after the config has been loaded. Values live in {@link KumoeConfig#settings}.
 *
 * <pre>{@code
 * public static final BoolSetting SHOW_RATE = Settings.register(
 *     new BoolSetting("economy.show_rate", Category.PRICES, "Show coins/hour", true));
 *
 * if (SHOW_RATE.get()) { ... }
 * }</pre>
 */
public final class Settings {
	private static final Map<String, Setting<?>> SETTINGS = new LinkedHashMap<>();

	private Settings() {}

	/** Registers a setting, loads its stored value and fires its {@code onChange} once. Duplicate ids throw. */
	public static <S extends Setting<?>> S register(S setting) {
		if (SETTINGS.putIfAbsent(setting.id(), setting) != null) {
			throw new IllegalArgumentException("Duplicate setting id: " + setting.id());
		}
		setting.markRegistered();
		return setting;
	}

	public static Setting<?> get(String id) {
		return SETTINGS.get(id);
	}

	/** All settings in registration order. */
	public static List<Setting<?>> all() {
		return Collections.unmodifiableList(new ArrayList<>(SETTINGS.values()));
	}

	public static List<Setting<?>> in(Category category) {
		return SETTINGS.values().stream().filter(s -> s.category() == category).toList();
	}

	/** Settings whose parent is exactly {@code feature}. */
	public static List<Setting<?>> childrenOf(Feature feature) {
		return SETTINGS.values().stream().filter(s -> s.parent() == feature).toList();
	}

	/** Re-reads every value from the config and re-fires {@code onChange}, e.g. after a config reload. */
	public static void reloadAll() {
		for (Setting<?> s : SETTINGS.values()) {
			s.load();
			s.fire();
		}
	}
}
