package dev.janisfox.events;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.skyblock.SkyBlockCalendar;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Spooky Festival (candy from the scoreboard, chest alert), Carnival (scoreboard goal lines, ticket gain) and the Dark
 * Auction countdown. The Carnival minigame solvers (fruit digging, zombie shootout) are not implemented.
 */
final class Seasonal {
	// Example scoreboard lines: "Green Candy: 12 (+36 pts)", "Purple Candy: 3"
	private static final Pattern CANDY = Patterns.compile("events.Seasonal.CANDY", "^(Green|Purple) Candy: (\\d+)");
	// Example: "Tickets: 124" (Carnival)
	private static final Pattern TICKETS = Patterns.compile("events.Seasonal.TICKETS", "^Tickets: ([\\d,]+)");
	// Example Carnival goal lines: "Fruit Digging", "Zombie Shootout", "Catch a Fish", "Fishing Time: 1:30"
	private static final Pattern CARNIVAL_LINE = Patterns.compile("events.Seasonal.CARNIVAL_LINE", "^(?:Fruit Digging|Zombie Shootout|Catch a Fish|Fishing Time|Score|Goal).*$");
	// Example: "TRICK OR TREAT! A Trick or Treat chest has spawned!" (guessed, not verified)
	private static final Pattern CHEST = Patterns.compile("events.Seasonal.CHEST", "^.*Trick or Treat.*(?:chest|Chest).*$");

	private static final Pattern STONK_BID = Patterns.compile("events.Seasonal.STONK_BID", "^Successfully placed your Stonk bid of ([\\d,]+) Coins!$");
	private static final Pattern STONK_RAISE = Patterns.compile("events.Seasonal.STONK_RAISE", "^Successfully increased your Stonk bid by ([\\d,]+) Coins!$");
	private static long bidRoundEnd;
	private static double bidAmount;

	private static final int[] CANDY_NOW = new int[2];
	private static final int[] CANDY_START = {-1, -1};
	private static long candyStartMs;
	private static double ticketsStart = -1, ticketsNow;
	private static final List<String> CARNIVAL_LINES = new ArrayList<>();
	private static int ticks;

	private Seasonal() {}

	static void init() {
		ChatHooks.onChat(CHEST, m -> {
			if (EventsModule.SPOOKY.isEnabled()) Notify.title("Trick or Treat", "chest nearby", true);
		});
		ChatHooks.onChat(STONK_BID, m -> {
			bidRoundEnd = stonksRoundEnd();
			bidAmount = TextUtil.parseNumber(m.group(1));
		});
		ChatHooks.onChat(STONK_RAISE, m -> {
			if (bidRoundEnd == stonksRoundEnd()) bidAmount += TextUtil.parseNumber(m.group(1));
		});
		TextHud.of("events.stonks", "Stonks Auction", Seasonal::stonksLines)
			.title("Stonks Auction").refreshTicks(10).minWidth(110).at(0.01f, 0.9f)
			.showWhen(() -> EventsModule.STONKS.isEnabled() && SkyBlock.inSkyBlock() && stonksRunning()).register();
		Safe.endTick(Seasonal::tick);
		TextHud.of("events.spooky", "Spooky candy", Seasonal::spookyLines)
			.title("Spooky Festival").refreshTicks(10).minWidth(110).at(0.01f, 0.6f)
			.showWhen(() -> EventsModule.SPOOKY.isEnabled() && SkyBlock.inSkyBlock() && CANDY_START[0] >= 0).register();
		TextHud.of("events.carnival", "Carnival", Seasonal::carnivalLines)
			.title("Carnival").refreshTicks(10).minWidth(110).at(0.01f, 0.7f)
			.showWhen(() -> EventsModule.CARNIVAL.isEnabled() && SkyBlock.inSkyBlock() && !CARNIVAL_LINES.isEmpty()).register();
		TextHud.of("events.auction", "Dark Auction", Seasonal::auctionLines)
			.title("Dark Auction").refreshTicks(10).minWidth(100).at(0.01f, 0.8f)
			.showWhen(() -> EventsModule.AUCTION.isEnabled() && SkyBlock.inSkyBlock() && auctionSoon()).register();
	}

	private static void tick(Minecraft mc) {
		if (++ticks < 10) return;
		ticks = 0;
		if (!SkyBlock.inSkyBlock()) return;
		boolean spooky = EventsModule.SPOOKY.isEnabled(), carnival = EventsModule.CARNIVAL.isEnabled();
		if (!spooky && !carnival) return;
		boolean candy = false;
		CARNIVAL_LINES.clear();
		for (String raw : SkyBlock.scoreboardLines()) {
			String line = TextUtil.clean(raw);
			Matcher m = CANDY.matcher(line);
			if (spooky && m.find()) {
				int i = m.group(1).equals("Green") ? 0 : 1;
				CANDY_NOW[i] = Integer.parseInt(m.group(2));
				if (CANDY_START[i] < 0) {
					CANDY_START[i] = CANDY_NOW[i];
					if (candyStartMs == 0) candyStartMs = System.currentTimeMillis();
				}
				candy = true;
				continue;
			}
			if (!carnival) continue;
			m = TICKETS.matcher(line);
			if (m.find()) {
				ticketsNow = TextUtil.parseNumber(m.group(1));
				if (ticketsStart < 0) ticketsStart = ticketsNow;
			}
			if (CARNIVAL_LINE.matcher(line).matches() || m.reset().find()) CARNIVAL_LINES.add(line);
		}
		if (!candy && CANDY_START[0] >= 0 && SkyBlock.island() != null && !SkyBlockCalendar.spookyFestival().active(System.currentTimeMillis())) {
			CANDY_START[0] = CANDY_START[1] = -1;
			candyStartMs = 0;
		}
	}

	private static List<Component> spookyLines() {
		List<Component> out = new ArrayList<>(3);
		double hours = Math.max(1 / 60.0, (System.currentTimeMillis() - candyStartMs) / 3_600_000.0);
		String[] names = {"§aGreen", "§5Purple"};
		for (int i = 0; i < 2; i++) {
			if (CANDY_START[i] < 0) continue;
			int gained = Math.max(0, CANDY_NOW[i] - CANDY_START[i]);
			out.add(Component.literal(names[i] + " §7candy: §f" + CANDY_NOW[i] + " §7(+" + gained + ", " + Math.round(gained / hours) + "/h)"));
		}
		return out;
	}

	private static List<Component> carnivalLines() {
		List<Component> out = new ArrayList<>(CARNIVAL_LINES.size() + 1);
		for (String s : CARNIVAL_LINES) out.add(Component.literal("§f" + s));
		if (ticketsStart >= 0) out.add(Component.literal("§7Tickets this session: §e+" + (long) Math.max(0, ticketsNow - ticketsStart)));
		return out;
	}

	/** Stonks rounds end on SkyBlock month boundaries (estimate). */
	private static long stonksRoundEnd() {
		long now = System.currentTimeMillis();
		var d = SkyBlockCalendar.at(now);
		return SkyBlockCalendar.startOf(d.year(), d.month(), 1) + SkyBlockCalendar.MONTH_MS;
	}

	/** The Stonks Auction only exists while a mayor / minister perk runs it; a bid this round also counts. */
	private static boolean stonksRunning() {
		if (bidRoundEnd == stonksRoundEnd()) return true;
		dev.janisfox.hudwidgets.MayorInfo.ensureLoaded();
		return dev.janisfox.hudwidgets.MayorInfo.perkMentions("Stonks");
	}

	/** The Dark Auction widget is only useful shortly before and while the auction is open. */
	private static boolean auctionSoon() {
		long now = System.currentTimeMillis();
		var e = SkyBlockCalendar.darkAuction(now);
		return e.active(now) || e.millisUntilStart(now) <= AUCTION_LEAD_MS;
	}

	private static final long AUCTION_LEAD_MS = 5 * 60_000L;

	private static List<Component> stonksLines() {
		long end = stonksRoundEnd();
		boolean bid = bidRoundEnd == end;
		return List.of(
			Component.literal("§7Round ends in §f" + EventsUtil.clock(end - System.currentTimeMillis())),
			Component.literal(bid ? "§aBid: §e" + TextUtil.formatCoinsShort(bidAmount) : "§cNo bid this round"));
	}

	private static List<Component> auctionLines() {
		long now = System.currentTimeMillis();
		var e = SkyBlockCalendar.darkAuction(now);
		if (e.active(now)) return List.of(Component.literal("§aOpen §7for §f" + EventsUtil.clock(e.millisUntilEnd(now))));
		return List.of(Component.literal("§7Opens in §f" + EventsUtil.clock(e.millisUntilStart(now))));
	}
}
