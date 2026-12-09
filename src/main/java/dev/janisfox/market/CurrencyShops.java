package dev.janisfox.market;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.economy.SackValue;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Coins per point in shops that sell for a non-coin currency: Bits (Community Shop / Elizabeth), Pelts (Trevor),
 * North Stars (Jerry), Fossil Dust and Glacite Powder shops. Tooltip line with the market value of the offer and the
 * coins you get per point spent, and an outline on the best offer of the menu. Copper (SkyMart) and Motes have their
 * own helpers.
 */
public final class CurrencyShops {
	public static final Feature FEATURE = Features.register(new Feature("market.currency_shops", Category.BAZAAR_AH, "Coins per bit and other currencies")
		.description("In shops that cost Bits, Pelts, North Stars or Fossil Dust, shows what each offer is worth on the market per point spent and outlines the best one."));
	public static final BoolSetting HIGHLIGHT = Settings.register(
		new BoolSetting("market.currency_shops.highlight", Category.BAZAAR_AH, "Outline the best offer", true).parent(FEATURE));

	/** Lore line under "Cost": {@code "2,000 Bits"}, {@code "12 Pelts"}, {@code "1.2k North Stars"}. */
	private static final Pattern COST = Patterns.compile("market.CurrencyShops.COST", "(?i)^([\\d,.]+[kKmM]?) (Bits|Pelts?|North Stars?|Fossil Dust|Glacite Powder)$");
	/** Shop offer names often end in a count: {@code "Kismet Feather x2"}. */
	private static final Pattern NAME_COUNT = Patterns.compile("market.CurrencyShops.NAME_COUNT", "^(.+?) x([\\d,]+)$");
	private static final long SCAN_MS = 500;

	/** One priced offer. */
	private record Offer(String currency, double points, double value) {
		double perPoint() { return value / points; }
	}

	private static AbstractContainerScreen<?> scanned;
	private static long scannedAt;
	private static Slot best;

	private CurrencyShops() {}

	static void init() {
		Safe.tooltip((stack, context, flag, lines) -> {
			if (!FEATURE.isEnabled() || !SkyBlock.inSkyBlock()) return;
			if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>)) return;
			Offer o = offer(stack);
			if (o == null) return;
			String unit = unit(o.currency);
			lines.add(Component.literal("§7Market value §6" + TextUtil.formatCoinsShort(o.value)
				+ " §8(§6" + TextUtil.formatCoinsShort(o.perPoint()) + "§8/" + unit + ")"));
		});
		ContainerHooks.slotOverlay(CurrencyShops::overlay);
	}

	private static void overlay(AbstractContainerScreen<?> screen, Slot slot, GuiGraphicsExtractor g) {
		if (!FEATURE.isEnabled() || !HIGHLIGHT.get() || !ContainerHooks.isContainerSlot(slot)) return;
		long now = System.currentTimeMillis();
		if (screen != scanned || now - scannedAt > SCAN_MS) {
			scanned = screen;
			scannedAt = now;
			best = SkyBlock.inSkyBlock() ? findBest(screen) : null;
		}
		if (slot == best) g.outline(slot.x, slot.y, 16, 16, Theme.current.accent());
	}

	private static Slot findBest(AbstractContainerScreen<?> screen) {
		Slot bestSlot = null;
		double bestValue = 0;
		int offers = 0;
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			if (!s.hasItem()) continue;
			Offer o = offer(s.getItem());
			if (o == null) continue;
			offers++;
			if (o.perPoint() > bestValue) {
				bestValue = o.perPoint();
				bestSlot = s;
			}
		}
		return offers >= 2 ? bestSlot : null;
	}

	/** The offer of a shop item, or null if it costs no tracked currency or has no market price. */
	private static Offer offer(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return null;
		List<Component> l = lore.lines();
		String currency = null;
		double points = 0;
		for (int i = 0; i + 1 < l.size(); i++) {
			if (!TextUtil.strip(l.get(i).getString()).trim().equals("Cost")) continue;
			for (int j = i + 1; j < l.size() && j <= i + 4; j++) {
				Matcher m = COST.matcher(TextUtil.strip(l.get(j).getString()).trim());
				if (m.matches()) {
					points = TextUtil.parseNumber(m.group(1));
					currency = m.group(2).toLowerCase(Locale.ROOT);
					break;
				}
			}
			break;
		}
		if (currency == null || Double.isNaN(points) || points <= 0) return null;
		String name = TextUtil.strip(stack.getHoverName().getString()).trim();
		int count = Math.max(1, stack.getCount());
		Matcher nc = NAME_COUNT.matcher(name);
		if (nc.matches()) {
			name = nc.group(1);
			double n = TextUtil.parseNumber(nc.group(2));
			if (!Double.isNaN(n) && n > 0) count = (int) n;
		}
		String id = SkyBlockItem.idOf(stack);
		if (id == null || id.isEmpty()) {
			RepoItems.Item item = RepoItems.byName(name);
			id = item == null ? "" : item.id();
		}
		double unit = SackValue.unitPrice(id);
		if (unit <= 0) return null;
		return new Offer(currency, points, unit * count);
	}

	private static String unit(String currency) {
		if (currency.startsWith("bit")) return "bit";
		if (currency.startsWith("pelt")) return "pelt";
		if (currency.startsWith("north")) return "star";
		if (currency.startsWith("fossil")) return "dust";
		return "powder";
	}
}
