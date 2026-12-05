package dev.janisfox.ui.widget;

import java.util.function.IntConsumer;

import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIContainer;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Compact color picker: a hue bar, a row of preset swatches and a hex field ({@code RRGGBB}, or {@code AARRGGBB}
 * when alpha is enabled). Fires {@code onChange} with an ARGB int. Used by {@link dev.janisfox.config.ColorSetting}.
 *
 * <pre>{@code
 * new ColorPicker(0xFFA78BFA, false, argb -> myColor = argb).fill()
 * }</pre>
 */
public class ColorPicker extends UIContainer<ColorPicker> {
	/** User-selectable presets (not UI theme colors). */
	private static final int[] PRESETS = {
		0xFFA78BFA, 0xFFF28BA8, 0xFFFF5555, 0xFFFFAA00, 0xFFFFFF55,
		0xFF55FF55, 0xFF55FFFF, 0xFF5555FF, 0xFFFFFFFF, 0xFF8D879B
	};
	private static final int SWATCH = 12, SWATCH_GAP = 3;

	private final boolean alpha;
	private final IntConsumer onChange;
	private final TextField hex;
	private int color;
	private float hue;
	private final float[] hsv = new float[3];

	public ColorPicker(int initial, boolean alpha, IntConsumer onChange) {
		super(Layout.COLUMN);
		this.alpha = alpha;
		this.onChange = onChange;
		this.color = alpha ? initial : Colors.withAlpha(initial, 0xFF);
		Colors.toHsv(color, hsv);
		this.hue = hsv[0];
		padding(4);
		gap(4);

		hex = new TextField().maxLength(alpha ? 8 : 6).placeholder(alpha ? "AARRGGBB" : "RRGGBB")
			.filter(s -> s.matches("[0-9a-fA-F]*"))
			.onChange(s -> {
				if (s.length() == (alpha ? 8 : 6)) {
					int rgb = (int) Long.parseLong(s, 16);
					apply(alpha ? rgb : Colors.withAlpha(rgb, 0xFF), false);
				}
			});
		hex.height(16);
		add(new HueBar().fill(), new Swatches().fill(), hex.fill());
		updateHex();
	}

	public int getColor() {
		return color;
	}

	/** Sets the color without firing the callback. */
	public ColorPicker setColor(int argb) {
		this.color = alpha ? argb : Colors.withAlpha(argb, 0xFF);
		Colors.toHsv(color, hsv);
		if (hsv[1] > 0.02f && hsv[2] > 0.02f) hue = hsv[0];
		updateHex();
		return this;
	}

	private void updateHex() {
		String s = String.format("%08X", color);
		hex.setText(alpha ? s : s.substring(2));
	}

	private void apply(int argb, boolean refreshHex) {
		if (argb == color) return;
		color = argb;
		Colors.toHsv(color, hsv);
		if (hsv[1] > 0.02f && hsv[2] > 0.02f) hue = hsv[0];
		if (refreshHex) updateHex();
		onChange.accept(color);
	}

	@Override
	protected void drawBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = Theme.current;
		Draw.box(g, x, y, width, height, t.widgetDisabled(), t.border());
	}

	private final class HueBar extends UIComponent<HueBar> {
		HueBar() {
			this.height = 10;
		}

		private void pick(double mx) {
			hue = (float) Math.clamp((mx - x) / Math.max(1, width - 1), 0, 1);
			Colors.toHsv(color, hsv);
			float s = hsv[1] < 0.05f ? 0.7f : hsv[1];
			float v = hsv[2] < 0.3f ? 0.9f : hsv[2];
			apply(Colors.withAlpha(Colors.hsv(hue, s, v), Colors.alpha(color)), true);
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			if (button != 0) return false;
			pick(mx);
			return true;
		}

		@Override
		public void onDrag(double mx, double my, int button, double dx, double dy) {
			pick(mx);
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			int seg = 3;
			for (int i = 0; i < width; i += seg) {
				Draw.rect(g, x + i, y, Math.min(seg, width - i), height, Colors.hsv((float) i / width, 0.7f, 0.95f));
			}
			Draw.border(g, x, y, width, height, theme().border());
			int mx = x + Math.round(hue * (width - 1));
			Draw.rect(g, mx - 1, y - 1, 3, height + 2, theme().text());
			Draw.rect(g, mx, y, 1, height, theme().background() | 0xFF000000);
		}
	}

	private final class Swatches extends UIComponent<Swatches> {
		Swatches() {
			this.height = SWATCH;
		}

		private int indexAt(double mx) {
			int i = (int) ((mx - x) / (SWATCH + SWATCH_GAP));
			return i >= 0 && i < PRESETS.length && (mx - x) - i * (SWATCH + SWATCH_GAP) < SWATCH ? i : -1;
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			int i = indexAt(mx);
			if (button != 0 || i < 0) return false;
			apply(Colors.withAlpha(PRESETS[i], Colors.alpha(color)), true);
			return true;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Theme t = theme();
			int hot = hovered ? indexAt(mouseX) : -1;
			for (int i = 0; i < PRESETS.length; i++) {
				int sx = x + i * (SWATCH + SWATCH_GAP);
				boolean selected = (PRESETS[i] & 0xFFFFFF) == (color & 0xFFFFFF);
				Draw.box(g, sx, y, SWATCH, SWATCH, PRESETS[i], selected ? t.text() : i == hot ? t.accent() : t.border());
			}
		}
	}
}
