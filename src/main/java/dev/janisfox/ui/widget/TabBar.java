package dev.janisfox.ui.widget;

import java.util.List;
import java.util.function.IntConsumer;

import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Sounds;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Row of tab chips that wraps onto more rows when it runs out of width. Give it a width with {@code fill()} (or
 * {@code width(...)}); the height follows from the number of rows.
 */
public class TabBar extends UIComponent<TabBar> {
	private static final int CHIP_H = 14, GAP = 3, PAD = 6;

	private final List<String> labels;
	private final int selected;
	private final IntConsumer onSelect;
	private int[] cx = new int[0], cy = new int[0], cw = new int[0];
	private boolean small;

	public TabBar(List<String> labels, int selected, IntConsumer onSelect) {
		this.labels = labels;
		this.selected = selected;
		this.onSelect = onSelect;
		this.height = CHIP_H;
	}

	/** Underlined text tabs instead of chips (for sub-tabs). */
	public TabBar small() {
		this.small = true;
		return this;
	}

	@Override
	public void layout() {
		int n = labels.size();
		cx = new int[n];
		cy = new int[n];
		cw = new int[n];
		int max = width > 0 ? width : Integer.MAX_VALUE;
		int px = 0, py = 0;
		for (int i = 0; i < n; i++) {
			int w = font().width(labels.get(i)) + PAD * 2;
			if (px > 0 && px + w > max) {
				px = 0;
				py += CHIP_H + GAP;
			}
			cx[i] = px;
			cy[i] = py;
			cw[i] = w;
			px += w + GAP;
		}
		if (width == 0) width = Math.max(0, px - GAP);
		height = n == 0 ? 0 : py + CHIP_H;
	}

	@Override
	protected boolean onClick(double mx, double my, int button) {
		if (button != 0) return false;
		for (int i = 0; i < labels.size(); i++) {
			if (mx >= x + cx[i] && mx < x + cx[i] + cw[i] && my >= y + cy[i] && my < y + cy[i] + CHIP_H) {
				if (i != selected) {
					Sounds.click();
					onSelect.accept(i);
				}
				return true;
			}
		}
		return false;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		for (int i = 0; i < labels.size(); i++) {
			int bx = x + cx[i], by = y + cy[i];
			boolean hot = mouseX >= bx && mouseX < bx + cw[i] && mouseY >= by && mouseY < by + CHIP_H;
			boolean sel = i == selected;
			if (small) {
				if (sel) Draw.rect(g, bx + 2, by + CHIP_H - 2, cw[i] - 4, 1, t.accent());
				else if (hot) Draw.rect(g, bx + 2, by + CHIP_H - 2, cw[i] - 4, 1, t.border());
			} else {
				int fill = sel ? Colors.shade(t.accent(), 0.45f) : hot ? t.widgetHover() : t.widget();
				Draw.roundedRect(g, bx, by, cw[i], CHIP_H, sel ? t.accent() : hot ? Colors.lerp(t.border(), t.accent(), 0.5f) : t.border());
				Draw.roundedRect(g, bx + 1, by + 1, cw[i] - 2, CHIP_H - 2, fill);
			}
			int color = sel ? t.text() : hot ? t.text() : t.textMuted();
			g.text(font(), labels.get(i), bx + PAD, by + 3, color, false);
		}
	}
}
