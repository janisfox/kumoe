package dev.janisfox.price;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import dev.janisfox.config.CoreSettings;
import dev.janisfox.economy.ValueSettings;
import dev.janisfox.economy.ValueTooltip;
import dev.janisfox.feature.Features;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

/**
 * Appends a price block to SkyBlock item tooltips:
 *
 * <pre>
 * Prices ×64 · 2m ago
 * Bazaar Buy    79,008   1,234.5 ea
 * Bazaar Sell   77,000   1,203.1 ea
 * Craft Cost    70,400   11% cheaper
 * </pre>
 *
 * Totals are for the whole stack. Each line has its own toggle under
 * {@link dev.janisfox.feature.Category#PRICES}.
 */
public final class PriceTooltip {
	private PriceTooltip() {}

	private record Row(String label, double each, Component note) {}

	public static void init() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			List<Component> extra = Features.PRICE_TOOLTIP.isEnabled() ? build(stack) : List.of();
			List<Component> value = ValueTooltip.lines(stack);
			if (extra.isEmpty() && value.isEmpty()) return;
			lines.add(Component.empty());
			lines.addAll(extra);
			lines.addAll(value);
		});
	}

	/** Whether any price line is switched on, i.e. whether prices need fetching at all. */
	public static boolean anyEnabled() {
		return (Features.PRICE_TOOLTIP.isEnabled()
			&& (Features.PRICE_BAZAAR.isEnabled() || Features.PRICE_BIN.isEnabled()
				|| Features.PRICE_NPC.isEnabled() || Features.PRICE_CRAFT.isEnabled()))
			|| ValueSettings.needsPrices();
	}

	private static List<Component> build(ItemStack stack) {
		PriceKeys keys = PriceKeys.of(stack);
		if (keys == null) return List.of();
		Theme t = Theme.current;
		int count = Math.max(1, stack.getCount());
		List<Row> rows = new ArrayList<>(5);
		Duration age = null;
		Double market = null;

		Prices.BazaarPrice bz = Prices.bazaar(keys.bazaar());
		if (bz != null) {
			if (bz.instantBuy() > 0) market = bz.instantBuy();
			if (Features.PRICE_BAZAAR.isEnabled()) {
				if (bz.instantBuy() > 0) rows.add(new Row("Bazaar Buy", bz.instantBuy(), null));
				if (bz.instantSell() > 0) rows.add(new Row("Bazaar Sell", bz.instantSell(), null));
				age = older(age, Prices.bazaarAge());
			}
		} else {
			// Bazaar items also show up in some BIN feeds; for those the Bazaar price is the one that matters.
			Double bin = Prices.lowestBin(keys.auction());
			if (bin != null && bin > 0) {
				market = bin;
				if (Features.PRICE_BIN.isEnabled()) {
					rows.add(new Row("Lowest BIN", bin, null));
					age = older(age, Prices.lowestBinAge());
				}
			}
		}

		if (Features.PRICE_NPC.isEnabled()) {
			Double npc = Prices.npcSell(keys.id());
			if (npc != null && npc > 0) rows.add(new Row("NPC Sell", npc, null));
		}

		if (Features.PRICE_CRAFT.isEnabled()) {
			Double craft = Recipes.craftCost(keys.auction());
			if (craft != null && craft > 0) rows.add(new Row("Craft Cost", craft, compare(craft, market, t)));
		}

		if (rows.isEmpty()) return List.of();
		List<Component> out = new ArrayList<>(rows.size() + 1);
		out.add(header(count, Features.PRICE_AGE.isEnabled() ? age : null, t));

		Font font = Minecraft.getInstance().font;
		int labelWidth = 0;
		for (Row r : rows) labelWidth = Math.max(labelWidth, font.width(r.label()));
		int valueWidth = 0;
		for (Row r : rows) valueWidth = Math.max(valueWidth, font.width(bold(TextUtil.formatCoinsShort(r.each() * count))));

		for (Row r : rows) {
			String total = TextUtil.formatCoinsShort(r.each() * count);
			MutableComponent line = Component.literal(pad(font, r.label(), labelWidth + 8)).withColor(rgb(t.textMuted()))
				.append(bold(total).withColor(rgb(t.text())));
			Component note = r.note() != null ? r.note()
				: count > 1 ? Component.literal(TextUtil.formatCoinsShort(r.each()) + " ea").withColor(rgb(t.textMuted()))
				: null;
			if (note != null) {
				line.append(Component.literal(spaces(font, valueWidth - font.width(bold(total)) + 8))).append(note);
			}
			out.add(line);
		}
		return out;
	}

	private static Component header(int count, Duration age, Theme t) {
		MutableComponent h = bold("Prices").withColor(rgb(t.accent()));
		if (count > 1) h.append(Component.literal(" ×" + count).withColor(rgb(t.textMuted())));
		if (age != null) {
			long staleAfter = Duration.ofMinutes(Math.max(1, CoreSettings.PRICE_REFRESH_MINUTES.get())).toMillis() * 3;
			int color = age.toMillis() > staleAfter ? t.danger() : t.textMuted();
			h.append(Component.literal(" · " + TextUtil.formatAge(age) + " ago").withColor(rgb(color)));
		}
		return h;
	}

	/** "12% cheaper" / "8% pricier" than buying, or null without a market price. */
	private static Component compare(double craft, Double market, Theme t) {
		if (market == null || market <= 0) return null;
		double diff = (market - craft) / market;
		long pct = Math.round(Math.abs(diff) * 100);
		if (pct == 0) return Component.literal("same as buying").withColor(rgb(t.textMuted()));
		return diff > 0
			? Component.literal(pct + "% cheaper").withColor(rgb(t.success()))
			: Component.literal(pct + "% pricier").withColor(rgb(t.danger()));
	}

	private static MutableComponent bold(String s) {
		return Component.literal(s).withStyle(Style.EMPTY.withBold(true));
	}

	/** {@code s} followed by spaces so the result is about {@code width} pixels wide. */
	private static String pad(Font font, String s, int width) {
		return s + spaces(font, width - font.width(s));
	}

	private static String spaces(Font font, int pixels) {
		int space = Math.max(1, font.width(" "));
		return " ".repeat(Math.max(1, Math.round(pixels / (float) space)));
	}

	private static Duration older(Duration a, Duration b) {
		if (a == null) return b;
		if (b == null) return a;
		return a.compareTo(b) >= 0 ? a : b;
	}

	private static int rgb(int argb) {
		return argb & 0xFFFFFF;
	}
}
