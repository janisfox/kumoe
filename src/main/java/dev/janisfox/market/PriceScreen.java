package dev.janisfox.market;

import java.util.List;

import dev.janisfox.market.BazaarData.Product;
import dev.janisfox.market.PriceHistory.Range;
import dev.janisfox.price.Prices;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.LineChart;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * {@code /kumoe price <item>}: current prices and a history chart (Coflnet) with Day / Week / Month buttons.
 * Shows loading and error states inside the chart.
 */
public final class PriceScreen extends UIScreen {
	private static final int CHART_W = 380, CHART_H = 170;

	private final String key;
	private final boolean bazaar;
	private final String title;
	private final LineChart chart = new LineChart().size(CHART_W, CHART_H);
	private Range range = Range.WEEK;
	private int request;

	/**
	 * @param key    Bazaar product id or lowest BIN key
	 * @param bazaar whether {@code key} is a Bazaar product
	 */
	public PriceScreen(String key, boolean bazaar, Screen parent) {
		super(Component.literal("Price"), parent);
		this.key = key;
		this.bazaar = bazaar;
		this.title = bazaar ? BazaarData.displayName(key) : BazaarData.prettify(key.replace(';', ' '));
		load();
	}

	private void load() {
		int id = ++request;
		chart.setSeries(List.of());
		chart.setEmptyText("Loading...");
		String tag = bazaar ? key : PriceHistory.ahTag(key);
		PriceHistory.fetch(bazaar, tag, range).whenCompleteAsync((series, e) -> {
			if (id != request) return;
			if (e != null) {
				Throwable cause = e.getCause() != null ? e.getCause() : e;
				chart.setSeries(List.of());
				chart.setEmptyText("Could not load history: " + cause.getMessage());
			} else {
				chart.setSeries(series);
			}
		}, dev.janisfox.net.Http.CLIENT_THREAD);
	}

	private Button rangeButton(Range r) {
		return new Button(r.label, b -> {
			if (range == r) return;
			range = r;
			load();
		}).text(() -> Component.literal(range == r ? "§l" + r.label : r.label)).size(60, 18);
	}

	private Component current() {
		if (bazaar) {
			Product p = BazaarData.get(key);
			if (p == null) return Component.literal("§7No current Bazaar data");
			return Component.literal("§7Buy now §f" + TextUtil.formatCoins(p.instantBuy())
				+ "  §7Sell now §f" + TextUtil.formatCoins(p.instantSell()));
		}
		Double bin = Prices.lowestBin(key);
		return Component.literal(bin == null ? "§7No current lowest BIN" : "§7Lowest BIN §f" + TextUtil.formatCoins(bin));
	}

	@Override
	protected UIComponent<?> build() {
		Box ranges = Box.row().gap(4).add(rangeButton(Range.DAY), rangeButton(Range.WEEK), rangeButton(Range.MONTH));
		return new Panel(title + " (" + (bazaar ? "Bazaar" : "Auction House") + ")")
			.padding(8)
			.gap(6)
			.add(new Label(this::current), ranges, chart);
	}
}
