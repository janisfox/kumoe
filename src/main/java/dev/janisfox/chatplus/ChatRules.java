package dev.janisfox.chatplus;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import dev.janisfox.Kumoe;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.sound.AlertSounds;
import dev.janisfox.ui.Notify;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * User chat rules: a regex plus actions (hide, replace, sound, title, toast), optionally limited to some islands.
 * Rules are stored as one JSON object per entry of the {@code chat.rules} setting and edited in
 * {@link ChatRulesScreen}. The regex is matched with {@code find()} against the line without formatting.
 *
 * <p>{@link #check} runs once per incoming line (side effects and hiding); {@link #replacements} then rewrites the
 * text of lines that stay visible.
 */
public final class ChatRules {
	/** One rule as stored in the config. */
	public static final class Rule {
		public String name = "New rule";
		public boolean enabled = true;
		/** Java regex, matched with find() on the plain line. */
		public String regex = "";
		public boolean hide;
		/** Replacement for the matched part ({@code $1} groups allowed); empty keeps the text. */
		public String replace = "";
		/** Vanilla sound id or file name in config/kumoe/sounds, empty for none. */
		public String sound = "";
		/** Big title text, empty for none. */
		public String title = "";
		public boolean toast;
		/** Island display names separated by commas ("Hub, The Park"); empty means everywhere. */
		public String islands = "";

		transient Pattern compiled;
		transient boolean compileFailed;

		Pattern pattern() {
			if (compiled == null && !compileFailed) {
				try {
					compiled = Pattern.compile(regex);
				} catch (PatternSyntaxException e) {
					compileFailed = true;
				}
			}
			return compiled;
		}

		boolean validRegex() {
			return !regex.isEmpty() && pattern() != null;
		}

		boolean activeHere() {
			if (islands.isBlank()) return true;
			String here = SkyBlock.island().displayName.toLowerCase(Locale.ROOT);
			String name = SkyBlock.islandName().toLowerCase(Locale.ROOT);
			for (String s : islands.split(",")) {
				String t = s.strip().toLowerCase(Locale.ROOT);
				if (!t.isEmpty() && (t.equals(here) || t.equals(name))) return true;
			}
			return false;
		}
	}

	public static final Feature FEATURE = Features.register(new Feature("chat.rules", Category.CHAT, "Chat rules")
		.description("Your own rules: match a chat line with a regex, then hide it, rewrite it, play a sound, show a title or a toast. Edit them with the button below."));

	/** Stored rules, one JSON object per entry. Edit through the rule editor. */
	public static final StringListSetting STORE = Settings.register(
		new StringListSetting("chat.rules.list", Category.CHAT, "Rules (JSON)", List.of())
			.description("The rules as JSON. Use the rule editor instead of editing this by hand.")
			.parent(FEATURE));

	private static final Gson GSON = new Gson();
	private static volatile List<Rule> rules = List.of();

	private ChatRules() {}

	static void init() {
		dev.janisfox.config.ActionSetting open = Settings.register(new dev.janisfox.config.ActionSetting(
			"chat.rules.editor", Category.CHAT, "Rule editor", "Open", () ->
				Minecraft.getInstance().gui.setScreen(new ChatRulesScreen(Minecraft.getInstance().gui.screen())))
			.description("Create, edit and delete chat rules.")
			.parent(FEATURE));
		STORE.onChange(v -> reload());
		reload();
	}

	/** Current rules (a copy; edit and call {@link #save}). */
	public static List<Rule> load() {
		List<Rule> out = new ArrayList<>();
		for (String json : STORE.get()) {
			try {
				Rule r = GSON.fromJson(json, Rule.class);
				if (r != null) out.add(r);
			} catch (JsonSyntaxException e) {
				Kumoe.LOGGER.warn("Ignoring broken chat rule: {}", json);
			}
		}
		return out;
	}

	public static void save(List<Rule> list) {
		List<String> out = new ArrayList<>();
		for (Rule r : list) out.add(GSON.toJson(r));
		STORE.set(out);
	}

	private static void reload() {
		rules = load();
	}

	/**
	 * Handles side effects of matching rules and decides whether the line is shown.
	 *
	 * @return false if a rule hides the line
	 */
	static boolean check(String text) {
		if (!FEATURE.isEnabled()) return true;
		boolean show = true;
		for (Rule r : rules) {
			if (!r.enabled || !r.validRegex() || !r.activeHere()) continue;
			Matcher m = r.pattern().matcher(text);
			if (!m.find()) continue;
			if (!r.sound.isBlank()) AlertSounds.play(r.sound, 1f, 1f);
			if (!r.title.isBlank()) Notify.title(m.replaceFirst(r.title), "", false);
			if (r.toast) Notify.toast(r.name, text, false);
			if (r.hide) show = false;
		}
		return show;
	}

	/** Edits that rewrite the matches of every replace rule in {@code text}. */
	static List<ChatText.Edit> replacements(String text) {
		List<ChatText.Edit> edits = new ArrayList<>();
		if (!FEATURE.isEnabled()) return edits;
		for (Rule r : rules) {
			if (!r.enabled || r.replace.isEmpty() || !r.validRegex() || !r.activeHere()) continue;
			Matcher m = r.pattern().matcher(text);
			int appended = 0;
			while (m.find()) {
				if (m.end() == m.start()) break;
				StringBuilder sb = new StringBuilder();
				try {
					m.appendReplacement(sb, r.replace);
				} catch (IllegalArgumentException | IndexOutOfBoundsException e) {
					break;
				}
				// appendReplacement first copies the text between the last match and this one; drop that part.
				edits.add(ChatText.Edit.replace(m.start(), m.end(), sb.substring(m.start() - appended)));
				appended = m.end();
			}
			if (!edits.isEmpty()) break; // one replacing rule per line keeps ranges consistent
		}
		return edits;
	}

	/** Convenience for the editor: a one line summary. */
	static Component describe(Rule r) {
		return Component.literal(r.name);
	}
}
