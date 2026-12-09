package dev.janisfox.foraging;

import java.time.Duration;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.RateTracker;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Heart of the Forest helper, same shape as the HOTM helper: level as stack size, a summary with the whispers the next
 * levels cost, whispers per hour, and a toast once you can afford the cheapest next level. Display only.
 */
final class Hotf {
	/** Menu title (unverified): {@code "Heart of the Forest"}. */
	private static final String TITLE = "Heart of the Forest";
	/** Lore: {@code "Level 3/10"}. */
	private static final Pattern LEVEL = Patterns.compile("foraging.Hotf.LEVEL", "^Level (\\d+)(?:/(\\d+))?$");
	/** Lore cost line: {@code "1,234 Whispers"} or {@code "1,234 Forest Whispers"}. */
	private static final Pattern COST = Patterns.compile("foraging.Hotf.COST", "^([\\d,]+) (?:Forest )?Whispers$");
	/** Lore: {@code "Forest Whispers: 12,345"} (the amount you own). */
	private static final Pattern OWNED = Patterns.compile("foraging.Hotf.OWNED", "^(?:Forest )?Whispers: ([\\d,]+)$");
	/** Chat or action bar: {@code "+25 Forest Whispers"}. */
	private static final Pattern GAIN = Patterns.compile("foraging.Hotf.GAIN", "\\+([\\d,]+) (?:Forest )?Whispers");

	private static final RateTracker RATE = new RateTracker(Duration.ofSeconds(120));
	private static long owned = -1, cheapest = -1, nextTotal;
	private static int levels, maxLevels;
	private static String summary = "";
	private static boolean notified;
	private static int ticks;

	private Hotf() {}

	static void init() {
		ChatHooks.onChat(GAIN, Hotf::gain);
		ChatHooks.onActionBar(GAIN, Hotf::gain);
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!ForagingModule.HOTF.isEnabled() || !isHotf(screen) || !ContainerHooks.isContainerSlot(slot) || !slot.hasItem()) return;
			int[] lv = level(slot.getItem());
			if (lv == null || lv[0] <= 0) return;
			String s = Integer.toString(lv[0]);
			var font = Minecraft.getInstance().font;
			int color = lv[1] > 0 && lv[0] >= lv[1] ? Theme.current.accent() : 0xFFFFFFFF;
			g.text(font, s, slot.x + 17 - font.width(s), slot.y + 9, color, true);
		});
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!ForagingModule.HOTF.isEnabled() || !isHotf(screen) || summary.isEmpty()) return;
			g.text(Minecraft.getInstance().font, summary, ContainerHooks.left(screen), ContainerHooks.top(screen) - 11, Theme.current.textMuted(), true);
		});
		Safe.endTick(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			if (!ForagingModule.HOTF.isEnabled()) return;
			if (mc.gui.screen() instanceof AbstractContainerScreen<?> screen && isHotf(screen)) scan(screen);
			else if (ForagingModule.HOTF_REMIND.get()) remind();
		});
	}

	private static void gain(Matcher m) {
		if (!ForagingModule.HOTF.isEnabled()) return;
		double n = TextUtil.parseNumber(m.group(1));
		if (Double.isNaN(n)) return;
		RATE.add(n);
		if (owned >= 0) owned += (long) n;
	}

	private static boolean isHotf(AbstractContainerScreen<?> screen) {
		return ContainerHooks.title(screen).equals(TITLE);
	}

	private static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return List.of();
		return lore.lines().stream().map(c -> TextUtil.strip(c.getString()).trim()).toList();
	}

	private static int[] level(ItemStack stack) {
		for (String line : lore(stack)) {
			Matcher m = LEVEL.matcher(line);
			if (m.matches()) return new int[] {Integer.parseInt(m.group(1)), m.group(2) == null ? 0 : Integer.parseInt(m.group(2))};
		}
		return null;
	}

	private static void scan(AbstractContainerScreen<?> screen) {
		int sum = 0, max = 0;
		long cheap = Long.MAX_VALUE, total = 0;
		boolean any = false;
		for (Slot slot : ContainerHooks.containerSlots(screen)) {
			if (!slot.hasItem()) continue;
			ItemStack stack = slot.getItem();
			List<String> lines = lore(stack);
			boolean perk = false;
			boolean maxed = false;
			for (String line : lines) {
				Matcher m = LEVEL.matcher(line);
				if (m.matches()) {
					perk = true;
					sum += Integer.parseInt(m.group(1));
					if (m.group(2) != null) {
						max += Integer.parseInt(m.group(2));
						maxed = Integer.parseInt(m.group(1)) >= Integer.parseInt(m.group(2));
					}
				}
				Matcher o = OWNED.matcher(line);
				if (o.matches()) owned = (long) TextUtil.parseNumber(o.group(1));
			}
			if (!perk) continue;
			any = true;
			if (maxed) continue;
			for (String line : lines) {
				Matcher m = COST.matcher(line);
				if (!m.matches()) continue;
				long cost = (long) TextUtil.parseNumber(m.group(1));
				cheap = Math.min(cheap, cost);
				total += cost;
			}
		}
		if (!any) return;
		levels = sum;
		maxLevels = max;
		cheapest = cheap == Long.MAX_VALUE ? -1 : cheap;
		nextTotal = total;
		StringBuilder sb = new StringBuilder("HOTF ").append(levels);
		if (maxLevels > 0) sb.append('/').append(maxLevels).append(" levels");
		if (nextTotal > 0) sb.append("  next ").append(TextUtil.formatCoinsShort(nextTotal)).append(" whispers");
		if (RATE.total() > 0) sb.append("  ").append(TextUtil.formatCoinsShort(RATE.perHour())).append("/h");
		summary = sb.toString();
	}

	private static void remind() {
		if (cheapest < 0 || owned < 0) return;
		boolean enough = owned >= cheapest;
		if (enough && !notified) {
			notified = true;
			Notify.toast("Heart of the Forest", "You can afford a perk level (" + TextUtil.formatCoinsShort(cheapest) + " whispers).");
		} else if (!enough) notified = false;
	}
}
