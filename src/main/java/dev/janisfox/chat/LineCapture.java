package dev.janisfox.chat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import dev.janisfox.Kumoe;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.Safe;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Records the distinct game text lines of a play session (chat, action bar, sidebar, tab list) to a file, so the
 * regexes the mod reads them with can be checked against what Hypixel really sends. Start and stop it with
 * {@code /kumoe debug capture}; the file goes to {@code config/kumoe/debug/} in the same format as the test fixtures in
 * {@code src/test/resources/game-lines/}, so lines can be pasted under the pattern that should read them.
 *
 * <p>Other players' chat (public, party, guild, private messages) is left out.
 */
public final class LineCapture {
	public enum Source { CHAT, ACTION_BAR, SIDEBAR, TAB }

	/** Lines per source, so a long session can't grow without bound. */
	private static final int MAX_PER_SOURCE = 4000;
	/** Player chat: {@code "[MVP+] Name: hi"}, {@code "[312] [VIP] Name: hi"}, {@code "Name: hi"}; NPCs ({@code "[NPC] Name: ..."}) stay. */
	private static final Pattern PLAYER_CHAT = Pattern.compile("^(?:\\[\\d+\\] )?(?:[^\\[\\]\\s]\\s)?(?:\\[(?!NPC\\]|BOSS\\])[A-Z+]+\\] )?\\w{3,16}(?: \\[\\w+\\])?: .*$");
	/** {@code "Party > ..."}, {@code "Guild > ..."}, {@code "Officer > ..."}, {@code "Co-op > ..."}, {@code "From [VIP] Name: ..."}, {@code "To Name: ..."}. */
	private static final Pattern CHANNEL_CHAT = Pattern.compile("^(?:(?:Party|Guild|Officer|Co-op) >|From |To ).*$");
	/** Digits in action bar and sidebar values change every second; collapse them so a session isn't thousands of copies. */
	private static final Pattern DIGITS = Pattern.compile("\\d");

	private static final Map<Source, Set<String>> LINES = new EnumMap<>(Source.class);
	/** Chat lines no hook matched (subset of {@code LINES[CHAT]}). */
	private static final Set<String> UNMATCHED = new LinkedHashSet<>();
	/** Shapes already seen for the noisy sources (digits replaced by 0). */
	private static final Set<String> SHAPES = new java.util.HashSet<>();
	private static final Set<String> ISLANDS = new TreeSet<>();
	private static boolean running;
	private static long startedAt;
	private static int ticks;
	private static boolean initialized;

	private LineCapture() {}

	public static void init() {
		if (initialized) return;
		initialized = true;
		Safe.endTick(mc -> {
			if (!running || ++ticks % 20 != 0) return;
			if (SkyBlock.islandName() != null && !SkyBlock.islandName().isEmpty()) ISLANDS.add(SkyBlock.islandName());
			for (String l : SkyBlock.scoreboardLines()) record(Source.SIDEBAR, l);
			for (String l : SkyBlock.tabLines()) record(Source.TAB, l);
		});
	}

	public static boolean running() {
		return running;
	}

	public static void start() {
		LINES.clear();
		UNMATCHED.clear();
		SHAPES.clear();
		ISLANDS.clear();
		ChatHooks.resetHits();
		startedAt = System.currentTimeMillis();
		running = true;
	}

	/** Stops and writes the file; returns its path. */
	public static Path stop() throws IOException {
		running = false;
		Path dir = FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID).resolve("debug");
		Files.createDirectories(dir);
		Path file = dir.resolve("capture-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".txt");
		Files.writeString(file, render(), StandardCharsets.UTF_8);
		return file;
	}

	/** Lines captured so far per source. */
	public static Map<Source, Integer> counts() {
		Map<Source, Integer> out = new EnumMap<>(Source.class);
		for (Source s : Source.values()) out.put(s, LINES.getOrDefault(s, Set.of()).size());
		return out;
	}

	static void onLine(Source source, String text, boolean matched) {
		if (!running) return;
		if (source == Source.CHAT && (PLAYER_CHAT.matcher(text).matches() || CHANNEL_CHAT.matcher(text).matches())) return;
		if (record(source, text) && source == Source.CHAT && !matched) UNMATCHED.add(text);
	}

	private static boolean record(Source source, String text) {
		String line = text.strip();
		if (line.isEmpty()) return false;
		if (source != Source.CHAT && !SHAPES.add(source + DIGITS.matcher(line).replaceAll("0"))) return false;
		Set<String> set = LINES.computeIfAbsent(source, s -> new LinkedHashSet<>());
		return set.size() < MAX_PER_SOURCE && set.add(line);
	}

	private static String render() {
		StringBuilder sb = new StringBuilder();
		long minutes = (System.currentTimeMillis() - startedAt) / 60_000;
		sb.append("# Kumoe line capture, ").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
			.append(", ").append(minutes).append(" min, islands: ").append(ISLANDS.isEmpty() ? "-" : String.join(", ", ISLANDS)).append('\n');
		sb.append("# Other players' chat is left out. To turn a line into a test, paste it under the pattern that should\n");
		sb.append("# read it in src/test/resources/game-lines/<package>.txt, e.g. [mining/Powder CHAT_GAIN].\n");
		section(sb, "chat: no Kumoe hook matched", UNMATCHED);
		Set<String> matched = new LinkedHashSet<>(LINES.getOrDefault(Source.CHAT, Set.of()));
		matched.removeAll(UNMATCHED);
		section(sb, "chat: read by a hook", matched);
		section(sb, "action bar", LINES.getOrDefault(Source.ACTION_BAR, Set.of()));
		section(sb, "sidebar", LINES.getOrDefault(Source.SIDEBAR, Set.of()));
		section(sb, "tab list", LINES.getOrDefault(Source.TAB, Set.of()));
		sb.append("\n## hooks (hits this capture)\n");
		List<ChatHooks.Handler> hooks = new ArrayList<>(ChatHooks.handlers());
		hooks.sort(Comparator.comparingInt(ChatHooks.Handler::hits).thenComparing(ChatHooks.Handler::owner));
		for (ChatHooks.Handler h : hooks) {
			sb.append(String.format("%6d  %-10s %-22s %s%s%n", h.hits(), h.kind(), h.owner(), h.regex(), h.isOverridden() ? "  (overridden)" : ""));
		}
		return sb.toString();
	}

	private static void section(StringBuilder sb, String title, Set<String> lines) {
		sb.append("\n## ").append(title).append(" (").append(lines.size()).append(")\n");
		for (String l : lines) sb.append(l).append('\n');
	}
}
