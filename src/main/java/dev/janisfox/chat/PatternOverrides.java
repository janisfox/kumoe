package dev.janisfox.chat;

import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.repo.KumoeData;

/**
 * Loads {@code data/patterns.json} from the Kumoe data repo and hands its overrides to {@link ChatHooks}: when Hypixel
 * rewords a chat or action bar message, a fixed regex can go out to every player without a mod update.
 *
 * <pre>{@code
 * {
 *   "revision": 2,
 *   "overrides": {
 *     "^You received \\+([\\d,]+) (Mithril|Gemstone|Glacite) Powder.*$": "^You (?:received|gained) \\+([\\d,]+) (Mithril|Gemstone|Glacite) Powder.*$"
 *   }
 * }
 * }</pre>
 *
 * Keys are the regex exactly as written in the mod's code, so an override stops applying by itself once the code
 * changes the pattern. A replacement must keep the original's capturing groups ({@link ChatHooks#checkOverride}).
 */
public final class PatternOverrides {
	static final String PATH = "patterns.json";

	private PatternOverrides() {}

	public static void init() {
		KumoeData.json(PATH, PatternOverrides::apply);
	}

	static void apply(JsonElement json) {
		Map<String, String> map = parse(json);
		int accepted = ChatHooks.setOverrides(map);
		if (!map.isEmpty()) Kumoe.LOGGER.info("Pattern overrides revision {}: {} of {} applied", KumoeData.revision(json), accepted, map.size());
	}

	public static Map<String, String> parse(JsonElement json) {
		Map<String, String> out = new LinkedHashMap<>();
		JsonObject root = json.getAsJsonObject();
		if (!root.has("overrides")) return out;
		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("overrides").entrySet()) out.put(e.getKey(), e.getValue().getAsString());
		return out;
	}
}
