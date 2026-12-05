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
		lines = max == Integer.MAX_VALUE ? List.of(c.getVisualOrderText()) : font().split(c, max);
		if (!isFill()) width = lines.stream().mapToInt(l -> font().width(l)).max().orElse(0);
		height = Math.max(1, lines.size()) * (font().lineHeight + 1) - 1;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		int c = color != null ? color.getAsInt() : (isEnabled() ? theme().text() : theme().textDisabled());
		int ly = y;
		for (FormattedCharSequence line : lines) {
			int lx = centered ? x + (width - font().width(line)) / 2 : x;
			g.text(font(), line, lx, ly, c, shadow);
			ly += font().lineHeight + 1;
		}
	}
}
