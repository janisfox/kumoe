package dev.janisfox.ui.widget;

import java.util.function.BooleanSupplier;

import dev.janisfox.ui.Draw;
import dev.janisfox.ui.UIContainer;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Column whose children are disabled (dimmed, not clickable) while {@code condition} is false, e.g. the options of a
 * feature that is switched off. Draws a thin guide line on its left, so put it in a row after a small spacer to
 * indent it.
 *
 * <pre>{@code
 * Gate options = new Gate(feature::isEnabled).add(slider, textField);
 * }</pre>
 */
public class Gate extends UIContainer<Gate> {
	private final BooleanSupplier condition;

	public Gate(BooleanSupplier condition) {
		super(Layout.COLUMN);
		this.condition = condition;
		gap(4);
	}

	@Override
	public boolean isEnabled() {
		return super.isEnabled() && condition.getAsBoolean();
	}

	@Override
	protected void drawBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Draw.rect(g, x - 6, y, 1, height, theme().border());
	}
}
