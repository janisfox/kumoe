package dev.janisfox.market;

import java.util.List;

import dev.janisfox.market.RecipeFlips.Entry;
import dev.janisfox.market.RecipeFlips.Mode;
import dev.janisfox.market.RecipeFlips.Sort;
import dev.janisfox.price.Prices;
import dev.janisfox.repo.Repo;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.TextField;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * {@code /kumoe flips craft|forge|npc}: crafts, Forge recipes and NPC shop offers that sell for more than their
 * inputs ({@link RecipeFlips}). Switch the mode and sort at the top, filter by weekly volume and maximum cost. Click a
 * row for the output's price history.
 */
public final class RecipeFlipsScreen extends UIScreen {
	private static final int W = 460, LIST_H = 190, ROW_H = 12;
	private static final int[] COLS = {0, 160, 220, 280, 335, 375, 420};

	private Mode mode;
	private Sort sort = Sort.PROFIT;
	private final TextField minVolume = new TextField().placeholder("Min volume").width(80);
	private final TextField maxCost = new TextField().placeholder("Max cost").width(80);
	private final Box list = Box.column().gap(0).scrollable().size(W, LIST_H).padding(2);
	private String builtKey = "";

	public RecipeFlipsScreen(Mode mode, Screen parent) {
		super(Component.literal("Recipe flips"), parent);
		this.mode = mode;
		if (mode == Mode.FORGE || mode == Mode.KAT) sort = Sort.PER_HOUR;
		if (mode == Mode.AUCTION) Prices.wantAverages();
		minVolume.setText(defaultVolume(mode));
		BazaarData.refresh(false);
		Prices.refresh(false);
		Repo.refresh(false);
	}

	private Button modeButton(Mode m) {
		return new Button(m.label, b -> {
			Mode previous = mode;
			mode = m;
			if ((previous == Mode.AUCTION) != (m == Mode.AUCTION)) minVolume.setText(defaultVolume(m));
			if (m == Mode.AUCTION) Prices.wantAverages();
			if (m == Mode.FORGE || m == Mode.KAT) sort = Sort.PER_HOUR;
			else if (sort == Sort.PER_HOUR) sort = Sort.PROFIT;
			builtKey = "";
		}).text(() -> Component.literal(mode == m ? "§l" + m.label : m.label)).size(58, 18);
	}

	/** Weekly Bazaar volume from the settings, or a few sales per day for auction flips. */
	private static String defaultVolume(Mode m) {
		return m == Mode.AUCTION ? "3" : String.valueOf(MarketSettings.MIN_VOLUME.get());
	}

	private Button sortButton(Sort s) {
		return new Button(s.label, b -> {
			sort = s;
			builtKey = "";
		}).text(() -> Component.literal(sort == s ? "§l" + s.label : s.label)).size(64, 18);
	}

	@Override
	protected UIComponent<?> build() {
		builtKey = "";
		Box modes = Box.row().gap(4).add(new Label("Type").color(() -> dev.janisfox.ui.Theme.current.textMuted()),
			modeButton(Mode.CRAFT), modeButton(Mode.FORGE), modeButton(Mode.NPC), modeButton(Mode.KAT), modeButton(Mode.AUCTION));
		Box sorts = Box.row().gap(4).add(new Label("Sort").color(() -> dev.janisfox.ui.Theme.current.textMuted()),
			sortButton(Sort.PROFIT), sortButton(Sort.MARGIN), sortButton(Sort.PER_HOUR), sortButton(Sort.VOLUME));
		Box filters = Box.row().gap(4).add(minVolume, maxCost);
		Label status = new Label(() -> Component.literal(statusText())).color(() -> dev.janisfox.ui.Theme.current.textMuted());
		return new Panel("Recipe flips")
			.padding(8)
			.gap(5)
			.add(modes, sorts, filters, new Header(), list, status);
	}

	private String statusText() {
		if (!Repo.ready()) return Repo.error() != null ? "Could not load the item repo: " + Repo.error() : "Loading item repo...";
		if (!BazaarData.isLoaded()) return BazaarData.error() != null ? "Could not load the Bazaar: " + BazaarData.error() : "Loading Bazaar data...";
		String base = "Tax " + String.format("%.2f", MarketSettings.TAX.get()) + "%. Inputs at instant buy, ";
		return switch (mode) {
			case CRAFT -> base + "output at sell offer. Volume filter applies to Bazaar outputs.";
			case FORGE -> base + "output at sell offer / auction price. Times ignore Quick Forge.";
			case NPC -> base + "output at instant sell. Click a row for its price history.";
			case KAT -> "Pet and items at their current price, upgraded pet at its auction price. Times ignore Kat flowers.";
			case AUCTION -> Prices.lowestBins().isEmpty()
				? "Loading auction prices and averages..."
				: "Lowest BIN vs. 3-day average after listing and claim tax. Volume = sales per day. Prices move: check before buying.";
		};
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		refreshRows();
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	private void refreshRows() {
		String key = mode + "|" + sort + "|" + BazaarData.stamp() + "|" + Prices.stamp() + "|" + Repo.version() + "|"
			+ minVolume.getText() + "|" + maxCost.getText();
		if (key.equals(builtKey)) return;
		builtKey = key;
		double vol = parse(minVolume.getText()), mc = parse(maxCost.getText());
		List<Entry> top = RecipeFlips.top(mode, sort, Double.isNaN(vol) ? 0 : (long) vol, Double.isNaN(mc) ? 0 : mc,
			MarketSettings.TOP_N.get());
		list.clear();
		list.scrollTo(0);
		for (Entry e : top) list.add(new Row(e));
	}

	private static double parse(String s) {
		return s.isBlank() ? Double.NaN : TextUtil.parseNumber(s);
	}

	/** Column titles. */
	private final class Header extends UIComponent<Header> {
		Header() {
			this.width = W;
			this.height = 11;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			int c = theme().textMuted();
			boolean timed = mode == Mode.FORGE || mode == Mode.KAT;
			String[] titles = {"Item", mode == Mode.AUCTION ? "Lowest BIN" : "Cost", mode == Mode.AUCTION ? "Avg (taxed)" : "Sells for",
				"Profit", "%", timed ? "Time" : mode == Mode.AUCTION ? "Sales/day" : "Vol/wk",
				timed ? "Profit/h" : mode == Mode.NPC ? "NPC" : ""};
			for (int i = 0; i < titles.length; i++) g.text(font(), titles[i], x + 4 + COLS[i], y + 1, c, false);
		}
	}

	private final class Row extends UIComponent<Row> {
		private final Entry entry;
		private final String[] vals;

		Row(Entry e) {
			this.entry = e;
			this.width = W - 10;
			this.height = ROW_H;
			String name = e.count() > 1 ? e.count() + "x " + e.name() : e.name();
			boolean timed = mode == Mode.FORGE || mode == Mode.KAT;
			String last = switch (mode) {
				case FORGE, KAT -> TextUtil.formatCoinsShort(e.perHour());
				case NPC -> e.source();
				case CRAFT, AUCTION -> "";
			};
			this.vals = new String[] {
				name,
				TextUtil.formatCoinsShort(e.cost()),
				TextUtil.formatCoinsShort(e.revenue()),
				TextUtil.formatCoinsShort(e.profit()),
				String.format("%.0f", e.marginPct()),
				timed ? duration(e.seconds()) : TextUtil.formatCoinsShort(e.volume()),
				last};
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			if (button != 0) return false;
			boolean bazaar = BazaarData.get(entry.output()) != null;
			Minecraft.getInstance().gui.setScreen(new PriceScreen(entry.output(), bazaar, RecipeFlipsScreen.this));
			return true;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			var t = theme();
			if (hovered) Draw.rect(g, x, y, width, height, Colors.withAlpha(t.accent(), 0x30));
			int ty = y + 2;
			for (int i = 0; i < vals.length; i++) {
				int limit = i + 1 < COLS.length ? COLS[i + 1] - COLS[i] - 6 : width - COLS[i] - 6;
				String s = font().plainSubstrByWidth(vals[i], Math.max(10, limit));
				int color = i == 3 ? t.accent() : i == 0 ? t.text() : t.textMuted();
				g.text(font(), s, x + 4 + COLS[i], ty, color, false);
			}
		}
	}

	private static String duration(long seconds) {
		if (seconds <= 0) return "-";
		long h = seconds / 3600, m = seconds % 3600 / 60;
		if (h >= 24) return (h / 24) + "d " + (h % 24) + "h";
		return h > 0 ? h + "h " + m + "m" : m + "m";
	}
}
