package dev.janisfox.ui.widget;

import java.util.function.Consumer;
import java.util.function.Supplier;

import dev.janisfox.ui.Anim;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Sounds;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Flat themed button. Left click triggers {@code onClick}; right click triggers {@code onRightClick} if set. */
public class Button extends UIComponent<Button> {
	private Supplier<Component> text;
	private Consumer<Button> onClick;
	private Consumer<Button> onRightClick;
	private boolean accent;
	private final Anim hover = new Anim(0);

	public Button(Component text, Consumer<Button> onClick) {
		this.text = () -> text;
		this.onClick = onClick;
		this.height = 20;
	}

	public Button(String text, Consumer<Button> onClick) {
		this(Component.literal(text), onClick);
	}

	public Button text(Component text) {
		this.text = () -> text;
		return this;
	}

	public Button text(Supplier<Component> text) {
		this.text = text;
		return this;
	}

	public Button onRightClick(Consumer<Button> onRightClick) {
		this.onRightClick = onRightClick;
		return this;
	}

	/** Highlight as the primary action. */
	public Button accent() {
		this.accent = true;
		return this;
	}

	@Override
	public void layout() {
		if (width == 0) width = font().width(text.get()) + 16;
	}

	@Override
	protected boolean onClick(double mx, double my, int button) {
		Consumer<Button> action = button == 0 ? onClick : button == 1 ? onRightClick : null;
		if (action == null) return false;
		Sounds.click();
		action.accept(this);
		return true;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		boolean enabled = isEnabled();
		float h = hover.target(hovered && enabled ? 1 : 0).get();

		int base = accent ? Colors.shade(t.accent(), 0.55f) : t.widget();
		int hot = accent ? Colors.shade(t.accent(), 0.75f) : t.widgetHover();
		int fill = enabled ? Colors.lerp(base, hot, h) : t.widgetDisabled();
		int border = enabled ? Colors.lerp(t.border(), t.accent(), h) : t.border();

		Draw.roundedRect(g, x, y, width, height, border);
		Draw.roundedRect(g, x + 1, y + 1, width - 2, height - 2, fill);
		if (enabled && height > 6) {
			// pixel bevel: a lighter top edge and a darker bottom edge give the flat fill some depth
			Draw.rect(g, x + 2, y + 1, width - 4, 1, Colors.withAlpha(0xFFFFFF, accent ? 0x30 : 0x14));
			Draw.rect(g, x + 2, y + height - 2, width - 4, 1, Colors.withAlpha(0x000000, 0x30));
		}

		Component label = text.get();
		int color = enabled ? t.text() : t.textDisabled();
		g.centeredText(font(), label, x + width / 2, y + (height - font().lineHeight) / 2 + 1, color);
	}
}
