package dev.janisfox.farming;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.price.PriceKeys;
import dev.janisfox.price.Prices;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Tooltip extras for Anita's shop (coins per medal), SkyMart (coins per Copper) and the Greenhouse tab-list HUD.
 * Menu titles and cost lines are guesses, see the patterns.
 */
final class GardenShops {
	/** Lore of an Anita item: {@code 8x Gold Medal} / {@code Cost: 8 Gold Medals}. */
	private static final Pattern MEDAL_COST = Pattern.compile("(?i)([\\d,]+)x? (bronze|silver|gold)(?: jacob's contest)? medals?");
	/** Lore of a SkyMart item: {@code 3,000 Copper} / {@code Cost: 3,000 Copper}. */
	private static final Pattern COPPER_COST = Pattern.compile("(?i)([\\d,]+)x? copper");
	/** Tab header of the Greenhouse widgets: {@code Mutations:} / {@code Greenhouse:} / {@code Crop Mutation:}. */
	private static final Pattern GH_HEADER = Pattern.compile("(?i)^\\s*(?:greenhouse|crop mutations?|mutations?)\\b.*:.*$");

	private static List<Component> greenhouse = List.of();
	private static int ticks;

	private GardenShops() {}

	static void init() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			boolean anita = FarmingConfig.ANITA.isEnabled(), mart = FarmingConfig.SKYMART.isEnabled();
			if ((!anita && !mart) || !SkyBlock.isOn(Island.GARDEN) || stack.isEmpty()) return;
			if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
			String title = ContainerHooks.title(screen).toLowerCase(java.util.Locale.ROOT);
			boolean isAnita = anita && title.contains("anita");
			boolean isMart = mart && title.contains("skymart");
			if (!isAnita && !isMart) return;
			double value = value(stack);
			if (value <= 0) return;
			for (String line : lore(stack)) {
				Matcher m = (isAnita ? MEDAL_COST : COPPER_COST).matcher(line);
				if (!m.find()) continue;
				double n = TextUtil.parseNumber(m.group(1));
				if (n > 0) {
					lines.add(Component.empty());
					lines.add(Component.literal("§7Worth: §6" + TextUtil.formatCoinsShort(value)));
					lines.add(Component.literal("§7Per " + (isAnita ? m.group(2).toLowerCase(java.util.Locale.ROOT) + " medal" : "Copper") + ": §6" + TextUtil.formatCoinsShort(value / n)));
				}
				return;
			}
		});
		TextHud.of("farming.greenhouse", "Greenhouse", () -> greenhouse)
			.title("Greenhouse")
			.refreshTicks(20)
			.at(0.02f, 0.3f)
			.showWhen(() -> FarmingConfig.GREENHOUSE.isEnabled() && inGreenhouse() && !greenhouse.isEmpty())
			.register();
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null || !FarmingConfig.GREENHOUSE.isEnabled() || !inGreenhouse() || ++ticks % 20 != 0) return;
			List<Component> out = new ArrayList<>();
			boolean in = false;
			for (String raw : SkyBlock.tabLines()) {
				String line = TextUtil.clean(raw);
				if (GH_HEADER.matcher(line).matches()) { in = true; out.add(Component.literal("§f" + line.trim())); continue; }
				if (in) {
					if (line.isBlank() || line.endsWith(":")) in = false;
					else out.add(Component.literal("§7" + line.trim()));
				}
			}
			greenhouse = out;
		});
	}

	/** The Greenhouse is a Garden sub-area / own island depending on version; match on any name. */
	private static boolean inGreenhouse() {
		return SkyBlock.inSkyBlock() && (SkyBlock.islandName().toLowerCase(java.util.Locale.ROOT).contains("greenhouse")
			|| SkyBlock.area().toLowerCase(java.util.Locale.ROOT).contains("greenhouse"));
	}

	private static double value(ItemStack stack) {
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
