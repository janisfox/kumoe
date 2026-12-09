package dev.janisfox.events;

import java.util.HashSet;
import java.util.Set;
import java.util.function.LongFunction;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.hudwidgets.MayorInfo;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.skyblock.SkyBlockCalendar;
import dev.janisfox.ui.Notify;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * Toasts a few minutes before calendar events start. Start times come from {@link SkyBlockCalendar} (and, for Jacob's
 * contest, the same wall-clock rule the farming module uses: :15 of every real hour). The Fishing Festival is only
 * announced while a mayor or minister has the "Fishing Festival" perk (it then starts on day 1 of every month). The
 * Mythological ritual runs for Diana's whole term, so there is nothing to count down to.
 */
final class EventToasts {
	private static final long HOUR = 3_600_000L, MINUTE = 60_000L;
	private static final Set<String> NOTIFIED = new HashSet<>();
	private static int ticks;

	private record Entry(String name, BoolSetting setting, LongFunction<Long> start) {}

	private static final Entry[] ENTRIES = {
		new Entry("Jacob's Farming Contest", EventsModule.TOAST_JACOB, now -> {
			long start = now - now % HOUR + 15 * MINUTE;
			return now >= start ? start + HOUR : start;
		}),
		new Entry("Dark Auction", EventsModule.TOAST_AUCTION, now -> {
			var e = SkyBlockCalendar.darkAuction(now);
			return e.active(now) ? e.startMs() + HOUR : e.startMs();
		}),
		new Entry("Jerry's Workshop", EventsModule.TOAST_WORKSHOP, now -> {
			var e = SkyBlockCalendar.jerrysWorkshop(now);
			return e.active(now) ? e.startMs() + SkyBlockCalendar.YEAR_MS : e.startMs();
		}),
		new Entry("Spooky Festival", EventsModule.TOAST_SPOOKY, now -> {
			var e = SkyBlockCalendar.spookyFestival(now);
			return e.active(now) ? e.startMs() + SkyBlockCalendar.YEAR_MS : e.startMs();
		}),
		new Entry("A new mayor takes office", EventsModule.TOAST_MAYOR, now -> SkyBlockCalendar.mayorTermChange(now).startMs()),
		new Entry("Chocolate egg spawn", EventsModule.TOAST_EGGS, now -> Hoppity.nextSpawnAny(now)),
		// Marina's perk: a Fishing Festival on day 1-3 of every SkyBlock month.
		new Entry("Fishing Festival", EventsModule.TOAST_FISHING_FESTIVAL, now -> {
			if (!MayorInfo.hasPerk("Fishing Festival")) return Long.MAX_VALUE;
			long since = now - SkyBlockCalendar.EPOCH_MS;
			return SkyBlockCalendar.EPOCH_MS + (since / SkyBlockCalendar.MONTH_MS + 1) * SkyBlockCalendar.MONTH_MS;
		}),
	};

	private EventToasts() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < 20) return;
			ticks = 0;
			if (!EventsModule.TOASTS.isEnabled() || !SkyBlock.inSkyBlock()) return;
			long now = System.currentTimeMillis();
			long lead = EventsModule.TOAST_LEAD.value() * MINUTE;
			for (Entry e : ENTRIES) {
				if (!e.setting().enabled()) continue;
				long start = e.start().apply(now);
				long until = start - now;
				if (until <= 0 || until > lead) continue;
				if (!NOTIFIED.add(e.name() + start)) continue;
				Notify.toast(e.name(), "starts in " + EventsUtil.clock(until), EventsModule.TOAST_SOUND);
				if (NOTIFIED.size() > 64) NOTIFIED.clear();
			}
		});
	}
}
