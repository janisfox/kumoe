package dev.janisfox.crimson;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.feature.Category;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.price.PriceKeys;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.tracker.ProfitTracker;
import dev.janisfox.tracker.TrackerHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Kuudra chest profit. When the player clicks "Open Reward Chest" in a Kuudra reward chest, the reward items shown in
 * the menu are valued and added to a {@link ProfitTracker}, the coin cost and the configured key cost are subtracted
 * and a run is counted. Reads only; the click itself is the player's.
 */
final class KuudraProfit {
	// Example lore line of the open button: "Cost" then "2,000,000 Coins" (the number is what counts).
	private static final Pattern COST = Patterns.compile("crimson.KuudraProfit.COST", "(?i)^([\\d,]+) coins$");

	private static ProfitTracker tracker;
	private static Object lastScreen;

	private KuudraProfit() {}

	static void init() {
		tracker = new ProfitTracker("kuudra", "Kuudra chests", Category.CRIMSON);
		TrackerHud.register(tracker, () -> CrimsonModule.KUUDRA_PROFIT.isEnabled() && CrimsonModule.active(), 0.01f, 0.55f);
		ContainerHooks.onSlotClick((screen, slot, button, input) -> {
			if (slot != null && CrimsonModule.KUUDRA_PROFIT.isEnabled() && SkyBlock.isOn(Island.KUUDRA)
				&& ContainerHooks.isContainerSlot(slot) && slot.hasItem()
				&& TextUtil.strip(slot.getItem().getHoverName().getString()).contains("Open Reward Chest")
				&& lastScreen != screen) {
				lastScreen = screen;
				record(screen, slot);
			}
			return false;
		});
	}

	private static void record(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen, Slot button) {
		double cost = 0;
		for (String line : lore(button.getItem())) {
			Matcher m = COST.matcher(line);
			if (m.matches()) cost = TextUtil.parseNumber(m.group(1));
		}
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			if (s == button || !s.hasItem()) continue;
			ItemStack stack = s.getItem();
			String name = TextUtil.strip(stack.getHoverName().getString());
			if (name.contains("Chest") || name.contains("Reroll")) continue;
			if (SkyBlockItem.idOf(stack).isEmpty()) continue;
			PriceKeys keys = PriceKeys.of(stack);
			tracker.addItem(keys == null ? SkyBlockItem.idOf(stack) : keys.bazaar(), stack.getCount());
		}
		double total = (Double.isNaN(cost) ? 0 : cost) + CrimsonModule.KEY_COST.get();
		if (total > 0) tracker.addCoins(-total);
		tracker.addCount("Runs");
	}

	private static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return List.of();
		return lore.lines().stream().map(c -> TextUtil.strip(c.getString()).trim()).toList();
	}
}
