package dev.janisfox.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mojang.brigadier.Command;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.skyblock.SkyBlockCalendar;
import dev.janisfox.storage.StorageCache;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.Patterns;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;

/**
 * New Year cake tracker. Reads the cakes out of the {@link StorageCache} (open the storage menus once so they are
 * cached) by their name, {@code New Year Cake (Year 400)}, and lists the years you are missing. Cheapest-missing
 * pricing is not done: cakes are not priced per year.
 */
final class Cakes {
	// Example item name: "New Year Cake (Year 400)"
	private static final Pattern CAKE = Patterns.compile("events.Cakes.CAKE", "New Year Cake \\(Year (\\d+)\\)");

	private Cakes() {}

	static void init() {
		KumoeCommands.sub(() -> ClientCommands.literal("cakes").executes(ctx -> {
			if (!EventsModule.CAKES.isEnabled()) {
				Notify.chat("The cake tracker is off.");
				return Command.SINGLE_SUCCESS;
			}
			Set<Integer> owned = owned();
			int current = SkyBlockCalendar.now().year();
			List<Integer> missing = new ArrayList<>();
			for (int y = current; y >= 1 && missing.size() < 12; y--) if (!owned.contains(y)) missing.add(y);
			Notify.chat("New Year cakes in cached storage: " + owned.size() + (owned.isEmpty() ? " (open your storage menus to cache them)" : "") + ".");
			if (!missing.isEmpty()) Notify.chat("Latest missing years: " + missing + ".");
			long now = System.currentTimeMillis();
			long year400 = SkyBlockCalendar.startOf(400, SkyBlockCalendar.Month.EARLY_SPRING, 1);
			if (year400 > now) Notify.chat("Year 400 starts in " + EventsUtil.clock(year400 - now) + ".");
			else if (!owned.contains(400)) Notify.chat("You are missing the Year 400 cake.");
			return Command.SINGLE_SUCCESS;
		}));
	}

	static Set<Integer> owned() {
		Set<Integer> years = new TreeSet<>();
		for (StorageCache.Found f : StorageCache.find(s -> !s.isEmpty() && EventsUtil.name(s).contains("New Year Cake"))) {
			Matcher m = CAKE.matcher(EventsUtil.name(f.stack()));
			if (m.find()) years.add(Integer.parseInt(m.group(1)));
		}
		return years;
	}
}
