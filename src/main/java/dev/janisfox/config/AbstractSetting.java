package dev.janisfox.config;

import java.util.function.Consumer;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;

/**
 * Adds the fluent configuration methods to {@link Setting}, returning the concrete type {@code S}.
 * Not used directly; extend it for a new setting type.
 */
public abstract class AbstractSetting<T, S extends AbstractSetting<T, S>> extends Setting<T> {
	protected AbstractSetting(String id, Category category, String name, T defaultValue) {
		super(id, category, name, defaultValue);
	}

	@SuppressWarnings("unchecked")
	protected final S self() {
		return (S) this;
	}

	/** Shown as a tooltip in the settings screen and searched by the settings search. */
	public S description(String description) {
		this.description = description == null ? "" : description;
		return self();
	}

	/**
	 * Makes this a child of {@code feature}: listed indented under the feature's toggle and disabled while the feature
	 * is off. The feature should be in the same category.
	 */
	public S parent(Feature feature) {
		this.parent = feature;
		return self();
	}

	/** Lists this setting in the settings screen only while Debug mode (General) is on. Its value still applies. */
	public S debugOnly() {
		this.debugOnly = true;
		return self();
	}

	/**
	 * Called with the new value whenever it changes, and once on registration with the loaded value (so it can push
	 * the value into whatever uses it).
	 */
	public S onChange(Consumer<T> onChange) {
		this.onChange = onChange;
		return self();
	}
}
