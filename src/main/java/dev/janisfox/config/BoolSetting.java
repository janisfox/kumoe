package dev.janisfox.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import dev.janisfox.feature.Category;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.Toggle;

/**
 * On/off option, shown as a switch. Prefer a {@link dev.janisfox.feature.Feature} for the main on/off of a feature;
 * use this for secondary switches.
 *
 * <pre>{@code
 * static final BoolSetting COMPACT = Settings.register(
 *     new BoolSetting("chat.compact", Category.CHAT, "Compact repeats", false).parent(FILTERS));
 * }</pre>
 */
public final class BoolSetting extends AbstractSetting<Boolean, BoolSetting> {
	public BoolSetting(String id, Category category, String name, boolean defaultValue) {
		super(id, category, name, defaultValue);
	}

	/** Unboxed shortcut for {@link #get()}. */
	public boolean enabled() {
		return get();
	}

	@Override
	protected JsonElement toJson(Boolean v) {
		return new JsonPrimitive(v);
	}

	@Override
	protected Boolean fromJson(JsonElement json) {
		return json.getAsBoolean();
	}

	@Override
	public UIComponent<?> createWidget() {
		Toggle t = new Toggle(name(), get(), this::set);
		if (!description().isEmpty()) t.tooltip(description());
		return t;
	}
}
