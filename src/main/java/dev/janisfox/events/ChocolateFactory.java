package dev.janisfox.events;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/**
 * Chocolate Factory helper. While the factory menu is open it reads every upgrade's cost and gain from the item lore,
 * highlights the best one (lowest cost per extra chocolate per second) and prints a summary line above the menu with
 * time tower charges and barn space. It only draws; it never clicks anything.
 *
 * <p>All patterns come from memory of the lore layout and need an in-game check; items whose lore does not match are
 * ignored.
 */
final class ChocolateFactory {
	private static final String TITLE = "Chocolate Factory";
	// Example lore line (after a "Cost" header): "123,456 Chocolate"
	private static final Pattern COST = Patterns.compile("events.ChocolateFactory.COST", "^([\\d,]+) Chocolate$");
	// Example: "+2 Chocolate per second" / "+0.5 Chocolate per second" / "Total production: +1.2 Chocolate per second"
	private static final Pattern GAIN = Patterns.compile("events.ChocolateFactory.GAIN", "\\+([\\d,]+(?:\\.\\d+)?) Chocolate per second");
	// Example item name: "123,456 Chocolate"
	private static final Pattern HAVE = Patterns.compile("events.ChocolateFactory.HAVE", "^([\\d,]+) Chocolate$");
	// Example: "Charges: 2/3"
	private static final Pattern CHARGES = Patterns.compile("events.ChocolateFactory.CHARGES", "^Charges: (\\d+)/(\\d+)");
	// Example: "Your Barn: 12/20 Rabbits"
	private static final Pattern BARN = Patterns.compile("events.ChocolateFactory.BARN", "^Your Barn: (\\d+)/(\\d+) Rabbits");

	private static int bestSlot = -1;
	private static int straySlot = -1;
	private static String summary = "";
	private static long bestCost;
	private static long have;
	private static long lastOpen = System.currentTimeMillis();
	private static long lastReminder;
	private static boolean affordNotified;
	private static int ticks;

	private ChocolateFactory() {}

	static void init() {
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!EventsModule.FACTORY.isEnabled() || !ContainerHooks.isContainerSlot(slot) || !isFactory(screen)) return;
			if (slot.index == bestSlot) Draw.border(g, slot.x - 1, slot.y - 1, 18, 18, Theme.current.accent());
			else if (slot.index == straySlot && EventsModule.FACTORY_STRAY.enabled()) Draw.border(g, slot.x - 1, slot.y - 1, 18, 18, Theme.current.warning());
		});
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!EventsModule.FACTORY.isEnabled() || !isFactory(screen) || summary.isEmpty()) return;
			g.text(Minecraft.getInstance().font, summary, ContainerHooks.left(screen), ContainerHooks.top(screen) - 11, Theme.current.textMuted(), true);
		});
		Safe.endTick(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			if (!EventsModule.FACTORY.isEnabled()) return;
			if (mc.gui.screen() instanceof AbstractContainerScreen<?> screen && isFactory(screen)) {
				scan(screen);
				lastOpen = System.currentTimeMillis();
			} else {
				bestSlot = straySlot = -1;
				remind();
			}
		});
	}

	private static boolean isFactory(AbstractContainerScreen<?> screen) {
		return ContainerHooks.title(screen).startsWith(TITLE);
	}

	private static void scan(AbstractContainerScreen<?> screen) {
		int best = -1, stray = -1;
		double bestRatio = Double.MAX_VALUE;
		long cost = 0;
		String tower = "", barn = "";
		long owned = 0;
		for (Slot slot : ContainerHooks.containerSlots(screen)) {
			if (!slot.hasItem()) continue;
			String name = EventsUtil.name(slot.getItem());
			if (name.contains("CLICK ME")) stray = slot.index;
			Matcher h = HAVE.matcher(name);
			if (h.matches()) owned = (long) TextUtil.parseNumber(h.group(1));
			long c = -1;
			double gain = 0;
			for (String line : EventsUtil.lore(slot.getItem())) {
				Matcher m = COST.matcher(line);
				if (m.matches()) c = (long) TextUtil.parseNumber(m.group(1));
				m = GAIN.matcher(line);
				if (m.find()) gain = TextUtil.parseNumber(m.group(1));
				m = CHARGES.matcher(line);
				if (m.find() && name.contains("Time Tower")) tower = "Time Tower " + m.group(1) + "/" + m.group(2);
				m = BARN.matcher(line);
				if (m.find()) barn = "Barn " + m.group(1) + "/" + m.group(2);
			}
			if (c > 0 && gain > 0 && c / gain < bestRatio) {
				bestRatio = c / gain;
				best = slot.index;
				cost = c;
			}
		}
		bestSlot = best;
		straySlot = stray;
		bestCost = cost;
		have = owned;
		List<String> parts = new ArrayList<>(3);
		if (best >= 0) parts.add("Best upgrade: " + TextUtil.formatCoinsShort(cost) + " (" + TextUtil.formatCoinsShort(bestRatio) + " per CPS)");
		if (!tower.isEmpty()) parts.add(tower);
		if (!barn.isEmpty()) parts.add(barn);
		summary = String.join("  |  ", parts);
		if (EventsModule.FACTORY_REMIND.enabled() && best >= 0 && have >= bestCost && !affordNotified) {
			affordNotified = true;
			Notify.toast("Chocolate Factory", "You can afford the best upgrade (" + TextUtil.formatCoinsShort(bestCost) + ").");
		} else if (have < bestCost) affordNotified = false;
	}

	private static void remind() {
		if (!EventsModule.FACTORY_REMIND.enabled() || !SkyBlock.inSkyBlock()) return;
		long now = System.currentTimeMillis();
		long gap = EventsModule.FACTORY_REMIND_MIN.value() * 60_000L;
		if (now - lastOpen < gap || now - lastReminder < gap) return;
		lastReminder = now;
		Notify.toast("Chocolate Factory", "You haven't checked your factory for a while.");
	}
}
