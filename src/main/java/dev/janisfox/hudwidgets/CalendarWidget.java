package dev.janisfox.hudwidgets;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.skyblock.SkyBlockCalendar;
import dev.janisfox.skyblock.SkyBlockCalendar.Event;
import dev.janisfox.ui.hud.TextHud;
import net.minecraft.network.chat.Component;

/** SkyBlock date and time with countdowns to Dark Auction, Jerry's Workshop, Spooky Festival and the mayor. */
final class CalendarWidget {
	static final Feature FEATURE = Features.register(new Feature("hud.calendar", Category.HUD, "SkyBlock calendar")
		.description("SkyBlock date and time with upcoming events."));
	static final BoolSetting DARK_AUCTION = Settings.register(new BoolSetting("hud.calendar.dark_auction", Category.HUD, "Dark Auction", true)
		.description("Countdown to the Dark Auction (every hour at :55).").parent(FEATURE));
	static final BoolSetting JERRY = Settings.register(new BoolSetting("hud.calendar.jerry", Category.HUD, "Jerry's Workshop", true)
		.description("The workshop is open during Late Winter.").parent(FEATURE));
	static final BoolSetting SPOOKY = Settings.register(new BoolSetting("hud.calendar.spooky", Category.HUD, "Spooky Festival", true)
		.description("Last three days of Late Autumn.").parent(FEATURE));
	static final BoolSetting MAYOR = Settings.register(new BoolSetting("hud.calendar.mayor", Category.HUD, "Mayor", true)
		.description("Current mayor and minister (public Hypixel API) and the time until the next term.").parent(FEATURE));

	private CalendarWidget() {}

	static void init() {
		TextHud.of("hud.calendar", "SkyBlock calendar", CalendarWidget::lines)
			.title("SkyBlock")
			.refreshTicks(10)
			.minWidth(120)
			.at(0.99f, 0.14f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	private static List<Component> lines() {
		long now = System.currentTimeMillis();
		List<Component> out = new ArrayList<>(6);
		SkyBlockCalendar.Date d = SkyBlockCalendar.at(now);
		out.add(Component.literal(d.dayString() + " §7Y" + d.year()));
		out.add(Component.literal("§7" + d.clock()));
		if (DARK_AUCTION.enabled()) out.add(event(SkyBlockCalendar.darkAuction(now), now));
		if (JERRY.enabled()) out.add(event(SkyBlockCalendar.jerrysWorkshop(now), now));
		if (SPOOKY.enabled()) out.add(event(SkyBlockCalendar.spookyFestival(now), now));
		if (MAYOR.enabled()) {
			MayorInfo.ensureLoaded();
			if (MayorInfo.loaded()) {
				String who = MayorInfo.mayor() + (MayorInfo.minister().isEmpty() ? "" : " §7+ §r" + MayorInfo.minister());
				out.add(Component.literal(HudFormat.line("Mayor", who)));
				out.add(Component.literal(HudFormat.line("New term", HudFormat.durationMs(SkyBlockCalendar.mayorTermChange(now).millisUntilStart(now)))
					+ (MayorInfo.electionOpen() ? " §7(vote open)" : "")));
			}
		}
		return out;
	}

	private static Component event(Event e, long now) {
		if (e.active(now)) return Component.literal("§a" + e.name() + " §rnow, " + HudFormat.durationMs(e.millisUntilEnd(now)) + " left");
		return Component.literal(HudFormat.line(e.name(), HudFormat.durationMs(e.millisUntilStart(now))));
	}
}
