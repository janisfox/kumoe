package dev.janisfox.events;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/**
 * City project reminder (time since your last contribution) and Bingo card helper (marks finished goals, lists the
 * next open ones above the menu). Formats are guessed and need an in-game check.
 */
final class CityBingo {
	// Example: "You contributed 12,345 Ender Pearls to the Community Project!" (guessed)
	private static final Pattern CONTRIBUTED = Patterns.compile("events.CityBingo.CONTRIBUTED", "^You contributed .+ to the .+$");
	private static final String BINGO_TITLE = "Bingo Card";
	// Example lore line of a finished goal: "GOAL REACHED"
	private static final Pattern DONE = Patterns.compile("events.CityBingo.DONE", "^(?:GOAL REACHED|COMPLETED)\\b.*$");

	static final class Data {
		long lastContribution;
		long lastReminder;
	}

	private static DataStore<Data> store;
	private static String bingoSummary = "";
	private static int ticks;
	/** Slot indices of completed goals, refreshed by the scan so rendering does no lore parsing. */
	private static final java.util.BitSet DONE_SLOTS = new java.util.BitSet();

	private CityBingo() {}

	static void init() {
		store = DataStore.ofProfile("events_city", Data.class, Data::new);
		ChatHooks.onChat(CONTRIBUTED, m -> {
			if (!EventsModule.CITY.isEnabled()) return;
			store.get().lastContribution = System.currentTimeMillis();
			store.markDirty();
		});
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!EventsModule.BINGO.isEnabled() || !ContainerHooks.isContainerSlot(slot) || !slot.hasItem() || !isBingo(screen)) return;
			if (DONE_SLOTS.get(slot.index)) Draw.border(g, slot.x - 1, slot.y - 1, 18, 18, Theme.current.success());
		});
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!EventsModule.BINGO.isEnabled() || !isBingo(screen) || bingoSummary.isEmpty()) return;
			g.text(Minecraft.getInstance().font, bingoSummary, ContainerHooks.left(screen), ContainerHooks.top(screen) - 11, Theme.current.textMuted(), true);
		});
		Safe.endTick(mc -> {
			if (++ticks < 20) return;
			ticks = 0;
			if (EventsModule.BINGO.isEnabled() && mc.gui.screen() instanceof AbstractContainerScreen<?> s && isBingo(s)) scanBingo(s);
			remindCity();
		});
	}

	private static boolean isBingo(AbstractContainerScreen<?> screen) {
		return ContainerHooks.title(screen).startsWith(BINGO_TITLE);
	}

	private static boolean done(Slot slot) {
		for (String line : EventsUtil.lore(slot.getItem())) if (DONE.matcher(line).matches()) return true;
		return false;
	}

	private static void scanBingo(AbstractContainerScreen<?> screen) {
		int done = 0, total = 0;
		List<String> next = new ArrayList<>(3);
		DONE_SLOTS.clear();
		for (Slot slot : ContainerHooks.containerSlots(screen)) {
			if (!slot.hasItem() || EventsUtil.lore(slot.getItem()).isEmpty()) continue;
			total++;
			if (done(slot)) {
				done++;
				DONE_SLOTS.set(slot.index);
			}
			else if (next.size() < 3) next.add(EventsUtil.name(slot.getItem()));
		}
		bingoSummary = total == 0 ? "" : "Bingo: " + done + "/" + total + " done" + (next.isEmpty() ? "" : "  |  next: " + String.join(", ", next));
	}

	private static void remindCity() {
		if (!EventsModule.CITY.isEnabled() || !SkyBlock.inSkyBlock()) return;
		Data d = store.get();
		long now = System.currentTimeMillis();
		long gap = EventsModule.CITY_HOURS.value() * 3_600_000L;
		if (d.lastContribution == 0) return; // nothing seen yet: stay quiet
		if (now - d.lastContribution < gap || now - d.lastReminder < gap) return;
		d.lastReminder = now;
		store.markDirty();
		Notify.toast("City project", "Time to contribute again.");
	}
}
