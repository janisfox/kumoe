package dev.janisfox.market;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.DoubleSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.price.PriceKeys;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

/**
 * Bazaar helpers: best sell method (instant vs. sell offer) in tooltips, order tooltips, a daily sales tracker with an
 * optional limit warning, and copying the amount of a cancelled sell offer to the clipboard.
 */
public final class BazaarExtras {
	public static final Feature SELL_METHOD = Features.register(new Feature("market.sellmethod", Category.BAZAAR_AH, "Best sell method")
		.description("Bazaar tooltips compare selling instantly with a sell offer (after tax) and say which pays more."));
	public static final Feature ORDER_TIP = Features.register(new Feature("market.ordertip", Category.BAZAAR_AH, "Order tooltips")
		.description("In Your Bazaar Orders, tooltips show the current top price and how far your order is from it."));
	public static final Feature DAILY = Features.register(new Feature("market.daily", Category.BAZAAR_AH, "Daily Bazaar sales tracker")
		.description("Adds up the coins you sold on the Bazaar today (UTC) and shows the total in chat after each sale."));
	public static final DoubleSetting DAILY_LIMIT = Settings.register(
		new DoubleSetting("market.daily.limit", Category.BAZAAR_AH, "Daily sales warning", 0, 0, 100_000_000_000.0, 1_000_000)
			.format(v -> v <= 0 ? "off" : TextUtil.formatCoinsShort(v))
			.description("Warn when today's Bazaar sales pass this amount. 0 turns the warning off.")
			.parent(DAILY));
	public static final Feature COPY_CANCEL = Features.register(new Feature("market.copycancel", Category.BAZAAR_AH, "Copy cancelled order amount")
		.description("When you cancel a sell offer, copies the refunded item amount to the clipboard so you can paste it into the next order."));

	// Example: "[Bazaar] Sold 1,000x Enchanted Diamond for 1,234,567 coins!"
	private static final Pattern SOLD = Patterns.compile("market.BazaarExtras.SOLD", "^\\[Bazaar] Sold ([\\d,]+)x (.+?) for ([\\d,.]+) coins!$");
	// Example: "[Bazaar] Claimed 123,456 coins from selling 5x Enchanted Diamond at 24,000 each!"
	private static final Pattern CLAIMED = Patterns.compile("market.BazaarExtras.CLAIMED", "^\\[Bazaar] Claimed ([\\d,.]+) coins from selling ([\\d,]+)x (.+?) at [\\d,.]+ each!$");
	// Example: "[Bazaar] Cancelled! Refunded 64x Enchanted Coal from cancelling Sell Offer!"
	private static final Pattern CANCELLED = Patterns.compile("market.BazaarExtras.CANCELLED", "^\\[Bazaar] Cancelled! Refunded ([\\d,]+)x (.+?) from cancelling Sell Offer!$");

	public static final class Daily {
		public String day = "";
		public double sold;
	}

	private static DataStore<Daily> store;

	private BazaarExtras() {}

	static void init() {
		store = DataStore.of("market_bazaar_daily", Daily.class, Daily::new);
		Safe.tooltip((stack, context, flag, lines) -> {
			if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> s)) return;
			String title = ContainerHooks.title(s).toLowerCase(Locale.ROOT);
			if (!title.contains("bazaar") && !title.contains("orders")) return;
			if (ORDER_TIP.isEnabled() && title.contains("orders")) {
				orderTip(stack, lines);
				return;
			}
			if (SELL_METHOD.isEnabled()) sellMethod(stack, lines);
		});
		ChatHooks.onChat(SOLD, m -> addSale(TextUtil.parseNumber(m.group(3))));
		ChatHooks.onChat(CLAIMED, m -> addSale(TextUtil.parseNumber(m.group(1))));
		ChatHooks.onChat(CANCELLED, BazaarExtras::onCancelled);
	}

	private static void sellMethod(net.minecraft.world.item.ItemStack stack, List<Component> lines) {
		PriceKeys keys = PriceKeys.of(stack);
		if (keys == null) return;
		BazaarData.Product p = BazaarData.get(keys.bazaar());
		if (p == null || !p.hasBoth()) return;
		double keep = 1 - MarketSettings.TAX.get() / 100.0;
		double instant = p.instantSell() * keep;
		double offer = Math.max(0, p.instantBuy() - 0.1) * keep;
		int n = Math.max(1, stack.getCount());
		boolean offerBetter = offer > instant;
		lines.add(Component.empty());
		lines.add(Component.literal("§7Instant sell §6" + TextUtil.formatCoinsShort(instant * n) + " §8(after tax)"));
		lines.add(Component.literal("§7Sell offer §6" + TextUtil.formatCoinsShort(offer * n) + " §8(after tax)"));
		lines.add(Component.literal("§7Best: " + (offerBetter ? "§aSell offer §7(+" + TextUtil.formatCoinsShort((offer - instant) * n) + ")"
			: "§aInstant sell §7(+" + TextUtil.formatCoinsShort((instant - offer) * n) + ")")));
	}

	private static void orderTip(net.minecraft.world.item.ItemStack stack, List<Component> lines) {
		OrderTracker.Order o = OrderTracker.parse(stack, false);
		if (o == null || o.product.isEmpty()) return;
		BazaarData.Product p = BazaarData.get(o.product);
		if (p == null) return;
		double top = o.buy ? p.instantSell() : p.instantBuy();
		if (top <= 0) return;
		double diff = o.buy ? top - o.price : o.price - top;
		lines.add(Component.empty());
		lines.add(Component.literal("§7Top " + (o.buy ? "buy order" : "sell offer") + " §6" + TextUtil.formatCoinsShort(top)));
		lines.add(Component.literal(diff > 0.05 ? "§cOutbid by " + String.format(Locale.ROOT, "%.1f", diff) + " per unit"
			: "§aYou are at the top"));
		lines.add(Component.literal("§7Total §6" + TextUtil.formatCoinsShort(o.price * o.amount) + " §8(" + o.filled + "/" + o.amount + " filled)"));
	}

	private static void addSale(double coins) {
		if (!DAILY.isEnabled() || !(coins > 0)) return;
		String today = LocalDate.now(ZoneOffset.UTC).toString();
		Daily d = store.get();
		if (!today.equals(d.day)) {
			d.day = today;
			d.sold = 0;
		}
		d.sold += coins;
		store.markDirty();
		double limit = DAILY_LIMIT.get();
		if (limit > 0 && d.sold >= limit) {
			Notify.chat(Component.literal("§cBazaar sales today: §6" + TextUtil.formatCoinsShort(d.sold) + " §7(limit " + TextUtil.formatCoinsShort(limit) + ")"));
		} else {
			Notify.chat(Component.literal("§7Bazaar sales today: §6" + TextUtil.formatCoinsShort(d.sold)));
		}
	}

	private static void onCancelled(Matcher m) {
		if (!COPY_CANCEL.isEnabled()) return;
		String amount = m.group(1).replace(",", "");
		Minecraft.getInstance().keyboardHandler.setClipboard(amount);
		Notify.chat(Component.literal("§7Copied §f" + amount + " §7to the clipboard."));
	}
}
