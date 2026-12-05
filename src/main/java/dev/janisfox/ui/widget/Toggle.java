package dev.janisfox.ui.widget;

import java.util.function.Consumer;

import dev.janisfox.ui.Anim;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Sounds;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Label on the left, animated switch on the right. Click anywhere on the row to flip it. */
public class Toggle extends UIComponent<Toggle> {
	private static final int SWITCH_W = 20, SWITCH_H = 10;

	private final Component label;
	private final Consumer<Boolean> onChange;
	private boolean value;
	private final Anim knob;

	public Toggle(Component label, boolean initial, Consumer<Boolean> onChange) {
		this.label = label;
		this.value = initial;
		this.onChange = onChange;
		this.knob = new Anim(initial ? 1 : 0, 18);
		this.height = 14;
	}

	public Toggle(String label, boolean initial, Consumer<Boolean> onChange) {
		this(Component.literal(label), initial, onChange);
	}

	public boolean getValue() {
		return value;
	}

	/** Sets the value without firing the callback. */
	public Toggle setValue(boolean value) {
		this.value = value;
		return this;
	}

	@Override
	public void layout() {
		if (width == 0) width = font().width(label) + 8 + SWITCH_W;
	}

	@Override
	protected boolean onClick(double mx, double my, int button) {
		if (button != 0) return false;
		value = !value;
		Sounds.play(value ? 1.2f : 0.9f);
		if (onChange != null) onChange.accept(value);
		return true;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		boolean enabled = isEnabled();
		float k = knob.target(value ? 1 : 0).get();

		g.text(font(), label, x, y + (height - font().lineHeight) / 2 + 1, enabled ? t.text() : t.textDisabled(), false);

		int sx = x + width - SWITCH_W, sy = y + (height - SWITCH_H) / 2;
		int track = enabled ? Colors.lerp(t.widget(), Colors.shade(t.accent(), 0.7f), k) : t.widgetDisabled();
		Draw.roundedRect(g, sx, sy, SWITCH_W, SWITCH_H, hovered && enabled ? Colors.lerp(t.border(), t.accent(), 0.5f) : t.border());
		Draw.roundedRect(g, sx + 1, sy + 1, SWITCH_W - 2, SWITCH_H - 2, track);
		int kx = sx + 2 + Math.round((SWITCH_W - SWITCH_H) * k);
		Draw.roundedRect(g, kx, sy + 2, SWITCH_H - 4, SWITCH_H - 4, enabled ? t.text() : t.textDisabled());
	}
}
