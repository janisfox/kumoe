package dev.janisfox.foraging;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.feature.Category;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.tracker.ProfitTracker;
import dev.janisfox.tracker.TrackerHud;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.RateTracker;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Foraging progress and profit. XP comes from the action bar, items from an inventory diff every half second (skipped
 * while a screen is open, so moving items around is never counted). Display only.
 */
final class ForagingProfit {
	/** Action bar: {@code "+12.5 Foraging (45.32%)"} (percent form). */
	private static final Pattern XP_PCT = Patterns.compile("foraging.ForagingProfit.XP_PCT", "\\+([\\d,.]+) Foraging \\(([\\d,.]+)%\\)");
	/** Action bar: {@code "+12.5 Foraging (1,234/5,000)"} (raw form). */
	private static final Pattern XP_RAW = Patterns.compile("foraging.ForagingProfit.XP_RAW", "\\+([\\d,.]+) Foraging \\(([\\d,.]+)/([\\d,.]+)\\)");

	private static ProfitTracker tracker;
	private static final RateTracker XP_RATE = new RateTracker(java.time.Duration.ofSeconds(90));
	private static double sessionXp, progress = -1;
	private static final Map<String, Integer> LAST = new HashMap<>(), NOW = new HashMap<>();
	private static boolean primed;
	private static int ticks;

	private ForagingProfit() {}

	static boolean here() {
		return SkyBlock.isOn(Island.THE_PARK, Island.GALATEA);
	}

	static void init() {
		tracker = new ProfitTracker("foraging", "Foraging", Category.FORAGING);
		TrackerHud.register(tracker, () -> ForagingModule.TREES.isEnabled() && here(), 0.01f, 0.45f);
		ChatHooks.onActionBar(XP_PCT, m -> xp(m, false));
		ChatHooks.onActionBar(XP_RAW, m -> xp(m, true));
		Safe.endTick(ForagingProfit::tick);
		TextHud.of("foraging.progress", "Foraging progress", ForagingProfit::lines)
			.title("Foraging")
			.refreshTicks(10)
			.minWidth(100)
			.at(0.01f, 0.3f)
			.showWhen(() -> ForagingModule.TREES.isEnabled() && sessionXp > 0)
			.register();
	}

	private static void xp(Matcher m, boolean raw) {
		if (!ForagingModule.TREES.isEnabled()) return;
		double gained = TextUtil.parseNumber(m.group(1));
		if (Double.isNaN(gained)) return;
		sessionXp += gained;
		XP_RATE.add(gained);
		if (raw) {
			double cur = TextUtil.parseNumber(m.group(2)), max = TextUtil.parseNumber(m.group(3));
			if (!Double.isNaN(cur) && max > 0) progress = cur / max * 100;
		} else {
			double p = TextUtil.parseNumber(m.group(2));
			if (!Double.isNaN(p)) progress = p;
		}
	}

	private static void tick(Minecraft mc) {
		if (++ticks < 10) return;
		ticks = 0;
		if (mc.player == null || !ForagingModule.TREES.isEnabled() || !here() || mc.gui.screen() != null) {
			primed = false;
			return;
		}
		NOW.clear();
		for (ItemStack stack : mc.player.getInventory().getNonEquipmentItems()) {
			if (stack.isEmpty()) continue;
			String id = SkyBlockItem.idOf(stack);
			if (!id.isEmpty()) NOW.merge(id, stack.getCount(), Integer::sum);
		}
		if (primed) {
			for (Map.Entry<String, Integer> e : NOW.entrySet()) {
				int gained = e.getValue() - LAST.getOrDefault(e.getKey(), 0);
				if (gained > 0) tracker.addItem(e.getKey(), gained);
			}
		}
		LAST.clear();
		LAST.putAll(NOW);
		primed = true;
	}

	private static List<Component> lines() {
		Theme t = Theme.current;
		String rate = XP_RATE.total() > 0 ? String.format(Locale.ROOT, " (%s/h)", TextUtil.formatCoinsShort(XP_RATE.perHour())) : "";
		Component xpLine = Component.literal("XP " + TextUtil.formatCoinsShort(sessionXp) + rate).withColor(t.text());
		if (progress < 0) return List.of(xpLine);
		return List.of(xpLine, Component.literal(String.format(Locale.ROOT, "Level progress %.1f%%", progress)).withColor(t.textMuted()));
	}
}
