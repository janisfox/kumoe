package dev.janisfox.farming;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.price.Prices;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Composter menu overlay: organic matter and fuel levels, time left and the cheapest refill.
 *
 * <p>The menu is titled "Composter"; the stock items are found by name ({@code Organic Matter}, {@code Fuel}) and
 * read from lore lines like {@code 12,345 / 40,000}. All of that is unverified. The matter / fuel values per item
 * below are ASSUMED (from memory of the wiki) and only used to rank refills by coins per point.
 */
final class Composter {
	/** Lore: {@code Stored: 12,345 / 40,000} or {@code 12,345/40,000}. */
	private static final Pattern LEVEL = Patterns.compile("farming.Composter.LEVEL", "([\\d,]+(?:\\.\\d+)?)\\s*/\\s*([\\d,]+(?:\\.\\d+)?)");
	/** Lore: {@code Time Left: 1h 5m} or {@code Next compost in: 3m 20s}. */
	private static final Pattern TIME = Patterns.compile("farming.Composter.TIME", "(?i)(?:time left|next compost|compost in|remaining)[^:]*:\\s*(.+)");
	/** Bazaar id -> organic matter per item. Enchanted crops are 160 raw items. */
	private static final Map<String, Double> MATTER = new LinkedHashMap<>();
	/** Bazaar id -> fuel per item. */
	private static final Map<String, Double> FUEL = new LinkedHashMap<>();
	static {
		MATTER.put("WHEAT", 4.0);
		MATTER.put("CARROT_ITEM", 4.0);
		MATTER.put("POTATO_ITEM", 4.0);
		MATTER.put("PUMPKIN", 4.0);
		MATTER.put("MELON", 4.0);
		MATTER.put("SUGAR_CANE", 4.0);
		MATTER.put("CACTUS", 4.0);
		MATTER.put("ENCHANTED_BREAD", 4.0 * 160);
		MATTER.put("ENCHANTED_HAY_BLOCK", 4.0 * 160 * 9);
		MATTER.put("ENCHANTED_CARROT", 4.0 * 160);
		MATTER.put("ENCHANTED_POTATO", 4.0 * 160);
		MATTER.put("ENCHANTED_PUMPKIN", 4.0 * 160);
		MATTER.put("ENCHANTED_SUGAR", 4.0 * 160);
		MATTER.put("ENCHANTED_CACTUS_GREEN", 4.0 * 160);
		FUEL.put("BIOFUEL", 3000.0);
		FUEL.put("VOLTA", 10000.0);
		FUEL.put("OIL_BARREL", 10000.0);
	}

	private static List<Component> panel = List.of();
	private static long panelStamp;

	private Composter() {}

	static void init() {
		ContainerHooks.onRender(Composter::render);
	}

	private static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (!FarmingConfig.COMPOSTER.isEnabled() || !SkyBlock.isOn(Island.GARDEN)) return;
		if (!ContainerHooks.title(screen).toLowerCase(java.util.Locale.ROOT).contains("composter")) return;
		long stamp = Prices.stamp() + (System.currentTimeMillis() / 1000);
		if (stamp != panelStamp) {
			panelStamp = stamp;
			panel = build(screen);
		}
		if (panel.isEmpty()) return;
		Font font = Minecraft.getInstance().font;
		Theme t = Theme.current;
		int w = 0;
		for (Component c : panel) w = Math.max(w, font.width(c));
		int pw = w + 12, ph = panel.size() * (font.lineHeight + 2) + 8;
		int x = ContainerHooks.left(screen) + ContainerHooks.imageWidth(screen) + 6;
		if (x + pw > screen.width) x = Math.max(2, ContainerHooks.left(screen) - pw - 6);
		int y = ContainerHooks.top(screen);
		Draw.box(g, x, y, pw, ph, t.panel(), t.border());
		int ty = y + 5;
		for (int i = 0; i < panel.size(); i++) {
			g.text(font, panel.get(i), x + 6, ty, i == 0 ? t.accent() : t.text(), false);
			ty += font.lineHeight + 2;
		}
	}

	private static List<Component> build(AbstractContainerScreen<?> screen) {
		List<Component> out = new ArrayList<>();
		out.add(Component.literal("§lComposter"));
		double matterLeft = -1, fuelLeft = -1;
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			ItemStack stack = s.getItem();
			if (stack.isEmpty()) continue;
			String name = TextUtil.clean(stack.getHoverName().getString());
			boolean matter = name.contains("Organic Matter"), fuel = name.equals("Fuel") || name.contains("Fuel");
			boolean timeItem = name.contains("Compost") || matter || fuel;
			if (!matter && !fuel && !timeItem) continue;
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore == null) continue;
			for (Component c : lore.lines()) {
				String line = TextUtil.clean(c.getString());
				Matcher m = LEVEL.matcher(line);
				if ((matter || fuel) && m.find()) {
					double cur = TextUtil.parseNumber(m.group(1)), max = TextUtil.parseNumber(m.group(2));
					String label = matter ? "Organic matter" : "Fuel";
					out.add(Component.literal("§7" + label + ": §f" + TextUtil.formatCoinsShort(cur) + " §8/ §f" + TextUtil.formatCoinsShort(max)));
					if (matter) matterLeft = max - cur; else fuelLeft = max - cur;
				}
				Matcher tm = TIME.matcher(line);
				if (tm.find()) out.add(Component.literal("§7Time left: §f" + tm.group(1).trim()));
			}
		}
		if (out.size() == 1) return List.of();
		String best = cheapest(MATTER);
		if (best != null) out.add(Component.literal("§7Cheapest matter: " + best + (matterLeft > 0 ? " §8(" + TextUtil.formatCoinsShort(matterLeft) + " missing)" : "")));
		String bestFuel = cheapest(FUEL);
		if (bestFuel != null) out.add(Component.literal("§7Cheapest fuel: " + bestFuel + (fuelLeft > 0 ? " §8(" + TextUtil.formatCoinsShort(fuelLeft) + " missing)" : "")));
		return out;
	}

	private static String cheapest(Map<String, Double> table) {
		String bestId = null;
		double bestRate = Double.MAX_VALUE;
		for (var e : table.entrySet()) {
			Prices.BazaarPrice bz = Prices.bazaar(e.getKey());
			if (bz == null || bz.instantBuy() <= 0) continue;
			double rate = bz.instantBuy() / e.getValue();
			if (rate < bestRate) { bestRate = rate; bestId = e.getKey(); }
		}
		if (bestId == null) return null;
		return "§f" + bestId.toLowerCase(java.util.Locale.ROOT).replace('_', ' ') + " §6" + String.format("%.2f", bestRate) + "/pt";
	}
}
