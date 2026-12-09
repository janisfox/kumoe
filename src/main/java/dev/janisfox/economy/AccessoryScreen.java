package dev.janisfox.economy;

import java.util.List;

import dev.janisfox.economy.Accessories.Missing;
import dev.janisfox.price.Prices;
import dev.janisfox.recipes.RecipeItems;
import dev.janisfox.recipes.RecipeScreen;
import dev.janisfox.repo.Repo;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.TextField;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * {@code /kumoe accessories}: accessories missing from your bag, cheapest magical power first ({@link Accessories}).
 * Filter by maximum price and name; click a row for its recipe. Open every accessory bag page once so the list knows
 * what you own.
 */
public final class AccessoryScreen extends UIScreen {
	private static final int W = 440, LIST_H = 200, ROW_H = 18;
	private static final int[] COLS = {22, 220, 262, 322, 382};

	private final TextField maxCost = new TextField().placeholder("Max price").width(80);
	private final TextField search = new TextField().placeholder("Search").width(120);
	private final Box list = Box.column().gap(0).scrollable().size(W, LIST_H).padding(2);
	private boolean showUnpriced;
	private Accessories.Result result;
	private String builtKey = "", resultKey = "";

	public AccessoryScreen(Screen parent) {
		super(Component.literal("Accessories"), parent);
		Prices.refresh(false);
		Repo.refresh(false);
	}

	@Override
	protected UIComponent<?> build() {
		builtKey = "";
		Button unpriced = new Button("Unpriced", b -> {
			showUnpriced = !showUnpriced;
			builtKey = "";
		}).text(() -> Component.literal(showUnpriced ? "§lShow unpriced" : "Show unpriced")).size(96, 18);
		Box filters = Box.row().gap(4).add(search, maxCost, unpriced);
		Label status = new Label(() -> Component.literal(statusText())).color(() -> Theme.current.textMuted());
		return new Panel("Missing accessories")
			.padding(8)
			.gap(5)
			.add(filters, new Header(), list, status);
	}

	private String statusText() {
		if (!Repo.ready()) return Repo.error() != null ? "Could not load the item repo: " + Repo.error() : "Loading item repo...";
		Accessories.Result r = result;
		if (r == null) return "";
		if (r.bagUpdated() == 0) return "Open every page of your accessory bag once so Kumoe knows what you own.";
		return r.owned() + " owned (" + r.ownedMp() + " MP at base rarity), " + r.missing().size() + " missing. Bag seen "
			+ TextUtil.formatAge(java.time.Duration.ofMillis(System.currentTimeMillis() - r.bagUpdated())) + " ago. Click a row for its recipe.";
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		refreshRows();
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	private void refreshRows() {
		String dataKey = Repo.version() + "|" + Prices.stamp();
		String key = dataKey + "|" + maxCost.getText() + "|" + search.getText() + "|" + showUnpriced;
		if (key.equals(builtKey)) return;
		builtKey = key;
		if (result == null || !dataKey.equals(resultKey)) {
			result = Accessories.compute();
			resultKey = dataKey;
		}
		double max = maxCost.getText().isBlank() ? Double.NaN : TextUtil.parseNumber(maxCost.getText());
		String q = search.getText().strip().toLowerCase(java.util.Locale.ROOT);
		list.clear();
		list.scrollTo(0);
		int shown = 0;
		for (Missing m : result.missing()) {
			if (m.cost() <= 0 && !showUnpriced) continue;
			if (!Double.isNaN(max) && m.cost() > max) continue;
			if (!q.isEmpty() && !TextUtil.strip(m.name()).toLowerCase(java.util.Locale.ROOT).contains(q)) continue;
			list.add(new Row(m));
			if (++shown >= 300) break;
		}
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
			String[] titles = {"Accessory", "MP", "Price", "Per MP", "Note"};
			for (int i = 0; i < titles.length; i++) g.text(font(), titles[i], x + 4 + COLS[i], y + 1, c, false);
		}
	}

	private static final class Row extends UIComponent<Row> {
		private final Missing missing;
		private final ItemStack icon;
		private final String name, mp, cost, perMp, note;

		Row(Missing m) {
			this.missing = m;
			this.width = W - 10;
			this.height = ROW_H;
			this.icon = RecipeItems.stack(m.id());
			this.name = m.name();
			this.mp = "+" + m.mpGain();
			this.cost = m.cost() > 0 ? TextUtil.formatCoinsShort(m.cost()) : "?";
			this.perMp = m.cost() > 0 ? TextUtil.formatCoinsShort(m.perMp()) : "-";
			this.note = m.upgrade() == null ? "" : "upgrades " + TextUtil.strip(RepoItems.displayName(m.upgrade()));
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			if (button != 0) return false;
			RecipeScreen.open(missing.id(), false);
			return true;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			var t = theme();
			if (hovered) Draw.rect(g, x, y, width, height, Colors.withAlpha(t.accent(), 0x30));
			if (icon != null && !icon.isEmpty()) g.item(icon, x + 2, y + 1);
			int ty = y + 5;
			g.text(font(), font().plainSubstrByWidth(name, COLS[1] - COLS[0] - 6), x + 4 + COLS[0], ty, t.text(), false);
			g.text(font(), mp, x + 4 + COLS[1], ty, t.textMuted(), false);
			g.text(font(), cost, x + 4 + COLS[2], ty, t.textMuted(), false);
			g.text(font(), perMp, x + 4 + COLS[3], ty, t.accent(), false);
			g.text(font(), font().plainSubstrByWidth(note, width - COLS[4] - 8), x + 4 + COLS[4], ty, t.textMuted(), false);
		}
	}
}
