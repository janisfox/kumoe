package dev.janisfox.ui.widget;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleFunction;

import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Themed multi-series line chart with auto-ranged axes and a hover crosshair that shows the value of every series
 * at the pointer.
 *
 * <pre>{@code
 * LineChart chart = new LineChart().size(360, 160);
 * chart.setSeries(List.of(
 *     new LineChart.Series("Buy", 0, times, buyPrices),     // color 0 = automatic from the theme
 *     new LineChart.Series("Sell", 0, times, sellPrices)));
 * chart.setEmptyText("Loading...");                         // shown while there is no data
 * }</pre>
 *
 * X values are epoch milliseconds by default (see {@link #xFormat} for other units). Points of a series must be
 * sorted by x. Y labels use short coin formatting ({@code 1.23k}, {@code 4.5M}); override with {@link #yFormat}.
 * Series colors are taken from the theme (accent, success, danger, muted) unless given explicitly.
 */
public class LineChart extends UIComponent<LineChart> {
	/**
	 * One line.
	 *
	 * @param name  legend text
	 * @param color ARGB color, or 0 to pick one from the theme by series index
	 * @param xs    x values, ascending
	 * @param ys    y values, same length as {@code xs}
	 */
	public record Series(String name, int color, double[] xs, double[] ys) {
		public int size() {
			return Math.min(xs.length, ys.length);
		}
	}

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d").withZone(ZoneId.systemDefault());
	private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("MMM d HH:mm").withZone(ZoneId.systemDefault());

	private static final int PAD_TOP = 14, PAD_BOTTOM = 12, PAD_RIGHT = 6, GRID_LINES = 4;

	private List<Series> series = List.of();
	private String emptyText = "No data";
	private DoubleFunction<String> yFormat = LineChart::shortCoins;
	private DoubleFunction<String> xFormat;
	private DoubleFunction<String> xAxisFormat;

	// Cached ranges, recomputed in setSeries.
	private double minX, maxX, minY, maxY;

	public LineChart() {
		this.width = 300;
		this.height = 140;
	}

	// ---------------------------------------------------------------- configuration

	/** Replaces the data. Series with fewer than one point are ignored. Safe to call every frame (cheap). */
	public LineChart setSeries(List<Series> newSeries) {
		List<Series> list = new ArrayList<>(newSeries.size());
		for (Series s : newSeries) if (s.size() > 0) list.add(s);
		this.series = List.copyOf(list);
		minX = Double.POSITIVE_INFINITY;
		maxX = Double.NEGATIVE_INFINITY;
		minY = Double.POSITIVE_INFINITY;
		maxY = Double.NEGATIVE_INFINITY;
		for (Series s : series) {
			for (int i = 0; i < s.size(); i++) {
				minX = Math.min(minX, s.xs[i]);
				maxX = Math.max(maxX, s.xs[i]);
				minY = Math.min(minY, s.ys[i]);
				maxY = Math.max(maxY, s.ys[i]);
			}
		}
		if (series.isEmpty()) return this;
		double span = maxY - minY;
		double pad = span > 0 ? span * 0.08 : Math.max(1, Math.abs(maxY) * 0.05);
		minY -= pad;
		maxY += pad;
		return this;
	}

	public boolean hasData() {
		return !series.isEmpty();
	}

	/** Text centered in the chart while there is no data, e.g. "Loading..." or an error message. */
	public LineChart setEmptyText(String text) {
		this.emptyText = text == null ? "" : text;
		return this;
	}

	/** Formats y values for axis labels and the hover readout. */
	public LineChart yFormat(DoubleFunction<String> format) {
		this.yFormat = format;
		return this;
	}

	/**
	 * Formats x values for axis labels and the hover readout. The default treats x as epoch milliseconds and prints
	 * times or dates depending on the visible span.
	 */
	public LineChart xFormat(DoubleFunction<String> format) {
		this.xFormat = format;
		this.xAxisFormat = format;
		return this;
	}

	// ---------------------------------------------------------------- formatting helpers

	/** {@code 950}, {@code 1.23k}, {@code 45.6k}, {@code 1.2M}, {@code 3.4B}; used for axis labels. */
	public static String shortCoins(double v) {
		double a = Math.abs(v);
		if (a >= 1e9) return trim(v / 1e9) + "B";
		if (a >= 1e6) return trim(v / 1e6) + "M";
		if (a >= 1e3) return trim(v / 1e3) + "k";
		if (a >= 100) return String.format(Locale.ROOT, "%.0f", v);
		if (a >= 10) return trim(v);
		return String.format(Locale.ROOT, "%.2f", v);
	}

	private static String trim(double v) {
		double a = Math.abs(v);
		String s = String.format(Locale.ROOT, a >= 100 ? "%.0f" : a >= 10 ? "%.1f" : "%.2f", v);
		if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
		return s;
	}

	private String formatX(double x, boolean axis) {
		DoubleFunction<String> f = axis ? xAxisFormat : xFormat;
		if (f != null) return f.apply(x);
		Instant t = Instant.ofEpochMilli((long) x);
		if (!axis) return FULL.format(t);
		return maxX - minX < 2 * 86_400_000d ? TIME.format(t) : DAY.format(t);
	}

	private int seriesColor(Series s, int index) {
		if (s.color != 0) return s.color;
		Theme t = theme();
		return switch (index % 4) {
			case 0 -> t.accent();
			case 1 -> t.success();
			case 2 -> t.danger();
			default -> t.textMuted();
		};
	}

	// ---------------------------------------------------------------- drawing

	private double[] niceTicks() {
		double range = maxY - minY;
		double rough = range / GRID_LINES;
		double mag = Math.pow(10, Math.floor(Math.log10(rough)));
		double norm = rough / mag;
		double step = (norm < 1.5 ? 1 : norm < 3.5 ? 2 : norm < 7.5 ? 5 : 10) * mag;
		double first = Math.ceil(minY / step) * step;
		int n = (int) Math.floor((maxY - first) / step) + 1;
		double[] ticks = new double[Math.max(0, n)];
		for (int i = 0; i < ticks.length; i++) ticks[i] = first + i * step;
		return ticks;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		Draw.box(g, x, y, width, height, t.panel(), t.border());

		if (series.isEmpty() || !(maxX >= minX)) {
			g.centeredText(font(), emptyText, x + width / 2, y + (height - font().lineHeight) / 2, t.textMuted());
			return;
		}

		double[] ticks = niceTicks();
		String[] tickLabels = new String[ticks.length];
		int labelW = 0;
		for (int i = 0; i < ticks.length; i++) {
			tickLabels[i] = yFormat.apply(ticks[i]);
			labelW = Math.max(labelW, font().width(tickLabels[i]));
		}
		int px = x + labelW + 8;
		int py = y + PAD_TOP;
		int pw = width - (px - x) - PAD_RIGHT;
		int ph = height - PAD_TOP - PAD_BOTTOM;
		if (pw < 10 || ph < 10) return;

		// Grid and y labels.
		for (int i = 0; i < ticks.length; i++) {
			int ly = yPos(ticks[i], py, ph);
			Draw.rect(g, px, ly, pw, 1, Colors.withAlpha(t.border(), 0x90));
			g.text(font(), tickLabels[i], px - 3 - font().width(tickLabels[i]), ly - font().lineHeight / 2, t.textMuted(), false);
		}
		// X labels: start, middle, end.
		for (int i = 0; i < 3; i++) {
			String label = formatX(minX + (maxX - minX) * i / 2.0, true);
			int lw = font().width(label);
			int lx = i == 0 ? px : i == 1 ? px + pw / 2 - lw / 2 : px + pw - lw;
			g.text(font(), label, lx, y + height - font().lineHeight - 1, t.textMuted(), false);
		}
		Draw.rect(g, px, py + ph, pw, 1, t.border());

		// Legend (top left).
		int lgx = px;
		for (int i = 0; i < series.size(); i++) {
			Series s = series.get(i);
			if (s.name == null || s.name.isEmpty()) continue;
			Draw.rect(g, lgx, y + 5, 6, 6, seriesColor(s, i));
			g.text(font(), s.name, lgx + 9, y + 3, t.text(), false);
			lgx += 9 + font().width(s.name) + 10;
		}

		// Lines: one filled vertical span per pixel column keeps steep segments connected.
		for (int si = 0; si < series.size(); si++) {
			Series s = series.get(si);
			int color = seriesColor(s, si);
			int n = s.size();
			int prevPx = Integer.MIN_VALUE, prevPy = 0;
			for (int i = 0; i < n; i++) {
				int cx = xPos(s.xs[i], px, pw), cy = yPos(s.ys[i], py, ph);
				if (i == 0) {
					Draw.rect(g, cx, cy, 1, 1, color);
				} else {
					segment(g, prevPx, prevPy, cx, cy, color);
				}
				prevPx = cx;
				prevPy = cy;
			}
		}

		// Hover crosshair.
		if (hovered && mouseX >= px && mouseX < px + pw && mouseY >= py && mouseY < py + ph) {
			double hx = minX + (mouseX - px) / (double) Math.max(1, pw - 1) * (maxX - minX);
			drawCrosshair(g, t, hx, px, py, pw, ph, mouseX);
		}
	}

	private static void segment(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		if (x1 <= x0) {
			Draw.rect(g, x1, Math.min(y0, y1), 1, Math.abs(y1 - y0) + 1, color);
			return;
		}
		int prevY = y0;
		for (int cx = x0; cx <= x1; cx++) {
			int cy = Math.round(y0 + (y1 - y0) * (cx - x0) / (float) (x1 - x0));
			int top = Math.min(prevY, cy), bottom = Math.max(prevY, cy);
			Draw.rect(g, cx, top, 1, bottom - top + 1, color);
			prevY = cy;
		}
	}

	private void drawCrosshair(GuiGraphicsExtractor g, Theme t, double hx, int px, int py, int pw, int ph, int mouseX) {
		Draw.rect(g, mouseX, py, 1, ph, Colors.withAlpha(t.textMuted(), 0xA0));
		List<String> lines = new ArrayList<>(series.size() + 1);
		List<Integer> colors = new ArrayList<>(series.size() + 1);
		lines.add(formatX(hx, false));
		colors.add(t.textMuted());
		for (int si = 0; si < series.size(); si++) {
			Series s = series.get(si);
			int i = nearest(s, hx);
			int color = seriesColor(s, si);
			int cx = xPos(s.xs[i], px, pw), cy = yPos(s.ys[i], py, ph);
			Draw.rect(g, cx - 2, cy - 2, 5, 5, t.panel());
			Draw.rect(g, cx - 1, cy - 1, 3, 3, color);
			String name = s.name == null || s.name.isEmpty() ? "" : s.name + ": ";
			lines.add(name + yFormat.apply(s.ys[i]));
			colors.add(color);
		}
		int w = 0;
		for (String l : lines) w = Math.max(w, font().width(l));
		int bw = w + 8, bh = lines.size() * (font().lineHeight + 1) + 6;
		int bx = mouseX + 8 + bw > x + width ? mouseX - 8 - bw : mouseX + 8;
		int by = Math.clamp((long) py + 2, py, Math.max(py, y + height - bh - 1));
		Draw.box(g, bx, by, bw, bh, t.panelHeader() | 0xFF000000, t.border());
		for (int i = 0; i < lines.size(); i++) {
			g.text(font(), lines.get(i), bx + 4, by + 3 + i * (font().lineHeight + 1), colors.get(i), false);
		}
	}

	private static int nearest(Series s, double x) {
		int lo = 0, hi = s.size() - 1;
		while (lo < hi) {
			int mid = (lo + hi) >>> 1;
			if (s.xs[mid] < x) lo = mid + 1;
			else hi = mid;
		}
		if (lo > 0 && Math.abs(s.xs[lo - 1] - x) <= Math.abs(s.xs[lo] - x)) return lo - 1;
		return lo;
	}

	private int xPos(double v, int px, int pw) {
		double span = maxX - minX;
		return px + (span <= 0 ? pw / 2 : (int) Math.round((v - minX) / span * (pw - 1)));
	}

	private int yPos(double v, int py, int ph) {
		double span = maxY - minY;
		return py + ph - 1 - (span <= 0 ? ph / 2 : (int) Math.round((v - minY) / span * (ph - 1)));
	}
}
