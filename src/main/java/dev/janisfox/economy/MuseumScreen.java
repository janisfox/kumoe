package dev.janisfox.economy;

import java.util.Locale;

import dev.janisfox.market.BazaarData;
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
 * {@code /kumoe museum}: museum donations you are missing, cheapest SkyBlock XP first ({@link Museum}). Filter by
 * category, maximum price and name; click a row for its recipe.
 */
public final class MuseumScreen extends UIScreen {
	private static final int W = 440, LIST_H = 200, ROW_H = 18;
	private static final int[] COLS = {22, 220, 282, 316, 376};

	private enum Filter {
		ALL("All", null), WEAPONS("Weapons", "WEAPONS"), ARMOR("Armor sets", "ARMOR_SETS"), RARITIES("Rarities", "RARITIES");

		final String label, type;

		Filter(String label, String type) {
			this.label = label;
			this.type = type;
		}
	}

	private final TextField maxCost = new TextField().placeholder("Max price").width(80);
	private final TextField search = new TextField().placeholder("Search").width(110);
	private final Box list = Box.column().gap(0).scrollable().size(W, LIST_H).padding(2);
	private Filter filter = Filter.ALL;
	private Museum.Result result;
	private String builtKey = "", resultKey = "";

	public MuseumScreen(Screen parent) {
		super(Component.literal("Museum"), parent);
		Prices.refresh(false);
		Repo.refresh(false);
		Museum.load();
	}

	@Override
	protected UIComponent<?> build() {
		builtKey = "";
		Box filters = Box.row().gap(4).add(search, maxCost);
		for (Filter f : Filter.values()) {
			filters.add(new Button(f.label, b -> {
				filter = f;
				builtKey = "";
			}).text(() -> Component.literal(filter == f ? "§l" + f.label : f.label)).size(f == Filter.ARMOR ? 64 : 52, 18));
		}
		Label status = new Label(() -> Component.literal(statusText())).color(() -> Theme.current.textMuted());
		return new Panel("Missing museum donations")
			.padding(8)
			.gap(5)
			.add(filters, new Header(), list, status);
	}

	private String statusText() {
		if (Museum.loading() && !Museum.ready()) return "Loading the item list...";
		if (Museum.error() != null && !Museum.ready()) return Museum.error();
		Museum.Result r = result;
		if (r == null) return "";
		String base = r.covered() + " of " + r.total() + " donated (from " + r.source() + "), " + r.missing().size() + " missing. ";
		if (Museum.error() != null) return base + Museum.error();
		if (r.source().equals("nothing yet")) return base + "Set a Hypixel API key or open your museum menus once.";
		return base + "Click a row for its recipe.";
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		refreshRows();
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	private void refreshRows() {
		String dataKey = Museum.version() + "|" + Prices.stamp() + "|" + Repo.version();
		String key = dataKey + "|" + maxCost.getText() + "|" + search.getText() + "|" + filter;
		if (key.equals(builtKey)) return;
		builtKey = key;
		if (result == null || !dataKey.equals(resultKey)) {
			result = Museum.compute();
			resultKey = dataKey;
		}
		double max = maxCost.getText().isBlank() ? Double.NaN : TextUtil.parseNumber(maxCost.getText());
		String q = search.getText().strip().toLowerCase(Locale.ROOT);
		list.clear();
		list.scrollTo(0);
		int shown = 0;
		for (MuseumData.Missing m : result.missing()) {
			if (filter.type != null && !filter.type.equals(m.donation().type())) continue;
			if (!Double.isNaN(max) && (m.cost() <= 0 || m.cost() > max)) continue;
			String name = name(m.donation());
			if (!q.isEmpty() && !TextUtil.strip(name).toLowerCase(Locale.ROOT).contains(q)) continue;
			list.add(new Row(m, name));
			if (++shown >= 300) break;
		}
	}

	/** Display name of a donation: the item name, or the set name with its piece count. */
	public static String name(MuseumData.Donation d) {
		if (d.type().equals("ARMOR_SETS")) return BazaarData.prettify(d.key()) + " §8(" + d.pieces().size() + " pieces)";
		return RepoItems.displayName(d.key());
	}

	private static final class Header extends UIComponent<Header> {
		Header() {
			this.width = W;
			this.height = 11;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			int c = theme().textMuted();
			String[] titles = {"Donation", "Category", "XP", "Price", "Per XP"};
			for (int i = 0; i < titles.length; i++) g.text(font(), titles[i], x + 4 + COLS[i], y + 1, c, false);
		}
	}

	private static final class Row extends UIComponent<Row> {
		private final MuseumData.Missing missing;
		private final ItemStack icon;
		private final String name, type, xp, cost, perXp;

		Row(MuseumData.Missing m, String name) {
			this.missing = m;
			this.width = W - 10;
			this.height = ROW_H;
			this.icon = RecipeItems.stack(m.donation().pieces().getFirst());
			this.name = name;
			this.type = switch (m.donation().type()) {
				case "WEAPONS" -> "Weapon";
				case "ARMOR_SETS" -> "Armor";
				case "RARITIES" -> "Rarity";
				default -> BazaarData.prettify(m.donation().type());
			};
			this.xp = "+" + m.donation().xp();
			this.cost = m.cost() > 0 ? TextUtil.formatCoinsShort(m.cost()) : "?";
			this.perXp = m.cost() > 0 ? TextUtil.formatCoinsShort(m.perXp()) : "-";
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			if (button != 0) return false;
			RecipeScreen.open(missing.donation().pieces().getFirst(), false);
			return true;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			var t = theme();
			if (hovered) Draw.rect(g, x, y, width, height, Colors.withAlpha(t.accent(), 0x30));
			if (icon != null && !icon.isEmpty()) g.item(icon, x + 2, y + 1);
			int ty = y + 5;
			g.text(font(), font().plainSubstrByWidth(name, COLS[1] - COLS[0] - 6), x + 4 + COLS[0], ty, t.text(), false);
			g.text(font(), type, x + 4 + COLS[1], ty, t.textMuted(), false);
			g.text(font(), xp, x + 4 + COLS[2], ty, t.textMuted(), false);
			g.text(font(), cost, x + 4 + COLS[3], ty, t.textMuted(), false);
			g.text(font(), perXp, x + 4 + COLS[4], ty, t.accent(), false);
		}
	}
}
