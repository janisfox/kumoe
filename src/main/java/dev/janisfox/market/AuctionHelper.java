package dev.janisfox.market;

import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.price.ItemValue;
import dev.janisfox.price.PriceKeys;
import dev.janisfox.price.Prices;
import dev.janisfox.economy.ValueSettings;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Auction house deal helper: in auction menus, listings get tooltip lines (lowest BIN, estimated value, deal
 * percentage) and a subtle slot tint (green good deal, red bad deal, relative to the lowest BIN).
 *
 * <p>The listing price is read from the item's lore, preferring {@code Buy it now}, then {@code Top bid}, then
 * {@code Starting bid}. Prices and lowest BIN cover the whole stack.
 */
public final class AuctionHelper {
	/** Lore, e.g. {@code Buy it now: 1,234,567 coins}. */
	private static final Pattern BUY_NOW = Patterns.compile("market.AuctionHelper.BUY_NOW", "(?i)^Buy it now: ([\\d,]+(?:\\.\\d+)?) coins");
	/** Lore, e.g. {@code Top bid: 1,234 coins}. */
	private static final Pattern TOP_BID = Patterns.compile("market.AuctionHelper.TOP_BID", "(?i)^Top bid: ([\\d,]+(?:\\.\\d+)?) coins");
	/** Lore, e.g. {@code Starting bid: 1,234 coins}. */
	private static final Pattern START_BID = Patterns.compile("market.AuctionHelper.START_BID", "(?i)^Starting bid: ([\\d,]+(?:\\.\\d+)?) coins");

	/** Deal data of one listing. {@code bin} is the lowest BIN for the whole stack, or 0 when unknown. */
	record Deal(double price, double bin) {
		/** Price relative to the lowest BIN, e.g. -0.12 = 12% cheaper; NaN when unknown. */
		double ratio() {
			return bin > 0 ? price / bin - 1 : Double.NaN;
		}
	}

	private record Entry(long stamp, Deal deal) {}

	private static final Map<ItemStack, Entry> CACHE = new WeakHashMap<>();
	private static final Deal NONE = new Deal(0, 0);

	private AuctionHelper() {}

	public static void init() {
		Safe.tooltip((stack, context, flag, lines) -> {
			if (!MarketSettings.AH.isEnabled() || !MarketSettings.AH_TOOLTIP.get() || !inAuctionMenu()) return;
			Deal deal = deal(stack);
			if (deal == NONE) return;
			lines.add(Component.empty());
			if (deal.bin() > 0) {
				lines.add(Component.literal("§7Lowest BIN §6" + TextUtil.formatCoins(deal.bin())));
			}
			ItemValue.Estimate est = ItemValue.estimate(stack);
			double value = est == null ? 0 : est.total(ValueSettings.ENABLED);
			if (value > 0) lines.add(Component.literal("§7Est. value §6" + TextUtil.formatCoinsShort(value)
				+ (deal.price() > 0 ? " §8(" + percent(deal.price() / value - 1) + " vs value)" : "")));
			double r = deal.ratio();
			if (!Double.isNaN(r)) {
				String color = r <= -MarketSettings.GOOD_PERCENT.get() / 100.0 ? "§a" : r >= MarketSettings.BAD_PERCENT.get() / 100.0 ? "§c" : "§e";
				lines.add(Component.literal("§7Deal " + color + percent(r) + " §7vs lowest BIN"));
			}
		});
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!MarketSettings.AH.isEnabled() || !MarketSettings.AH_TINT.get() || !slot.hasItem()) return;
			if (!ContainerHooks.isContainerSlot(slot) || !isAuctionTitle(ContainerHooks.title(screen))) return;
			Deal deal = deal(slot.getItem());
			double r = deal.ratio();
			if (Double.isNaN(r)) return;
			Theme t = Theme.current;
			int color;
			if (r <= -MarketSettings.GOOD_PERCENT.get() / 100.0) color = Colors.withAlpha(t.success(), 0x50);
			else if (r >= MarketSettings.BAD_PERCENT.get() / 100.0) color = Colors.withAlpha(t.danger(), 0x40);
			else return;
			g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, color);
		});
	}

	private static String percent(double ratio) {
		return String.format(Locale.ROOT, "%+.0f%%", ratio * 100).replace('-', '−');
	}

	private static boolean inAuctionMenu() {
		return Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> s && isAuctionTitle(ContainerHooks.title(s));
	}

	/** Titles such as {@code Auctions Browser}, {@code Auction View}, {@code BIN Auction View}, {@code Auctions: "hyperion"}. */
	private static boolean isAuctionTitle(String title) {
		String t = title.toLowerCase(Locale.ROOT);
		return t.contains("auction") || t.startsWith("bin ");
	}

	/** The deal for a listing stack, or {@link #NONE} when it isn't a listing. Cached per stack until prices change. */
	static Deal deal(ItemStack stack) {
		if (stack.isEmpty()) return NONE;
		long stamp = Prices.stamp();
		Entry e = CACHE.get(stack);
		if (e != null && e.stamp == stamp) return e.deal;
		Deal d = compute(stack);
		CACHE.put(stack, new Entry(stamp, d));
		return d;
	}

	private static Deal compute(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return NONE;
		double buyNow = 0, topBid = 0, startBid = 0;
		for (Component line : lore.lines()) {
			String text = TextUtil.strip(line.getString()).trim();
			Matcher m = BUY_NOW.matcher(text);
			if (m.find()) buyNow = TextUtil.parseNumber(m.group(1));
			m = TOP_BID.matcher(text);
			if (m.find()) topBid = TextUtil.parseNumber(m.group(1));
			m = START_BID.matcher(text);
			if (m.find()) startBid = TextUtil.parseNumber(m.group(1));
		}
		double price = buyNow > 0 ? buyNow : topBid > 0 ? topBid : startBid;
		if (!(price > 0)) return NONE;
		PriceKeys keys = PriceKeys.of(stack);
		Double bin = keys == null ? null : Prices.lowestBin(keys.auction());
		return new Deal(price, bin == null ? 0 : bin * Math.max(1, stack.getCount()));
	}
}
