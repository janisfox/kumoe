package dev.janisfox.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import dev.janisfox.feature.Category;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Sounds;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.ColorPicker;
import dev.janisfox.ui.widget.Label;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * ARGB color, shown as a swatch that expands into a picker (hue bar, preset swatches, hex field). Without
 * {@link #withAlpha()} the alpha channel is forced to {@code 0xFF}.
 *
 * <pre>{@code
 * static final ColorSetting BEAM = Settings.register(
 *     new ColorSetting("waypoints.color", Category.WAYPOINTS, "Default color", 0xFFA78BFA));
 * int argb = BEAM.get();
 * }</pre>
 */
public final class ColorSetting extends AbstractSetting<Integer, ColorSetting> {
	private boolean alpha;

	public ColorSetting(String id, Category category, String name, int defaultArgb) {
		super(id, category, name, defaultArgb | 0xFF000000);
	}

	/** Allow a custom alpha channel (8-digit hex). */
	public ColorSetting withAlpha() {
		this.alpha = true;
		return this;
	}

	/** Unboxed shortcut for {@link #get()}. */
	public int argb() {
		return get();
	}

	@Override
	protected Integer sanitize(Integer v) {
		return alpha ? v : v | 0xFF000000;
	}

	@Override
	protected JsonElement toJson(Integer v) {
		return new JsonPrimitive(v);
	}

	@Override
	protected Integer fromJson(JsonElement json) {
		return json.getAsInt();
	}

	@Override
	public UIComponent<?> createWidget() {
		ColorPicker picker = new ColorPicker(get(), alpha, this::set).fill();
		picker.visible(false);
		Swatch swatch = new Swatch(picker);
		Box row = Box.row().gap(4).add(new Label(name()).fill(), swatch);
		if (!description().isEmpty()) row.tooltip(description());
		return Box.column().gap(3).add(row.fill(), picker);
	}

	private final class Swatch extends UIComponent<Swatch> {
		private final ColorPicker picker;

		Swatch(ColorPicker picker) {
			this.picker = picker;
			this.width = 28;
			this.height = 14;
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			if (button != 0) return false;
			Sounds.click();
			picker.visible(!picker.isVisible());
			return true;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Draw.box(g, x, y, width, height, get(), hovered ? theme().accent() : theme().border());
		}
	}
}
