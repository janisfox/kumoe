package dev.janisfox.foraging;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.farming.ItemNames;
import dev.janisfox.price.PriceKeys;
import dev.janisfox.price.Prices;
import dev.janisfox.screen.ContainerHooks;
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
 * Starlyn sisters (Agatha and Miria) coupon shops: adds the profit of each offer to its tooltip, as sell value minus
 * the price of the cost items, and per coupon. Cost lines look like {@code "Enchanted Spruce Log x32"} below a
 * {@code "Cost"} header; this format is a guess and needs an in-game check.
 */
final class Starlyn {
	private static final Pattern COST_LINE = Patterns.compile("foraging.Starlyn.COST_LINE", "^(?:(\\d[\\d,]*)x )?(.+?)(?: x(\\d[\\d,]*))?$");

	private Starlyn() {}

	static void init() {
		Safe.tooltip((stack, context, flag, lines) -> {
			if (!ForagingModule.STARLYN.isEnabled() || stack.isEmpty()) return;
			if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
			String title = ContainerHooks.title(screen);
			if (!title.equals("Agatha's Shop") && !title.equals("Miria's Shop")) return;
			ItemNames.ensureLoaded();
			List<String> lore = lore(stack);
			int header = -1;
			for (int i = 0; i < lore.size(); i++) if (lore.get(i).trim().equals("Cost")) header = i;
			if (header < 0) return;
			double cost = 0, coupons = 0;
			for (int i = header + 1; i < lore.size() && !lore.get(i).isBlank(); i++) {
				Matcher m = COST_LINE.matcher(lore.get(i).trim());
				if (!m.matches()) continue;
				String amountText = m.group(1) != null ? m.group(1) : m.group(3);
				double amount = amountText == null ? 1 : TextUtil.parseNumber(amountText);
				if (Double.isNaN(amount)) amount = 1;
				String name = m.group(2).trim();
				if (name.toLowerCase(Locale.ROOT).contains("coupon")) {
					coupons += amount;
					continue;
				}
				String id = ItemNames.idOf(name);
				Prices.BazaarPrice bz = id == null ? null : Prices.bazaar(id);
				Double bin = id == null ? null : Prices.lowestBin(id);
				cost += amount * (bz != null ? bz.instantBuy() : bin != null ? bin : 0);
			}
			double worth = worth(stack);
			if (worth <= 0 || coupons <= 0) return;
			double profit = worth - cost;
			lines.add(Component.empty());
			lines.add(Component.literal("§7Sell value: §6" + TextUtil.formatCoinsShort(worth) + " §7Cost: §6" + TextUtil.formatCoinsShort(cost)));
			lines.add(Component.literal("§7Profit per coupon: §6" + TextUtil.formatCoinsShort(profit / coupons)));
		});
	}

	private static double worth(ItemStack stack) {
		PriceKeys keys = PriceKeys.of(stack);
		if (keys == null) return 0;
		double v = 0;
		Prices.BazaarPrice bz = Prices.bazaar(keys.bazaar());
		if (bz != null) v = bz.instantSell();
		Double bin = Prices.lowestBin(keys.auction());
		if (bin != null && bin > v) v = bin;
		return v * stack.getCount();
	}

	private static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return List.of();
		List<String> out = new ArrayList<>(lore.lines().size());
		for (Component c : lore.lines()) out.add(TextUtil.clean(c.getString()));
		return out;
	}
}
