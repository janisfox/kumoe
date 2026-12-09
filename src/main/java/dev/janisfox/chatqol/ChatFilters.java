package dev.janisfox.chatqol;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import dev.janisfox.Kumoe;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.Named;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

/**
 * Chat filters: built-in presets (each its own switch) plus custom regexes. Matching lines are either hidden or, in
 * {@link Mode#COMPACT}, kept but collapsed when repeated (see {@link ChatCompactor}).
 *
 * <p>Presets are matched against the whole line with formatting removed ({@code matches()}); custom regexes use
 * {@code find()}, so {@code "Kill Combo"} is enough to catch every line containing it. Action bar messages are never
 * touched. All patterns come from memory of Hypixel's wording, so each carries an example line.
 */
public final class ChatFilters {
	/** What happens with a line that matches a filter. */
	public enum Mode implements Named {
		HIDE("Hide"), COMPACT("Compact repeats");

		private final String label;

		Mode(String label) { this.label = label; }

		@Override
		public String displayName() { return label; }
	}

	private record Preset(BoolSetting setting, Pattern pattern) {}

	public static final Feature FILTERS = Features.register(new Feature("chat.filters", Category.CHAT, "Chat filters")
		.description("Hide spammy Hypixel messages. Pick presets below or add your own regexes."));

	public static final EnumSetting<Mode> MODE = Settings.register(
		new EnumSetting<>("chat.filters.mode", Category.CHAT, "Filter mode", Mode.class, Mode.HIDE)
			.description("Hide: matching lines disappear. Compact: matching lines stay, but identical repeats collapse into one line with (xN).")
			.parent(FILTERS));

	public static final StringListSetting CUSTOM = Settings.register(
		new StringListSetting("chat.filters.custom", Category.CHAT, "Custom regexes", List.of())
			.description("Lines containing a match of any of these Java regexes are filtered. Invalid regexes are ignored.")
			.placeholder("regex, e.g. ^Sending to .*")
			.parent(FILTERS));

	private static final List<Preset> PRESETS = new ArrayList<>();
	private static volatile List<Pattern> custom = List.of();

	// Example: "[MVP+] Steve joined the lobby!"  /  "✦ [MVP++] Steve spooked into the lobby!"
	private static final Pattern LOBBY_JOIN = Patterns.compile("chatqol.ChatFilters.LOBBY_JOIN", "^[^:]*\\b(?:joined|spooked into|slid into|dropped into|warped into) the lobby!$");
	// Example: "Sending to server mini123A..."
	private static final Pattern SENDING = Patterns.compile("chatqol.ChatFilters.SENDING", "^Sending to server .+\\.\\.\\.$");
	// Example: "You are playing on profile: Strawberry"  /  "Profile ID: 0d6d2a94-0000-0000-0000-000000000000"
	private static final Pattern PROFILE = Patterns.compile("chatqol.ChatFilters.PROFILE", "^(?:You are playing on profile: .+|Profile ID: .+)$");
	// Example: "You have just received 1,000,000 coins as interest in your personal bank account!"
	private static final Pattern BANK_INTEREST = Patterns.compile("chatqol.ChatFilters.BANK_INTEREST", "^(?:Since you've been away you earned |You have just received ).*coins? as interest .*$");
	// Example: "+5 Kill Combo +3% Magic Find"  /  "Your Kill Combo has expired! You reached a 25 Kill Combo!"
	private static final Pattern KILL_COMBO = Patterns.compile("chatqol.ChatFilters.KILL_COMBO", "^(?:\\+\\d+ Kill Combo.*|Your Kill Combo has expired!.*)$");
	// Example: "Used Instant Transmission!"
	private static final Pattern ABILITY_USED = Patterns.compile("chatqol.ChatFilters.ABILITY_USED", "^Used [^:]+!(?: \\(.*\\))?$");
	// Example: "Your Implosion hit 5 enemies for 1,234,567.8 damage."
	private static final Pattern IMPLOSION = Patterns.compile("chatqol.ChatFilters.IMPLOSION", "^Your Implosion hit \\d+ enem(?:y|ies) for [\\d,.]+ damage\\.$");
	// Example: "[WATCHDOG ANNOUNCEMENT]" / "Watchdog has banned 7,000 players in the last 7 days." / "Staff have banned an additional 1,000 players in the last 7 days." / "Blacklisted modifications are a bannable offense!"
	private static final Pattern WATCHDOG = Patterns.compile("chatqol.ChatFilters.WATCHDOG", "^(?:\\[WATCHDOG ANNOUNCEMENT\\]|Watchdog has banned .*|Staff have banned an additional .*|Blacklisted modifications are a bannable offense!)$");
	// Example: "Guild > Steve joined."  /  "Friend > Alex left."
	private static final Pattern GUILD_FRIEND = Patterns.compile("chatqol.ChatFilters.GUILD_FRIEND", "^(?:Guild|Friend) > \\S+ (?:joined|left)\\.$");
	// Example: "Whoa! Slow down there!"
	private static final Pattern SLOW_DOWN = Patterns.compile("chatqol.ChatFilters.SLOW_DOWN", "^Whoa! Slow down there!$");
	// Example: "Latest update: SkyBlock v0.21.5 (click to read)"
	private static final Pattern UPDATE_NOTE = Patterns.compile("chatqol.ChatFilters.UPDATE_NOTE", "^(?:Latest update: SkyBlock v.*|Welcome to Hypixel SkyBlock!)$");

	private ChatFilters() {}

	private static void preset(String id, String name, String description, boolean def, Pattern pattern) {
		BoolSetting s = Settings.register(new BoolSetting("chat.filters." + id, Category.CHAT, name, def)
			.description(description).parent(FILTERS));
		PRESETS.add(new Preset(s, pattern));
	}

	public static void init() {
		preset("lobby", "Lobby join messages", "\"Steve joined the lobby!\" spam.", true, LOBBY_JOIN);
		preset("sending", "Server transfer messages", "\"Sending to server ...\" lines.", true, SENDING);
		preset("profile", "Profile messages", "\"You are playing on profile\" and \"Profile ID\" lines.", true, PROFILE);
		preset("interest", "Bank interest", "Bank interest payout messages.", false, BANK_INTEREST);
		preset("kill_combo", "Kill Combo", "Kill Combo gain and expiry messages.", true, KILL_COMBO);
		preset("ability", "Ability used", "\"Used X!\" ability lines.", false, ABILITY_USED);
		preset("implosion", "Implosion damage", "\"Your Implosion hit N enemies\" lines.", true, IMPLOSION);
		preset("watchdog", "Watchdog announcements", "The [WATCHDOG ANNOUNCEMENT] block.", true, WATCHDOG);
		preset("guild_friend", "Guild / friend join and leave", "\"Guild > Steve joined.\" lines.", false, GUILD_FRIEND);
		preset("slow_down", "Slow down warning", "\"Whoa! Slow down there!\"", false, SLOW_DOWN);
		preset("welcome", "Welcome and update notes", "\"Welcome to Hypixel SkyBlock!\" and the latest update line.", false, UPDATE_NOTE);

		CUSTOM.onChange(ChatFilters::compileCustom);
		compileCustom(CUSTOM.get());

		// Hypixel sends nearly everything (including player chat) as game messages; action bar (overlay) is left alone.
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (overlay || !FILTERS.isEnabled() || MODE.get() != Mode.HIDE) return true;
			return !matches(TextUtil.strip(message.getString()));
		});
	}

	private static void compileCustom(List<String> regexes) {
		List<Pattern> out = new ArrayList<>();
		for (String r : regexes) {
			try {
				out.add(Pattern.compile(r));
			} catch (PatternSyntaxException e) {
				Kumoe.LOGGER.warn("Ignoring invalid chat filter regex \"{}\": {}", r, e.getDescription());
			}
		}
		custom = List.copyOf(out);
	}

	/** Whether the (formatting-free) chat line is caught by an enabled preset or a custom regex. */
	public static boolean matches(String text) {
		if (!FILTERS.isEnabled()) return false;
		for (Preset p : PRESETS) {
			if (p.setting.get() && p.pattern.matcher(text).matches()) return true;
		}
		for (Pattern p : custom) {
			if (p.matcher(text).find()) return true;
		}
		return false;
	}
}
