package dev.janisfox.ui.widget;

import dev.janisfox.ui.Draw;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Empty space, or a 1px divider line with {@link #divider()}. */
public class Spacer extends UIComponent<Spacer> {
	private boolean divider;
	private boolean vertical;

	public Spacer(int width, int height) {
		size(width, height);
	}

	/** Full-width horizontal divider for columns. */
	public static Spacer divider() {
		Spacer s = new Spacer(0, 5).fill();
		s.divider = true;
		return s;
	}

	/** 1px vertical divider line of the given height, for rows. */
	public static Spacer vertical(int height) {
		Spacer s = new Spacer(5, height);
		s.divider = true;
		s.vertical = true;
		return s;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (!divider) return;
		if (vertical) Draw.rect(g, x + width / 2, y, 1, height, theme().border());
		else Draw.rect(g, x, y + height / 2, width, 1, theme().border());
	}
}
