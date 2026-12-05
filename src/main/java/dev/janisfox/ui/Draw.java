package dev.janisfox.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Drawing helpers on top of {@link GuiGraphicsExtractor}. */
public final class Draw {
	private Draw() {}

	public static void rect(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w > 0 && h > 0) g.fill(x, y, x + w, y + h, color);
	}

	/** 1px border drawn inside the given bounds. */
	public static void border(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w > 0 && h > 0) g.outline(x, y, w, h, color);
	}

	/** Filled rect with a 1px border. */
	public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int border) {
		rect(g, x, y, w, h, fill);
		border(g, x, y, w, h, border);
	}

	/** Filled rect with its corner pixels cut off — a cheap "rounded" look that matches the pixel style. */
	public static void roundedRect(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w < 3 || h < 3) {
			rect(g, x, y, w, h, color);
			return;
		}
		g.fill(x + 1, y, x + w - 1, y + h, color);
		g.fill(x, y + 1, x + 1, y + h - 1, color);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}
}
