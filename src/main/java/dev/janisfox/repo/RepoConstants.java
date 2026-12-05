package dev.janisfox.repo;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.janisfox.Kumoe;

/**
 * The {@code constants/} files of the NEU repo, read lazily: fairy souls, enigma souls, essence costs, pet levels,
 * reforges, garden data and anything else through {@link #json(String)}.
 *
 * <p>The formats are written from memory and parsed tolerantly; the typed helpers return empty results when a
 * file or field is not there. Use {@link #json(String)} for data this class has no helper for.
 */
public final class RepoConstants {
	private static final Map<String, JsonElement> CACHE = new ConcurrentHashMap<>();
	private static final JsonObject EMPTY = new JsonObject();
	private static volatile Path dir;

	private RepoConstants() {}

	static void install(Path constantsDir) {
		CACHE.clear();
		dir = constantsDir;
	}

	/** A position in the world. */
	public record Pos(double x, double y, double z) {}

	/** One star / level of an essence upgrade: how much essence and which extra items. */
	public record EssenceStep(int level, int essence, List<RepoRecipes.Ingredient> items) {}

	/** Essence upgrade path of an item. {@code essenceType} is e.g. {@code Wither} or {@code Gold}. */
	public record EssenceCost(String essenceType, List<EssenceStep> steps) {}

	// ---------------------------------------------------------------- raw access

	/** Parsed {@code constants/<name>.json} (name without extension), or an empty object if missing. */
	public static JsonElement json(String name) {
		JsonElement cached = CACHE.get(name);
		if (cached != null) return cached;
		Path d = dir;
		if (d == null) return EMPTY;
		Path file = d.resolve(name + ".json").normalize();
		if (!file.startsWith(d) || !Files.exists(file)) return EMPTY;
		try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			JsonElement parsed = JsonParser.parseReader(r);
			CACHE.put(name, parsed);
			return parsed;
		} catch (IOException | RuntimeException e) {
			Kumoe.LOGGER.warn("Could not read repo constants {}", name, e);
			return EMPTY;
		}
	}

	/** First existing file of {@code names}. */
	public static JsonElement firstOf(String... names) {
		for (String n : names) {
			JsonElement e = json(n);
			if (e != EMPTY) return e;
		}
		return EMPTY;
	}

	// ---------------------------------------------------------------- souls

	/** Fairy soul positions per island name (from {@code fairy_souls.json}). */
	public static Map<String, List<Pos>> fairySouls() {
		return positions(json("fairy_souls"));
	}

	/** Total number of fairy souls as listed by the repo ({@code Max Fairy Souls}), or the sum of all positions. */
	public static int fairySoulTotal() {
		JsonElement e = json("fairy_souls");
		if (e.isJsonObject() && e.getAsJsonObject().has("Max Fairy Souls")) {
			try {
				return e.getAsJsonObject().get("Max Fairy Souls").getAsInt();
			} catch (RuntimeException ignored) {}
		}
		int n = 0;
		for (List<Pos> l : fairySouls().values()) n += l.size();
		return n;
	}

	/** Enigma soul positions per group (from {@code enigma_souls.json} / {@code enigmasouls.json}). */
	public static Map<String, List<Pos>> enigmaSouls() {
		return positions(firstOf("enigma_souls", "enigmasouls"));
	}

	/** Reads every array of positions in an object: elements {@code [x,y,z]}, {@code {x,y,z}} or {@code "x,y,z"}. */
	private static Map<String, List<Pos>> positions(JsonElement root) {
		Map<String, List<Pos>> out = new LinkedHashMap<>();
		if (!root.isJsonObject()) return out;
		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject().entrySet()) {
			JsonElement value = e.getValue();
			if (value.isJsonObject() && value.getAsJsonObject().has("souls")) value = value.getAsJsonObject().get("souls");
			if (!value.isJsonArray()) continue;
			List<Pos> list = new ArrayList<>();
			for (JsonElement p : value.getAsJsonArray()) {
				Pos pos = pos(p);
				if (pos != null) list.add(pos);
			}
			if (!list.isEmpty()) out.put(e.getKey(), List.copyOf(list));
		}
		return out;
	}

	private static Pos pos(JsonElement p) {
		try {
			if (p.isJsonArray() && p.getAsJsonArray().size() >= 3) {
				JsonArray a = p.getAsJsonArray();
				return new Pos(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
			}
			if (p.isJsonObject() && p.getAsJsonObject().has("x")) {
				JsonObject o = p.getAsJsonObject();
				return new Pos(o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble());
			}
			if (p.isJsonPrimitive()) {
				String[] s = p.getAsString().split("[,:\\s]+");
				if (s.length >= 3) return new Pos(Double.parseDouble(s[0]), Double.parseDouble(s[1]), Double.parseDouble(s[2]));
			}
		} catch (RuntimeException ignored) {}
		return null;
	}

	// ---------------------------------------------------------------- essence, pets, reforges, garden

	/**
	 * Essence upgrade path of an item from {@code essencecosts.json}: numeric keys are the essence per level, an
	 * {@code items} object lists extra items per level. Null if the item has none.
	 */
	public static EssenceCost essenceCosts(String itemId) {
		JsonElement root = json("essencecosts");
		if (!root.isJsonObject() || !root.getAsJsonObject().has(itemId) || !root.getAsJsonObject().get(itemId).isJsonObject()) return null;
		JsonObject o = root.getAsJsonObject().getAsJsonObject(itemId);
		String type = o.has("type") ? o.get("type").getAsString() : "";
		JsonObject items = o.has("items") && o.get("items").isJsonObject() ? o.getAsJsonObject("items") : EMPTY;
		List<EssenceStep> steps = new ArrayList<>();
		for (int level = 1; level <= 15; level++) {
			String key = String.valueOf(level);
			boolean hasEssence = o.has(key) && o.get(key).isJsonPrimitive();
			boolean hasItems = items.has(key) && items.get(key).isJsonArray();
			if (!hasEssence && !hasItems) continue;
			List<RepoRecipes.Ingredient> list = new ArrayList<>();
			if (hasItems) {
				for (JsonElement i : items.getAsJsonArray(key)) {
					RepoRecipes.Ingredient ing = RepoRecipes.ingredient(i.getAsString());
					if (ing != null) list.add(ing);
				}
			}
			steps.add(new EssenceStep(level, hasEssence ? o.get(key).getAsInt() : 0, List.copyOf(list)));
		}
		return steps.isEmpty() ? null : new EssenceCost(type, List.copyOf(steps));
	}

	/** Cumulative pet XP needed per level (from {@code pets.json}, key {@code pet_levels}); empty if unknown. */
	public static List<Integer> petLevelXp() {
		JsonElement root = json("pets");
		if (!root.isJsonObject() || !root.getAsJsonObject().has("pet_levels")) return List.of();
		List<Integer> out = new ArrayList<>();
		try {
			for (JsonElement e : root.getAsJsonObject().getAsJsonArray("pet_levels")) out.add(e.getAsInt());
		} catch (RuntimeException e) {
			return List.of();
		}
		return List.copyOf(out);
	}

	/** Raw {@code reforges.json} (reforge name to its data), empty object if missing. */
	public static JsonObject reforges() {
		JsonElement e = json("reforges");
		return e.isJsonObject() ? e.getAsJsonObject() : EMPTY;
	}

	/** Raw {@code reforgestones.json} (reforge stone id to its data), empty object if missing. */
	public static JsonObject reforgeStones() {
		JsonElement e = json("reforgestones");
		return e.isJsonObject() ? e.getAsJsonObject() : EMPTY;
	}

	/** Raw {@code garden.json}-style data ({@code garden} / {@code gardennpcs} are tried), empty object if missing. */
	public static JsonObject garden() {
		JsonElement e = firstOf("garden", "garden_data", "gardennpcs");
		return e.isJsonObject() ? e.getAsJsonObject() : EMPTY;
	}
}
