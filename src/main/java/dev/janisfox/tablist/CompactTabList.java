package dev.janisfox.tablist;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import dev.janisfox.mixin.scoreboard.PlayerTabOverlayAccessor;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Draws the SkyBlock tab list in one of two {@link TabListModule.Layout layouts}:
 * <ul>
 *   <li>{@code CARDS}: one card per widget; cards flow top to bottom, then left to right, centered at the top.</li>
 *   <li>{@code PANEL}: like the vanilla tab list, a block at the top with the server's header and footer and the
 *       widgets in columns, as short as the screen width allows; header, footer and every widget are separate
 *       cards.</li>
 * </ul>
 * The layout is rebuilt only when the widgets, the settings or the screen size change, so a frame allocates nothing.
 */
final class CompactTabList {
	private static final int PAD = 5;
	private static final int GAP = 4;
	private static final int TOP = 8;
	/** Lines that carry no information: {@code "None"}, {@code "Not active"}, {@code "No pet"}. */
	private static final Pattern BORING = Patterns.compile("tablist.CompactTabList.BORING", "^(?:None|Not active|Inactive|N/A|No [\\w ]+|\\?+|-+)$", Pattern.CASE_INSENSITIVE);

	private record Card(int x, int y, int w, int h, FormattedCharSequence title, FormattedCharSequence[] lines) {}

	/** Panel layout extras: the header and footer cards ({@code x}, {@code w} shared, height 0 when absent). */
	private record Frame(int x, int w, FormattedCharSequence[] header, int[] headerW, int headerY, int headerH,
		FormattedCharSequence[] footer, int[] footerW, int footerY, int footerH) {}

	private static Card[] cards = new Card[0];
	private static Frame frame;
	private static int builtVersion = -1;
	private static int builtW = -1, builtH = -1;
	private static List<String> builtHidden;
	private static boolean builtPlayers, builtBoring, builtExtras;
	private static TabListModule.Layout builtLayout;
	private static Component builtHeader, builtFooter;

	private CompactTabList() {}

	static void init() {}

	/** True when this replaced the vanilla tab list for this frame. */
	static boolean render(GuiGraphicsExtractor g, int screenWidth) {
		if (!TabListModule.COMPACT.isEnabled() || !SkyBlock.inSkyBlock()) return false;
		List<TabWidget> all = TabWidgets.all();
		if (all.isEmpty()) return false;

		int screenHeight = g.guiHeight();
		boolean players = TabListModule.SHOW_PLAYERS.get();
		boolean boring = TabListModule.HIDE_BORING.get();
		boolean untitled = TabListModule.HIDE_UNTITLED.get();
		boolean extras = !untitled;
		List<String> hidden = TabListModule.HIDDEN.get();
		TabListModule.Layout layout = TabListModule.LAYOUT.get();
		PlayerTabOverlayAccessor tab = (PlayerTabOverlayAccessor) Minecraft.getInstance().gui.hud.getTabList();
		Component header = layout == TabListModule.Layout.PANEL && extras ? tab.kumoe$header() : null;
		Component footer = layout == TabListModule.Layout.PANEL && extras ? tab.kumoe$footer() : null;
		if (builtVersion != TabWidgets.version() || builtW != screenWidth || builtH != screenHeight
			|| builtHidden != hidden || builtPlayers != players || builtBoring != boring || builtLayout != layout
			|| builtExtras != extras || header != builtHeader || footer != builtFooter) {
			builtVersion = TabWidgets.version();
			builtW = screenWidth;
			builtH = screenHeight;
			builtHidden = hidden;
			builtPlayers = players;
			builtBoring = boring;
			builtLayout = layout;
			builtExtras = extras;
			builtHeader = header;
			builtFooter = footer;
			List<TabWidget> visible = new ArrayList<>();
			for (TabWidget w : all) if (shown(w, players, boring, hidden)) visible.add(w);
			// the panel's top-aligned block only keeps titled widgets; untitled text shows as its header / footer
			if (untitled || layout == TabListModule.Layout.PANEL) visible.removeIf(w -> w.title().isEmpty() && !w.players());
			if (layout == TabListModule.Layout.PANEL) {
				layoutPanel(visible, header, footer, screenWidth, screenHeight);
			} else {
				frame = null;
				cards = layoutCards(visible, screenWidth, screenHeight);
			}
		}

		Font font = Minecraft.getInstance().font;
		Theme t = TabListModule.OWN_OPACITY.get()
			? Theme.base.withOpacity(TabListModule.BACKGROUND_OPACITY.get() / 100f, TabListModule.BORDER_OPACITY.get() / 100f)
			: Theme.hud;
		if (frame != null) drawPanel(g, font, t);
		else drawCards(g, font, t);
		return true;
	}

	private static void drawCards(GuiGraphicsExtractor g, Font font, Theme t) {
		for (Card c : cards) card(g, font, t, c);
	}

	private static void card(GuiGraphicsExtractor g, Font font, Theme t, Card c) {
		Draw.rect(g, c.x, c.y, c.w, c.h, t.panel());
		if (c.title != null) Draw.rect(g, c.x, c.y, c.w, PAD + font.lineHeight + 1, t.panelHeader());
		Draw.border(g, c.x, c.y, c.w, c.h, t.border());
		drawContent(g, font, t, c, c.x + PAD, c.y + PAD, c.w - PAD * 2);
	}

	private static void drawPanel(GuiGraphicsExtractor g, Font font, Theme t) {
		Frame f = frame;
		textCard(g, font, t, f.x, f.w, f.header, f.headerW, f.headerY, f.headerH);
		drawCards(g, font, t);
		textCard(g, font, t, f.x, f.w, f.footer, f.footerW, f.footerY, f.footerH);
	}

	/** Header or footer: centered lines on a card of their own. */
	private static void textCard(GuiGraphicsExtractor g, Font font, Theme t, int x, int w, FormattedCharSequence[] lines,
		int[] widths, int y, int h) {
		if (lines.length == 0) return;
		Draw.rect(g, x, y, w, h, t.panel());
		Draw.border(g, x, y, w, h, t.border());
		int lh = font.lineHeight + 1;
		for (int i = 0; i < lines.length; i++) g.text(font, lines[i], x + (w - widths[i]) / 2, y + PAD + i * lh, t.text(), false);
	}

	/** Title (accent, underlined) and lines of one widget at {@code (x, y)}, {@code w} wide. */
	private static void drawContent(GuiGraphicsExtractor g, Font font, Theme t, Card c, int x, int y, int w) {
		int lh = font.lineHeight;
		int ty = y;
		if (c.title != null) {
			g.text(font, c.title, x, ty, t.accent(), false);
			ty += lh + 1;
			Draw.rect(g, x, ty, w, 1, t.border());
			ty += 3;
		}
		for (FormattedCharSequence line : c.lines) {
			g.text(font, line, x, ty, t.text(), false);
			ty += lh + 1;
		}
	}

	private static boolean shown(TabWidget w, boolean players, boolean boring, List<String> hidden) {
		if (w.players()) return players;
		if (w.lines().isEmpty()) return false;
		for (String h : hidden) if (w.titled(h)) return false;
		if (boring) {
			boolean allBoring = true;
			for (String p : w.plain()) {
				if (!BORING.matcher(p).matches()) {
					allBoring = false;
					break;
				}
			}
			if (allBoring) return false;
		}
		return true;
	}

	/** Measured widget: inner width / height and draw-ready text. */
	private record Measured(int w, int h, FormattedCharSequence title, FormattedCharSequence[] lines) {}

	private static List<Measured> measure(List<TabWidget> visible) {
		Font font = Minecraft.getInstance().font;
		int lh = font.lineHeight;
		List<Measured> out = new ArrayList<>(visible.size());
		for (TabWidget tw : visible) {
			int width = 0;
			FormattedCharSequence title = null;
			if (!tw.title().isEmpty()) {
				title = Component.literal(tw.title()).getVisualOrderText();
				width = font.width(title);
			}
			FormattedCharSequence[] lines = new FormattedCharSequence[tw.lines().size()];
			for (int j = 0; j < lines.length; j++) {
				lines[j] = tw.lines().get(j).getVisualOrderText();
				width = Math.max(width, font.width(lines[j]));
			}
			int h = lines.length * (lh + 1) - 1 + (title != null ? lh + 4 : 0);
			out.add(new Measured(width, Math.max(h, 0), title, lines));
		}
		return out;
	}

	private static Card[] layoutCards(List<TabWidget> visible, int screenWidth, int screenHeight) {
		int maxHeight = Math.max(60, screenHeight - TOP * 2);
		List<Measured> m = measure(visible);
		int n = m.size();

		// Assign columns: fill a column until the next card would not fit.
		int[] col = new int[n], y = new int[n];
		List<Integer> colWidth = new ArrayList<>();
		int cy = 0, cw = 0, column = 0;
		for (int i = 0; i < n; i++) {
			int h = m.get(i).h + PAD * 2;
			if (cy > 0 && cy + h > maxHeight) {
				colWidth.add(cw);
				column++;
				cy = 0;
				cw = 0;
			}
			col[i] = column;
			y[i] = TOP + cy;
			cy += h + GAP;
			cw = Math.max(cw, m.get(i).w + PAD * 2);
		}
		colWidth.add(cw);

		int total = GAP * (colWidth.size() - 1);
		for (int c : colWidth) total += c;
		int[] colX = new int[colWidth.size()];
		int x = Math.max(2, (screenWidth - total) / 2);
		for (int c = 0; c < colX.length; c++) {
			colX[c] = x;
			x += colWidth.get(c) + GAP;
		}

		Card[] out = new Card[n];
		for (int i = 0; i < n; i++) {
			Measured mi = m.get(i);
			out[i] = new Card(colX[col[i]], y[i], colWidth.get(col[i]), mi.h + PAD * 2, mi.title, mi.lines);
		}
		return out;
	}

	/**
	 * Vanilla-like block at the top: the header card, the widget cards in columns, the footer card. Columns are made as
	 * short as possible while everything still fits the screen width, so the list stays compact like the vanilla one.
	 */
	private static void layoutPanel(List<TabWidget> visible, Component header, Component footer, int sw, int sh) {
		Font font = Minecraft.getInstance().font;
		int lh = font.lineHeight + 1;
		List<Measured> m = measure(visible);
		int n = m.size();

		FormattedCharSequence[] head = split(font, header, sw - 40);
		FormattedCharSequence[] foot = split(font, footer, sw - 40);
		int[] headW = widths(font, head), footW = widths(font, foot);
		int headH = head.length == 0 ? 0 : head.length * lh - 1 + PAD * 2;
		int footH = foot.length == 0 ? 0 : foot.length * lh - 1 + PAD * 2;
		int maxBody = Math.max(40, sh - TOP * 2 - (headH > 0 ? headH + GAP : 0) - (footH > 0 ? footH + GAP : 0));

		// card sizes
		int[] cw = new int[n], ch = new int[n];
		int tallest = 0, sum = 0;
		for (int i = 0; i < n; i++) {
			cw[i] = m.get(i).w + PAD * 2;
			ch[i] = m.get(i).h + PAD * 2;
			tallest = Math.max(tallest, ch[i]);
			sum += ch[i] + GAP;
		}
		// Find the shortest column height (widest block) that still fits the screen width.
		int[] col = new int[n], y = new int[n];
		List<Integer> colWidth = new ArrayList<>();
		int bodyH = Math.min(maxBody, Math.max(tallest, 1));
		int maxW = sw - 16;
		while (true) {
			colWidth.clear();
			int cy = 0, width = 0, column = 0, used = 0;
			for (int i = 0; i < n; i++) {
				if (cy > 0 && cy + ch[i] > bodyH) {
					colWidth.add(width);
					column++;
					cy = 0;
					width = 0;
				}
				col[i] = column;
				y[i] = cy;
				cy += ch[i] + GAP;
				used = Math.max(used, cy - GAP);
				width = Math.max(width, cw[i]);
			}
			colWidth.add(width);
			int total = GAP * (colWidth.size() - 1);
			for (int c : colWidth) total += c;
			if (total <= maxW || bodyH >= maxBody || bodyH >= sum) {
				bodyH = Math.min(bodyH, Math.max(used, 1));
				break;
			}
			bodyH += 10;
		}

		int contentW = GAP * (colWidth.size() - 1);
		for (int c : colWidth) contentW += c;
		int w = Math.max(contentW, Math.max(max(headW), max(footW)) + PAD * 2);
		int px = Math.max(2, (sw - w) / 2);
		int headY = TOP;
		int bodyTop = headY + (headH > 0 ? headH + GAP : 0);
		int startX = px + (w - contentW) / 2;
		int[] colX = new int[colWidth.size()];
		int x = startX;
		for (int c = 0; c < colX.length; c++) {
			colX[c] = x;
			x += colWidth.get(c) + GAP;
		}

		Card[] out = new Card[n];
		for (int i = 0; i < n; i++) {
			Measured mi = m.get(i);
			out[i] = new Card(colX[col[i]], bodyTop + y[i], colWidth.get(col[i]), ch[i], mi.title, mi.lines);
		}
		cards = out;
		int footY = bodyTop + (n > 0 ? bodyH + GAP : 0);
		frame = new Frame(px, w, head, headW, headY, headH, foot, footW, footY, footH);
	}

	private static FormattedCharSequence[] split(Font font, Component c, int maxW) {
		if (c == null || c.getString().isBlank()) return new FormattedCharSequence[0];
		// split at line breaks, keeping each piece's style
		List<net.minecraft.network.chat.MutableComponent> lines = new ArrayList<>();
		lines.add(Component.empty());
		c.visit((style, text) -> {
			String[] parts = text.split("\n", -1);
			for (int i = 0; i < parts.length; i++) {
				if (i > 0) lines.add(Component.empty());
				if (!parts[i].isEmpty()) lines.getLast().append(Component.literal(parts[i]).withStyle(style));
			}
			return java.util.Optional.empty();
		}, net.minecraft.network.chat.Style.EMPTY);
		List<FormattedCharSequence> out = new ArrayList<>();
		for (Component line : lines) {
			if (line.getString().isBlank()) continue;
			out.addAll(font.split(line, maxW));
		}
		return out.toArray(new FormattedCharSequence[0]);
	}

	private static int[] widths(Font font, FormattedCharSequence[] lines) {
		int[] w = new int[lines.length];
		for (int i = 0; i < lines.length; i++) w[i] = font.width(lines[i]);
		return w;
	}

	private static int max(int[] a) {
		int m = 0;
		for (int v : a) m = Math.max(m, v);
		return m;
	}
}
