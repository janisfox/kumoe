package dev.janisfox.qol;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.DataStore;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Persistent reminders. Other modules can schedule one with a stable id (scheduling the same id again replaces it),
 * e.g. the forge:
 *
 * <pre>{@code
 * Reminders.schedule("mining.forge.slot1", Instant.now().plusSeconds(3600), "Your Divan's Alloy is done!");
 * Reminders.cancel("mining.forge.slot1");
 * }</pre>
 *
 * Reminders survive restarts. When one comes due it is delivered through {@link Notify} (toast with sound plus a chat
 * line) and removed; reminders that came due while the game was closed are delivered after joining a world. Safe to
 * call from the client thread at any time (also before the QoL module initialized).
 *
 * <p>The master switch "Reminders" turns delivery off; due reminders then wait until it is switched on again.
 */
public final class Reminders {
	/** One scheduled reminder (persisted). */
	public static final class Entry {
		public String id;
		public long at; // epoch millis
		public String text;

		public Entry() {}

		Entry(String id, long at, String text) {
			this.id = id;
			this.at = at;
			this.text = text;
		}

		public Instant when() { return Instant.ofEpochMilli(at); }
	}

	/** Persisted state. */
	public static final class Data {
		public List<Entry> entries = new ArrayList<>();
	}

	public static final Feature REMINDERS = Features.register(new Feature("qol.reminders", Category.QOL, "Reminders")
		.description("Deliver reminders (/kumoe remind, forge timers, cake) as a toast, sound and chat line."));

	public static final Feature CAKE = Features.register(new Feature("qol.cake_reminder", Category.QOL, "New Year Cake reminder")
		.description("Remind you when a new SkyBlock year starts (new year cake time).").defaultEnabled(false).parent(REMINDERS));

	public static final IntSetting CAKE_LEAD = Settings.register(
		new IntSetting("qol.cake_reminder.lead", Category.QOL, "Cake reminder lead time", 0, 0, 60)
			.description("Minutes before the new year to remind you.").format(v -> v + " min").parent(CAKE));

	/** SkyBlock epoch (start of year 1) and year length. */
	private static final long SKYBLOCK_EPOCH_MS = 1_560_275_700_000L;
	private static final long YEAR_MS = 446_400_000L;
	private static final String CAKE_ID = "kumoe:new_year_cake";

	// Example: "1h30m", "45m", "2d 3h", "90s"
	private static final Pattern DURATION_PART = Pattern.compile("(\\d+)\\s*([dhms])", Pattern.CASE_INSENSITIVE);

	private static DataStore<Data> store;

	private Reminders() {}

	private static DataStore<Data> store() {
		if (store == null) store = DataStore.of("reminders", Data.class, Data::new);
		return store;
	}

	// ---------------------------------------------------------------- API

	/** Schedules (or replaces the reminder with the same id) a reminder for {@code when}. */
	public static void schedule(String id, Instant when, String text) {
		DataStore<Data> s = store();
		s.get().entries.removeIf(e -> e.id.equals(id));
		s.get().entries.add(new Entry(id, when.toEpochMilli(), text));
		s.markDirty();
	}

	/** Removes a reminder; returns whether it existed. */
	public static boolean cancel(String id) {
		DataStore<Data> s = store();
		boolean removed = s.get().entries.removeIf(e -> e.id.equals(id));
		if (removed) s.markDirty();
		return removed;
	}

	public static boolean isScheduled(String id) {
		return store().get().entries.stream().anyMatch(e -> e.id.equals(id));
	}

	/** Pending reminders, soonest first (a copy). */
	public static List<Entry> list() {
		List<Entry> out = new ArrayList<>(store().get().entries);
		out.sort(Comparator.comparingLong(e -> e.at));
		return out;
	}

	public static void clear() {
		store().edit(d -> d.entries.clear());
	}

	/**
	 * Parses {@code 1h30m} / {@code 45m} / {@code 2d 3h} / {@code 90s}; null if it is not a duration.
	 */
	public static Duration parseDuration(String text) {
		Matcher m = DURATION_PART.matcher(text);
		long seconds = 0;
		int end = 0;
		while (m.find()) {
			if (!text.substring(end, m.start()).isBlank()) return null;
			end = m.end();
			long n = Long.parseLong(m.group(1));
			seconds += n * switch (Character.toLowerCase(m.group(2).charAt(0))) {
				case 'd' -> 86_400L;
				case 'h' -> 3_600L;
				case 'm' -> 60L;
				default -> 1L;
			};
		}
		if (end == 0 || !text.substring(end).isBlank() || seconds <= 0) return null;
		return Duration.ofSeconds(seconds);
	}

	// ---------------------------------------------------------------- tick

	static void init() {
		store();
		ClientTickEvents.END_CLIENT_TICK.register(Reminders::tick);
	}

	private static int tickCount;

	private static void tick(Minecraft mc) {
		if (mc.player == null) return;
		if (++tickCount % 20 != 0) return; // once a second is plenty
		syncCake();
		if (!REMINDERS.isEnabled()) return;
		List<Entry> entries = store().get().entries;
		if (entries.isEmpty()) return;
		long now = System.currentTimeMillis();
		List<Entry> due = null;
		for (Entry e : entries) {
			if (e.at <= now) {
				if (due == null) due = new ArrayList<>();
				due.add(e);
			}
		}
		if (due == null) return;
		entries.removeAll(due);
		store().markDirty();
		due.sort(Comparator.comparingLong(e -> e.at));
		for (Entry e : due) {
			Notify.toast("Reminder", e.text, true);
			Notify.chat(Component.literal("§e" + e.text));
		}
	}

	/** Keeps the cake reminder pointed at the next SkyBlock year start. */
	private static void syncCake() {
		if (!REMINDERS.isEnabled() || !CAKE.isEnabled()) {
			if (isScheduled(CAKE_ID)) cancel(CAKE_ID);
			return;
		}
		long now = System.currentTimeMillis();
		long yearIndex = Math.floorDiv(now - SKYBLOCK_EPOCH_MS, YEAR_MS);
		long nextStart = SKYBLOCK_EPOCH_MS + (yearIndex + 1) * YEAR_MS;
		long at = nextStart - CAKE_LEAD.get() * 60_000L;
		if (at <= now) at = nextStart; // lead time already passed for this year: remind at the rollover
		for (Entry e : store().get().entries) {
			if (e.id.equals(CAKE_ID) && e.at == at) return;
		}
		schedule(CAKE_ID, Instant.ofEpochMilli(at), "SkyBlock Year " + (yearIndex + 2) + " begins"
			+ (CAKE_LEAD.get() > 0 ? " in " + CAKE_LEAD.get() + " min" : " now") + ". Grab your New Year Cake!");
	}
}
