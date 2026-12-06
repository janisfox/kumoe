package dev.janisfox.ui.widget;

import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Text. Pass a {@link Supplier} for text that changes every frame (HUD values, timers, ...).
 * Supports Minecraft formatting codes through {@link Component} styles.
 */
public class Label extends UIComponent<Label> {
	private final Supplier<Component> text;
	private IntSupplier color;
	private boolean shadow = true;
	private boolean centered;
	private int wrapWidth;
	private List<FormattedCharSequence> lines = List.of();
	private int[] lineWidths = new int[0];
	private Component cachedText;
	private int cachedMax = -1;

	public Label(Supplier<Component> text) {
		this.text = text;
	}

	public Label(Component text) {
		this(() -> text);
	}

	public Label(String text) {
		this(Component.literal(text));
	}

	public static Label of(Supplier<String> text) {
		return new Label(() -> Component.literal(text.get()));
	}

	/** Overrides the theme text color. Formatting colors in the component still win. */
	public Label color(int argb) {
		this.color = () -> argb;
		return this;
	}

	/** Color read every frame, e.g. {@code () -> Theme.current.accent()} to follow theme changes. */
	public Label color(IntSupplier argb) {
		this.color = argb;
		return this;
	}

	public Label shadow(boolean shadow) {
		this.shadow = shadow;
		return this;
	}

	/** Center horizontally within the label's width (useful with {@code fill()}). */
	public Label centered() {
		this.centered = true;
		return this;
	}

	/** Wrap into multiple lines no wider than {@code maxWidth}. */
	public Label wrap(int maxWidth) {
		this.wrapWidth = maxWidth;
		return this;
	}

	@Override
	public void layout() {
		Component c = text.get();
		if (c == null) c = Component.empty();
		int max = wrapWidth > 0 ? wrapWidth : (isFill() && width > 0 ? width : Integer.MAX_VALUE);
		// Splitting and measuring text is costly and layout runs every frame: only redo it when the text or wrap changes.
		if (max != cachedMax || cachedText == null || (c != cachedText && !c.equals(cachedText))) {
			cachedText = c;
			cachedMax = max;
			lines = max == Integer.MAX_VALUE ? List.of(c.getVisualOrderText()) : font().split(c, max);
			lineWidths = new int[lines.size()];
			for (int i = 0; i < lineWidths.length; i++) lineWidths[i] = font().width(lines.get(i));
		}
		if (!isFill()) {
			int w = 0;
			for (int lw : lineWidths) w = Math.max(w, lw);
			width = w;
		}
		height = Math.max(1, lines.size()) * (font().lineHeight + 1) - 1;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		int c = color != null ? color.getAsInt() : (isEnabled() ? theme().text() : theme().textDisabled());
		int ly = y;
		for (int i = 0; i < lines.size(); i++) {
			FormattedCharSequence line = lines.get(i);
			int lx = centered ? x + (width - lineWidths[i]) / 2 : x;
			g.text(font(), line, lx, ly, c, shadow);
			ly += font().lineHeight + 1;
		}
	}
}
