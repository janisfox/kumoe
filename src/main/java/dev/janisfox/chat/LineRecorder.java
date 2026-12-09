package dev.janisfox.chat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import dev.janisfox.Kumoe;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.CoreSettings;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.SafeFiles;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Debug tool: remembers the distinct Hypixel lines seen this session (chat, action bar, sidebar, tab list) and which
 * {@link Patterns} match each one, so a line that no pattern matches anymore can be spotted and sent in.
 *
 * <p>Only runs in debug mode with {@link #ENABLED} on. Lines that look like player chat (a name followed by a colon,
 * party / guild / private messages) are never recorded. Numbers are folded for de-duplication, so
 * {@code "Mana: 120/300"} and {@code "Mana: 125/300"} count as one line (the first one seen is kept).
 *
 * <p>{@link #fixtures()} writes the lines in the format of the unit test fixtures in
 * {@code src/test/resources/fixtures/lines.txt}: {@code <pattern id> | <line>}, with {@code ?} for unmatched lines.
 */
public final class LineRecorder {
	public enum Kind { CHAT, ACTION_BAR, SCOREBOARD, TAB }

	public static final BoolSetting ENABLED = Settings.register(
		new BoolSetting("general.debug_record_lines", Category.GENERAL, "Record game text", true)
			.description("In debug mode, remember distinct chat, action bar, sidebar and tab list lines (never player chat) "
				+ "and which patterns match them. /kumoe debug lines saves them; bug reports list the unmatched ones.")
			.debugOnly());

	private static final int MAX_LINES = 600;
	private static final Pattern DIGITS = Pattern.compile("\\d+");
	/** Player chat: optional channel, level, emblem and rank, then a name and a colon. Also private messages. */
	private static final Pattern PLAYER_CHAT = Pattern.compile(
		"^(?:(?:From|To) .*|(?:(?:Party|Guild|Officer|Co-op) > )?(?:\\[\\d{1,3}\\] )?(?:[^\\w\\s\\[]+ )?(?:\\[[A-Z+]+\\] )?\\w{3,16}(?: \\[[A-Za-z0-9]+\\])?: .*)$");

	/** One distinct line: what matched it in full ({@code ids}) or only in part ({@code partial}). */
	public record Line(Kind kind, String text, List<String> ids, List<String> partial, int count) {
		public boolean unmatched() {
			return ids.isEmpty() && partial.isEmpty();
		}
	}

	private static final Map<String, Line> LINES = new LinkedHashMap<>(256, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Line> eldest) {
			return size() > MAX_LINES;
		}
	};

	private LineRecorder() {}

	public static boolean active() {
		return CoreSettings.DEBUG_MODE.get() && ENABLED.get();
	}

	public static void record(Kind kind, String text) {
		if (!active() || text == null) return;
		String t = text.strip();
		if (t.isEmpty() || (kind == Kind.CHAT && PLAYER_CHAT.matcher(t).matches())) return;
		String key = kind.ordinal() + "|" + DIGITS.matcher(t).replaceAll("#");
		synchronized (LINES) {
			Line old = LINES.get(key);
			if (old != null) {
				LINES.put(key, new Line(kind, old.text(), old.ids(), old.partial(), old.count() + 1));
				return;
			}
		}
		List<String> ids = new ArrayList<>();
		List<String> partial = new ArrayList<>();
		for (Patterns.Entry e : Patterns.all()) {
			var m = e.pattern().matcher(t);
			if (m.matches()) ids.add(e.id());
			else if (m.reset().find()) partial.add(e.id());
		}
		synchronized (LINES) {
			LINES.put(key, new Line(kind, t, List.copyOf(ids), List.copyOf(partial), 1));
		}
	}

	/** Records every line of a list (sidebar or tab list). Cheap when off. */
	public static void recordAll(Kind kind, List<String> lines) {
		if (!active()) return;
		for (String l : lines) record(kind, l);
	}

	public static List<Line> lines() {
		synchronized (LINES) {
			return new ArrayList<>(LINES.values());
		}
	}

	public static List<Line> unmatched() {
		List<Line> out = new ArrayList<>();
		for (Line l : lines()) if (l.unmatched()) out.add(l);
		return out;
	}

	public static void clear() {
		synchronized (LINES) {
			LINES.clear();
		}
	}

	/** The recorded lines in fixture format, grouped by kind. */
	public static String fixtures() {
		StringBuilder sb = new StringBuilder("# Recorded by Kumoe ").append(LocalDateTime.now()).append('\n')
			.append("# <pattern id> | <line>; '?' = no pattern matches the whole line, '~id' = matches only part of it\n");
		for (Kind kind : Kind.values()) {
			boolean header = false;
			for (Line l : lines()) {
				if (l.kind() != kind) continue;
				if (!header) {
					sb.append("\n# ").append(kind.name().toLowerCase()).append('\n');
					header = true;
				}
				String text = l.text().replace("\n", " ");
				if (l.ids().isEmpty() && l.partial().isEmpty()) sb.append("? | ").append(text).append('\n');
				for (String id : l.ids()) sb.append(id).append(" | ").append(text).append('\n');
				for (String id : l.partial()) sb.append('~').append(id).append(" | ").append(text).append('\n');
			}
		}
		return sb.toString();
	}

	/** Writes {@link #fixtures()} to {@code config/kumoe/debug/lines-<time>.txt} and returns the file. */
	public static Path save() throws IOException {
		Path file = FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID).resolve("debug")
			.resolve("lines-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".txt");
		String text = fixtures();
		SafeFiles.write(file, w -> w.write(text));
		return file;
	}
}
