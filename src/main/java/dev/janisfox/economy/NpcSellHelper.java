package dev.janisfox.economy;

import java.util.List;

import dev.janisfox.price.PriceKeys;
import dev.janisfox.price.Prices;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * NPC sell helper: while an NPC shop is open, marks the items in your inventory that sell for clearly more on the
 * Bazaar / Auction House than to the NPC, and adds an "NPC vs market" line to their tooltips. Display only; selling
 * stays the player's own click. Off on Ironman / Stranded, where the NPC is the only market.
 */
final class NpcSellHelper {
	/** How often the "is this an NPC shop" check runs per open screen. */
	private static final long CONTEXT_MS = 250;
	/** Slot index cache size; player inventories have well under this many slots in any menu. */
	private static final int SLOTS = 128;

	/** Verdict for one stack: whether the NPC or the market pays more. */
	private enum Verdict { NONE, NPC, MARKET }

	private record Quote(double npc, double market, Verdict verdict) {
		static final Quote NONE = new Quote(0, 0, Verdict.NONE);
	}

	private static AbstractContainerScreen<?> contextScreen;
	private static long contextAt;
	private static boolean context;

	private static final ItemStack[] cachedStacks = new ItemStack[SLOTS];
	private static final Quote[] cachedQuotes = new Quote[SLOTS];
	private static long cachedStamp = Long.MIN_VALUE;
	private static int cachedPercent = -1;

	private NpcSellHelper() {}

	static void init() {
		ContainerHooks.slotOverlay(NpcSellHelper::overlay);
		ItemTooltipCallback.EVENT.register((stack, tooltipContext, flag, lines) -> {
			if (!ValueSettings.NPC_SELL.isEnabled() || !ValueSettings.NPC_SELL_TOOLTIP.get()) return;
			if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen) || !inShop(screen)) return;
			Component line = tooltip(quote(stack));
			if (line != null) lines.add(line);
		});
	}

	// ---------------------------------------------------------------- overlay

	private static void overlay(AbstractContainerScreen<?> screen, Slot slot, GuiGraphicsExtractor g) {
		if (!ValueSettings.NPC_SELL.isEnabled() || ContainerHooks.isContainerSlot(slot) || !slot.hasItem()) return;
		if (!inShop(screen)) return;
		Quote q = cached(slot);
		Theme t = Theme.current;
		if (q.verdict == Verdict.MARKET) {
			g.outline(slot.x, slot.y, 16, 16, t.danger());
		} else if (q.verdict == Verdict.NPC && ValueSettings.NPC_SELL_MARK_NPC.get()) {
			g.outline(slot.x, slot.y, 16, 16, t.success());
		}
	}

	/** Quote of the stack in {@code slot}, recomputed only when the stack, prices or threshold changed. */
	private static Quote cached(Slot slot) {
		long stamp = Prices.stamp();
		int percent = ValueSettings.NPC_SELL_PERCENT.value();
		if (stamp != cachedStamp || percent != cachedPercent) {
			java.util.Arrays.fill(cachedStacks, null);
			cachedStamp = stamp;
			cachedPercent = percent;
		}
		int i = slot.index;
		if (i < 0 || i >= SLOTS) return quote(slot.getItem());
		ItemStack stack = slot.getItem();
		if (cachedStacks[i] != stack || cachedQuotes[i] == null) {
			cachedStacks[i] = stack;
			cachedQuotes[i] = quote(stack);
		}
		return cachedQuotes[i];
	}

	// ---------------------------------------------------------------- prices

	private static Quote quote(ItemStack stack) {
		if (stack == null || stack.isEmpty() || ValueSettings.npcOnly()) return Quote.NONE;
		PriceKeys keys = PriceKeys.of(stack);
		if (keys == null) return Quote.NONE;
		Double npcPrice = Prices.npcSell(keys.id());
		double npc = npcPrice == null ? 0 : npcPrice;
		double market = market(keys);
		if (npc <= 0 && market <= 0) return Quote.NONE;
		int count = Math.max(1, stack.getCount());
		Verdict v;
		if (market <= 0) v = Verdict.NPC;
		else if (npc <= 0) v = Verdict.MARKET;
		else v = market >= npc * (1 + ValueSettings.NPC_SELL_PERCENT.value() / 100.0) ? Verdict.MARKET : Verdict.NPC;
		return new Quote(npc * count, market * count, v);
	}

	/** What one unit sells for right now: Bazaar instant sell, else the auction price under the configured basis. */
	private static double market(PriceKeys keys) {
		Prices.BazaarPrice bz = Prices.bazaar(keys.bazaar());
		if (bz != null) return Math.max(0, bz.instantSell());
		Double bin = Prices.binPrice(keys.auction());
		return bin == null ? 0 : bin;
	}

	private static Component tooltip(Quote q) {
		if (q.verdict == Verdict.NONE) return null;
		Theme t = Theme.current;
		MutableComponent line = Component.literal("NPC ").withColor(t.textMuted() & 0xFFFFFF);
		line.append(Component.literal(q.npc > 0 ? TextUtil.formatCoinsShort(q.npc) : "-").withColor(t.text() & 0xFFFFFF));
		line.append(Component.literal("  Market ").withColor(t.textMuted() & 0xFFFFFF));
		line.append(Component.literal(q.market > 0 ? TextUtil.formatCoinsShort(q.market) : "-").withColor(t.text() & 0xFFFFFF));
		if (q.verdict == Verdict.MARKET) {
			line.append(Component.literal("  sell on market").withColor(t.danger() & 0xFFFFFF));
		} else {
			line.append(Component.literal("  NPC is fine").withColor(t.success() & 0xFFFFFF));
		}
		return line;
	}

	// ---------------------------------------------------------------- shop detection

	private static boolean inShop(AbstractContainerScreen<?> screen) {
		if (!SkyBlock.inSkyBlock()) return false;
		long now = System.currentTimeMillis();
		if (screen != contextScreen || now - contextAt > CONTEXT_MS) {
			contextScreen = screen;
			contextAt = now;
			context = isShop(screen);
		}
		return context;
	}

	/** NPC shops have a "Sell Item" slot or a "Click to buy back" entry; their titles are just the NPC's name. */
	private static boolean isShop(AbstractContainerScreen<?> screen) {
		List<Slot> slots = ContainerHooks.containerSlots(screen);
		for (Slot slot : slots) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String name = TextUtil.strip(stack.getHoverName().getString());
			if (name.equals("Sell Item") || name.equals("Sell Items")) return true;
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore == null) continue;
			for (Component line : lore.lines()) {
				if (TextUtil.strip(line.getString()).contains("Click to buy back")) return true;
			}
		}
		return false;
	}
}
