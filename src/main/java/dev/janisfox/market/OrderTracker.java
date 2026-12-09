package dev.janisfox.market;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.market.BazaarData.Product;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Tracks your Bazaar orders. They are read from the lore of the items in "Your Bazaar Orders" / "Co-op Bazaar
 * Orders" whenever one of these menus is open, stored in {@code bazaar_orders.json}, compared with the live book on
 * every Bazaar refresh (outbid alerts, once per change of the top price) and updated from the filled / claimed chat
 * messages.
 */
public final class OrderTracker {
	/** Container titles, e.g. {@code Your Bazaar Orders}, {@code Co-op Bazaar Orders}. */
	private static final String TITLE_MARKER = "bazaar orders";

	/** Item name, e.g. {@code BUY Enchanted Diamond} / {@code SELL Enchanted Diamond} (also {@code Buy Order: ...}). */
	private static final Pattern NAME = Patterns.compile("market.OrderTracker.NAME", "(?i)^(BUY|SELL)(?: Order| Offer)?:?\\s+(.+)$");
	/** Lore, e.g. {@code Order amount: 64x} / {@code Offer amount: 64x}. */
	private static final Pattern AMOUNT = Patterns.compile("market.OrderTracker.AMOUNT", "(?i)(?:Order|Offer) amount: ([\\d,]+)");
	/** Lore, e.g. {@code Price per unit: 1,234.5 coins}. */
	private static final Pattern PRICE = Patterns.compile("market.OrderTracker.PRICE", "(?i)Price per unit: ([\\d,]+(?:\\.\\d+)?) coins");
	/** Lore, e.g. {@code Filled: 20/64 31.3%!}. */
	private static final Pattern FILLED = Patterns.compile("market.OrderTracker.FILLED", "(?i)Filled: ([\\d,]+)/([\\d,]+)");
	/** Chat, e.g. {@code [Bazaar] Your Buy Order for 64x Enchanted Diamond was filled!} */
	private static final Pattern CHAT_FILLED = Patterns.compile("market.OrderTracker.CHAT_FILLED", "^\\[Bazaar] Your (Buy Order|Sell Offer) for ([\\d,]+)x (.+?) was filled!$");
	/** Chat, e.g. {@code [Bazaar] Claimed 64x Enchanted Diamond worth 12,000 coins bought for 187.5 each!} */
	private static final Pattern CHAT_CLAIM_BUY = Patterns.compile("market.OrderTracker.CHAT_CLAIM_BUY", "^\\[Bazaar] Claimed ([\\d,]+)x (.+?) worth [\\d,.]+ coins bought for [\\d,.]+ each!$");
	/** Chat, e.g. {@code [Bazaar] Claimed 12,000 coins from selling 64x Enchanted Diamond at 187.5 each!} */
	private static final Pattern CHAT_CLAIM_SELL = Patterns.compile("market.OrderTracker.CHAT_CLAIM_SELL", "^\\[Bazaar] Claimed [\\d,.]+ coins from selling ([\\d,]+)x (.+?) at [\\d,.]+ each!$");

	/** A tracked order. Public mutable fields for Gson. */
	public static final class Order {
		public boolean buy;
		public String product = "";
		public String name = "";
		public double price;
		public int amount;
		public int filled;
		public boolean coop;
		/** Top price we last alerted about (0 = no alert pending). */
		public double alertedTop;
		/** Set by the filled chat message; the order stays until claimed. */
		public boolean done;
		/** Top of the book on our side (0 unknown); recomputed on refresh, not saved. */
		public transient double top;
		public transient boolean outbid;

		boolean same(Order o) {
			return buy == o.buy && name.equals(o.name) && Math.abs(price - o.price) < 0.01 && amount == o.amount;
		}
	}

	public static final class Orders {
		public List<Order> orders = new ArrayList<>();
	}

	private static DataStore<Orders> store;
	private static int ticks;
	private static List<Component> hudLines = List.of();

	private OrderTracker() {}

	public static void init() {
		store = DataStore.of("bazaar_orders", Orders.class, Orders::new);
		Safe.endTick(mc -> {
			if (++ticks % 10 == 0 && MarketSettings.ORDERS.isEnabled()) scanOpenScreen(mc);
		});
		BazaarData.onRefresh(OrderTracker::evaluate);
		ChatHooks.onChat(CHAT_FILLED, OrderTracker::onFilled);
		ChatHooks.onChat(CHAT_CLAIM_BUY, m -> onClaimed(true, m.group(2)));
		ChatHooks.onChat(CHAT_CLAIM_SELL, m -> onClaimed(false, m.group(2)));

		TextHud.of("market.orders", "Bazaar orders", OrderTracker::hudLines)
			.title("Bazaar orders")
			.refreshTicks(20)
			.at(0.02f, 0.45f)
			.showWhen(() -> SkyBlock.inSkyBlock() && MarketSettings.ORDERS.isEnabled() && MarketSettings.ORDER_HUD.isEnabled())
			.register();
	}

	/** Snapshot of the tracked orders. */
	public static List<Order> orders() {
		return List.copyOf(store.get().orders);
	}

	// ---------------------------------------------------------------- reading the menu

	private static void scanOpenScreen(Minecraft mc) {
		if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
		String title = ContainerHooks.title(screen);
		if (!title.toLowerCase(Locale.ROOT).contains(TITLE_MARKER)) return;
		boolean coop = title.toLowerCase(Locale.ROOT).startsWith("co-op");
		List<Order> seen = new ArrayList<>();
		for (Slot slot : ContainerHooks.containerSlots(screen)) {
			Order o = parse(slot.getItem(), coop);
			if (o != null) seen.add(o);
		}
		if (seen.isEmpty() && !populated(screen)) return;
		List<Order> all = store.get().orders;
		boolean changed = false;
		List<Order> next = new ArrayList<>();
		for (Order old : all) if (old.coop != coop) next.add(old);
		for (Order o : seen) {
			for (Order old : all) {
				if (old.coop == coop && old.same(o)) {
					o.alertedTop = old.alertedTop;
					o.done = old.done && o.filled >= o.amount;
					break;
				}
			}
			next.add(o);
		}
		if (next.size() != all.size()) changed = true;
		else for (int i = 0; i < next.size() && !changed; i++) {
			Order a = next.get(i), b = all.get(i);
			changed = !a.same(b) || a.filled != b.filled || a.done != b.done;
		}
		if (changed) {
			store.get().orders = next;
			store.markDirty();
			evaluate();
		}
	}

	/** Whether any container slot holds an item, i.e. the server has sent the menu contents. */
	private static boolean populated(AbstractContainerScreen<?> screen) {
		for (Slot slot : ContainerHooks.containerSlots(screen)) {
			if (!slot.getItem().isEmpty()) return true;
		}
		return false;
	}

	/** Parses one order item, or null if the stack is not an order. */
	static Order parse(ItemStack stack, boolean coop) {
		if (stack.isEmpty()) return null;
		Matcher nm = NAME.matcher(TextUtil.strip(stack.getHoverName().getString()).trim());
		if (!nm.matches()) return null;
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return null;
		Order o = new Order();
		o.buy = nm.group(1).equalsIgnoreCase("BUY");
		o.name = nm.group(2).trim();
		o.coop = coop;
		boolean hasPrice = false;
		for (Component line : lore.lines()) {
			String text = TextUtil.strip(line.getString()).trim();
			Matcher m = AMOUNT.matcher(text);
			if (m.find()) o.amount = (int) TextUtil.parseNumber(m.group(1));
			m = PRICE.matcher(text);
			if (m.find()) {
				o.price = TextUtil.parseNumber(m.group(1));
				hasPrice = true;
			}
			m = FILLED.matcher(text);
			if (m.find()) {
				o.filled = (int) TextUtil.parseNumber(m.group(1));
				if (o.amount == 0) o.amount = (int) TextUtil.parseNumber(m.group(2));
			}
		}
		if (!hasPrice || o.amount <= 0) return null;
		String id = BazaarData.idForName(o.name);
		o.product = id == null ? "" : id;
		return o;
	}

	// ---------------------------------------------------------------- comparing with the book

	/** Recomputes top prices and fires one alert per change of the top price while an order is outbid. */
	static void evaluate() {
		if (store == null || !MarketSettings.ORDERS.isEnabled()) return;
		boolean dirty = false;
		for (Order o : store.get().orders) {
			o.top = 0;
			o.outbid = false;
			if (o.done || o.filled >= o.amount) continue;
			Product p = BazaarData.get(o.product);
			if (p == null) continue;
			// Our side of the book: buy orders compete with the highest buy order, sell offers with the lowest offer.
			double top = o.buy ? p.instantSell() : p.instantBuy();
			if (top <= 0) continue;
			o.top = top;
			o.outbid = o.buy ? top > o.price + 0.05 : top < o.price - 0.05;
			if (!o.outbid) {
				if (o.alertedTop != 0) {
					o.alertedTop = 0;
					dirty = true;
				}
			} else if (Math.abs(o.alertedTop - top) > 0.05) {
				o.alertedTop = top;
				dirty = true;
				String what = o.buy ? "buy order" : "sell offer";
				String msg = "Outbid: " + o.name + " " + what + " at " + TextUtil.formatCoins(o.price)
					+ ", " + (o.buy ? "top" : "lowest") + " is " + TextUtil.formatCoins(top);
				Notify.toast("Bazaar", msg, true);
				if (MarketSettings.ORDER_CHAT.get()) Notify.chat("§e" + msg);
			}
		}
		if (dirty) store.markDirty();
	}

	// ---------------------------------------------------------------- chat

	private static void onFilled(Matcher m) {
		if (!MarketSettings.ORDERS.isEnabled()) return;
		boolean buy = m.group(1).startsWith("Buy");
		String name = m.group(3);
		for (Order o : store.get().orders) {
			if (o.buy == buy && o.name.equalsIgnoreCase(name) && !o.done) {
				o.done = true;
				o.filled = o.amount;
				o.outbid = false;
				store.markDirty();
				break;
			}
		}
		String msg = (buy ? "Buy order" : "Sell offer") + " filled: " + m.group(2) + "x " + name;
		Notify.toast("Bazaar", msg, true);
		if (MarketSettings.ORDER_CHAT.get()) Notify.chat("§a" + msg);
	}

	private static void onClaimed(boolean buy, String name) {
		if (!MarketSettings.ORDERS.isEnabled()) return;
		boolean removed = store.get().orders.removeIf(o -> o.buy == buy && o.name.equalsIgnoreCase(name) && (o.done || o.filled >= o.amount));
		if (removed) store.markDirty();
	}

	// ---------------------------------------------------------------- HUD

	private static List<Component> hudLines() {
		List<Order> orders = store == null ? List.of() : store.get().orders;
		if (orders.isEmpty()) return List.of();
		List<Component> out = new ArrayList<>();
		int shown = 0;
		for (Order o : orders) {
			if (shown++ >= 10) {
				out.add(Component.literal("§7+" + (orders.size() - 10) + " more"));
				break;
			}
			String status;
			if (o.done || o.filled >= o.amount) status = "§afilled";
			else if (o.outbid) status = "§coutbid §7(" + TextUtil.formatCoins(o.top) + ")";
			else status = "§7" + o.filled + "/" + o.amount;
			out.add(Component.literal((o.buy ? "§aB " : "§6S ") + "§f" + o.name + " §7@ " + TextUtil.formatCoins(o.price) + " " + status));
		}
		return out;
	}
}
