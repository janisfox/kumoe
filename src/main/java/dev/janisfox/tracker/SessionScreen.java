package dev.janisfox.tracker;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import dev.janisfox.price.Prices;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * {@code /kumoe session}: every profit tracker side by side (slayer, fishing, Diana, mining, pests, ...) with this
 * session's value, coins per hour and the all-time total on this profile, plus the sum of all of them. Trackers that
 * have nothing yet are left out.
 */
public final class SessionScreen extends UIScreen {
	private static final int W = 380, LIST_H = 180, ROW_H = 12;
	private static final int[] COLS = {0, 150, 230, 300};

	private final Box list = Box.column().gap(0).scrollable().size(W, LIST_H).padding(2);
	private long builtAt;
	private double sessionSum, totalSum, hourSum;

	public SessionScreen(Screen parent) {
		super(Component.literal("Session"), parent);
	}

	@Override
	protected UIComponent<?> build() {
		builtAt = 0;
		Button reset = new Button("Reset all sessions", b -> {
			for (ProfitTracker t : ProfitTracker.all()) t.resetSession();
			builtAt = 0;
		}).size(130, 18);
		Label sum = new Label(() -> Component.literal("Session §f" + TextUtil.formatCoinsShort(sessionSum) + "§7  ·  "
			+ TextUtil.formatCoinsShort(hourSum) + "/h  ·  all time §f" + TextUtil.formatCoinsShort(totalSum)))
			.color(() -> Theme.current.textMuted());
		return new Panel("Profit this session")
			.padding(8)
			.gap(5)
			.add(new Header(), list, sum, reset);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		long now = System.currentTimeMillis();
		if (now - builtAt > 2000) {
			builtAt = now;
			rebuild();
		}
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	private record Row0(String name, double session, double perHour, double total) {}

	private void rebuild() {
		Prices.refresh(false);
		List<Row0> rows = new ArrayList<>();
		double s = 0, h = 0, t = 0;
		for (ProfitTracker tr : ProfitTracker.all()) {
			double session = tr.totalValue(ProfitTracker.View.SESSION);
			double total = tr.totalValue(ProfitTracker.View.TOTAL);
			if (session == 0 && total == 0) continue;
			double perHour = session == 0 ? 0 : tr.perHour();
			rows.add(new Row0(tr.name(), session, perHour, total));
			s += session;
			h += perHour;
			t += total;
		}
		rows.sort(Comparator.comparingDouble(Row0::session).reversed().thenComparing(Comparator.comparingDouble(Row0::total).reversed()));
		sessionSum = s;
		hourSum = h;
		totalSum = t;
		list.clear();
		if (rows.isEmpty()) {
			list.add(new Label("Nothing tracked yet on this profile.").color(() -> Theme.current.textMuted()));
			return;
		}
		for (Row0 r : rows) list.add(new Row(r));
	}

	private static final class Header extends UIComponent<Header> {
		Header() {
			this.width = W;
			this.height = 11;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			int c = theme().textMuted();
			String[] titles = {"Tracker", "Session", "Per hour", "All time"};
			for (int i = 0; i < titles.length; i++) g.text(font(), titles[i], x + 4 + COLS[i], y + 1, c, false);
		}
	}

	private static final class Row extends UIComponent<Row> {
		private final String[] vals;

		Row(Row0 r) {
			this.width = W - 10;
			this.height = ROW_H;
			this.vals = new String[] {r.name(), TextUtil.formatCoinsShort(r.session()),
				r.perHour() > 0 ? TextUtil.formatCoinsShort(r.perHour()) : "-", TextUtil.formatCoinsShort(r.total())};
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			var t = theme();
			if (hovered) Draw.rect(g, x, y, width, height, Colors.withAlpha(t.accent(), 0x20));
			for (int i = 0; i < vals.length; i++) {
				int color = i == 0 ? t.text() : i == 1 ? t.accent() : t.textMuted();
				g.text(font(), font().plainSubstrByWidth(vals[i], (i + 1 < COLS.length ? COLS[i + 1] - COLS[i] : 80) - 6),
					x + 4 + COLS[i], y + 2, color, false);
			}
		}
	}
}
