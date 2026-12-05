package dev.janisfox.market;

import java.util.List;

import dev.janisfox.market.Flips.Flip;
import dev.janisfox.market.Flips.Sort;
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
 * {@code /kumoe flips}: the best Bazaar flips, sortable by profit per hour, margin % or volume, with filters for
 * minimum weekly volume, maximum buy price and budget (the budget field is the highest buy price per unit you can
 * afford; the profit/h estimate itself uses the "Max coins per flip" setting). Click a row for its price history.
 */
public final class FlipsScreen extends UIScreen {
	private static final int W = 440, LIST_H = 190, ROW_H = 12;
	
	private Sort sort = Sort.PROFIT;
	private final TextField minVolume = new TextField().placeholder("Min volume").width(80);
	private final TextField maxPrice = new TextField().placeholder("Max price").width(80);
	private final TextField budget = new TextField().placeholder("Budget").width(80);
	private final Box list = Box.column().gap(0).scrollable().size(W, LIST_H).padding(2);
	private long builtStamp = -1;
	private String builtFilters = "";

	public FlipsScreen(Screen parent) {
		super(Component.literal("Flips"), parent);
		minVolume.setText(String.valueOf(MarketSettings.MIN_VOLUME.get()));
		BazaarData.refresh(false);
	}

	private Button sortButton(Sort s) {
		return new Button(s.label, b -> {
			sort = s;
			builtStamp = -1;
		}).text(() -> Component.literal(sort == s ? "§l" + s.label : s.label)).size(70, 18);
	}

	@Override
	protected UIComponent<?> build() {
		builtStamp = -1;
		Box sorts = Box.row().gap(4).add(new Label("Sort").color(() -> dev.janisfox.ui.Theme.current.textMuted()),
			sortButton(Sort.PROFIT), sortButton(Sort.MARGIN), sortButton(Sort.VOLUME));
		Box filters = Box.row().gap(4).add(minVolume, maxPrice, budget);
		Label status = new Label(() -> Component.literal(statusText())).color(() -> dev.janisfox.ui.Theme.current.textMuted());
		return new Panel("Bazaar flips")
			.padding(8)
			.gap(5)
			.add(sorts, filters, new Header(), list, status);
	}

	private String statusText() {
		if (!BazaarData.isLoaded()) return BazaarData.error() != null ? "Could not load the Bazaar: " + BazaarData.error() : "Loading Bazaar data...";
		return "Tax " + String.format("%.2f", MarketSettings.TAX.get()) + "%, budget "
			+ TextUtil.formatCoinsShort(MarketSettings.BUDGET.get()) + ", share " + MarketSettings.SHARE.get() + "%. Click a row for its price history.";
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		refreshRows();
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	private void refreshRows() {
		String filters = minVolume.getText() + "|" + maxPrice.getText() + "|" + budget.getText();
		if (builtStamp == BazaarData.stamp() && filters.equals(builtFilters)) return;
		builtStamp = BazaarData.stamp();
		builtFilters = filters;
		double vol = parse(minVolume.getText());
		long minVol = Double.isNaN(vol) ? 0 : (long) vol;
		double mp = parse(maxPrice.getText()), bg = parse(budget.getText());
		List<Flip> top = Flips.top(sort, minVol, Double.isNaN(mp) ? 0 : mp, Double.isNaN(bg) ? 0 : bg, MarketSettings.TOP_N.get());
		list.clear();
		list.scrollTo(0);
		for (Flip f : top) list.add(new Row(f));
	}

	private static double parse(String s) {
		return s.isBlank() ? Double.NaN : TextUtil.parseNumber(s);
	}

	/** Column titles. */
	private static final class Header extends UIComponent<Header> {
		Header() {
			this.width = W;
			this.height = 11;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			int c = theme().textMuted();
			String[] titles = {"Item", "Buy", "Sell", "Margin", "%", "Volume/wk", "Profit/h"};
			int[] cols = {0, 150, 215, 270, 305, 330, 385};
			for (int i = 0; i < titles.length; i++) g.text(font(), titles[i], x + 4 + cols[i], y + 1, c, false);
		}
	}

	private final class Row extends UIComponent<Row> {
		private final Flip flip;
		private final String buy, sell, margin, pct, volume, profit;

		Row(Flip f) {
			this.flip = f;
			this.width = W - 10;
			this.height = ROW_H;
			this.buy = TextUtil.formatCoinsShort(f.buyAt());
			this.sell = TextUtil.formatCoinsShort(f.sellAt());
			this.margin = TextUtil.formatCoinsShort(f.margin());
			this.pct = String.format("%.1f", f.marginPct());
			this.volume = TextUtil.formatCoinsShort(f.volume());
			this.profit = TextUtil.formatCoinsShort(f.profitPerHour());
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			if (button != 0) return false;
			Minecraft.getInstance().gui.setScreen(new PriceScreen(flip.id(), true, FlipsScreen.this));
			return true;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			var t = theme();
			if (hovered) Draw.rect(g, x, y, width, height, Colors.withAlpha(t.accent(), 0x30));
			int ty = y + 2;
			int[] cols = {0, 150, 215, 270, 305, 330, 385};
			String[] vals = {font().plainSubstrByWidth(flip.name(), 144), buy, sell, margin, pct, volume, profit};
			for (int i = 0; i < vals.length; i++) {
				int color = i == 6 ? t.accent() : i == 0 ? t.text() : t.textMuted();
				g.text(font(), vals[i], x + 4 + cols[i], ty, color, false);
			}
		}
	}
}
