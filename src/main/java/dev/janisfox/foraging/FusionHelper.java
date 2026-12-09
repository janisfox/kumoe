package dev.janisfox.foraging;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.price.Prices;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Shard fusion helper: in a menu whose title contains "Fusion" (the fusion machine's menus; titles and layout are
 * written from memory), lists every shard in the menu with its Bazaar price and stack value next to the menu, most
 * valuable first, so the inputs can be weighed against the possible results. Display only.
 */
final class FusionHelper {
	static final Feature FUSION = Features.register(new Feature("foraging.fusion", Category.FORAGING, "Shard fusion helper")
		.description("In shard fusion menus, lists the shards in the menu with their Bazaar price and total value, most "
			+ "valuable first, so you can compare what goes in with what can come out."));

	private static final int MAX_LINES = 14;
	private static List<String> lines = List.of();
	private static int ticks;

	private FusionHelper() {}

	static void init() {
		Safe.endTick(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			lines = mc.gui.screen() instanceof AbstractContainerScreen<?> screen && active(screen) ? compute(screen) : List.of();
		});
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (lines.isEmpty() || !active(screen)) return;
			Font font = Minecraft.getInstance().font;
			int x = ContainerHooks.left(screen) + ContainerHooks.imageWidth(screen) + 6;
			int y = ContainerHooks.top(screen) + 4;
			Theme t = Theme.current;
			for (int i = 0; i < lines.size(); i++) {
				g.text(font, lines.get(i), x, y + i * 10, i == 0 ? t.accent() : t.text(), true);
			}
		});
	}

	private static boolean active(AbstractContainerScreen<?> screen) {
		return FUSION.isEnabled() && SkyBlock.inSkyBlock()
			&& ContainerHooks.title(screen).toLowerCase(Locale.ROOT).contains("fusion");
	}

	private static List<String> compute(AbstractContainerScreen<?> screen) {
		List<FusionValue.Slot> slots = new ArrayList<>();
		for (Slot slot : ContainerHooks.containerSlots(screen)) {
			if (!slot.hasItem()) continue;
			ItemStack stack = slot.getItem();
			SkyBlockItem sb = SkyBlockItem.of(stack);
			slots.add(new FusionValue.Slot(sb == null ? "" : sb.id(), TextUtil.strip(stack.getHoverName().getString()), stack.getCount()));
		}
		List<FusionValue.Line> found = FusionValue.lines(slots, FusionHelper::price);
		if (found.isEmpty()) return List.of();
		List<String> out = new ArrayList<>();
		out.add("Shards in this menu");
		for (FusionValue.Line l : found) {
			if (out.size() > MAX_LINES) {
				out.add("§7... " + (found.size() - MAX_LINES) + " more");
				break;
			}
			String value = l.unit() > 0 ? "§6" + TextUtil.formatCoinsShort(l.total()) + " §8(" + TextUtil.formatCoinsShort(l.unit()) + " each)" : "§8no price";
			out.add("§f" + l.count() + "x " + l.name() + " " + value);
		}
		return out;
	}

	/** Instant-sell Bazaar price (what the shard is worth to you now), else lowest BIN. */
	private static double price(String id) {
		Prices.BazaarPrice bz = Prices.bazaar(id);
		if (bz != null && bz.instantSell() > 0) return bz.instantSell();
		Double bin = Prices.lowestBin(id);
		return bin == null ? 0 : bin;
	}
}
