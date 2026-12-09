package dev.janisfox.util;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.janisfox.Kumoe;

/**
 * Named regex patterns for Hypixel text (chat, action bar, scoreboard, tab list, lore), with overrides that can be
 * shipped without a new Kumoe release.
 *
 * <pre>{@code
 * // Example: "Notch joined the party."
 * private static final Pattern MEMBER_JOINED = Patterns.compile("skyblock.Party.MEMBER_JOINED", "^(\\w+) joined the party\\.$");
 * }</pre>
 *
 * <p>The id is {@code <package below dev.janisfox>.<Class>.<FIELD>}. When Hypixel rewords a message, a fixed regex is
 * published in Kumoe's data repo ({@code patterns.json}, see {@code PatternUpdates}); Kumoe downloads it at most once a
 * day and keeps a copy in {@code config/kumoe/remote/kumoe/patterns.json}. A file {@code config/kumoe/patterns.json}
 * (for testing a fix locally) wins over the downloaded one. Both have the form
 *
 * <pre>{@code
 * {"patterns": {"skyblock.Party.MEMBER_JOINED": "^(\\w+) has joined the party\\.$"}}
 * }</pre>
 *
 * <p>An override is ignored (with a log line) if it does not compile or has a different number or names of capture
 * groups than the built-in regex, because the code reading the groups would break. Overrides are read once, when the
 * first pattern is compiled; downloads take effect on the next start, except for chat hooks, which look up
 * {@link #current} on every line.
 */
public final class Patterns {
	private static final Pattern NAMED_GROUP = Pattern.compile("\\(\\?<([a-zA-Z][a-zA-Z0-9]*)>");

	/** A registered pattern: the regex in the code, its flags, and the one in use (override or built-in). */
	public record Entry(String id, String builtIn, int flags, Pattern pattern, boolean overridden) {}

	private static final Map<String, Entry> ENTRIES = new ConcurrentHashMap<>();
	private static final Map<Pattern, String> IDS = Collections.synchronizedMap(new IdentityHashMap<>());
	private static volatile Map<String, String> overrides;
	/** Where overrides are read from; tests replace it. */
	static volatile OverrideSource source = Patterns::readOverrideFiles;

	@FunctionalInterface
	interface OverrideSource {
		Map<String, String> load();
	}

	private Patterns() {}

	public static Pattern compile(String id, String regex) {
		return compile(id, regex, 0);
	}

	public static Pattern compile(String id, String regex, int flags) {
		Pattern builtIn = Pattern.compile(regex, flags);
		Pattern used = builtIn;
		String override = overrides().get(id);
		if (override != null && !override.equals(regex)) {
			String problem = checkOverride(builtIn, override, flags);
			if (problem == null) {
				used = Pattern.compile(override, flags);
				Kumoe.LOGGER.info("Pattern {} uses the updated regex from patterns.json", id);
			} else {
				Kumoe.LOGGER.warn("Ignoring the patterns.json override of {}: {}", id, problem);
			}
		}
		Entry entry = new Entry(id, regex, flags, used, used != builtIn);
		Entry old = ENTRIES.put(id, entry);
		if (old != null && !old.builtIn().equals(regex)) Kumoe.LOGGER.warn("Pattern id {} is used twice", id);
		IDS.put(used, id);
		return used;
	}

	/** The id {@code pattern} was registered under, or null for patterns not created here. */
	public static String idOf(Pattern pattern) {
		return IDS.get(pattern);
	}

	/**
	 * The pattern to use for {@code id} right now: a newer override downloaded this session if there is one,
	 * otherwise what {@link #compile} returned.
	 */
	public static Pattern current(String id, Pattern fallback) {
		Entry e = id == null ? null : ENTRIES.get(id);
		return e == null ? fallback : e.pattern();
	}

	/** Every pattern registered so far, sorted by id. */
	public static List<Entry> all() {
		List<Entry> list = new ArrayList<>(ENTRIES.values());
		list.sort((a, b) -> a.id().compareTo(b.id()));
		return list;
	}

	/** Ids that have an override in use. */
	public static List<String> overridden() {
		List<String> ids = new ArrayList<>();
		for (Entry e : all()) if (e.overridden()) ids.add(e.id());
		return ids;
	}

	/**
	 * Applies a freshly downloaded override file to already registered patterns (used by chat hooks through
	 * {@link #current}). Returns how many patterns changed.
	 */
	public static int applyLive(Map<String, String> fresh) {
		int changed = 0;
		for (Map.Entry<String, String> o : fresh.entrySet()) {
			Entry e = ENTRIES.get(o.getKey());
			if (e == null || o.getValue().equals(e.pattern().pattern())) continue;
			String problem = checkOverride(Pattern.compile(e.builtIn(), e.flags()), o.getValue(), e.flags());
			if (problem != null) {
				Kumoe.LOGGER.warn("Ignoring the patterns.json override of {}: {}", e.id(), problem);
				continue;
			}
			Pattern p = Pattern.compile(o.getValue(), e.flags());
			ENTRIES.put(e.id(), new Entry(e.id(), e.builtIn(), e.flags(), p, true));
			IDS.put(p, e.id());
			changed++;
		}
		return changed;
	}

	/** Null if {@code override} can replace {@code builtIn}, otherwise why not. */
	static String checkOverride(Pattern builtIn, String override, int flags) {
		Pattern p;
		try {
			p = Pattern.compile(override, flags);
		} catch (PatternSyntaxException e) {
			return "does not compile: " + e.getDescription();
		}
		int want = builtIn.matcher("").groupCount();
		int got = p.matcher("").groupCount();
		if (want != got) return "has " + got + " capture groups instead of " + want;
		if (!namedGroups(builtIn.pattern()).equals(namedGroups(override))) return "named groups differ";
		return null;
	}

	private static List<String> namedGroups(String regex) {
		List<String> names = new ArrayList<>();
		Matcher m = NAMED_GROUP.matcher(regex);
		while (m.find()) names.add(m.group(1));
		Collections.sort(names);
		return names;
	}

	/** Reads {@code {"patterns": {id: regex}}}; anything else yields an empty map. */
	public static Map<String, String> parse(JsonElement json) {
		Map<String, String> out = new LinkedHashMap<>();
		if (json == null || !json.isJsonObject()) return out;
		JsonElement patterns = json.getAsJsonObject().get("patterns");
		if (patterns == null || !patterns.isJsonObject()) return out;
		for (Map.Entry<String, JsonElement> e : ((JsonObject) patterns).entrySet()) {
			if (e.getValue().isJsonPrimitive()) out.put(e.getKey(), e.getValue().getAsString());
		}
		return out;
	}

	private static Map<String, String> overrides() {
		Map<String, String> o = overrides;
		if (o == null) {
			synchronized (Patterns.class) {
				o = overrides;
				if (o == null) {
					try {
						o = source.load();
					} catch (RuntimeException | LinkageError e) {
						o = Map.of();
					}
					overrides = o;
				}
			}
		}
		return o;
	}

	/** Downloaded copy first, then the local file on top. */
	private static Map<String, String> readOverrideFiles() {
		Path dir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID);
		Map<String, String> out = new LinkedHashMap<>();
		for (Path file : List.of(dir.resolve("remote/kumoe/patterns.json"), dir.resolve("patterns.json"))) {
			if (!Files.isRegularFile(file)) continue;
			try {
				out.putAll(parse(JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))));
			} catch (Exception e) {
				Kumoe.LOGGER.warn("Could not read {}: {}", file, e.toString());
			}
		}
		if (!out.isEmpty()) Kumoe.LOGGER.info("Loaded {} pattern overrides", out.size());
		return out;
	}
}
