package dev.janisfox.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import dev.janisfox.feature.Category;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.TextField;

/**
 * Free text, shown as a label with a text field below. Changes apply while typing; an empty value falls back to the
 * default unless {@link #allowEmpty()} is set.
 *
 * <pre>{@code
 * static final StringSetting KEY = Settings.register(
 *     new StringSetting("profile.api_key", Category.PROFILE, "Hypixel API key", "")
 *         .allowEmpty().masked().placeholder("paste key"));
 * }</pre>
 */
public final class StringSetting extends AbstractSetting<String, StringSetting> {
	private String placeholder = "";
	private int maxLength = 256;
	private boolean allowEmpty;
	private boolean masked;

	public StringSetting(String id, Category category, String name, String defaultValue) {
		super(id, category, name, defaultValue);
	}

	public StringSetting placeholder(String placeholder) {
		this.placeholder = placeholder;
		return this;
	}

	public StringSetting maxLength(int maxLength) {
		this.maxLength = maxLength;
		return this;
	}

	/** Lets the user clear the field instead of reverting to the default. */
	public StringSetting allowEmpty() {
		this.allowEmpty = true;
		return this;
	}

	public boolean isMasked() {
		return masked;
	}

	/** Shows {@code *} instead of the text (API keys). */
	public StringSetting masked() {
		this.masked = true;
		return this;
	}

	@Override
	protected String sanitize(String v) {
		if (v == null) return null;
		String s = v.strip();
		if (s.length() > maxLength) s = s.substring(0, maxLength);
		return s.isEmpty() && !allowEmpty ? defaultValue() : s;
	}

	@Override
	protected JsonElement toJson(String v) {
		return new JsonPrimitive(v);
	}

	@Override
	protected String fromJson(JsonElement json) {
		return json.getAsString();
	}

	@Override
	public UIComponent<?> createWidget() {
		TextField field = new TextField().placeholder(placeholder.isEmpty() ? defaultValue() : placeholder)
			.maxLength(maxLength).masked(masked).setText(get().equals(defaultValue()) && !allowEmpty ? "" : get());
		field.onChange(this::set).fill();
		Box col = Box.column().gap(2).add(new Label(name()).fill(), field);
		if (!description().isEmpty()) col.tooltip(description());
		return col;
	}
}
