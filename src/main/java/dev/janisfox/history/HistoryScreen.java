package dev.janisfox.history;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.janisfox.skyblock.ProfileState;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.LineChart;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * {@code /kumoe history}: one metric of {@link HistoryData} as a chart (pick it with the buttons), and every metric
 * with its change over the last 7 and 30 days.
 */
public final class HistoryScreen extends UIScreen {
	private static final int CHART_W = 420, CHART_H = 160;

	private final LineChart chart = new LineChart().size(CHART_W, CHART_H);
	private HistoryData.Metric metric = HistoryData.Metric.NETWORTH;

	public HistoryScreen(Screen parent) {
		super(Component.literal("Profile history"), parent);
		if (ProfileState.known()) HistoryModule.snapshot();
		update();
	}

	private void update() {
		HistoryData.History h = HistoryModule.STORE.get();
		List<Double> xs = new ArrayList<>();
		List<Double> ys = new ArrayList<>();
		for (HistoryData.Day d : h.days) {
			double v = metric.value(d);
			if (Double.isNaN(v)) continue;
			xs.add((double) LocalDate.parse(d.date).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
			ys.add(v);
		}
		chart.yFormat(metric.coins ? LineChart::shortCoins : HistoryScreen::plain);
		chart.setEmptyText(ProfileState.known()
			? "No " + metric.label.toLowerCase(Locale.ROOT) + " recorded yet. Kumoe saves one reading per day while you play."
			: "Join SkyBlock so Kumoe knows your profile.");
		chart.setSeries(List.of(new LineChart.Series(metric.label, 0, unbox(xs), unbox(ys))));
	}

	private static double[] unbox(List<Double> list) {
		double[] out = new double[list.size()];
		for (int i = 0; i < out.length; i++) out[i] = list.get(i);
		return out;
	}

	private static String plain(double v) {
		return v == Math.rint(v) ? Long.toString((long) v) : String.format(Locale.ROOT, "%.2f", v);
	}

	private Button metricButton(HistoryData.Metric m) {
		return new Button(m.label, b -> {
			metric = m;
			update();
		}).text(() -> Component.literal(metric == m ? "§l" + m.label : m.label)).size(102, 18);
	}

	private static String format(HistoryData.Metric m, double v) {
		return m.coins ? TextUtil.formatCoinsShort(v) : plain(v);
	}

	private static String change(HistoryData.Metric m, double delta) {
		if (Double.isNaN(delta)) return "§8-";
		String sign = delta > 0 ? "§a+" : delta < 0 ? "§c-" : "§7±";
		return sign + format(m, Math.abs(delta));
	}

	/** {@code Networth  1.2B   7 days +40M   30 days +200M} for every metric with data. */
	private Box summary() {
		Box box = Box.column().gap(1);
		HistoryData.History h = HistoryModule.STORE.get();
		LocalDate today = LocalDate.now();
		boolean any = false;
		for (HistoryData.Metric m : HistoryData.Metric.values()) {
			double now = HistoryData.latest(h, m);
			if (Double.isNaN(now)) continue;
			any = true;
			String text = "§7" + m.label + " §f" + format(m, now)
				+ "   §77 days " + change(m, HistoryData.changeSince(h, m, today, 7))
				+ "   §730 days " + change(m, HistoryData.changeSince(h, m, today, 30));
			box.add(new Label(Component.literal(text)));
		}
		if (!any) box.add(new Label("Nothing recorded for this profile yet.").color(() -> Theme.current.textMuted()));
		int days = h.days.size();
		box.add(new Label(days + (days == 1 ? " day" : " days") + " recorded for "
			+ (ProfileState.known() ? ProfileState.name() : "this profile") + ". Levels come from the Hypixel API (if a key is set) and the game.")
			.color(() -> Theme.current.textMuted()));
		return box;
	}

	@Override
	protected UIComponent<?> build() {
		HistoryData.Metric[] all = HistoryData.Metric.values();
		Box row1 = Box.row().gap(4);
		Box row2 = Box.row().gap(4);
		for (int i = 0; i < all.length; i++) (i < 4 ? row1 : row2).add(metricButton(all[i]));
		return new Panel("Profile history")
			.padding(8)
			.gap(6)
			.add(row1, row2, chart, summary());
	}
}
