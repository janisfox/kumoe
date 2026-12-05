package dev.janisfox.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Plain layout container with an optional background color. */
public class Box extends UIContainer<Box> {
	private int background;

	public Box(Layout layout) {
		super(layout);
	}

	public static Box column() {
		return new Box(Layout.COLUMN);
	}

	public static Box row() {
		return new Box(Layout.ROW).align(Align.CENTER);
	}

	public static Box free() {
		return new Box(Layout.FREE);
	}

	public Box background(int argb) {
		this.background = argb;
		return this;
	}

	@Override
	protected void drawBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (Colors.alpha(background) != 0) Draw.rect(g, x, y, width, height, background);
	}
}
