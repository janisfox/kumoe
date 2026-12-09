package dev.janisfox.misc;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.price.PriceKeys;
import dev.janisfox.price.Prices;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * George's pet offer: in his menu, compares the coins he offers for the pet you put in with that pet's lowest BIN,
 * so you can see whether selling on the Auction House pays more. The menu title and the offer line are written from
 * memory (fixable through patterns.json). Display only.
 */
final class GeorgeOffer {
	/** Menu title (unverified): {@code "Offer Pets"}. */
	private static final Pattern MENU = Patterns.compile("misc.GeorgeOffer.MENU", "(?i)^(?:Offer Pets|George.*)$");
	/** Lore of the offer button (unverified), e.g. {@code "Offer: 1,250,000 coins"} or {@code "George will pay 1,250,000 Coins"}. */
	private static final Pattern OFFER = Patterns.compile("misc.GeorgeOffer.OFFER", "(?i)^.*?\\b([\\d,]+(?:\\.\\d+)?) coins\\b.*$");

	private static String line = "";
	private static int ticks;

	private GeorgeOffer() {}

	static void init() {
		Safe.endTick(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			line = mc.gui.screen() instanceof AbstractContainerScreen<?> s && active(s) ? compute(s) : "";
		});
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (line.isEmpty() || !active(screen)) return;
			g.text(Minecraft.getInstance().font, line, ContainerHooks.left(screen), ContainerHooks.top(screen) - 11, Theme.current.text(), true);
		});
	}

	private static boolean active(AbstractContainerScreen<?> screen) {
		return MiscModule.GEORGE.isEnabled() && SkyBlock.inSkyBlock() && MENU.matcher(ContainerHooks.title(screen)).matches();
	}

	private static String compute(AbstractContainerScreen<?> screen) {
		String petKey = null;
		double offer = 0;
		for (Slot slot : ContainerHooks.containerSlots(screen)) {
			if (!slot.hasItem()) continue;
			ItemStack stack = slot.getItem();
			PriceKeys keys = PriceKeys.of(stack);
			if (keys != null && "PET".equals(keys.id())) {
				if (petKey == null) petKey = keys.auction();
				continue;
			}
			for (String l : MiscUtil.lore(stack)) {
				Matcher m = OFFER.matcher(l.trim());
				if (m.matches()) offer = Math.max(offer, TextUtil.parseNumber(m.group(1)));
			}
		}
		if (petKey == null || offer <= 0 || Double.isNaN(offer)) return "";
		return verdict(offer, Prices.lowestBin(petKey));
	}

	/** {@code "George 1.2M · lowest BIN 3.4M: the Auction House pays more"}; package-private for tests. */
	static String verdict(double offer, Double bin) {
		String george = "§7George §6" + TextUtil.formatCoinsShort(offer);
		if (bin == null || bin <= 0) return george + " §8· no lowest BIN for this pet";
		String market = " §7· lowest BIN §6" + TextUtil.formatCoinsShort(bin);
		return george + market + (bin > offer ? "§7: §athe Auction House pays more" : "§7: §aGeorge pays more");
	}
}
