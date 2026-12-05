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

	private DungeonSettings() {}

	/** Forces class loading (registers everything above). */
	static void init() {}
}
