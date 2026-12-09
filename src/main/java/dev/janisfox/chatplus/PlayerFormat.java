package dev.janisfox.chatplus;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;

/**
 * Player chat formatting: profile type icons (learned from other players' chat prefix and the tab list, added where
 * a line lacks one), shorter rank tags and level colors. Only touches lines that look like player chat.
 */
public final class PlayerFormat {
	/**
	 * Groups: 1 channel prefix, 2 level, 3 icon before rank, 4 rank, 5 name, 6 icon after name.
	 * Examples: "[217] ♲ [MVP+] Steve: hi", "Party > [VIP] Alex: hi", "[120] Steve ☀: hi", "Guild > Steve: hi".
	 */
	static final Pattern PLAYER_LINE = Patterns.compile("chatplus.PlayerFormat.PLAYER_LINE", 
		"^((?:Party|Guild|Officer|Co-op) > )?(?:\\[(\\d{1,4})\\] )?([♲☀Ⓑ] )?((?:\\[[^\\]]+\\] )?)(\\w{1,16})(?: ([♲☀Ⓑ]))?: .*$");
	// Example (tab list): "[217] ♲ [MVP+] Steve" or "[217] Steve ♲"
	private static final Pattern TAB_PLAYER = Patterns.compile("chatplus.PlayerFormat.TAB_PLAYER", "^\\[(\\d{1,4})\\] (?:([♲☀Ⓑ]) )?(?:\\[[^\\]]+\\] )?(\\w{3,16})(?: ([♲☀Ⓑ]))?\\b.*$");

	public static final Feature FEATURE = Features.register(new Feature("chat.format", Category.CHAT, "Player chat formatting")
		.description("Tidy up player chat lines: profile icons, level colors and shorter rank tags."));
	public static final BoolSetting ICONS = Settings.register(new BoolSetting("chat.format.icons", Category.CHAT, "Profile icons", true)
		.description("Add the ironman / stranded / bingo icon to lines of players whose icon is known (learned from chat and the tab list).")
		.parent(FEATURE));
	public static final BoolSetting LEVEL_COLORS = Settings.register(new BoolSetting("chat.format.level_colors", Category.CHAT, "Level colors", true)
		.description("Color the SkyBlock level in front of a name by its tier.")
		.parent(FEATURE));
	public static final BoolSetting SHORT_RANKS = Settings.register(new BoolSetting("chat.format.short_ranks", Category.CHAT, "Shorter rank tags", false)
		.description("[MVP+] becomes M+, [VIP] becomes V, and so on.")
		.parent(FEATURE));

	private static final Map<String, String> ICON_BY_PLAYER = new HashMap<>();
	private static int ticks;

	private PlayerFormat() {}

	static void init() {
		Safe.endTick(mc -> {
			if (++ticks < 40) return;
			ticks = 0;
			if (!FEATURE.isEnabled() || !SkyBlock.inSkyBlock()) return;
			for (String line : SkyBlock.tabLines()) {
				Matcher m = TAB_PLAYER.matcher(line);
				if (m.matches()) learn(m.group(3), m.group(2) != null ? m.group(2) : m.group(4));
			}
		});
	}

	private static void learn(String name, String icon) {
		if (icon == null || icon.isEmpty()) return;
		if (ICON_BY_PLAYER.size() > 2000) ICON_BY_PLAYER.clear();
		ICON_BY_PLAYER.put(name.toLowerCase(Locale.ROOT), icon);
	}

	static String iconOf(String name) {
		return ICON_BY_PLAYER.get(name.toLowerCase(Locale.ROOT));
	}

	/** Edits for one chat line, empty when it is not player chat or the feature is off. */
	static void edits(String text, List<ChatText.Edit> out) {
		if (!FEATURE.isEnabled()) return;
		Matcher m = PLAYER_LINE.matcher(text);
		if (!m.matches()) return;
		String name = m.group(5);
		String icon = m.group(3) != null ? m.group(3).strip() : m.group(6);
		if (icon != null) learn(name, icon);

		if (LEVEL_COLORS.get() && m.group(2) != null) {
			int level = Integer.parseInt(m.group(2));
			out.add(ChatText.Edit.color(m.start(2) - 1, m.end(2) + 1, levelColor(level)));
		}
		if (ICONS.get() && icon == null) {
			String known = iconOf(name);
			if (known != null) out.add(ChatText.Edit.insert(m.start(4), known + " "));
		}
		if (SHORT_RANKS.get() && !m.group(4).isEmpty()) {
			String rank = m.group(4).strip();
			String shortRank = shorten(rank);
			if (shortRank != null) out.add(ChatText.Edit.replace(m.start(4), m.start(4) + rank.length(), shortRank));
		}
	}

	private static String shorten(String rank) {
		return switch (rank) {
			case "[VIP]" -> "V";
			case "[VIP+]" -> "V+";
			case "[MVP]" -> "M";
			case "[MVP+]" -> "M+";
			case "[MVP++]" -> "M++";
			default -> null;
		};
	}

	/** Level tiers of 40; one color each, no new hues beyond the standard chat palette. */
	static int levelColor(int level) {
		int[] colors = {0xAAAAAA, 0xFFFFFF, 0xFFFF55, 0x55FF55, 0x00AA00, 0x55FFFF, 0x00AAAA, 0x5555FF, 0xFF55FF, 0xAA00AA, 0xFFAA00, 0xFF5555};
		return colors[Math.min(colors.length - 1, level / 40)];
	}
}
