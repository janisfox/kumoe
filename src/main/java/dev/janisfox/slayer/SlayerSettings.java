package dev.janisfox.slayer;

import java.util.List;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.ColorSetting;
import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Named;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;

/** Features and options of the Slayer and combat workstream. Call {@link #init()} to register them. */
public final class SlayerSettings {
	/** What to do with damage splash armor stands. */
	public enum DamageMode implements Named {
		COMPACT("Compact (12.3M)"), HIDE("Hide");

		private final String label;

		DamageMode(String label) {
			this.label = label;
		}

		@Override
		public String displayName() {
			return label;
		}
	}

	/** Which Bazaar side drops are valued at. */
	public enum ValueMode implements Named {
		INSTANT_SELL("Instant sell"), SELL_OFFER("Sell offer");

		private final String label;

		ValueMode(String label) {
			this.label = label;
		}

		@Override
		public String displayName() {
			return label;
		}
	}

	// ---------------------------------------------------------------- quest HUD + alert

	public static final Feature QUEST_HUD = Features.register(
		new Feature("slayer.quest_hud", Category.SLAYER, "Slayer quest HUD")
			.description("Boss, tier, progress and bosses per hour, read from the scoreboard."));

	public static final Feature BOSS_ALERT = Features.register(
		new Feature("slayer.boss_alert", Category.SLAYER, "Boss spawn alert")
			.description("Big alert when the slayer boss spawns (\"Slay the boss!\")."));

	public static final BoolSetting ALERT_SOUND = Settings.register(
		new BoolSetting("slayer.boss_alert.sound", Category.SLAYER, "Alert sound", true).parent(BOSS_ALERT));

	// ---------------------------------------------------------------- profit

	public static final Feature PROFIT = Features.register(
		new Feature("slayer.profit", Category.SLAYER, "Slayer profit tracker")
			.description("Tracks quest cost and drops per slayer boss, per session and in total."));

	public static final IntSetting DISCOUNT = Settings.register(
		new IntSetting("slayer.profit.discount", Category.SLAYER, "Quest cost discount", 0, 0, 50)
			.format(v -> v + "%")
			.description("Percent off the quest start cost (Aatrox perk).")
			.parent(PROFIT));

	public static final EnumSetting<ValueMode> VALUE_MODE = Settings.register(
		new EnumSetting<>("slayer.profit.value_mode", Category.SLAYER, "Value drops at", ValueMode.class, ValueMode.INSTANT_SELL)
			.description("Bazaar side used to price drops. Auction items use lowest BIN.")
			.parent(PROFIT));

	// ---------------------------------------------------------------- highlighting

	public static final Feature HIGHLIGHT = Features.register(
		new Feature("slayer.highlight", Category.SLAYER, "Mob highlighting")
			.description("Client-side glowing outline for starred mobs, minibosses and your own slayer boss.")
			.defaultEnabled(false));

	public static final BoolSetting HL_STARRED = Settings.register(
		new BoolSetting("slayer.highlight.starred", Category.SLAYER, "Starred dungeon mobs", true).parent(HIGHLIGHT));
	public static final ColorSetting HL_STARRED_COLOR = Settings.register(
		new ColorSetting("slayer.highlight.starred_color", Category.SLAYER, "Starred color", 0xA78BFA).parent(HIGHLIGHT));
	public static final BoolSetting HL_NAMED = Settings.register(
		new BoolSetting("slayer.highlight.named", Category.SLAYER, "Named mobs", true).parent(HIGHLIGHT));
	public static final ColorSetting HL_NAMED_COLOR = Settings.register(
		new ColorSetting("slayer.highlight.named_color", Category.SLAYER, "Named color", 0xE5C07B).parent(HIGHLIGHT));
	public static final StringListSetting HL_NAMES = Settings.register(
		new StringListSetting("slayer.highlight.names", Category.SLAYER, "Highlighted names", List.of(
			"Revenant Sycophant", "Revenant Champion", "Deformed Revenant", "Atoned Revenant", "Atoned Champion",
			"Tarantula Vermin", "Tarantula Beast", "Mutant Tarantula",
			"Pack Enforcer", "Sven Follower", "Sven Alpha",
			"Voidling Devotee", "Voidling Radical", "Voidcrazed Maniac",
			"Flare Demon", "Kindleheart Demon", "Burningsoul Demon"))
			.placeholder("part of a mob name...")
			.description("A mob is highlighted when its name contains one of these (case-insensitive).")
			.parent(HIGHLIGHT));
	public static final BoolSetting HL_BOSS = Settings.register(
		new BoolSetting("slayer.highlight.boss", Category.SLAYER, "Own slayer boss", true).parent(HIGHLIGHT));
	public static final ColorSetting HL_BOSS_COLOR = Settings.register(
		new ColorSetting("slayer.highlight.boss_color", Category.SLAYER, "Boss color", 0xF87171).parent(HIGHLIGHT));

	// ---------------------------------------------------------------- damage splash

	public static final Feature DAMAGE = Features.register(
		new Feature("slayer.damage", Category.SLAYER, "Damage splash compacting")
			.description("Shorten or hide the floating damage numbers. Only changes what you see.")
			.defaultEnabled(false));

	public static final EnumSetting<DamageMode> DAMAGE_MODE = Settings.register(
		new EnumSetting<>("slayer.damage.mode", Category.SLAYER, "Mode", DamageMode.class, DamageMode.COMPACT).parent(DAMAGE));

	private SlayerSettings() {}

	/** Forces class loading (registers everything above). */
	public static void init() {}
}
