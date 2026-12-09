package dev.janisfox.market;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.price.PriceKeys;
import dev.janisfox.price.Prices;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Auction house safety net and price card. The misclick guard cancels <em>your own</em> click on the confirm button
 * of a BIN purchase that is far above the lowest BIN, or of a listing far below it; holding Shift lets the click
 * through. It never clicks for you. The price card is a small panel next to the BIN view with price, market price and
 * verdict.
 */
public final class MarketGuard {
	public static final Feature GUARD = Features.register(new Feature("market.guard", Category.BAZAAR_AH, "Auction misclick guard")
		.description("Blocks your click on Confirm when you would buy a BIN far above the lowest BIN, or list one far below it. Hold Shift to confirm anyway."));
	public static final IntSetting BUY_LIMIT = Settings.register(
		new IntSetting("market.guard.buy", Category.BAZAAR_AH, "Block buying above", 25, 5, 500)
			.step(5).format(v -> "+" + v + "% vs lowest BIN").parent(GUARD));
	public static final IntSetting SELL_LIMIT = Settings.register(
		new IntSetting("market.guard.sell", Category.BAZAAR_AH, "Block listing below", 30, 5, 95)
			.step(5).format(v -> "-" + v + "% vs lowest BIN").parent(GUARD));

	public static final Feature CARD = Features.register(new Feature("market.card", Category.BAZAAR_AH, "Auction price card")
		.description("Panel next to the BIN auction view with the price, the lowest BIN, a verdict and the coin difference."));

	// Example lore: "Cost: 1,234,567 coins", "Buy it now: 1,234 coins", "Item price: 5,000,000 coins", "Starting bid: 1,000 coins"
	private static final Pattern PRICE = Patterns.compile("market.MarketGuard.PRICE", "(?i)^(?:Cost|Price|Buy it now|Item price|Starting bid|Total price):? ([\\d,]+(?:\\.\\d+)?) coins");
	private static final String[] CONFIRM_NAMES = {"confirm", "create bin auction", "create auction"};
	private static final int ITEM_SLOT = 13;

	private MarketGuard() {}

	static void init() {
		ContainerHooks.onSlotClick((screen, slot, button, input) -> {
			if (!GUARD.isEnabled() || slot == null || !slot.hasItem() || !ContainerHooks.isContainerSlot(slot)) return false;
			String title = ContainerHooks.title(screen).toLowerCase(Locale.ROOT);
			boolean buy = title.contains("confirm purchase");
			boolean sell = !buy && title.contains("auction") && (title.contains("confirm") || title.startsWith("create"));
			if (!buy && !sell) return false;
			String name = TextUtil.strip(slot.getItem().getHoverName().getString()).trim().toLowerCase(Locale.ROOT);
			boolean confirm = false;
			for (String n : CONFIRM_NAMES) confirm |= name.equals(n);
			if (!confirm) return false;
			if (Minecraft.getInstance().hasShiftDown()) return false;
			return check(screen, buy);
		});
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!CARD.isEnabled()) return;
			String title = ContainerHooks.title(screen).toLowerCase(Locale.ROOT);
			if (!title.contains("auction view") || title.contains("confirm")) return;
			Slot item = screen.getMenu().slots.size() > ITEM_SLOT ? screen.getMenu().slots.get(ITEM_SLOT) : null;
			if (item == null || !item.hasItem()) return;
			AuctionHelper.Deal deal = AuctionHelper.deal(item.getItem());
			if (deal.price() <= 0) return;
			drawCard(screen, g, deal);
		});
	}

	private static boolean check(AbstractContainerScreen<?> screen, boolean buy) {
		double price = 0;
		ItemStack item = null;
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			if (!s.hasItem()) continue;
			ItemStack st = s.getItem();
			if (price <= 0) price = priceOf(st);
			if (item == null && s.index == ITEM_SLOT && PriceKeys.of(st) != null) item = st;
		}
		if (item == null) {
			for (Slot s : ContainerHooks.containerSlots(screen)) {
				if (s.hasItem() && PriceKeys.of(s.getItem()) != null) {
					item = s.getItem();
					break;
				}
			}
		}
		if (price <= 0 || item == null) return false;
		PriceKeys keys = PriceKeys.of(item);
		Double bin = Prices.lowestBin(keys.auction());
		if (bin == null || bin <= 0) return false;
		double total = bin * Math.max(1, item.getCount());
		double ratio = price / total - 1;
		if (buy && ratio > BUY_LIMIT.get() / 100.0) {
			Notify.toast("Purchase blocked", "Costs " + TextUtil.formatCoinsShort(price) + ", " + Math.round(ratio * 100)
				+ "% above the lowest BIN. Shift-click to buy anyway.");
			return true;
		}
		if (!buy && ratio < -SELL_LIMIT.get() / 100.0) {
			Notify.toast("Listing blocked", "Listed at " + TextUtil.formatCoinsShort(price) + ", " + Math.round(-ratio * 100)
				+ "% below the lowest BIN. Shift-click to list anyway.");
			return true;
		}
		return false;
	}

	/** First price found in a stack's lore, or 0. */
	static double priceOf(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return 0;
		for (Component line : lore.lines()) {
			Matcher m = PRICE.matcher(TextUtil.strip(line.getString()).trim());
			if (m.find()) return TextUtil.parseNumber(m.group(1));
		}
		return 0;
	}

	private static void drawCard(AbstractContainerScreen<?> screen, net.minecraft.client.gui.GuiGraphicsExtractor g, AuctionHelper.Deal deal) {
		Theme t = Theme.current;
		Minecraft mc = Minecraft.getInstance();
		var font = mc.font;
		int x = ContainerHooks.left(screen) + ContainerHooks.imageWidth(screen) + 4;
		int y = ContainerHooks.top(screen);
		int w = 130, h = 56;
		Draw.box(g, x, y, w, h, t.panel(), t.border());
		g.text(font, "Price card", x + 6, y + 5, t.accent(), false);
		g.text(font, "Price  " + TextUtil.formatCoinsShort(deal.price()), x + 6, y + 17, t.text(), false);
		if (deal.bin() <= 0) {
			g.text(font, "No lowest BIN known", x + 6, y + 29, t.textMuted(), false);
			return;
		}
		g.text(font, "Market " + TextUtil.formatCoinsShort(deal.bin()), x + 6, y + 28, t.textMuted(), false);
		double r = deal.ratio();
		boolean good = r <= -MarketSettings.GOOD_PERCENT.get() / 100.0;
		boolean bad = r >= MarketSettings.BAD_PERCENT.get() / 100.0;
		int c = good ? t.success() : bad ? t.danger() : t.text();
		String verdict = good ? "Good deal" : bad ? "Overpriced" : "Fair";
		double diff = deal.price() - deal.bin();
		g.text(font, verdict + "  " + (diff >= 0 ? "+" : "-") + TextUtil.formatCoinsShort(Math.abs(diff)), x + 6, y + 40, c, false);
		Draw.rect(g, x, y + h - 2, w, 2, Colors.withAlpha(c, 0xA0));
	}
}
