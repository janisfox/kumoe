package dev.janisfox.progression;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import dev.janisfox.util.Patterns;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Progression paths ("what do you main?") parsed from {@code paths.json}. No Minecraft classes, so it can be tested.
 *
 * <p>File format:
 * <pre>{@code
 * {"revision": 1, "paths": [{
 *   "id": "mage", "name": "Mage", "group": "Dungeons", "icon": "BAT_WAND", "blurb": "...",
 *   "base": "dungeons",                  // optional: a "template": true path whose stages are merged in by stage id
 *   "stages": [{"id": "early", "name": "...", "summary": "...",
 *     "goals": [
 *       {"stat": "class.mage", "min": 10},                                      // level or count from the profile
 *       {"items": ["A", "B"], "count": 1, "slot": "weapon", "label": "..."},    // own count distinct ids of the list
 *       {"pet": "SHEEP", "tier": "LEGENDARY", "level": 1, "slot": "pet"},      // a pet of at least that rarity/level
 *       {"manual": true, "label": "..."}                                        // ticked off by the player
 *     ],                                                                        // every goal: optional "why", "where", "id"
 *     "areas": [{"name": "...", "warp": "hub", "why": "..."}],                // warp: [a-z0-9_] only
 *     "tips": ["..."]}]}]}
 * }</pre>
 *
 * Item goals with a {@code slot} count as outgrown once a later stage's goal with the same slot is done. Stat keys:
 * see {@link #STAT_KEY}.
 *
 * <p>Ticked-off goals are saved by key: {@code <path>:<stage>:<id>}, where the id is the goal's {@code "id"} or,
 * without one, what the goal checks (see {@link #goalId}). Goals can be added and reordered freely, but changing a
 * goal's stat, min, first item, pet or manual label (or its stage id) drops its tick unless it has a fixed {@code "id"}.
 */
public final class ProgressionData {
	public enum GoalType { STAT, ITEMS, PET, MANUAL }

	/** {@code skill.<name>}, {@code class.<name>}, {@code slayer.<type>}, {@code floor.<0-7>}, {@code master.<1-7>}, {@code kuudra.<tier>} or a plain key. */
	/** Warp names: {@code /warp <name>} is sent as is, so nothing but a plain word. */
	static final Pattern WARP = Patterns.compile("progression.ProgressionData.WARP", "[a-z0-9_]*");

	public static final Pattern STAT_KEY = Patterns.compile("progression.ProgressionData.STAT_KEY", 
		"skill\\.(farming|mining|combat|foraging|fishing|enchanting|alchemy|taming|carpentry|runecrafting|social)"
			+ "|class\\.(healer|mage|berserk|archer|tank)"
			+ "|slayer\\.(zombie|spider|wolf|enderman|blaze|vampire)"
			+ "|floor\\.[0-7]|master\\.[1-7]"
			+ "|kuudra\\.(none|hot|burning|fiery|infernal)"
			+ "|catacombs|hotm|magical_power|sb_level|reputation|garden");

	public static final List<String> PET_TIERS = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");

	/**
	 * One goal.
	 *
	 * @param key   stable id for manual ticks: {@code path:stage:index-in-own-stage-list} (template goals use the
	 *              template's id, so a tick carries over between classes)
	 * @param stat  stat key ({@link GoalType#STAT})
	 * @param min   level/count needed ({@link GoalType#STAT}), or pet level ({@link GoalType#PET})
	 * @param items acceptable item ids ({@link GoalType#ITEMS}), or the pet type ({@link GoalType#PET})
	 * @param count distinct items of {@code items} needed
	 * @param tier  minimum pet rarity index into {@link #PET_TIERS}
	 */
	public record Goal(String key, GoalType type, String label, String why, String where, String slot,
		String stat, double min, List<String> items, int count, int tier) {}

	public record Area(String name, String warp, String why) {}

	public record Stage(String id, String name, String summary, List<Goal> goals, List<Area> areas, List<String> tips) {}

	public record Path(String id, String name, String group, String icon, String blurb, List<Stage> stages) {}

	public record Data(int revision, String updated, List<Path> paths) {
		public Path path(String id) {
			for (Path p : paths) if (p.id.equals(id)) return p;
			return null;
		}
	}

	/** A file that is not usable. */
	public static final class FormatException extends RuntimeException {
		public FormatException(String message) {
			super(message);
		}
	}

	private ProgressionData() {}

	public static Data parse(JsonElement root) {
		if (root == null || !root.isJsonObject()) throw new FormatException("root is not an object");
		JsonObject o = root.getAsJsonObject();
		int revision = o.has("revision") ? o.get("revision").getAsInt() : 0;
		String updated = str(o, "updated");
		JsonArray arr = o.has("paths") && o.get("paths").isJsonArray() ? o.getAsJsonArray("paths") : new JsonArray();

		Map<String, JsonObject> templates = new HashMap<>();
		List<JsonObject> listed = new ArrayList<>();
		for (JsonElement e : arr) {
			if (!e.isJsonObject()) continue;
			JsonObject p = e.getAsJsonObject();
			String id = str(p, "id");
			if (id.isEmpty()) throw new FormatException("path without id");
			if (p.has("template") && p.get("template").getAsBoolean()) templates.put(id, p);
			else listed.add(p);
		}

		List<Path> paths = new ArrayList<>();
		Map<String, Boolean> seen = new HashMap<>();
		for (JsonObject p : listed) {
			String id = str(p, "id");
			if (seen.put(id, true) != null) throw new FormatException("duplicate path " + id);
			String base = str(p, "base");
			JsonObject template = base.isEmpty() ? null : templates.get(base);
			if (!base.isEmpty() && template == null) throw new FormatException(id + ": unknown base " + base);
			paths.add(path(p, template));
		}
		if (paths.isEmpty()) throw new FormatException("no paths");
		return new Data(revision, updated, List.copyOf(paths));
	}

	private static Path path(JsonObject p, JsonObject template) {
		String id = str(p, "id");
		Map<String, JsonObject> baseStages = new LinkedHashMap<>();
		if (template != null) {
			for (JsonElement e : arr(template, "stages")) baseStages.put(str(e.getAsJsonObject(), "id"), e.getAsJsonObject());
		}
		List<Stage> stages = new ArrayList<>();
		for (JsonElement e : arr(p, "stages")) {
			JsonObject s = e.getAsJsonObject();
			String sid = str(s, "id");
			if (sid.isEmpty()) throw new FormatException(id + ": stage without id");
			JsonObject b = baseStages.remove(sid);
			List<Goal> goals = new ArrayList<>();
			List<Area> areas = new ArrayList<>();
			List<String> tips = new ArrayList<>();
			if (b != null) collect(str(template, "id"), b, goals, areas, tips);
			// the path's own goals come after the shared ones, its own areas and tips first
			List<Area> ownAreas = new ArrayList<>();
			List<String> ownTips = new ArrayList<>();
			collect(id, s, goals, ownAreas, ownTips);
			ownAreas.addAll(areas);
			ownTips.addAll(tips);
			String name = str(s, "name");
			stages.add(new Stage(sid, name.isEmpty() ? pretty(sid) : name, str(s, "summary"), List.copyOf(goals),
				List.copyOf(ownAreas), List.copyOf(ownTips)));
		}
		if (!baseStages.isEmpty()) throw new FormatException(id + ": template stages not in path: " + baseStages.keySet());
		if (stages.isEmpty()) throw new FormatException(id + ": no stages");
		String name = str(p, "name");
		String group = str(p, "group");
		return new Path(id, name.isEmpty() ? pretty(id) : name, group.isEmpty() ? "Other" : group, str(p, "icon"),
			str(p, "blurb"), List.copyOf(stages));
	}

	private static void collect(String owner, JsonObject s, List<Goal> goals, List<Area> areas, List<String> tips) {
		String sid = str(s, "id");
		Set<String> keys = new HashSet<>();
		for (JsonElement e : arr(s, "goals")) {
			JsonObject g = e.getAsJsonObject();
			String key = owner + ":" + sid + ":" + goalId(g);
			if (!keys.add(key)) throw new FormatException(key + ": duplicate goal, give one of them an \"id\"");
			goals.add(goal(key, g));
		}
		for (JsonElement e : arr(s, "areas")) {
			JsonObject a = e.getAsJsonObject();
			if (str(a, "name").isEmpty()) throw new FormatException(owner + ":" + sid + ": area without name");
			if (!WARP.matcher(str(a, "warp")).matches()) throw new FormatException(owner + ":" + sid + ": bad warp " + str(a, "warp"));
			areas.add(new Area(str(a, "name"), str(a, "warp"), str(a, "why")));
		}
		for (JsonElement e : arr(s, "tips")) if (e.isJsonPrimitive()) tips.add(e.getAsString());
	}

	/**
	 * Stable part of a goal's key, so ticks survive goals being added or reordered: the goal's {@code id} if set,
	 * otherwise what it checks ({@code skill.mining}, the first item id, the pet type and tier, or the manual label).
	 */
	static String goalId(JsonObject g) {
		String id = str(g, "id");
		if (!id.isEmpty()) return id;
		if (g.has("stat")) return str(g, "stat") + "@" + (g.has("min") ? number(g.get("min").getAsDouble()) : "1");
		if (g.has("items") && g.get("items").isJsonArray() && !g.getAsJsonArray("items").isEmpty()) {
			return g.getAsJsonArray("items").get(0).getAsString().toUpperCase(Locale.ROOT);
		}
		if (g.has("pet")) return "pet:" + str(g, "pet").toUpperCase(Locale.ROOT) + ":" + str(g, "tier").toUpperCase(Locale.ROOT);
		return "manual:" + str(g, "label").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
	}

	private static String number(double v) {
		return v == Math.rint(v) ? Long.toString((long) v) : Double.toString(v);
	}

	private static Goal goal(String key, JsonObject g) {
		String label = str(g, "label"), why = str(g, "why"), where = str(g, "where"), slot = str(g, "slot");
		if (g.has("stat")) {
			String stat = str(g, "stat");
			if (!STAT_KEY.matcher(stat).matches()) throw new FormatException(key + ": unknown stat " + stat);
			double min = g.has("min") ? g.get("min").getAsDouble() : 1;
			return new Goal(key, GoalType.STAT, label.isEmpty() ? statLabel(stat, min) : label, why, where, slot, stat, min, List.of(), 0, 0);
		}
		if (g.has("items")) {
			List<String> items = new ArrayList<>();
			for (JsonElement e : arr(g, "items")) items.add(e.getAsString().toUpperCase(Locale.ROOT));
			if (items.isEmpty()) throw new FormatException(key + ": empty items");
			int count = g.has("count") ? g.get("count").getAsInt() : 1;
			if (count < 1 || count > items.size()) throw new FormatException(key + ": count " + count + " out of range");
			return new Goal(key, GoalType.ITEMS, label, why, where, slot, "", 0, List.copyOf(items), count, 0);
		}
		if (g.has("pet")) {
			String pet = str(g, "pet").toUpperCase(Locale.ROOT);
			String tierName = g.has("tier") ? str(g, "tier").toUpperCase(Locale.ROOT) : "COMMON";
			int tier = PET_TIERS.indexOf(tierName);
			if (tier < 0) throw new FormatException(key + ": unknown pet tier " + tierName);
			double level = g.has("level") ? g.get("level").getAsDouble() : 1;
			String shown = label.isEmpty() ? pretty(tierName) + " " + pretty(pet) + " pet" + (level > 1 ? " (level " + (int) level + ")" : "") : label;
			return new Goal(key, GoalType.PET, shown, why, where, slot, "", level, List.of(pet), 1, tier);
		}
		if (g.has("manual") && g.get("manual").getAsBoolean()) {
			if (label.isEmpty()) throw new FormatException(key + ": manual goal without label");
			return new Goal(key, GoalType.MANUAL, label, why, where, slot, "", 0, List.of(), 0, 0);
		}
		throw new FormatException(key + ": goal needs stat, items, pet or manual");
	}

	/** Default label for a stat goal, e.g. {@code Catacombs 20}, {@code Zombie Slayer 5}. */
	public static String statLabel(String stat, double min) {
		int n = (int) Math.round(min);
		String[] p = stat.split("\\.", 2);
		return switch (p[0]) {
			case "skill" -> pretty(p[1]) + " " + n;
			case "class" -> pretty(p[1]) + " " + n;
			case "slayer" -> slayerName(p[1]) + " " + n;
			case "floor" -> (p[1].equals("0") ? "Entrance" : "Floor " + roman(Integer.parseInt(p[1]))) + " clears: " + n;
			case "master" -> "Master Floor " + roman(Integer.parseInt(p[1])) + " clears: " + n;
			case "kuudra" -> pretty(p[1].equals("none") ? "basic" : p[1]) + " Kuudra clears: " + n;
			case "catacombs" -> "Catacombs " + n;
			case "hotm" -> "Heart of the Mountain " + n;
			case "magical_power" -> n + " Magical Power";
			case "sb_level" -> "SkyBlock level " + n;
			case "reputation" -> String.format(Locale.ROOT, "%,d faction reputation", n);
			case "garden" -> "Garden level " + n;
			default -> stat + " " + n;
		};
	}

	/** Short name of what a stat measures, e.g. {@code Catacombs}, {@code Zombie Slayer}. */
	public static String statName(String stat) {
		String[] p = stat.split("\\.", 2);
		return switch (p[0]) {
			case "skill", "class" -> pretty(p[1]);
			case "slayer" -> slayerName(p[1]);
			case "floor", "master", "kuudra" -> "Clears";
			case "hotm" -> "HOTM";
			case "magical_power" -> "Magical Power";
			case "sb_level" -> "SkyBlock level";
			case "reputation" -> "Reputation";
			case "garden" -> "Garden level";
			default -> pretty(stat);
		};
	}

	private static String slayerName(String type) {
		return switch (type) {
			case "zombie" -> "Zombie Slayer";
			case "spider" -> "Spider Slayer";
			case "wolf" -> "Wolf Slayer";
			case "enderman" -> "Enderman Slayer";
			case "blaze" -> "Blaze Slayer";
			case "vampire" -> "Vampire Slayer";
			default -> pretty(type) + " Slayer";
		};
	}

	static String roman(int n) {
		return switch (n) {
			case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; case 4 -> "IV";
			case 5 -> "V"; case 6 -> "VI"; case 7 -> "VII";
			default -> Integer.toString(n);
		};
	}

	static String pretty(String id) {
		StringBuilder sb = new StringBuilder();
		boolean up = true;
		for (char c : id.toCharArray()) {
			if (c == '_' || c == ' ') {
				sb.append(' ');
				up = true;
			} else {
				sb.append(up ? Character.toUpperCase(c) : Character.toLowerCase(c));
				up = false;
			}
		}
		return sb.toString();
	}

	private static JsonArray arr(JsonObject o, String key) {
		JsonElement e = o == null ? null : o.get(key);
		return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray();
	}

	private static String str(JsonObject o, String key) {
		JsonElement e = o == null ? null : o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
	}
}
