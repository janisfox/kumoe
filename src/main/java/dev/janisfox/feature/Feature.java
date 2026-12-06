package dev.janisfox.feature;

import java.util.Locale;
import java.util.function.Consumer;

import dev.janisfox.config.KumoeConfig;

/**
 * A toggleable feature, shown as a switch in the settings screen under its {@link Category}.
 * Its state is stored in {@link KumoeConfig#features} under {@link #id()}.
 *
 * <pre>{@code
 * public static final Feature TOOLTIP_PRICES = Features.register(
 *     new Feature("prices.tooltip", Category.PRICES, "Tooltip prices")
 *         .description("Show Bazaar / BIN prices in item tooltips."));
 *
 * if (TOOLTIP_PRICES.isEnabled()) { ... }
 * }</pre>
 */
public final class Feature {
	private final String id;
	private final Category category;
	private final String name;
	private String description = "";
	private boolean defaultEnabled = true;
	private Consumer<Boolean> onChange;
	private Feature parent;

	public Feature(String id, Category category, String name) {
		this.id = id;
		this.category = category;
		this.name = name;
	}

	public Feature description(String description) {
		this.description = description == null ? "" : description;
		return this;
	}

	public Feature defaultEnabled(boolean defaultEnabled) {
		this.defaultEnabled = defaultEnabled;
		return this;
	}

	/**
	 * Makes this feature a sub-toggle of {@code parent}: shown indented under it and disabled while the parent is off.
	 * Must be in the same category.
	 */
	public Feature parent(Feature parent) {
		this.parent = parent;
		return this;
	}

	/** Called with the new value whenever the toggle changes, and once on registration. */
	public Feature onChange(Consumer<Boolean> onChange) {
		this.onChange = onChange;
		return this;
	}

	public String id() { return id; }
	/** The parent feature, or null. */
	public Feature parent() { return parent; }
	public Category category() { return category; }
	public String name() { return name; }
	public String description() { return description; }
	public boolean defaultEnabled() { return defaultEnabled; }

	/** Global pause: while true every feature reports as disabled; stored settings are untouched. */
	private static volatile boolean paused;

	public static boolean paused() { return paused; }

	public static void setPaused(boolean p) { paused = p; }

	public boolean isEnabled() {
		return !paused && KumoeConfig.get().features.getOrDefault(id, defaultEnabled);
	}

	public void setEnabled(boolean enabled) {
		KumoeConfig.get().features.put(id, enabled);
		fireChange();
	}

	void fireChange() {
		if (onChange != null) onChange.accept(isEnabled());
	}

	/** Case-insensitive match of an already lower-cased query against name, description and category. */
	public boolean matches(String lowerQuery) {
		if (lowerQuery.isEmpty()) return true;
		return name.toLowerCase(Locale.ROOT).contains(lowerQuery)
			|| description.toLowerCase(Locale.ROOT).contains(lowerQuery)
			|| category.displayName.toLowerCase(Locale.ROOT).contains(lowerQuery);
	}
}
