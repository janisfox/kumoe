package dev.janisfox.menus;

import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Sounds;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Building blocks of the custom menu screens. */
public final class MenuWidgets {
	private MenuWidgets() {}

	/** Cuts {@code s} to {@code max} pixels with "...". */
	public static String fit(Font font, String s, int max) {
		if (font.width(s) <= max) return s;
		return font.plainSubstrByWidth(s, Math.max(0, max - font.width("..."))) + "...";
	}

	/** Draws a slot-sized item with its count, and queues its tooltip when the mouse is over it. */
	static void item(GuiGraphicsExtractor g, Font font, ItemStack stack, int x, int y, int mouseX, int mouseY) {
		if (stack == null || stack.isEmpty()) return;
		g.item(stack, x, y);
		g.itemDecorations(font, stack, x, y);
		if (mouseX >= x - 1 && mouseX < x + 17 && mouseY >= y - 1 && mouseY < y + 17) g.setTooltipForNextFrame(font, stack, mouseX, mouseY);
	}

	/**
	 * A menu button of the sidebar: the slot's item and a label. Left and right clicks are passed on to the slot as one
	 * click each (Hypixel's cycle buttons go back on right click). Hovering shows the item's own tooltip.
	 */
	public static final class SlotButton extends UIComponent<SlotButton> {
		public static final int HEIGHT = 18;

		private final CustomMenuScreen screen;
		private final int slot;
		private final ItemStack stack;
		private final String label;
		private final boolean active;

		public SlotButton(CustomMenuScreen screen, BrowserMenuScreen.Part part, String label, boolean active) {
			this.screen = screen;
			this.slot = part.slot();
			this.stack = part.stack();
			this.label = label;
			this.active = active;
			this.height = HEIGHT;
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			if (button != 0 && button != 1) return false;
			Sounds.click();
			screen.click(slot, button);
			return true;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Theme t = theme();
			int fill = active ? Colors.shade(t.accent(), 0.4f) : hovered ? t.widgetHover() : t.widget();
			int border = active ? t.accent() : hovered ? Colors.lerp(t.border(), t.accent(), 0.6f) : t.border();
			Draw.box(g, x, y, width, height, fill, border);
			g.item(stack, x + 1, y + 1);
			g.text(font(), fit(font(), label, width - 24), x + 20, y + 5, active || hovered ? t.text() : t.textMuted(), false);
			if (hovered) g.setTooltipForNextFrame(font(), stack, mouseX, mouseY);
		}
	}

	/** Small muted heading in the sidebar. */
	public static final class Heading extends UIComponent<Heading> {
		private final String text;

		public Heading(String text) {
			this.text = text;
			this.height = 11;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			g.text(font(), text, x + 1, y + 2, theme().textMuted(), false);
		}
	}

	/**
	 * Base of an entry tile (a party, an auction, a Bazaar product): background, the item in a slot on the left (with
	 * its tooltip on hover), and the body drawn by the subclass. Clicking the tile clicks the entry's slot once.
	 */
	public abstract static class EntryCard extends UIComponent<EntryCard> {
		protected static final int PAD = 4, ICON = 20;

		protected final CustomMenuScreen screen;
		protected final BrowserMenuScreen.Part part;
		/** Outline color (argb), 0 for the normal one. */
		protected int outline;
		/** Draw the card faded, e.g. a party you can't join. */
		protected boolean faded;

		protected EntryCard(CustomMenuScreen screen, BrowserMenuScreen.Part part, int width, int height) {
			this.screen = screen;
			this.part = part;
			this.width = width;
			this.height = height;
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			if (button != 0 && button != 1) return false;
			Sounds.click();
			screen.click(part.slot(), button);
			return true;
		}

		@Override
		protected final void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Theme t = theme();
			int fill = hovered ? t.widgetHover() : t.widget();
			int border = outline != 0 ? outline : hovered ? Colors.lerp(t.border(), t.accent(), 0.7f) : t.border();
			Draw.box(g, x, y, width, height, fill, border);
			int ix = x + PAD, iy = y + PAD;
			Draw.box(g, ix, iy, ICON, ICON, t.widgetDisabled(), t.border());
			item(g, font(), part.stack(), ix + 2, iy + 2, mouseX, mouseY);
			int bx = ix + ICON + PAD;
			drawBody(g, bx, y + PAD, x + width - PAD - bx, mouseX, mouseY);
			if (faded) Draw.rect(g, x + 1, y + 1, width - 2, height - 2, Colors.withAlpha(t.panel(), 0x90));
		}

		/** Draws the text part; {@code (bx, by)} is its top left corner and {@code bw} its width. */
		protected abstract void drawBody(GuiGraphicsExtractor g, int bx, int by, int bw, int mouseX, int mouseY);

		/** Text cut to {@code max} pixels. */
		protected void text(GuiGraphicsExtractor g, String s, int tx, int ty, int max, int color) {
			g.text(font(), fit(font(), s, max), tx, ty, color, false);
		}

		/** Text drawn right-aligned so it ends at {@code right}; returns its left edge. */
		protected int textRight(GuiGraphicsExtractor g, String s, int right, int ty, int color) {
			int w = font().width(s);
			g.text(font(), s, right - w, ty, color, false);
			return right - w;
		}

		/** A formatted name (keeps Hypixel's rarity colors), cut to {@code max} pixels. */
		protected void name(GuiGraphicsExtractor g, Component name, int tx, int ty, int max) {
			var font = font();
			if (font.width(name) <= max) {
				g.text(font, name, tx, ty, theme().text(), false);
				return;
			}
			var cut = font.substrByWidth(name, Math.max(0, max - font.width("...")));
			g.text(font, net.minecraft.locale.Language.getInstance().getVisualOrder(
				net.minecraft.network.chat.FormattedText.composite(cut, net.minecraft.network.chat.FormattedText.of("..."))), tx, ty, theme().text(), false);
		}
	}

	/** One line of the instant search results: an optional icon, a name and a right-aligned info text. */
	public static final class SuggestionRow extends UIComponent<SuggestionRow> {
		public static final int HEIGHT = 18;

		private final ItemStack icon;
		private final String name, info;
		private final int infoColor;
		private final Runnable onClick;

		public SuggestionRow(ItemStack icon, String name, String info, int infoColor, int width, Runnable onClick) {
			this.icon = icon;
			this.name = name;
			this.info = info;
			this.infoColor = infoColor;
			this.onClick = onClick;
			this.width = width;
			this.height = HEIGHT;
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
			if (hovered) Draw.rect(g, x, y, width, height, Colors.withAlpha(t.accent(), 0x30));
			int tx = x + 3;
			if (icon != null && !icon.isEmpty()) {
				g.item(icon, x + 1, y + 1);
				tx = x + 21;
			}
			int iw = font().width(info);
			g.text(font(), info, x + width - 4 - iw, y + 5, infoColor, false);
			g.text(font(), fit(font(), name, x + width - 10 - iw - tx), tx, y + 5, hovered ? t.text() : Colors.lerp(t.text(), t.textMuted(), 0.2f), false);
		}
	}
}
