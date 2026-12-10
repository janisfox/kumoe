package dev.janisfox.dungeons;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Named;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;

/** Every feature and setting of the Dungeons workstream. */
public final class DungeonSettings {
	/** Dungeon class used by the party finder highlight. */
	public enum DungeonClass implements Named {
		ANY("Any"), ARCHER("Archer"), BERSERK("Berserk"), HEALER("Healer"), MAGE("Mage"), TANK("Tank");

		private final String label;

		DungeonClass(String label) { this.label = label; }

		@Override
		public String displayName() { return label; }
	}

	// ---- party finder
	public static final Feature PARTY_FINDER = Features.register(new Feature("dungeons.party_finder", Category.DUNGEONS, "Party finder overlay")
		.description("Shows cata level / class level on party finder slots and a member list while hovering. Reads item lore only."));
	public static final EnumSetting<DungeonClass> WANTED_CLASS = Settings.register(
		new EnumSetting<>("dungeons.party_finder.class", Category.DUNGEONS, "Highlight parties missing class", DungeonClass.class, DungeonClass.ANY)
			.description("Parties without this class get a green highlight. Any = off.").parent(PARTY_FINDER));
	public static final IntSetting MIN_CATA = Settings.register(
		new IntSetting("dungeons.party_finder.min_cata", Category.DUNGEONS, "Minimum level", 0, 0, 60)
			.description("Slots whose lowest known level is below this get a red outline. 0 = off.")
			.format(v -> v == 0 ? "off" : String.valueOf(v)).parent(PARTY_FINDER));

	// ---- score
	public static final Feature SCORE = Features.register(new Feature("dungeons.score", Category.DUNGEONS, "Score calculator")
		.description("Estimated dungeon score (skill, exploration, speed, bonus) from the tab list and sidebar. An estimate, not the server's score."));
	public static final BoolSetting SPIRIT_PET = Settings.register(
		new BoolSetting("dungeons.score.spirit", Category.DUNGEONS, "Spirit pet equipped", false)
			.description("The first death only costs 1 point instead of 2.").parent(SCORE));
	public static final BoolSetting PAUL = Settings.register(
		new BoolSetting("dungeons.score.paul", Category.DUNGEONS, "Paul (EZPZ) active", false)
			.description("Adds the +10 bonus of the Paul mayor perk.").parent(SCORE));
	public static final BoolSetting MIMIC = Settings.register(
		new BoolSetting("dungeons.score.mimic", Category.DUNGEONS, "Assume mimic killed", false)
			.description("Adds +2 on floors with a mimic. Also switched on by a 'Mimic Killed!' chat line.").parent(SCORE));
	public static final BoolSetting PENDING_PUZZLES = Settings.register(
		new BoolSetting("dungeons.score.pending_puzzles", Category.DUNGEONS, "Count unfinished puzzles as failed", false)
			.description("Subtract the puzzle penalty for puzzles that are not solved yet.").parent(SCORE));
	public static final BoolSetting ALERT_300 = Settings.register(
		new BoolSetting("dungeons.score.alert", Category.DUNGEONS, "Alert at 300", true)
			.description("Title alert once the estimate reaches S+ (300).").parent(SCORE));

	// ---- secrets / rooms
	public static final Feature SECRETS = Features.register(new Feature("dungeons.secrets", Category.DUNGEONS, "Secrets and rooms")
		.description("HUD with secrets of the current room, found secrets, completed rooms, crypts and deaths."));
	public static final BoolSetting SUMMARY = Settings.register(
		new BoolSetting("dungeons.secrets.summary", Category.DUNGEONS, "Run summary in chat", true)
			.description("One line with score, time, secrets and deaths when the run ends.").parent(SECRETS));

	// ---- chest profit
	public static final Feature CHEST_PROFIT = Features.register(new Feature("dungeons.chest_profit", Category.DUNGEONS, "Chest profit")
		.description("Value, cost and profit of dungeon reward chests and Croesus chests."));
	public static final BoolSetting INCLUDE_KEY = Settings.register(
		new BoolSetting("dungeons.chest_profit.key", Category.DUNGEONS, "Count chest key as cost", true)
			.description("Adds the Bazaar price of a Dungeon Chest Key when the chest needs one.").parent(CHEST_PROFIT));

	// ---- terminals
	public static final Feature TERMINALS = Features.register(new Feature("dungeons.terminals", Category.DUNGEONS, "Terminal highlights (F7/M7)")
		.description("Opt-in. Only highlights the correct slots in terminal menus; it never clicks or sends anything. "
			+ "Whether this is allowed is up to Hypixel's rules: use at your own risk.")
		.defaultEnabled(false));
	public static final IntSetting NEXT_COUNT = Settings.register(
		new IntSetting("dungeons.terminals.next", Category.DUNGEONS, "Numbers shown ahead", 3, 1, 3)
			.description("How many upcoming panes to mark in 'Click in order!'.").parent(TERMINALS));


	// ---- score alerts, run events
	public static final BoolSetting ALERT_270 = Settings.register(
		new BoolSetting("dungeons.score.alert_270", Category.DUNGEONS, "Alert at 270", true)
			.description("Title alert once the estimate reaches S (270).").parent(SCORE));
	public static final BoolSetting ANNOUNCE_SCORE = Settings.register(
		new BoolSetting("dungeons.score.announce", Category.DUNGEONS, "Announce 270 / 300 in party chat", false)
			.description("Sends '270 score' / '300 score' to the party chat when the estimate reaches it. Off by default.").parent(SCORE));
	public static final Feature RUN_ALERTS = Features.register(new Feature("dungeons.run_alerts", Category.DUNGEONS, "Run alerts")
		.description("Crypt reminder, mimic and prince killed messages and a death counter."));
	public static final IntSetting CRYPT_REMINDER = Settings.register(
		new IntSetting("dungeons.run_alerts.crypts", Category.DUNGEONS, "Crypt reminder after", 5, 0, 15)
			.description("Minutes into the run after which you are reminded when fewer than 5 crypts are found. 0 = off.")
			.format(v -> v == 0 ? "off" : v + " min").parent(RUN_ALERTS));
	public static final BoolSetting ANNOUNCE_MIMIC = Settings.register(
		new BoolSetting("dungeons.run_alerts.announce_mimic", Category.DUNGEONS, "Announce mimic in party chat", false)
			.description("Sends 'Mimic Killed!' to the party chat when a mimic dies next to you. Off by default.").parent(RUN_ALERTS));
	public static final BoolSetting DEATH_HUD = Settings.register(
		new BoolSetting("dungeons.run_alerts.deaths", Category.DUNGEONS, "Death counter HUD", true)
			.description("Shows who died how often (from the death chat lines).").parent(RUN_ALERTS));

	// ---- teammates
	public static final Feature TEAMMATES = Features.register(new Feature("dungeons.teammates", Category.DUNGEONS, "Teammate helpers")
		.description("Low health alert, class colored outlines, leap announce and a warning when a teammate drops out of the tab list."));
	public static final IntSetting LOW_HEALTH = Settings.register(
		new IntSetting("dungeons.teammates.low_health", Category.DUNGEONS, "Low health alert", 30, 0, 80)
			.description("Alert when a teammate's health falls below this percentage. 0 = off.")
			.format(v -> v == 0 ? "off" : v + "%").parent(TEAMMATES));
	public static final BoolSetting CLASS_OUTLINE = Settings.register(
		new BoolSetting("dungeons.teammates.outline", Category.DUNGEONS, "Class colored outlines", true)
			.description("Outlines teammates in the color of their class.").parent(TEAMMATES));
	public static final BoolSetting MISSING_WARN = Settings.register(
		new BoolSetting("dungeons.teammates.missing", Category.DUNGEONS, "Missing teammate warning", true)
			.description("Warns when a teammate is no longer in the dungeon tab list.").parent(TEAMMATES));
	public static final BoolSetting LEAP_ANNOUNCE = Settings.register(
		new BoolSetting("dungeons.teammates.leap_announce", Category.DUNGEONS, "Announce leaps in party chat", false)
			.description("Sends 'Leaped to <name>' to the party chat after you used a spirit leap. Off by default.").parent(TEAMMATES));

	// ---- keys, mobs
	public static final Feature HIGHLIGHTS = Features.register(new Feature("dungeons.highlights", Category.DUNGEONS, "Key and mob highlights")
		.description("Marks dropped wither / blood keys and outlines starred mobs and Fels. Highlight only."));
	public static final BoolSetting KEYS = Settings.register(
		new BoolSetting("dungeons.highlights.keys", Category.DUNGEONS, "Highlight keys", true)
			.description("Box and label on dropped wither and blood keys.").parent(HIGHLIGHTS));
	public static final BoolSetting DOORS = Settings.register(
		new BoolSetting("dungeons.highlights.doors", Category.DUNGEONS, "Highlight wither and blood doors", true)
			.description("Box on closed wither (coal) and blood (red terracotta) doors. Highlight only.").parent(HIGHLIGHTS));
	public static final BoolSetting STARRED = Settings.register(
		new BoolSetting("dungeons.highlights.starred", Category.DUNGEONS, "Outline starred mobs", true)
			.description("Glow outline on starred mobs.").parent(HIGHLIGHTS));
	public static final BoolSetting FEL = Settings.register(
		new BoolSetting("dungeons.highlights.fel", Category.DUNGEONS, "Outline Fels", true)
			.description("Glow outline on Fel mobs.").parent(HIGHLIGHTS));

	// ---- boss, terminal status, splits
	public static final Feature BOSS = Features.register(new Feature("dungeons.boss", Category.DUNGEONS, "Terminal status and times")
		.description("Terminal / device / lever progress, terminals per player and your own terminal times."));
	public static final Feature SPLITS = Features.register(new Feature("dungeons.splits", Category.DUNGEONS, "Run splits")
		.description("Run timer with blood opened, blood done, boss entered and end splits (also the blood camp duration)."));

	// ---- spirit leap, sellable, party join
	public static final Feature SPIRIT_LEAP = Features.register(new Feature("dungeons.spirit_leap", Category.DUNGEONS, "Spirit leap overlay")
		.description("Big list of the leap targets with class, name and status above the leap menu. Display only: you still click the head yourself."));
	public static final Feature SELLABLE = Features.register(new Feature("dungeons.sellable", Category.DUNGEONS, "Sellable dungeon items")
		.description("Marks unstarred dungeon gear in your inventory while a sell, trade or salvage menu is open."));
	public static final IntSetting SELL_RARITY = Settings.register(
		new IntSetting("dungeons.sellable.rarity", Category.DUNGEONS, "Highest rarity", 3, 0, 5)
			.description("0 common, 1 uncommon, 2 rare, 3 epic, 4 legendary, 5 mythic.").parent(SELLABLE));
	public static final Feature PARTY_JOIN = Features.register(new Feature("dungeons.party_join", Category.DUNGEONS, "Party join info")
		.description("A chat line with the class and class level of players joining your dungeon party (from the party finder message)."));

	public static final BoolSetting PARTY_JOIN_API = Settings.register(
		new BoolSetting("dungeons.party_join.api", Category.DUNGEONS, "Look up cata level and secrets", true)
			.description("Asks the Hypixel API (needs your API key in the Profile settings) for the joiner's Catacombs level and secret count.").parent(PARTY_JOIN));

	// ---- solvers (highlight only, off by default)
	public static final Feature DEVICES = Features.register(new Feature("dungeons.devices", Category.DUNGEONS, "Device solvers (F7/M7)")
		.description("Opt-in, highlight only (Simon Says order). Never clicks or sends anything. "
			+ "Whether this is allowed is up to Hypixel's rules: use at your own risk.")
		.defaultEnabled(false));
	public static final BoolSetting TIMING_TERMINAL = Settings.register(
		new BoolSetting("dungeons.terminals.timing", Category.DUNGEONS, "Highlight 'Click the button on time!'", true)
			.description("Marks the target pane of the timing terminal. Highlight only.").parent(TERMINALS));

	// ---- boss helpers
	public static final Feature BOSS_HELPERS = Features.register(new Feature("dungeons.boss_helpers", Category.DUNGEONS, "Boss and blood camp helpers")
		.description("Livid finder (F5), Spirit Bear timer (F4), Terracotta respawn timers (F6), the Watcher move timer and the "
			+ "F7/M7 boss timers (dragons, Goldor's gates, Necron's frenzy). Display only."));
	public static final BoolSetting LIVID = Settings.register(
		new BoolSetting("dungeons.boss_helpers.livid", Category.DUNGEONS, "Livid finder", true)
			.description("Outlines the real Livid of the F5 boss (the one matching the color of the wool).").parent(BOSS_HELPERS));
	public static final BoolSetting BEAR = Settings.register(
		new BoolSetting("dungeons.boss_helpers.bear", Category.DUNGEONS, "Spirit Bear timer", true)
			.description("Shows the bear's progress (lanterns lit) and the time until it spawns in the F4 boss.").parent(BOSS_HELPERS));
	public static final BoolSetting TERRACOTTA = Settings.register(
		new BoolSetting("dungeons.boss_helpers.terracotta", Category.DUNGEONS, "Terracotta timers", true)
			.description("Shows when a killed terracotta respawns in the F6 boss.").parent(BOSS_HELPERS));
	public static final BoolSetting BLOOD_TIMER = Settings.register(
		new BoolSetting("dungeons.boss_helpers.blood", Category.DUNGEONS, "Watcher move timer", true)
			.description("Counts down until the Watcher moves in the blood room.").parent(BOSS_HELPERS));

	public static final BoolSetting DRAGON_TIMER = Settings.register(
		new BoolSetting("dungeons.boss_helpers.dragons", Category.DUNGEONS, "Wither King dragon timer (M7)", true)
			.description("Counts down to the next dragon (one every 30 s) and counts destroyed statues.").parent(BOSS_HELPERS));
	public static final BoolSetting GOLDOR_GATE = Settings.register(
		new BoolSetting("dungeons.boss_helpers.goldor_gate", Category.DUNGEONS, "Goldor gate timer", true)
			.description("Counts down the 5 s until the gate opens once a terminal section is done.").parent(BOSS_HELPERS));
	public static final BoolSetting NECRON_FRENZY = Settings.register(
		new BoolSetting("dungeons.boss_helpers.necron_frenzy", Category.DUNGEONS, "Necron frenzy timer", true)
			.description("Counts down Necron's frenzy (about 10 s) after he announces it.").parent(BOSS_HELPERS));

	// ---- croesus
	public static final BoolSetting CROESUS_OPENED = Settings.register(
		new BoolSetting("dungeons.chest_profit.opened", Category.DUNGEONS, "Mark opened Croesus runs", true)
			.description("Marks runs in Croesus whose chest you already opened.").parent(CHEST_PROFIT));

	private DungeonSettings() {}

	/** Forces class loading (registers everything above). */
	static void init() {}
}
