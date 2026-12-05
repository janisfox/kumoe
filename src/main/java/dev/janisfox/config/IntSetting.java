package dev.janisfox.config;

import java.util.function.IntFunction;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import dev.janisfox.feature.Category;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.Slider;

/**
 * Whole number in {@code [min, max]}, shown as a slider.
 *
 * <pre>{@code
 * static final IntSetting REFRESH = Settings.register(
 *     new IntSetting("prices.refresh_minutes", Category.PRICES, "Refresh interval", 2, 1, 30)
 *         .format(v -> v + " min"));
 * int minutes = REFRESH.get();
 * }</pre>
 */
public final class IntSetting extends AbstractSetting<Integer, IntSetting> {
	private final int min, max;
	private int step = 1;
	private IntFunction<String> format = String::valueOf;

	public IntSetting(String id, Category category, String name, int defaultValue, int min, int max) {
		super(id, category, name, Math.clamp(defaultValue, min, max));
		this.min = min;
		this.max = max;
	}

	public int min() { return min; }
	public int max() { return max; }

	/** Slider granularity (default 1). */
	public IntSetting step(int step) {
		this.step = Math.max(1, step);
		return this;
	}

	/** How the value is displayed next to the slider, e.g. {@code v -> v + " min"}. */
	public IntSetting format(IntFunction<String> format) {
		this.format = format;
		return this;
	}

	/** Unboxed shortcut for {@link #get()}. */
	public int value() {
		return get();
	}

	@Override
	protected Integer sanitize(Integer v) {
		return Math.clamp(v, min, max);
	}

	@Override
	protected JsonElement toJson(Integer v) {
		return new JsonPrimitive(v);
	}

	@Override
	protected Integer fromJson(JsonElement json) {
		return (int) Math.round(json.getAsDouble());
	}

	@Override
	public UIComponent<?> createWidget() {
		Slider s = new Slider(name(), min, max, step, get(), v -> set((int) Math.round(v)))
			.format(v -> format.apply((int) Math.round(v)));
		if (!description().isEmpty()) s.tooltip(description());
		return s;
	}
}
