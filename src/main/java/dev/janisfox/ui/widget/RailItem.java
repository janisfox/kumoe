package dev.janisfox.ui.widget;

import dev.janisfox.ui.Anim;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Sounds;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/**
 * Row of a vertical navigation rail: small item icon and a name. The selected item is drawn with the accent;
 * with {@link #iconOnly()} only the icon is shown (the name becomes the tooltip) for narrow screens.
 *
 * <pre>{@code
 * new RailItem(new ItemStack(Items.COMPASS), "HUD", current == HUD, () -> open(HUD)).fill()
 * }</pre>
 */
public class RailItem extends UIComponent<RailItem> {
	public static final int HEIGHT = 22;

	private final ItemStack icon;
	private final String name;
	private final boolean selected;
	private final Runnable onClick;
	private boolean iconOnly;
	private final Anim hover = new Anim(0);

	public RailItem(ItemStack icon, String name, boolean selected, Runnable onClick) {
		this.icon = icon;
		this.name = name;
		this.selected = selected;
		this.onClick = onClick;
		this.height = HEIGHT;
	}

	public RailItem iconOnly() {
		this.iconOnly = true;
		tooltip(name);
		return this;
	}

	@Override
	protected boolean onClick(double mx, double my, int button) {
		if (button != 0 || selected) return false;
		Sounds.click();
		onClick.run();
		return true;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		float h = hover.target(hovered && !selected ? 1 : 0).get();
		if (selected) Draw.rect(g, x, y, width, height, Colors.withAlpha(t.accent(), 0x30));
		else if (h > 0.01f) Draw.rect(g, x, y, width, height, Colors.withAlpha(t.widgetHover(), Math.round(h * 255)));
		if (selected) Draw.rect(g, x, y, 2, height, t.accent());

		g.item(icon, x + (iconOnly ? (width - 16) / 2 : 6), y + (height - 16) / 2);
		if (!iconOnly) {
			int color = selected ? t.accent() : Colors.lerp(t.textMuted(), t.text(), h);
			String shown = name;
			int max = width - 28 - 2;
			if (font().width(shown) > max) shown = font().plainSubstrByWidth(shown, Math.max(0, max - font().width("..."))) + "...";
			g.text(font(), shown, x + 28, y + (height - font().lineHeight) / 2 + 1, color, false);
		}
	}
}
