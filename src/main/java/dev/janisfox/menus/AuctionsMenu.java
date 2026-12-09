package dev.janisfox.menus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.Named;
import dev.janisfox.market.AuctionHelper;
import dev.janisfox.market.MarketSettings;
import dev.janisfox.menus.MenuWidgets.EntryCard;
import dev.janisfox.menus.MenuWidgets.SuggestionRow;
import dev.janisfox.price.Prices;
import dev.janisfox.recipes.RecipeItems;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

/**
 * The Auctions Browser as tiles: item, BIN or bid price, the deal versus lowest BIN, seller and time left. Categories,
 * sort, rarity and BIN filters are Hypixel's own buttons in the sidebar. The search field shows matching items with
 * their lowest BIN while you type; Enter (or a click on a suggestion) searches Hypixel ({@link MenuSearch}).
 */
final class AuctionsMenu extends BrowserMenuScreen {
	// Title of a search result page: Auctions: "hyperion"
	private static final Pattern QUERY_TITLE = Pattern.compile("^Auctions: \"(.*)\"");
	// Lore: "Seller: [MVP+] Janis"
	private static final Pattern RANK = Pattern.compile("^\\[[^\\]]+\\]\\s*");
	// Lore: "Ends in: 3h 2m 1s" (we drop the seconds)
	private static final Pattern SECONDS = Pattern.compile("\\s+\\d+s$");
	// Repo pet names: "[Lvl {LVL}] Ender Dragon"
	private static final Pattern PET_PREFIX = Pattern.compile("^\\[Lvl \\{LVL}]\\s*");
	private static final int MAX_SUGGESTIONS = 40;

	enum Sort implements Named {
		MENU("Menu order"), PRICE("Cheapest first"), DEAL("Best deal first");

		private final String label;

		Sort(String label) {
			this.label = label;
		}

		@Override
		public String displayName() {
			return label;
		}
	}

	private static Sort sort = Sort.MENU;
	private final String shownQuery;

	AuctionsMenu(ChestMenu menu, Component title) {
		super(menu, title);
		Matcher m = QUERY_TITLE.matcher(TextUtil.strip(title.getString()));
		this.shownQuery = m.find() ? m.group(1) : "";
	}

	@Override
	protected boolean isEntry(Part part) {
		for (String line : part.lore()) {
			String t = line.trim();
			if (t.startsWith("Seller:") || t.startsWith("Buy it now:") || t.startsWith("Starting bid:") || t.startsWith("Top bid:")) return true;
		}
		return false;
	}

	@Override
	protected String searchPlaceholder() {
		return "Search the Auction House...";
	}

	@Override
	protected String initialSearch() {
		return shownQuery;
	}

	@Override
	protected void onSearchSubmit(String query) {
		MenuSearch.search(this, query, "/ahs", control("search.*"));
	}

	@Override
	protected List<UIComponent<?>> headerChips() {
		Button order = new Button(Component.empty(), b -> {
			sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
			markDirty();
		}).text(() -> Component.literal(sort.displayName())).size(92, 18)
			.tooltip("Sorts the auctions of this page. Hypixel's own sort is in the sidebar.");
		return List.of(order);
	}

	@Override
	protected int minCardWidth() {
		return 160;
	}

	@Override
	protected List<Part> arrange(List<Part> entries) {
		if (sort == Sort.MENU) return entries;
		List<Part> out = new ArrayList<>(entries);
		if (sort == Sort.PRICE) out.sort(Comparator.comparingDouble(p -> price(p) > 0 ? price(p) : Double.MAX_VALUE));
		else out.sort(Comparator.comparingDouble(p -> {
			double r = AuctionHelper.deal(p.stack()).ratio();
			return Double.isNaN(r) ? Double.MAX_VALUE : r;
		}));
		return out;
	}

	private static double price(Part p) {
		return AuctionHelper.deal(p.stack()).price();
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
		if (RepoItems.count() == 0) {
			content.add(new SuggestionRow(ItemStack.EMPTY, "Item suggestions appear once the item list (NEU repo) has loaded.", "", t.textMuted(), width, () -> {}));
			return;
		}
		List<RepoItems.Item> found = RepoItems.search(q, MAX_SUGGESTIONS * 3);
		List<RepoItems.Item> withBin = new ArrayList<>(), without = new ArrayList<>();
		for (RepoItems.Item item : found) (Prices.lowestBin(item.id()) != null ? withBin : without).add(item);
		withBin.addAll(without);
		Set<String> names = new HashSet<>();
		int n = 0;
		for (RepoItems.Item item : withBin) {
			String name = PET_PREFIX.matcher(item.name()).replaceFirst("");
			if (!names.add(name.toLowerCase(Locale.ROOT))) continue;
			Double bin = Prices.lowestBin(item.id());
			String info = bin == null ? "" : "LBIN " + TextUtil.formatCoinsShort(bin);
			content.add(new SuggestionRow(RecipeItems.stack(item.id()), name, info, t.textMuted(), width, () -> {
				search.setText(name);
				onSearchSubmit(name);
			}));
			if (++n >= MAX_SUGGESTIONS) break;
		}
	}

	@Override
	protected UIComponent<?> entryCard(Part part, int width) {
		return new AuctionCard(part, width);
	}

	@Override
	protected String emptyText() {
		return shownQuery.isEmpty() ? "No auctions on this page." : "No auctions found for \"" + shownQuery + "\".";
	}

	@Override
	protected String status(List<Part> entries, int total) {
		return total + (total == 1 ? " auction" : " auctions") + " on this page. Hover an item for its tooltip.";
	}

	private final class AuctionCard extends EntryCard {
		private final AuctionHelper.Deal deal;
		private final boolean bin, hasBid;
		private final String seller, ends, bids;

		AuctionCard(Part part, int width) {
			super(AuctionsMenu.this, part, width, 40);
			this.deal = AuctionHelper.deal(part.stack());
			this.bin = MenuItems.after(part.lore(), "Buy it now:") != null;
			this.hasBid = MenuItems.after(part.lore(), "Top bid:") != null;
			String s = MenuItems.after(part.lore(), "Seller:");
			this.seller = s == null ? "" : RANK.matcher(s).replaceFirst("");
			String e = MenuItems.after(part.lore(), "Ends in:");
			if (e != null) this.ends = SECONDS.matcher(e).replaceFirst("");
			else this.ends = MenuItems.contains(part.lore(), "ended") ? "Ended" : "";
			String b = MenuItems.after(part.lore(), "Bids:");
			this.bids = b == null ? "" : b;
			Theme t = Theme.current;
			double r = deal.ratio();
			if (!Double.isNaN(r) && r <= -MarketSettings.GOOD_PERCENT.get() / 100.0) outline = Colors.lerp(t.border(), t.success(), 0.6f);
		}

		@Override
		protected void drawBody(GuiGraphicsExtractor g, int bx, int by, int bw, int mouseX, int mouseY) {
			Theme t = theme();
			int right = bx + bw;
			int count = part.stack().getCount();
			Component name = count > 1 ? Component.literal("§7" + count + "x ").append(part.stack().getHoverName()) : part.stack().getHoverName();
			name(g, name, bx, by, bw);

			String priceText = deal.price() > 0 ? (bin ? "BIN " : hasBid ? "Bid " : "Start ") + TextUtil.formatCoinsShort(deal.price()) : "";
			double r = deal.ratio();
			int left = right;
			if (!Double.isNaN(r)) {
				int color = r <= -MarketSettings.GOOD_PERCENT.get() / 100.0 ? t.success()
					: r >= MarketSettings.BAD_PERCENT.get() / 100.0 ? t.danger() : t.textMuted();
				left = textRight(g, String.format(Locale.ROOT, "%+.0f%%", r * 100), right, by + 11, color) - 6;
			}
			text(g, priceText, bx, by + 11, left - bx, bin ? t.accent() : t.text());

			String meta = seller;
			if (!ends.isEmpty()) meta = meta.isEmpty() ? ends : meta + " · " + ends;
			if (!bin && !bids.isEmpty()) meta += " · " + bids;
			text(g, meta, bx, by + 22, bw, t.textMuted());
		}
	}
}
