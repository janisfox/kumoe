package dev.janisfox.tablist;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Draws the tab list as cards instead of the vanilla four columns. Cards flow top to bottom, then left to right,
 * and the whole block is centered at the top of the screen. The layout is rebuilt only when the widgets, the
 * settings or the screen size change, so a frame allocates nothing.
 */
final class CompactTabList {
	private static final int PAD = 5;
	private static final int GAP = 4;
	private static final int TOP = 8;
	/** Lines that carry no information: {@code "None"}, {@code "Not active"}, {@code "No pet"}. */
	private static final Pattern BORING = Pattern.compile("^(?:None|Not active|Inactive|N/A|No [\\w ]+|\\?+|-+)$", Pattern.CASE_INSENSITIVE);

	private record Card(int x, int y, int w, int h, FormattedCharSequence title, FormattedCharSequence[] lines) {}

	private static Card[] cards = new Card[0];
	private static int builtVersion = -1;
	private static int builtW = -1, builtH = -1;
	private static List<String> builtHidden;
	private static boolean builtPlayers, builtBoring;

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
		List<String> hidden = TabListModule.HIDDEN.get();
		if (builtVersion != TabWidgets.version() || builtW != screenWidth || builtH != screenHeight
			|| builtHidden != hidden || builtPlayers != players || builtBoring != boring) {
			builtVersion = TabWidgets.version();
			builtW = screenWidth;
			builtH = screenHeight;
			builtHidden = hidden;
			builtPlayers = players;
			builtBoring = boring;
			cards = layout(all, players, boring, hidden, screenWidth, screenHeight);
		}

		Font font = Minecraft.getInstance().font;
		Theme t = TabListModule.OWN_OPACITY.get()
			? Theme.base.withOpacity(TabListModule.BACKGROUND_OPACITY.get() / 100f, TabListModule.BORDER_OPACITY.get() / 100f)
			: Theme.current;
		int lh = font.lineHeight;
		for (Card c : cards) {
			Draw.rect(g, c.x, c.y, c.w, c.h, t.panel());
			Draw.border(g, c.x, c.y, c.w, c.h, t.border());
			int ty = c.y + PAD;
			if (c.title != null) {
				g.text(font, c.title, c.x + PAD, ty, t.accent(), false);
				ty += lh + 1;
				Draw.rect(g, c.x + PAD, ty, c.w - PAD * 2, 1, t.border());
				ty += 3;
			}
			for (FormattedCharSequence line : c.lines) {
				g.text(font, line, c.x + PAD, ty, t.text(), false);
				ty += lh + 1;
			}
		}
		return true;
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

	private static Card[] layout(List<TabWidget> all, boolean players, boolean boring, List<String> hidden,
		int screenWidth, int screenHeight) {
		Font font = Minecraft.getInstance().font;
		int lh = font.lineHeight;
		int maxHeight = Math.max(60, screenHeight - TOP * 2);

		List<TabWidget> visible = new ArrayList<>();
		for (TabWidget w : all) if (shown(w, players, boring, hidden)) visible.add(w);

		int n = visible.size();
		int[] w = new int[n], h = new int[n];
		FormattedCharSequence[] titles = new FormattedCharSequence[n];
		FormattedCharSequence[][] lines = new FormattedCharSequence[n][];
		for (int i = 0; i < n; i++) {
			TabWidget tw = visible.get(i);
			int width = 0;
			if (!tw.title().isEmpty()) {
				titles[i] = Component.literal(tw.title()).getVisualOrderText();
				width = font.width(titles[i]);
			}
			lines[i] = new FormattedCharSequence[tw.lines().size()];
			for (int j = 0; j < lines[i].length; j++) {
				lines[i][j] = tw.lines().get(j).getVisualOrderText();
				width = Math.max(width, font.width(lines[i][j]));
			}
			w[i] = width + PAD * 2;
			h[i] = PAD * 2 + lines[i].length * (lh + 1) - 1 + (titles[i] != null ? lh + 4 : 0);
		}

		// Assign columns: fill a column until the next card would not fit.
		int[] col = new int[n], y = new int[n];
		List<Integer> colWidth = new ArrayList<>();
		int cy = 0, cw = 0, column = 0;
		for (int i = 0; i < n; i++) {
			if (cy > 0 && cy + h[i] > maxHeight) {
				colWidth.add(cw);
				column++;
				cy = 0;
				cw = 0;
			}
			col[i] = column;
			y[i] = TOP + cy;
			cy += h[i] + GAP;
			cw = Math.max(cw, w[i]);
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
			out[i] = new Card(colX[col[i]], y[i], colWidth.get(col[i]), h[i], titles[i], lines[i]);
		}
		return out;
	}
}
