package dev.janisfox.menus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.market.BazaarData;
import dev.janisfox.menus.MenuWidgets.EntryCard;
import dev.janisfox.menus.MenuWidgets.SuggestionRow;
import dev.janisfox.recipes.RecipeItems;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Bazaar categories, product groups and search results as tiles with the current instant buy / sell prices from the
 * Bazaar API. The search field lists every matching product with its prices while you type; Enter (or a click on a
 * result) searches Hypixel ({@link MenuSearch}). Product pages and orders stay Hypixel's own menus.
 */
final class BazaarMenu extends BrowserMenuScreen {
	// Title of a search result page: Bazaar ➜ "diamond"
	private static final Pattern QUERY_TITLE = Pattern.compile("[➜→>] \"(.*)\"");
	// Lore lines that only tell you to click: "Click to view products!", "Click to view details!"
	private static final Pattern CLICK_HINT = Pattern.compile("(?i)^\\s*(?:click|right-click|left-click).*$");
	private static final int MAX_SUGGESTIONS = 40;

	// Buttons of a product page, which stays Hypixel's own menu: "Buy Instantly", "Create Buy Order", ...
	private static final Pattern PRODUCT_PAGE = Pattern.compile("(?i)^(?:buy instantly|sell instantly|create buy order|create sell offer)$");

	private final String shownQuery;

	BazaarMenu(ChestMenu menu, Component title) {
		super(menu, title);
		BazaarData.refresh(false);
		Matcher m = QUERY_TITLE.matcher(TextUtil.strip(title.getString()));
		this.shownQuery = m.find() ? m.group(1) : "";
	}

	@Override
	protected void refresh() {
		for (Part p : parts()) {
			if (PRODUCT_PAGE.matcher(p.name()).matches()) {
				handBack();
				return;
			}
		}
		super.refresh();
	}

	/** Products and product groups fill the middle of the menu; the left column and bottom row are buttons. */
	@Override
	protected boolean isEntry(Part part) {
		if (part.slot() % 9 == 0 || part.slot() >= size() - 9) return false;
		String n = part.name().toLowerCase(Locale.ROOT);
		return !n.equals("go back") && !n.startsWith("search") && !n.equals("close");
	}

	@Override
	protected String searchPlaceholder() {
		return "Search the Bazaar...";
	}

	@Override
	protected String initialSearch() {
		return shownQuery;
	}

	@Override
	protected void onSearchSubmit(String query) {
		MenuSearch.search(this, query, "/bz", control("search.*"));
	}

	@Override
	protected int minCardWidth() {
		return 150;
	}

	@Override
	protected void fillContent(Box content, List<Part> entries, int width) {
		String q = search == null ? "" : search.getText().strip();
		if (q.length() >= 2 && !q.equalsIgnoreCase(shownQuery)) {
			suggestions(content, q, width);
			return;
		}
		super.fillContent(content, entries, width);
	}

	private void suggestions(Box content, String q, int width) {
		Theme t = Theme.current;
		content.add(new SuggestionRow(ItemStack.EMPTY, "Search Hypixel for \"" + q + "\"", "Enter", t.accent(), width,
			() -> onSearchSubmit(q)));
		String lower = q.toLowerCase(Locale.ROOT);
		String[] words = lower.split("\\s+");
		List<BazaarData.Product> found = new ArrayList<>();
		for (BazaarData.Product p : BazaarData.all().values()) {
			String name = BazaarData.displayName(p.id()).toLowerCase(Locale.ROOT);
			boolean all = true;
			for (String w : words) {
				if (!name.contains(w)) {
					all = false;
					break;
				}
			}
			if (all) found.add(p);
		}
		found.sort(Comparator.comparing((BazaarData.Product p) -> !BazaarData.displayName(p.id()).toLowerCase(Locale.ROOT).startsWith(lower))
			.thenComparing(Comparator.comparingLong((BazaarData.Product p) -> p.buyMovingWeek() + p.sellMovingWeek()).reversed()));
		if (found.isEmpty() && !BazaarData.isLoaded()) {
			content.add(new SuggestionRow(ItemStack.EMPTY, "Loading Bazaar prices...", "", t.textMuted(), width, () -> {}));
			return;
		}
		int n = 0;
		for (BazaarData.Product p : found) {
			String name = BazaarData.displayName(p.id());
			String info = "Buy " + TextUtil.formatCoinsShort(p.instantBuy()) + "  Sell " + TextUtil.formatCoinsShort(p.instantSell());
			ItemStack icon = RepoItems.get(p.id()) != null ? RecipeItems.stack(p.id()) : ItemStack.EMPTY;
			content.add(new SuggestionRow(icon, name, info, t.textMuted(), width, () -> {
				search.setText(name);
				onSearchSubmit(name);
			}));
			if (++n >= MAX_SUGGESTIONS) break;
		}
	}

	@Override
	protected UIComponent<?> entryCard(Part part, int width) {
		return new ProductCard(part, width);
	}

	@Override
	protected String emptyText() {
		return shownQuery.isEmpty() ? "Nothing in this category." : "No products found for \"" + shownQuery + "\".";
	}

	@Override
	protected String status(List<Part> entries, int total) {
		return total + (total == 1 ? " item" : " items") + (BazaarData.isLoaded() ? ". Prices from the Bazaar API." : ". Loading prices...");
	}

	private final class ProductCard extends EntryCard {
		private final BazaarData.Product product;
		private final List<String> info = new ArrayList<>(2);

		ProductCard(Part part, int width) {
			super(BazaarMenu.this, part, width, 40);
			String id = BazaarData.idForName(part.name());
			this.product = BazaarData.get(id);
			if (product == null) {
				for (String line : part.lore()) {
					String t = line.strip();
					if (t.isEmpty() || CLICK_HINT.matcher(t).matches()) continue;
					info.add(t);
					if (info.size() == 2) break;
				}
			}
		}

		@Override
		protected void drawBody(GuiGraphicsExtractor g, int bx, int by, int bw, int mouseX, int mouseY) {
			Theme t = theme();
			name(g, part.stack().getHoverName(), bx, by, bw);
			if (product == null) {
				for (int i = 0; i < info.size(); i++) text(g, info.get(i), bx, by + 11 + i * 11, bw, t.textMuted());
				return;
			}
			String buy = "Buy " + TextUtil.formatCoinsShort(product.instantBuy());
			String sell = "Sell " + TextUtil.formatCoinsShort(product.instantSell());
			g.text(font(), buy, bx, by + 11, t.accent(), false);
			text(g, sell, bx + font().width(buy) + 8, by + 11, bw - font().width(buy) - 8, t.text());
			String meta = TextUtil.formatCoinsShort(product.buyMovingWeek() + product.sellMovingWeek()) + "/week";
			if (product.hasBoth()) {
				double spread = product.instantBuy() - product.instantSell();
				meta = "Spread " + TextUtil.formatCoinsShort(spread)
					+ String.format(Locale.ROOT, " (%.1f%%)", spread / product.instantBuy() * 100) + " · " + meta;
			}
			text(g, meta, bx, by + 22, bw, t.textMuted());
		}
	}
}
