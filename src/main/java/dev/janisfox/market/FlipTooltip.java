package dev.janisfox.market;

import java.util.List;

import dev.janisfox.market.BazaarData.Product;
import dev.janisfox.market.Flips.Flip;
import dev.janisfox.price.PriceKeys;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Appends the flip margin and estimated profit per hour to tooltips of Bazaar items:
 *
 * <pre>
 * Flip margin 1,234 (5.2%)
 * ~ 3.4M coins/h  |  210k / week
 * </pre>
 *
 * Only inside Bazaar menus unless {@link MarketSettings#TOOLTIP_ALL} is on.
 */
public final class FlipTooltip {
	private FlipTooltip() {}

	public static void init() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (!MarketSettings.FLIPS.isEnabled() || !BazaarData.isLoaded()) return;
			if (!MarketSettings.TOOLTIP_ALL.get() && !inBazaarMenu()) return;
			PriceKeys keys = PriceKeys.of(stack);
			if (keys == null) return;
			Product p = BazaarData.get(keys.bazaar());
			Flip f = Flips.evaluate(p);
			if (f == null) return;
			lines.addAll(build(f));
		});
	}

	static List<Component> build(Flip f) {
		String sign = f.margin() >= 0 ? "§a" : "§c";
		return List.of(
			Component.literal("§7Flip margin " + sign + TextUtil.formatCoins(f.margin())
				+ " §7(" + sign + String.format("%.1f", f.marginPct()) + "%§7)"),
			Component.literal("§7~ §6" + TextUtil.formatCoinsShort(f.profitPerHour()) + " §7coins/h  §8|  §7"
				+ TextUtil.formatCoinsShort(f.volume()) + " / week"));
	}

	private static boolean inBazaarMenu() {
		if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return false;
		return ContainerHooks.title(screen).startsWith("Bazaar") || ContainerHooks.title(screen).contains("Bazaar Orders");
	}
}
