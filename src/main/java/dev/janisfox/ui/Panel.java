package dev.janisfox.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Bordered, themed container with an optional title bar. */
public class Panel extends UIContainer<Panel> {
	private Component title;

	public Panel() {
		super(Layout.COLUMN);
		padding(6);
		gap(4);
	}

	public Panel(Component title) {
		this();
		this.title = title;
	}

	public Panel(String title) {
		this(Component.literal(title));
	}

	public Panel title(Component title) {
		this.title = title;
		return this;
	}

	@Override
	protected int headerHeight() {
		return title == null ? 0 : font().lineHeight + 7;
	}

	@Override
	protected int minWidth() {
		return title == null ? 0 : font().width(title) + 12;
	}

	@Override
	protected void drawBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		// drop shadow for depth
		Draw.rect(g, x + 2, y + height, width - 1, 2, 0x50000000);
		Draw.rect(g, x + width, y + 2, 2, height, 0x50000000);
		Draw.rect(g, x, y, width, height, t.panel());
		if (title != null) {
			int h = headerHeight();
			Draw.rect(g, x, y, width, h, t.panelHeader());
			Draw.rect(g, x, y + h - 1, width, 1, t.border());
			g.text(font(), title, x + 6, y + 4, t.text(), false);
		}
		Draw.border(g, x, y, width, height, t.border());
		// accent line along the top edge
		Draw.rect(g, x + 1, y, width - 2, 1, Colors.withAlpha(t.accent(), 0xB0));
	}
}
