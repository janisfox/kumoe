package dev.janisfox.market;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.ProfileState;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** NPC shop helpers: cost per item and how many you can afford with your purse, as extra tooltip lines. */
public final class NpcShop {
	public static final Feature FEATURE = Features.register(new Feature("market.npcshop", Category.BAZAAR_AH, "NPC shop helper")
		.description("In NPC shops, tooltips show the cost per item and the most you can afford with your purse."));

	// Example lore line after a "Cost" header: "1,500 Coins"
	private static final Pattern COINS = Patterns.compile("market.NpcShop.COINS", "(?i)^([\\d,]+(?:\\.\\d+)?) coins$");

	private NpcShop() {}

	static void init() {
		Safe.tooltip((stack, context, flag, lines) -> {
			if (!FEATURE.isEnabled() || !(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>)) return;
			double cost = cost(stack);
			if (cost <= 0) return;
			int count = Math.max(1, stack.getCount());
			lines.add(Component.empty());
			if (count > 1) lines.add(Component.literal("§7Per item §6" + TextUtil.formatCoinsShort(cost / count)));
			double purse = ProfileState.purse();
			if (purse > 0) {
				long trades = (long) Math.floor(purse / cost);
				lines.add(Component.literal("§7Affordable §f" + trades + (count > 1 ? " §7trades (§f" + trades * count + " §7items)" : "§7x")));
			}
		});
	}

	/** Coin cost listed under a "Cost" lore header, or 0 when the stack is not a shop offer. */
	static double cost(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return 0;
		List<Component> l = lore.lines();
		boolean trade = false;
		double cost = 0;
		for (int i = 0; i < l.size(); i++) {
			String t = TextUtil.strip(l.get(i).getString()).trim();
			if (t.startsWith("Click to trade") || t.startsWith("Click to purchase")) trade = true;
			if (t.equals("Cost") && i + 1 < l.size()) {
				Matcher m = COINS.matcher(TextUtil.strip(l.get(i + 1).getString()).trim());
				if (m.find()) cost = TextUtil.parseNumber(m.group(1));
			}
		}
		return trade ? cost : 0;
	}
}
