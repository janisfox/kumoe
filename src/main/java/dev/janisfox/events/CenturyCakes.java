package dev.janisfox.events;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.qol.Reminders;
import dev.janisfox.skyblock.ProfileState;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import net.minecraft.network.chat.Component;

/**
 * Century Cake buff timers. Eating a Century Cake gives a stat buff for 48 hours; the chat line starts the timer for
 * that stat (eating the same cake again refreshes it). The HUD shows the time left and a reminder fires when the
 * first buff runs out. Saved per profile, so timers survive restarts.
 */
final class CenturyCakes {
	// Example: "Yum! You gain +2❁ Strength for 48 hours!", "Big Yum! You refresh +5☘ Farming Fortune for 48 hours!"
	private static final Pattern EAT = Patterns.compile("events.CenturyCakes.EAT", "^(?:Big )?Yum! You (?:gain|refresh) (.+?) for (\\d+) hours?!$");
	/** Reminder id prefix; one reminder per profile ({@code kumoe:century_cake:<profile>}). */
	private static final String REMINDER_PREFIX = "kumoe:century_cake:";
	/** Buffs ending within this window of each other are shown as one line. */
	private static final long SAME_BATCH_MS = 10 * 60_000L;
	/** Expired buffs stay on the HUD this long, then they are dropped. */
	private static final long SHOW_EXPIRED_MS = 24 * 3_600_000L;

	/** Saved per profile: stat name to the epoch millis its buff ends. */
	public static final class Data {
		public Map<String, Long> ends = new LinkedHashMap<>();
	}

	private static final DataStore<Data> STORE = DataStore.ofProfile("century_cakes", Data.class, Data::new);

	private CenturyCakes() {}

	static void init() {
		ChatHooks.onChat(EAT, CenturyCakes::eaten);
		TextHud.of("events.century_cake", "Century Cakes", CenturyCakes::lines)
			.title("Century Cakes").refreshTicks(20).minWidth(110).at(0.99f, 0.5f)
			.showWhen(() -> EventsModule.CENTURY_CAKE.isEnabled() && SkyBlock.inSkyBlock() && !STORE.get().ends.isEmpty())
			.register();
		// set here, not at registration, so loading the config does not fire them before a profile is known
		EventsModule.CENTURY_CAKE.onChange(on -> reschedule());
		EventsModule.CENTURY_CAKE_REMIND.onChange(on -> reschedule());
	}

	private static void eaten(Matcher m) {
		if (!EventsModule.CENTURY_CAKE.isEnabled()) return;
		String stat = m.group(1).replaceFirst("^[^A-Za-z]+", "").trim(); // drop "+2❁ "
		if (stat.isEmpty()) return;
		long end = System.currentTimeMillis() + Long.parseLong(m.group(2)) * 3_600_000L;
		STORE.edit(d -> d.ends.put(stat, end));
		reschedule();
	}

	/**
	 * Points this profile's reminder at its first active buff to run out (or cancels it). Turning the feature or the
	 * reminder off cancels the reminders of every profile.
	 */
	private static void reschedule() {
		if (!EventsModule.CENTURY_CAKE.isEnabled() || !EventsModule.CENTURY_CAKE_REMIND.get()) {
			for (Reminders.Entry e : Reminders.list()) {
				if (e.id.startsWith(REMINDER_PREFIX)) Reminders.cancel(e.id);
			}
			return;
		}
		if (!ProfileState.known()) return; // the store is not this profile's yet
		String id = REMINDER_PREFIX + ProfileState.name().toLowerCase(Locale.ROOT);
		long now = System.currentTimeMillis();
		long first = Long.MAX_VALUE;
		for (long end : STORE.get().ends.values()) if (end > now) first = Math.min(first, end);
		if (first == Long.MAX_VALUE) {
			Reminders.cancel(id);
			return;
		}
		Reminders.schedule(id, Instant.ofEpochMilli(first),
			"Your Century Cake buffs on " + ProfileState.name() + " are running out. Time for new cakes!");
	}

	private static List<Component> lines() {
		long now = System.currentTimeMillis();
		Map<String, Long> ends = STORE.get().ends;
		if (ends.values().removeIf(end -> now - end > SHOW_EXPIRED_MS)) STORE.markDirty();
		List<Map.Entry<String, Long>> sorted = new ArrayList<>(ends.entrySet());
		sorted.sort(Map.Entry.comparingByValue());
		List<Component> out = new ArrayList<>();
		if (sorted.isEmpty()) return out;
		long min = sorted.get(0).getValue(), max = sorted.get(sorted.size() - 1).getValue();
		if (sorted.size() > 1 && max - min <= SAME_BATCH_MS) {
			// all eaten in one go: one line is enough
			out.add(Component.literal("§7" + sorted.size() + " buffs: " + left(min, now)));
			return out;
		}
		for (Map.Entry<String, Long> e : sorted) out.add(Component.literal("§7" + e.getKey() + ": " + left(e.getValue(), now)));
		return out;
	}

	private static String left(long end, long now) {
		return end > now ? "§f" + EventsUtil.clock(end - now) : "§cexpired";
	}
}
