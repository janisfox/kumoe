package dev.janisfox.ui.widget;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Numeric slider with label and formatted value. Drag, click, or scroll to change. */
public class Slider extends UIComponent<Slider> {
	private final Component label;
	private final double min, max, step;
	private double value;
	private final DoubleConsumer onChange;
	private DoubleFunction<String> format;

	public Slider(Component label, double min, double max, double step, double initial, DoubleConsumer onChange) {
		this.label = label;
		this.min = min;
		this.max = max;
		this.step = step;
		this.onChange = onChange;
		this.value = snap(initial);
		this.height = 22;
		this.width = 120;
		this.format = step >= 1 ? v -> String.valueOf((long) v) : v -> String.format("%.2f", v);
	}

	public Slider(String label, double min, double max, double step, double initial, DoubleConsumer onChange) {
		this(Component.literal(label), min, max, step, initial, onChange);
	}

	public Slider format(DoubleFunction<String> format) {
		this.format = format;
		return this;
	}

	public double getValue() {
		return value;
	}

	private double snap(double v) {
		if (step > 0) v = min + Math.round((v - min) / step) * step;
		return Math.clamp(v, min, max);
	}

	private void set(double v) {
		v = snap(v);
		if (v != value) {
			value = v;
			if (onChange != null) onChange.accept(v);
		}
	}

	private int trackY() {
		return y + font().lineHeight + 4;
	}

	private void setFromMouse(double mx) {
		double p = (mx - x - 2) / Math.max(1, width - 4);
		set(min + Math.clamp(p, 0, 1) * (max - min));
	}

	@Override
	protected boolean onClick(double mx, double my, int button) {
		if (button != 0) return false;
		setFromMouse(mx);
		return true;
	}

	@Override
	public void onDrag(double mx, double my, int button, double dx, double dy) {
		setFromMouse(mx);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double amount) {
		if (!isVisible() || !isEnabled() || !contains(mx, my)) return false;
		double s = step > 0 ? step : (max - min) / 100;
		set(value + Math.signum(amount) * s);
		return true;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		boolean enabled = isEnabled();
		String shown = format.apply(value);
		g.text(font(), label, x, y, enabled ? t.text() : t.textDisabled(), false);
		g.text(font(), shown, x + width - font().width(shown), y, enabled ? t.accent() : t.textDisabled(), false);

		int ty = trackY();
		float p = (float) ((value - min) / Math.max(1e-9, max - min));
		int filled = Math.round((width - 4) * p);
		Draw.rect(g, x, ty + 2, width, 4, t.widget());
		Draw.rect(g, x, ty + 2, filled + 2, 4, enabled ? Colors.shade(t.accent(), 0.8f) : t.widgetDisabled());
		int kx = x + filled;
		Draw.roundedRect(g, kx, ty, 4, 8, hovered && enabled ? t.accent() : (enabled ? t.text() : t.textDisabled()));
	}
}
