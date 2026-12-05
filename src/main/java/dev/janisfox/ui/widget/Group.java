package dev.janisfox.ui.widget;

import java.util.function.BooleanSupplier;

import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIContainer;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Bordered raised block that groups related rows (a feature toggle with its options). While the {@code active}
 * condition holds, a 2px accent bar marks the left edge.
 *
 * <pre>{@code
 * new Group(feature::isEnabled).add(toggle, options).fill()
 * }</pre>
 */
public class Group extends UIContainer<Group> {
	private BooleanSupplier active = () -> false;

	public Group() {
		super(Layout.COLUMN);
		padding(5);
		gap(4);
	}

	public Group(BooleanSupplier active) {
		this();
		this.active = active;
	}

	@Override
	protected void drawBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		Draw.box(g, x, y, width, height, t.widget(), t.border());
		if (active.getAsBoolean()) Draw.rect(g, x, y, 2, height, t.accent());
	}
}
