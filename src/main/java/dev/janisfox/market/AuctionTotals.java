package dev.janisfox.market;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Panel beside "Manage Auctions" / "Your Bids" with the totals of your listings: still running, sold and waiting to be
 * claimed, and expired. Read from the lore of each auction item. Display only.
 */
public final class AuctionTotals {
	public static final Feature FEATURE = Features.register(new Feature("market.auction_totals", Category.BAZAAR_AH, "Auction listing totals")
		.description("In Manage Auctions, a panel with the value of your running, sold (unclaimed) and expired auctions."));

	/** Menu titles: {@code "Manage Auctions"}, {@code "Co-op Auctions"}. */
	private static final Pattern TITLE = Patterns.compile("market.AuctionTotals.TITLE", "^(?:Manage|Co-op) Auctions$");
	/** Lore: {@code "Buy it now: 1,500,000 coins"}, {@code "Starting bid: 10,000 coins"}, {@code "Top bid: 12,345 coins"}. */
	private static final Pattern PRICE = Patterns.compile("market.AuctionTotals.PRICE", "^(Buy it now|Starting bid|Top bid|Sold for): ([\\d,]+) coins$");
	/** Lore: {@code "Status: Sold!"}, {@code "Status: Expired!"}, {@code "Ends in: 5h 3m"}. */
	private static final Pattern STATUS = Patterns.compile("market.AuctionTotals.STATUS", "^Status: (Sold|Expired|Ended)!?$");
	private static final int PAD = 5, ROW = 11;

	private static AbstractContainerScreen<?> lastScreen;
	private static long lastKey = Long.MIN_VALUE;
	private static double running, sold, expired;
	private static int nRunning, nSold, nExpired;

	private AuctionTotals() {}

	static void init() {
		ContainerHooks.onRender(AuctionTotals::render);
	}

	private static void ensure(AbstractContainerScreen<?> screen) {
		long key = 17;
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			ItemStack st = s.getItem();
			key = key * 31 + (st.isEmpty() ? 0 : System.identityHashCode(st));
		}
		if (screen == lastScreen && key == lastKey) return;
		lastScreen = screen;
		lastKey = key;
		running = sold = expired = 0;
		nRunning = nSold = nExpired = 0;
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			if (s.hasItem()) add(s.getItem());
		}
	}

	private static void add(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return;
		double price = 0;
		String status = null;
		boolean bin = false;
		for (Component line : lore.lines()) {
			String t = TextUtil.strip(line.getString()).trim();
			Matcher p = PRICE.matcher(t);
			if (p.matches()) {
				double v = TextUtil.parseNumber(p.group(2));
				// A top bid beats the starting bid; BIN and "sold for" are final.
				if (!Double.isNaN(v) && (p.group(1).equals("Top bid") || price == 0 || !bin)) price = v;
				if (p.group(1).equals("Buy it now")) bin = true;
				continue;
			}
			Matcher st = STATUS.matcher(t);
			if (st.matches()) status = st.group(1);
		}
		if (price <= 0) return;
		if (status == null) {
			running += price;
			nRunning++;
		} else if (status.equals("Sold")) {
			sold += price;
			nSold++;
		} else {
			expired += price;
			nExpired++;
		}
	}

	private static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		if (!FEATURE.isEnabled() || !SkyBlock.inSkyBlock() || !TITLE.matcher(ContainerHooks.title(screen)).matches()) return;
		ensure(screen);
		if (nRunning + nSold + nExpired == 0) return;
		Font font = Minecraft.getInstance().font;
		String[] lines = {
			"Running (" + nRunning + "): " + TextUtil.formatCoinsShort(running),
			"Sold (" + nSold + "): " + TextUtil.formatCoinsShort(sold),
			"Expired (" + nExpired + "): " + TextUtil.formatCoinsShort(expired)};
		int w = font.width("Your auctions");
		for (String l : lines) w = Math.max(w, font.width(l));
		int panelW = w + PAD * 2, panelH = PAD * 2 + ROW * (lines.length + 1);
		int x = ContainerHooks.left(screen) - panelW - 4;
		if (x < 2) {
			x = ContainerHooks.left(screen) + ContainerHooks.imageWidth(screen) + 4;
			if (x + panelW > g.guiWidth() - 2) x = 2;
		}
		int y = Math.max(2, Math.min(ContainerHooks.top(screen), g.guiHeight() - panelH - 2));
		Theme t = Theme.current;
		Draw.box(g, x, y, panelW, panelH, t.panel(), t.border());
		int cy = y + PAD;
		g.text(font, "Your auctions", x + PAD, cy, t.accent());
		cy += ROW;
		int[] colors = {t.text(), t.success(), t.textMuted()};
		for (int i = 0; i < lines.length; i++) {
			g.text(font, lines[i], x + PAD, cy, colors[i]);
			cy += ROW;
		}
	}
}
