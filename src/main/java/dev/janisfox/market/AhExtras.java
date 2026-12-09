package dev.janisfox.market;

import java.util.Locale;
import java.util.regex.Pattern;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.compat.Compat;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.input.KeybindSetting;
import dev.janisfox.price.PriceKeys;
import dev.janisfox.price.Prices;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;

/**
 * Auction house helpers: outbid warning, "copy underbid price" key (lowest BIN minus one coin) and a key that opens the
 * hovered item on a price website. All three act only on your key press or on a chat line, nothing is sent to the server.
 */
public final class AhExtras {
	// Example: "[Auction] Steve bid 1,234,567 coins on Hyperion and outbid you!"  (wording differs; matched loosely)
	private static final Pattern OUTBID_CHAT = Patterns.compile("market.AhExtras.OUTBID_CHAT", "^\\[Auction] (\\w{1,16}) .*outbid you.*$");

	public static final Feature OUTBID = Features.register(new Feature("market.outbid", Category.BAZAAR_AH, "Auction outbid warning")
		.description("Warns with a toast when someone outbids you on an auction."));
	public static final Feature COPY = Features.register(new Feature("market.underbid", Category.BAZAAR_AH, "Copy underbid price")
		.description("Press the key over an item in an auction menu to copy (lowest BIN - 1) to the clipboard, ready for the price sign."));
	public static final Feature SITE = Features.register(new Feature("market.site", Category.BAZAAR_AH, "Open on price website")
		.description("Press the key over an item to open its price history on sky.coflnet.com."));

	public static final KeybindSetting COPY_KEY = Settings.register(new KeybindSetting("copy_underbid", "Copy underbid price", InputConstants.UNKNOWN.getValue())
		.description("Over an item in a container: copies lowest BIN minus one coin."));
	public static final KeybindSetting SITE_KEY = Settings.register(new KeybindSetting("price_site", "Open price website", InputConstants.UNKNOWN.getValue())
		.description("Over an item in a container: opens it on a price website."));

	private AhExtras() {}

	static void init() {
		ChatHooks.onChat(OUTBID_CHAT, m -> {
			if (OUTBID.isEnabled()) Notify.toast("Outbid", m.group(1) + " outbid you on an auction.");
		});
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				boolean copy = COPY.isEnabled() && COPY_KEY.matches(event);
				boolean site = SITE.isEnabled() && SITE_KEY.matches(event);
				if (!copy && !site) return true;
				Slot hovered = ContainerHooks.hoveredSlot(container);
				if (hovered == null || !hovered.hasItem()) return true;
				PriceKeys keys = PriceKeys.of(hovered.getItem());
				if (keys == null) return true;
				if (copy) copyUnderbid(keys);
				else openSite(keys, container);
				return false;
			});
		});
	}

	private static void copyUnderbid(PriceKeys keys) {
		Double bin = Prices.lowestBin(keys.auction());
		if (bin == null || bin <= 1) {
			Notify.toast("Underbid", "No lowest BIN known for this item.");
			return;
		}
		String price = Long.toString((long) Math.floor(bin) - 1);
		Minecraft.getInstance().keyboardHandler.setClipboard(price);
		Notify.toast("Copied " + price, "Lowest BIN " + TextUtil.formatCoinsShort(bin) + " minus 1 coin");
	}

	private static void openSite(PriceKeys keys, AbstractContainerScreen<?> screen) {
		String id = keys.id().toUpperCase(Locale.ROOT);
		Compat.confirmLink(screen, "https://sky.coflnet.com/item/" + id, true);
	}

}
