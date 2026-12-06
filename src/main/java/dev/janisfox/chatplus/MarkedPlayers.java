package dev.janisfox.chatplus;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.ColorSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.render.Glow;
import net.minecraft.world.entity.player.Player;

/** Mark players: their names are colored in chat and they glow in the world (client side only). */
public final class MarkedPlayers {
	public static final Feature FEATURE = Features.register(new Feature("chat.marked", Category.CHAT, "Mark players")
		.description("Highlight chosen player names in chat and give them a glow outline in the world. Add names below or with /kumoe mark <name>."));
	public static final StringListSetting NAMES = Settings.register(
		new StringListSetting("chat.marked.names", Category.CHAT, "Marked players", List.of())
			.description("Player names, one per entry.")
			.placeholder("player name")
			.parent(FEATURE));
	public static final ColorSetting COLOR = Settings.register(new ColorSetting("chat.marked.color", Category.CHAT, "Mark color", 0xFFFFAA00)
		.description("Color of marked names in chat and of their outline.")
		.parent(FEATURE));

	private static volatile Set<String> lower = Set.of();
	private static volatile Pattern chatPattern;

	private MarkedPlayers() {}

	static void init() {
		NAMES.onChange(v -> rebuild());
		rebuild();
		Glow.register(e -> FEATURE.isEnabled() && !lower.isEmpty() && e instanceof Player p
			&& lower.contains(p.getName().getString().toLowerCase(Locale.ROOT)), () -> COLOR.argb() & 0xFFFFFF);
	}

	private static void rebuild() {
		Set<String> set = new HashSet<>();
		StringBuilder alt = new StringBuilder();
		for (String n : NAMES.get()) {
			String t = n.strip();
			if (t.isEmpty() || !t.matches("\\w{1,16}")) continue;
			if (set.add(t.toLowerCase(Locale.ROOT))) alt.append(alt.isEmpty() ? "" : "|").append(Pattern.quote(t));
		}
		lower = set;
		chatPattern = set.isEmpty() ? null : Pattern.compile("(?<!\\w)(?:" + alt + ")(?!\\w)", Pattern.CASE_INSENSITIVE);
	}

	/** Adds the name, or removes it when already marked. @return true if it is marked now */
	public static boolean toggle(String name) {
		List<String> list = new java.util.ArrayList<>(NAMES.get());
		boolean removed = list.removeIf(s -> s.equalsIgnoreCase(name));
		if (!removed) list.add(name);
		NAMES.set(list);
		return !removed;
	}

	static void edits(String text, List<ChatText.Edit> out) {
		Pattern p = chatPattern;
		if (!FEATURE.isEnabled() || p == null) return;
		Matcher m = p.matcher(text);
		while (m.find()) out.add(ChatText.Edit.color(m.start(), m.end(), COLOR.argb() & 0xFFFFFF));
	}
}
