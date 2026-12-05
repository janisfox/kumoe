package dev.janisfox.ui.widget;

import java.util.function.Supplier;

import dev.janisfox.ui.Anim;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Sounds;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/**
 * Clickable tile: item icon in a slot on the left, a title with a right-aligned meta text ("3 of 5 on") and a
 * one-line description below (ellipsized, full text as tooltip). Used for the category grid of the settings screen.
 *
 * <pre>{@code
 * new Card(new ItemStack(Items.DIAMOND_PICKAXE), "Mining", "Commissions and powder.", () -> "2 of 4 on",
 *     () -> open(Category.MINING)).fill()
 * }</pre>
 */
public class Card extends UIComponent<Card> {
	public static final int HEIGHT = 38;
	private static final int ICON_BOX = 26, PAD = 6;

	private final ItemStack icon;
	private final String title, description;
	private final Supplier<String> meta;
	private final Runnable onClick;
	private boolean marked;
	private final Anim hover = new Anim(0);

	public Card(ItemStack icon, String title, String description, Supplier<String> meta, Runnable onClick) {
		this.icon = icon;
		this.title = title;
		this.description = description;
		this.meta = meta;
		this.onClick = onClick;
		this.height = HEIGHT;
		if (!description.isEmpty()) tooltip(description);
	}

	/** Outlines the card in a muted accent, e.g. the category opened last. */
	public Card marked(boolean marked) {
		this.marked = marked;
		return this;
	}

	@Override
	protected boolean onClick(double mx, double my, int button) {
		if (button != 0) return false;
		Sounds.click();
		onClick.run();
		return true;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		float h = hover.target(hovered ? 1 : 0).get();
		int border = Colors.lerp(marked ? Colors.lerp(t.border(), t.accent(), 0.45f) : t.border(), t.accent(), h);
		Draw.box(g, x, y, width, height, Colors.lerp(t.widget(), t.widgetHover(), h), border);

		int bx = x + PAD, by = y + (height - ICON_BOX) / 2;
		Draw.box(g, bx, by, ICON_BOX, ICON_BOX, t.widgetDisabled(), Colors.lerp(t.border(), t.accent(), h * 0.6f));
		g.item(icon, bx + (ICON_BOX - 16) / 2, by + (ICON_BOX - 16) / 2);

		int tx = bx + ICON_BOX + PAD;
		int right = x + width - PAD;
		String m = meta.get();
		int mw = font().width(m);
		g.text(font(), m, right - mw, y + 8, mw > 0 && !m.startsWith("0") ? t.accent() : t.textMuted(), false);
		g.text(font(), fit(title, right - mw - 6 - tx), tx, y + 8, t.text(), false);
		g.text(font(), fit(description, right - tx), tx, y + 21, t.textMuted(), false);
	}

	private static String fit(String s, int max) {
		var font = font();
		if (font.width(s) <= max) return s;
		return font.plainSubstrByWidth(s, Math.max(0, max - font.width("..."))) + "...";
	}
}
