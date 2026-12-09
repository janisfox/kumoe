package dev.janisfox.mining;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.render.Glow;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Highlights the mobs of the commissions in the tab list (glow) and marks the finished ones in the Commissions menu.
 * Commission blocks are not highlighted (they would need block scanning).
 */
final class CommissionHighlights {
	/** Tab row: {@code "Goblin Slayer: 45%"}, {@code "Ice Walker Slayer: 3%"}, {@code "Star Sentry Puncher: DONE"}. */
	private static final Pattern MOB_ROW = Patterns.compile("mining.CommissionHighlights.MOB_ROW", "^(.+?) (?:Slayer|Puncher|Killer): (\\d+(?:\\.\\d+)?%|DONE)$");
	/** Menu title of the commissions list. */
	private static final String MENU = "Commissions";

	private static volatile List<String> targets = List.of();
	private static int ticks;

	private CommissionHighlights() {}

	static void init() {
		Safe.endTick(mc -> {
			if (++ticks < 20) return;
			ticks = 0;
			if (!MiningModule.COMMISSION_HL.isEnabled() || !MiningModule.inMiningArea()) {
				if (!targets.isEmpty()) targets = List.of();
				return;
			}
			List<String> next = new ArrayList<>();
			for (String row : TabSection.read("Commissions", s -> s.contains(":"))) {
				Matcher m = MOB_ROW.matcher(row);
				if (m.matches() && !m.group(2).equals("DONE")) next.add(m.group(1).toLowerCase(Locale.ROOT));
			}
			targets = next;
		});
		Glow.register(CommissionHighlights::isTarget, () -> Theme.current.accent() & 0xFFFFFF);
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!MiningModule.COMMISSION_HL.isEnabled() || !ContainerHooks.isContainerSlot(slot) || !slot.hasItem()) return;
			if (!ContainerHooks.title(screen).equals(MENU)) return;
			if (completed(slot.getItem())) Draw.border(g, slot.x - 1, slot.y - 1, 18, 18, Theme.current.success());
		});
	}

	private static boolean isTarget(Entity e) {
		List<String> list = targets;
		if (list.isEmpty()) return false;
		SkyBlockMob mob = MobDetector.of(e);
		if (mob == null) return false;
		String name = mob.name().toLowerCase(Locale.ROOT);
		for (String t : list) if (name.contains(t)) return true;
		return false;
	}

	/** Lore of a finished commission contains {@code "COMPLETED"} (or progress 100%). */
	private static boolean completed(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return false;
		for (var c : lore.lines()) {
			String s = TextUtil.strip(c.getString()).trim();
			if (s.equals("COMPLETED") || s.equals("Progress: 100%")) return true;
		}
		return false;
	}
}
