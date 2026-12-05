package dev.janisfox.config;

import java.util.function.DoubleFunction;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import dev.janisfox.feature.Category;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.Slider;

/**
 * Decimal number in {@code [min, max]} snapped to {@code step}, shown as a slider.
 *
 * <pre>{@code
 * static final DoubleSetting SCALE = Settings.register(
 *     new DoubleSetting("qol.tooltip_scale", Category.QOL, "Tooltip scale", 1.0, 0.5, 2.0, 0.1)
 *         .format(v -> String.format("%.1fx", v)));
 * }</pre>
 */
public final class DoubleSetting extends AbstractSetting<Double, DoubleSetting> {
	private final double min, max, step;
	private DoubleFunction<String> format;

	public DoubleSetting(String id, Category category, String name, double defaultValue, double min, double max, double step) {
		super(id, category, name, Math.clamp(defaultValue, min, max));
		this.min = min;
		this.max = max;
		this.step = step;
		this.format = step >= 1 ? v -> String.valueOf((long) v) : v -> String.format("%.2f", v);
	}

	public double min() { return min; }
	public double max() { return max; }

	/** How the value is displayed next to the slider. */
	public DoubleSetting format(DoubleFunction<String> format) {
		this.format = format;
		return this;
	}

	/** Unboxed shortcut for {@link #get()}. */
	public double value() {
		return get();
	}

	@Override
	protected Double sanitize(Double v) {
		return Double.isNaN(v) ? null : Math.clamp(v, min, max);
	}

	@Override
	protected JsonElement toJson(Double v) {
		return new JsonPrimitive(v);
	}

	@Override
	protected Double fromJson(JsonElement json) {
		return json.getAsDouble();
	}

	@Override
	public UIComponent<?> createWidget() {
		Slider s = new Slider(name(), min, max, step, get(), this::set).format(format);
		if (!description().isEmpty()) s.tooltip(description());
		return s;
	}
}
