package dev.janisfox.events;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.ColorSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.SoundSetting;
import dev.janisfox.config.StringSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.input.KeybindSetting;
import dev.janisfox.module.Module;
import net.minecraft.client.KeyMapping;

/**
 * Entry point of the Events (W26) workstream: event toasts, Hoppity's Hunt, Chocolate Factory, Jerry's Workshop,
 * Spooky Festival, Carnival, Dark Auction, cake trackers, city project reminders and the Bingo card. Display only:
 * nothing here clicks, and the only chat/command send (the Reindrake warp) is a key press through
 * {@code CommandSender}.
 */
public final class EventsModule implements Module {
	// ---------------------------------------------------------------- toasts
	public static final Feature TOASTS = Features.register(new Feature("events.toasts", Category.EVENTS, "Event notifications")
		.description("Toast shortly before calendar events start."));
	public static final IntSetting TOAST_LEAD = Settings.register(
		new IntSetting("events.toasts.lead", Category.EVENTS, "Minutes before", 2, 1, 30).parent(TOASTS));
	public static final BoolSetting TOAST_JACOB = Settings.register(
		new BoolSetting("events.toasts.jacob", Category.EVENTS, "Jacob's contest", true).parent(TOASTS));
	public static final BoolSetting TOAST_AUCTION = Settings.register(
		new BoolSetting("events.toasts.auction", Category.EVENTS, "Dark Auction", false).parent(TOASTS));
	public static final BoolSetting TOAST_WORKSHOP = Settings.register(
		new BoolSetting("events.toasts.workshop", Category.EVENTS, "Jerry's Workshop", true).parent(TOASTS));
	public static final BoolSetting TOAST_SPOOKY = Settings.register(
		new BoolSetting("events.toasts.spooky", Category.EVENTS, "Spooky Festival", true).parent(TOASTS));
	public static final BoolSetting TOAST_MAYOR = Settings.register(
		new BoolSetting("events.toasts.mayor", Category.EVENTS, "New mayor", true).parent(TOASTS));
	public static final BoolSetting TOAST_EGGS = Settings.register(
		new BoolSetting("events.toasts.eggs", Category.EVENTS, "Hoppity eggs", false)
			.description("Also when a chocolate egg is about to spawn (needs the Hoppity timers).").parent(TOASTS));
	public static final BoolSetting TOAST_FISHING_FESTIVAL = Settings.register(
		new BoolSetting("events.toasts.fishing_festival", Category.EVENTS, "Fishing Festival", true)
			.description("While Marina's Fishing Festival perk is active: before each festival (day 1 of every SkyBlock month).").parent(TOASTS));
	public static final SoundSetting TOAST_SOUND = Settings.register(
		new SoundSetting("events.toasts.sound", Category.EVENTS, "Toast sound", "minecraft:block.note_block.pling", 60).parent(TOASTS));

	// ---------------------------------------------------------------- Hoppity
	public static final Feature HOPPITY = Features.register(new Feature("events.hoppity", Category.EVENTS, "Hoppity's Hunt")
		.description("Egg spawn timers, collection stats and a new / duplicate rabbit summary."));
	public static final BoolSetting EGG_ALERT = Settings.register(
		new BoolSetting("events.hoppity.alert", Category.EVENTS, "Egg spawned alert", true).parent(HOPPITY));
	public static final BoolSetting RABBIT_SUMMARY = Settings.register(
		new BoolSetting("events.hoppity.summary", Category.EVENTS, "Rabbit summary in chat", true)
			.description("After a rabbit find, prints how many new and duplicate rabbits you found.").parent(HOPPITY));
	public static final Feature LOCATOR = Features.register(new Feature("events.hoppity.locator", Category.EVENTS, "Egg locator line")
		.description("While holding the Egglocator, draws a line along the particle trail it leaves. Display only.").parent(HOPPITY));
	public static final ColorSetting LOCATOR_COLOR = Settings.register(
		new ColorSetting("events.hoppity.locator.color", Category.EVENTS, "Line color", 0xFFFFAA00).parent(LOCATOR));

	// ---------------------------------------------------------------- Chocolate Factory
	public static final Feature FACTORY = Features.register(new Feature("events.factory", Category.EVENTS, "Chocolate Factory helper")
		.description("In the factory menu: highlights the best upgrade, shows time tower and barn. Never clicks."));
	public static final BoolSetting FACTORY_STRAY = Settings.register(
		new BoolSetting("events.factory.stray", Category.EVENTS, "Highlight stray rabbit", true).parent(FACTORY));
	public static final BoolSetting FACTORY_REMIND = Settings.register(
		new BoolSetting("events.factory.remind", Category.EVENTS, "Upgrade reminders", true)
			.description("Toast when the best upgrade is affordable, and when you haven't opened the factory for a while.").parent(FACTORY));
	public static final IntSetting FACTORY_REMIND_MIN = Settings.register(
		new IntSetting("events.factory.remind_minutes", Category.EVENTS, "Remind after (minutes)", 60, 10, 600).parent(FACTORY));

	// ---------------------------------------------------------------- Jerry's Workshop
	public static final Feature WORKSHOP = Features.register(new Feature("events.workshop", Category.EVENTS, "Jerry's Workshop tracker")
		.description("Frozen treasure and gift profit, plus a unique gift counter."));
	public static final Feature REINDRAKE = Features.register(new Feature("events.reindrake", Category.EVENTS, "Reindrake alert")
		.description("Alert when a Reindrake spawns, with an optional warp key."));
	public static final StringSetting REINDRAKE_WARP = Settings.register(
		new StringSetting("events.reindrake.warp", Category.EVENTS, "Warp command", "/warp jerry")
			.description("Sent once when you press the key below.").maxLength(48).parent(REINDRAKE));
	public static final KeyMapping REINDRAKE_KEY = Settings.register(
		new KeybindSetting("reindrake_warp", "Reindrake warp", InputConstants.UNKNOWN.getValue())).mapping();

	// ---------------------------------------------------------------- seasonal
	public static final Feature SPOOKY = Features.register(new Feature("events.spooky", Category.EVENTS, "Spooky Festival helper")
		.description("Candy tracker from the scoreboard and an alert for trick or treat chests."));
	public static final Feature CARNIVAL = Features.register(new Feature("events.carnival", Category.EVENTS, "Carnival goals")
		.description("Shows the Carnival scoreboard lines (tickets, game goals) and the tickets earned this session."));
	public static final Feature AUCTION = Features.register(new Feature("events.auction", Category.EVENTS, "Dark Auction timer")
		.description("Countdown to the next Dark Auction."));
	public static final Feature DA_ITEMS = Features.register(new Feature("events.dark_auction_items", Category.EVENTS, "Dark Auction item prices")
		.description("In the Dark Auction, shows each item's minimum bid and market value in its tooltip."));
	public static final Feature STONKS = Features.register(new Feature("events.stonks", Category.EVENTS, "Stonks Auction timer")
		.description("Countdown to the end of the current Stonks Auction round (estimated from the calendar) and your bid."));
	public static final Feature CAKES = Features.register(new Feature("events.cakes", Category.EVENTS, "New Year cake tracker")
		.description("Cakes found in your cached storage and the years you are missing. /kumoe cakes lists them."));
	public static final Feature CENTURY_CAKE = Features.register(new Feature("events.century_cake", Category.EVENTS, "Century Cake timers")
		.description("Time left on your Century Cake buffs (48 hours each), started from the chat line when you eat one."));
	public static final BoolSetting CENTURY_CAKE_REMIND = Settings.register(
		new BoolSetting("events.century_cake.remind", Category.EVENTS, "Remind when they run out", true)
			.description("Reminder (toast and chat) when the first buff ends. Needs Reminders on.").parent(CENTURY_CAKE));
	public static final Feature CITY = Features.register(new Feature("events.city", Category.EVENTS, "City project reminder")
		.description("Reminds you to contribute to the city project again after a while."));
	public static final IntSetting CITY_HOURS = Settings.register(
		new IntSetting("events.city.hours", Category.EVENTS, "Remind after (hours)", 24, 1, 168).parent(CITY));
	public static final Feature BINGO = Features.register(new Feature("events.bingo", Category.EVENTS, "Bingo card helper")
		.description("In the Bingo card menu: marks finished goals and shows the next open ones."));

	@Override
	public void init() {
		EventToasts.init();
		Hoppity.init();
		ChocolateFactory.init();
		Workshop.init();
		Seasonal.init();
		DarkAuctionItems.init();
		Cakes.init();
		CenturyCakes.init();
		CityBingo.init();
	}
}
