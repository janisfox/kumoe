package dev.janisfox.mining;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.qol.Reminders;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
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
 * Forge timers. While "The Forge" container is open every slot item is read (name and lore), the completion time is
 * stored as an absolute instant and a reminder {@code kumoe:forge:<slot>} is scheduled. The remaining time is read
 * from the lore, so the Quick Forge perk is accounted for automatically.
 */
final class Forge {
	/** Lore: {@code "Time Remaining: 1h 23m 4s"}, {@code "Time Remaining: Ready!"}. */
	private static final Pattern REMAINING = Patterns.compile("mining.Forge.REMAINING", "^Time Remaining:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
	/** Lore: {@code "Ready!"}, {@code "Completed!"}, {@code "Done!"}, {@code "Click to pick up!"}. */
	private static final Pattern READY = Patterns.compile("mining.Forge.READY", "^(?:Ready|Completed|Done|Finished)!?$|^Click to pick up.*$", Pattern.CASE_INSENSITIVE);
	/** Name or lore: {@code "Slot #3"}. */
	private static final Pattern SLOT_NO = Patterns.compile("mining.Forge.SLOT_NO", "Slot #(\\d+)");

	static final class Entry {
		String name = "";
		long finish; // epoch millis
	}

	static final class Data {
		Map<String, Entry> slots = new TreeMap<>();
	}

	private static DataStore<Data> store;
	private static int ticks;
	private static long lastCleanup;

	private Forge() {}

	static void init() {
		store = DataStore.of("mining_forge", Data.class, Data::new);
		Safe.endTick(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			if (MiningModule.FORGE.isEnabled()) scan(mc);
		});
		TextHud.of("mining.forge", "Forge", Forge::lines)
			.title("Forge")
			.refreshTicks(10)
			.minWidth(100)
			.at(0.01f, 0.62f)
			.showWhen(() -> MiningModule.FORGE.isEnabled() && SkyBlock.inSkyBlock()
				&& (MiningModule.FORGE_EVERYWHERE.get() || MiningModule.inMiningArea()))
			.register();
	}

	private static void scan(Minecraft mc) {
		if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
		if (!ContainerHooks.title(screen).equals("The Forge")) return;
		List<Slot> slots = ContainerHooks.containerSlots(screen);
		boolean loaded = false;
		for (Slot s : slots) if (s.hasItem()) { loaded = true; break; }
		if (!loaded) return;

		long now = System.currentTimeMillis();
		Data data = store.get();
		boolean changed = false;
		for (Slot slot : slots) {
			String key = String.valueOf(slot.index);
			ItemStack stack = slot.getItem();
			Entry old = data.slots.get(key);
			if (stack.isEmpty()) {
				if (old != null) changed |= remove(data, key);
				continue;
			}
			String name = TextUtil.strip(stack.getHoverName().getString()).trim();
			List<String> lore = lore(stack);
			Long finish = parseFinish(lore, now, old);
			if (finish == null) {
				if (old != null) changed |= remove(data, key);
				continue;
			}
			String label = label(name, lore, key);
			boolean done = finish <= now;
			if (old == null || Math.abs(old.finish - finish) > 3000 || !old.name.equals(label)) {
				Entry e = new Entry();
				e.name = label;
				e.finish = finish;
				data.slots.put(key, e);
				changed = true;
				if (done) Reminders.cancel("kumoe:forge:" + key);
				else if (MiningModule.FORGE_REMIND.get()) {
					Reminders.schedule("kumoe:forge:" + key, Instant.ofEpochMilli(finish), "Forge: " + label + " is ready.");
				}
			} else if (done && Reminders.isScheduled("kumoe:forge:" + key)) {
				Reminders.cancel("kumoe:forge:" + key);
			}
		}
		if (changed) store.markDirty();
	}

	private static boolean remove(Data data, String key) {
		Reminders.cancel("kumoe:forge:" + key);
		return data.slots.remove(key) != null;
	}

	private static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return List.of();
		List<String> out = new ArrayList<>(lore.lines().size());
		for (Component c : lore.lines()) out.add(TextUtil.strip(c.getString()).trim());
		return out;
	}

	/** Absolute completion time in epoch millis, or null if the item is not a forge job. */
	private static Long parseFinish(List<String> lore, long now, Entry old) {
		for (String line : lore) {
			Matcher m = REMAINING.matcher(line);
			if (m.matches()) {
				String rest = m.group(1).trim();
				if (READY.matcher(rest).matches()) return doneAt(old, now);
				Duration d = Reminders.parseDuration(rest);
				if (d == null) return null;
				return now + d.toMillis();
			}
		}
		for (String line : lore) {
			if (READY.matcher(line).matches()) return doneAt(old, now);
		}
		return null;
	}

	private static long doneAt(Entry old, long now) {
		return old != null ? Math.min(old.finish, now) : now;
	}

	private static String label(String name, List<String> lore, String key) {
		if (!name.isEmpty() && !name.startsWith("Slot")) return name;
		for (String line : lore) {
			Matcher m = SLOT_NO.matcher(line);
			if (m.find()) return "Slot " + m.group(1);
		}
		Matcher m = SLOT_NO.matcher(name);
		return m.find() ? "Slot " + m.group(1) : name.isEmpty() ? "Slot " + key : name;
	}

	private static List<Component> lines() {
		Data data = store.get();
		if (data.slots.isEmpty()) return List.of();
		long now = System.currentTimeMillis();
		Theme t = Theme.current;
		List<Component> out = new ArrayList<>(data.slots.size());
		for (Entry e : data.slots.values()) {
			long left = e.finish - now;
			Component status = left <= 0
				? Component.literal("Ready").withColor(t.accent())
				: Component.literal(format(left)).withColor(t.textMuted());
			out.add(Component.empty().append(Component.literal(e.name + " ").withColor(t.text())).append(status));
		}
		return out;
	}

	/** {@code "1h 23m"}, {@code "4m 10s"}, {@code "35s"}. */
	private static String format(long millis) {
		long s = Math.max(0, (millis + 999) / 1000);
		long h = s / 3600, m = s % 3600 / 60, sec = s % 60;
		if (h >= 24) return (h / 24) + "d " + (h % 24) + "h";
		if (h > 0) return h + "h " + m + "m";
		if (m > 0) return m + "m " + sec + "s";
		return sec + "s";
	}
}
