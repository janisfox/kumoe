package dev.janisfox.mining;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Heart of the Mountain helper. In the HOTM menu every perk shows its level as a stack size, a summary line shows the
 * total progress and the powder the next levels cost; a toast tells you when a powder type covers the cheapest next
 * level seen in the menu. Display only.
 */
final class HotmHelper {
	/** Menu title: {@code "Heart of the Mountain"}. */
	private static final String TITLE = "Heart of the Mountain";
	/** Lore: {@code "Level 25/50"} (also {@code "Level 25"} for unlimited perks, then max is 0). */
	private static final Pattern LEVEL = Patterns.compile("mining.HotmHelper.LEVEL", "^Level (\\d+)(?:/(\\d+))?$");
	/** Lore under "Cost": {@code "12,345 Mithril Powder"}. */
	private static final Pattern COST = Patterns.compile("mining.HotmHelper.COST", "^([\\d,]+) (Mithril|Gemstone|Glacite) Powder$");

	private static final String[] TYPES = {"Mithril", "Gemstone", "Glacite"};
	private static final Map<String, Long> CHEAPEST = new HashMap<>();
	private static final Map<String, Long> NEXT_TOTAL = new HashMap<>();
	private static int levels, maxLevels;
	private static String summary = "";
	private static final Map<String, Boolean> NOTIFIED = new HashMap<>();
	private static int ticks;

	private HotmHelper() {}

	static void init() {
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!MiningModule.HOTM.isEnabled() || !isHotm(screen) || !ContainerHooks.isContainerSlot(slot) || !slot.hasItem()) return;
			int[] lv = level(slot.getItem());
			if (lv == null || lv[0] <= 0) return;
			String s = Integer.toString(lv[0]);
			var font = Minecraft.getInstance().font;
			int color = lv[1] > 0 && lv[0] >= lv[1] ? Theme.current.accent() : 0xFFFFFFFF;
			g.text(font, s, slot.x + 17 - font.width(s), slot.y + 9, color, true);
		});
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!MiningModule.HOTM.isEnabled() || !isHotm(screen) || summary.isEmpty()) return;
			var font = Minecraft.getInstance().font;
			g.text(font, summary, ContainerHooks.left(screen), ContainerHooks.top(screen) - 11, Theme.current.textMuted(), true);
		});
		Safe.endTick(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			if (!MiningModule.HOTM.isEnabled()) return;
			if (mc.gui.screen() instanceof AbstractContainerScreen<?> screen && isHotm(screen)) scan(screen);
			else if (MiningModule.HOTM_REMIND.get()) remind();
		});
	}

	private static boolean isHotm(AbstractContainerScreen<?> screen) {
		return ContainerHooks.title(screen).equals(TITLE);
	}

	/** @return {level, max} of a perk item, or null if it is not a perk */
	private static int[] level(ItemStack stack) {
		for (String line : lore(stack)) {
			Matcher m = LEVEL.matcher(line);
			if (m.matches()) return new int[] {Integer.parseInt(m.group(1)), m.group(2) == null ? 0 : Integer.parseInt(m.group(2))};
		}
		return null;
	}

	private static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return List.of();
		return lore.lines().stream().map(c -> TextUtil.strip(c.getString()).trim()).toList();
	}

	private static void scan(AbstractContainerScreen<?> screen) {
		int sum = 0, max = 0;
		CHEAPEST.clear();
		NEXT_TOTAL.clear();
		boolean any = false;
		for (Slot slot : ContainerHooks.containerSlots(screen)) {
			if (!slot.hasItem()) continue;
			int[] lv = level(slot.getItem());
			if (lv == null) continue;
			any = true;
			sum += lv[0];
			if (lv[1] > 0) {
				max += lv[1];
				if (lv[0] >= lv[1]) continue;
			}
			for (String line : lore(slot.getItem())) {
				Matcher m = COST.matcher(line);
				if (!m.matches()) continue;
				long cost = (long) TextUtil.parseNumber(m.group(1));
				CHEAPEST.merge(m.group(2), cost, Math::min);
				NEXT_TOTAL.merge(m.group(2), cost, Long::sum);
			}
		}
		if (!any) return;
		levels = sum;
		maxLevels = max;
		StringBuilder sb = new StringBuilder("HOTM ").append(levels);
		if (maxLevels > 0) sb.append('/').append(maxLevels).append(" levels (").append(levels * 100 / maxLevels).append("%)");
		for (String type : TYPES) {
			Long n = NEXT_TOTAL.get(type);
			if (n != null) sb.append("  next ").append(type).append(' ').append(TextUtil.formatCoinsShort(n));
		}
		summary = sb.toString();
	}

	private static void remind() {
		for (String type : TYPES) {
			Long cost = CHEAPEST.get(type);
			if (cost == null) continue;
			long have = Powder.current(type);
			boolean enough = have >= cost;
			if (enough && !NOTIFIED.getOrDefault(type, false)) {
				NOTIFIED.put(type, true);
				Notify.toast("HOTM", "You can afford a " + type + " powder perk level (" + TextUtil.formatCoinsShort(cost) + ").");
			} else if (!enough) NOTIFIED.put(type, false);
		}
	}
}
