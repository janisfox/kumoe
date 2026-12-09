package dev.janisfox.profile;

import static dev.janisfox.profile.ProfileApi.num;
import static dev.janisfox.profile.ProfileApi.obj;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;

/**
 * Plain-data pages of the profile viewer (collections, mining, bestiary, dungeons, Kuudra, Rift, magical power, garden,
 * museum). Each page is a list of {@link Group}s of label/value {@link Row}s, so the screen can render them all the
 * same way. Field names come from memory of the Hypixel API; a missing field simply produces no row.
 */
public final class ProfilePages {
	private ProfilePages() {}

	/** One line; {@code fraction} below zero means no bar. */
	public record Row(String label, String value, float fraction) {}

	public record Group(String title, List<Row> rows) {}

	// Example key: "graveyard_zombie_30" or "zombie_1"; the trailing number is the mob tier/level and is dropped.
	private static final Pattern TRAILING_NUMBER = Patterns.compile("profile.ProfilePages.TRAILING_NUMBER", "_\\d+$");
	private static final String[] DUNGEON_FLOORS = {"Entrance", "F1", "F2", "F3", "F4", "F5", "F6", "F7"};
	private static final String[] KUUDRA_TIERS = {"none", "hot", "burning", "fiery", "infernal"};
	private static final String[] KUUDRA_NAMES = {"Basic", "Hot", "Burning", "Fiery", "Infernal"};
	private static final int ENIGMA_TOTAL = 42;

	private static Group group(String title) {
		return new Group(title, new ArrayList<>());
	}

	private static void row(Group g, String label, String value) {
		g.rows.add(new Row(label, value, -1));
	}

	private static void row(Group g, String label, double n) {
		g.rows.add(new Row(label, String.format(Locale.ROOT, "%,.0f", n), -1));
	}

	private static List<Group> nonEmpty(List<Group> in) {
		in.removeIf(g -> g.rows.isEmpty());
		return in;
	}

	public static List<Group> collections(JsonObject m) {
		List<Group> out = new ArrayList<>();
		JsonObject c = obj(m, "collection");
		if (c == null) return out;
		List<Map.Entry<String, JsonElement>> list = numeric(c);
		Group g = group("Collections (" + list.size() + ")");
		list.sort((a, b) -> Double.compare(b.getValue().getAsDouble(), a.getValue().getAsDouble()));
		for (var e : list) row(g, ProfileView.pretty(e.getKey()), e.getValue().getAsDouble());
		out.add(g);
		return out;
	}

	/** Heart of the Forest: whispers per area and per perk slot, from {@code foraging_core}. */
	public static List<Group> foraging(JsonObject m) {
		List<Group> out = new ArrayList<>();
		JsonObject whispers = obj(obj(m, "foraging_core"), "whispers");
		if (whispers == null) return out;
		for (String area : new String[] {"forest", "desert"}) {
			JsonObject a = obj(whispers, area);
			if (a == null) continue;
			Group g = group("Whispers: " + ProfileView.pretty(area));
			row(g, "Total", num(a, "total"));
			for (int i = 1; i <= 5; i++) {
				JsonObject slot = obj(a, String.valueOf(i));
				if (slot != null) row(g, "Slot " + i + " spent", num(slot, "spent") + num(slot, "spent_non_refundable"));
			}
			out.add(g);
		}
		return out;
	}

	public static List<Group> mining(JsonObject m) {
		List<Group> out = new ArrayList<>();
		JsonObject core = obj(m, "mining_core");
		if (core == null) return out;
		// HOTM moved into the shared skill tree: XP in skill_tree.experience.mining, tokens spent in
		// skill_tree.tokens_spent.mountain, and mining_core.tokens then holds the unspent tokens. Older profiles keep
		// XP and tokens_spent in mining_core, with tokens as the total earned.
		JsonObject tree = obj(m, "skill_tree");
		JsonObject treeXp = obj(tree, "experience"), treeSpent = obj(tree, "tokens_spent");
		boolean newFormat = treeXp != null && treeXp.has("mining");
		double xp = newFormat ? num(treeXp, "mining") : num(core, "experience");
		Levels.Level lv = Levels.compute(xp, Levels.HOTM, Levels.HOTM.length);
		Group hotm = group("Heart of the Mountain");
		hotm.rows.add(new Row("HOTM level " + (lv.level() + 1), TextUtil.formatCoinsShort(xp) + " XP", (float) lv.progress()));
		double spent = treeSpent != null && treeSpent.has("mountain") ? num(treeSpent, "mountain") : num(core, "tokens_spent");
		double available = newFormat ? num(core, "tokens") : Math.max(0, num(core, "tokens") - spent);
		row(hotm, "Tokens of the Mountain", String.format(Locale.ROOT, "%,.0f available / %,.0f spent", available, spent));
		out.add(hotm);
		Group powder = group("Powder");
		row(powder, "Mithril", num(core, "powder_mithril") + num(core, "powder_spent_mithril"));
		row(powder, "Gemstone", num(core, "powder_gemstone") + num(core, "powder_spent_gemstone"));
		row(powder, "Glacite", num(core, "powder_glacite") + num(core, "powder_spent_glacite"));
		out.add(powder);
		JsonObject nodes = obj(core, "nodes");
		if (nodes != null) {
			Group g = group("Perks");
			List<Map.Entry<String, JsonElement>> list = new ArrayList<>();
			for (var e : nodes.entrySet()) {
				// toggle_* entries are booleans, not levels
				if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) list.add(e);
			}
			list.sort((a, b) -> Double.compare(b.getValue().getAsDouble(), a.getValue().getAsDouble()));
			for (var e : list) row(g, ProfileView.pretty(e.getKey()), "Lv " + e.getValue().getAsInt());
			out.add(g);
		}
		return nonEmpty(out);
	}

	/** Entries of {@code o} whose value is a number; the API mixes in strings and objects (e.g. last_killed_mob). */
	private static List<Map.Entry<String, JsonElement>> numeric(JsonObject o) {
		List<Map.Entry<String, JsonElement>> out = new ArrayList<>();
		for (var e : o.entrySet()) {
			if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) out.add(e);
		}
		return out;
	}

	public static List<Group> bestiary(JsonObject m) {
		List<Group> out = new ArrayList<>();
		JsonObject kills = obj(obj(m, "bestiary"), "kills");
		if (kills == null) return out;
		Map<String, Double> byMob = new TreeMap<>();
		double total = 0;
		for (var e : kills.entrySet()) {
			// skip non-counts such as last_killed_mob: "graveyard_zombie_1"
			if (!e.getValue().isJsonPrimitive() || !e.getValue().getAsJsonPrimitive().isNumber() || e.getKey().equals("total")) continue;
			double n = e.getValue().getAsDouble();
			byMob.merge(TRAILING_NUMBER.matcher(e.getKey()).replaceFirst(""), n, Double::sum);
			total += n;
		}
		Group g = group("Bestiary");
		row(g, "Total kills", total);
		row(g, "Mobs tracked", byMob.size());
		out.add(g);
		List<Map.Entry<String, Double>> list = new ArrayList<>(byMob.entrySet());
		list.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
		Group top = group("Most killed");
		for (int i = 0; i < Math.min(30, list.size()); i++) row(top, ProfileView.pretty(list.get(i).getKey()), list.get(i).getValue());
		out.add(top);
		return out;
	}

	public static List<Group> dungeons(JsonObject m) {
		List<Group> out = new ArrayList<>();
		JsonObject d = obj(m, "dungeons");
		if (d == null) return out;
		Group general = group("General");
		row(general, "Secrets found", num(d, "secrets"));
		out.add(general);
		JsonObject types = obj(d, "dungeon_types");
		for (String type : new String[] {"catacombs", "master_catacombs"}) {
			JsonObject t = obj(types, type);
			if (t == null) continue;
			boolean master = type.startsWith("master");
			Group g = group(master ? "Master Mode" : "Catacombs");
			JsonObject done = obj(t, "tier_completions"), pb = obj(t, "fastest_time_s_plus"), best = obj(t, "best_score");
			for (int f = master ? 1 : 0; f < DUNGEON_FLOORS.length; f++) {
				String key = Integer.toString(f);
				double runs = num(done, key);
				if (runs <= 0) continue;
				String label = (master ? "M" + f : DUNGEON_FLOORS[f]);
				StringBuilder sb = new StringBuilder(String.format(Locale.ROOT, "%,.0f runs", runs));
				if (pb != null && pb.has(key)) sb.append("  S+ ").append(time(num(pb, key)));
				if (best != null && best.has(key)) sb.append("  best ").append((int) num(best, key));
				row(g, label, sb.toString());
			}
			out.add(g);
		}
		return nonEmpty(out);
	}

	private static String time(double ms) {
		long s = Math.round(ms / 1000);
		return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
	}

	public static List<Group> kuudra(JsonObject m) {
		List<Group> out = new ArrayList<>();
		JsonObject k = obj(obj(m, "nether_island_player_data"), "kuudra_completed_tiers");
		if (k == null) return out;
		Group g = group("Kuudra completions");
		double total = 0;
		for (int i = 0; i < KUUDRA_TIERS.length; i++) {
			double n = num(k, KUUDRA_TIERS[i]);
			total += n;
			if (n > 0) row(g, KUUDRA_NAMES[i], n);
		}
		row(g, "Total", total);
		out.add(g);
		JsonObject nether = obj(m, "nether_island_player_data");
		Group rep = group("Faction");
		String faction = ProfileApi.str(nether, "selected_faction");
		if (!faction.isEmpty()) row(rep, "Faction", ProfileView.pretty(faction));
		row(rep, "Barbarians reputation", num(nether, "barbarians_reputation"));
		row(rep, "Mages reputation", num(nether, "mages_reputation"));
		out.add(rep);
		return nonEmpty(out);
	}

	public static List<Group> rift(JsonObject m) {
		List<Group> out = new ArrayList<>();
		JsonObject r = obj(m, "rift");
		if (r == null) return out;
		Group g = group("The Rift");
		JsonObject enigma = obj(r, "enigma");
		int souls = enigma != null && enigma.get("found_souls") instanceof JsonArray a ? a.size() : 0;
		g.rows.add(new Row("Enigma souls", souls + " / " + ENIGMA_TOTAL, souls / (float) ENIGMA_TOTAL));
		JsonObject cats = obj(r, "dead_cats");
		int found = cats != null && cats.get("found_cats") instanceof JsonArray a ? a.size() : 0;
		row(g, "Montezuma / dead cats found", found);
		row(g, "Motes", num(obj(m, "currencies"), "motes_purse"));
		out.add(g);
		return out;
	}

	public static List<Group> magicalPower(JsonObject m) {
		List<Group> out = new ArrayList<>();
		JsonObject bag = obj(m, "accessory_bag_storage");
		if (bag == null) return out;
		Group g = group("Accessory bag");
		row(g, "Magical power", num(bag, "highest_magical_power"));
		String power = ProfileApi.str(bag, "selected_power");
		if (!power.isEmpty()) row(g, "Power stone", ProfileView.pretty(power));
		row(g, "Bag upgrades", num(bag, "bag_upgrades_purchased"));
		out.add(g);
		return out;
	}

	/** Garden level from the per-level XP steps of the repo's garden constants (level 0 when unknown). */
	public static int gardenLevel(double xp) {
		com.google.gson.JsonElement steps = dev.janisfox.repo.RepoConstants.garden().get("garden_exp");
		if (!(steps instanceof JsonArray arr)) return 0;
		double sum = 0;
		int level = 0;
		for (int i = 0; i < arr.size(); i++) {
			sum += arr.get(i).getAsDouble();
			if (sum > xp) break;
			level = i;
		}
		return level;
	}

	/** Result of {@code skyblock/garden?profile=}. */
	public static List<Group> garden(JsonObject root) {
		List<Group> out = new ArrayList<>();
		JsonObject g = obj(root, "garden");
		if (g == null) return out;
		Group a = group("Garden");
		double xp = num(g, "garden_experience");
		row(a, "Garden level", gardenLevel(xp));
		row(a, "Garden XP", xp);
		JsonArray plots = g.get("unlocked_plots_ids") instanceof JsonArray p ? p : null;
		if (plots != null) row(a, "Plots unlocked", plots.size());
		JsonObject commission = obj(g, "commission_data");
		row(a, "Visitors served", num(commission, "total_completed"));
		row(a, "Unique visitors", num(commission, "unique_npcs_served"));
		out.add(a);
		JsonObject res = obj(g, "resources_collected");
		if (res != null) {
			Group c = group("Crops collected");
			Map<String, Double> sorted = new LinkedHashMap<>();
			numeric(res).stream().sorted((x, y) -> Double.compare(y.getValue().getAsDouble(), x.getValue().getAsDouble()))
				.forEach(e -> sorted.put(e.getKey(), e.getValue().getAsDouble()));
			sorted.forEach((k, v) -> row(c, ProfileView.pretty(k), v));
			out.add(c);
		}
		JsonObject up = obj(g, "crop_upgrade_levels");
		if (up != null) {
			Group u = group("Crop upgrades");
			for (var e : numeric(up)) row(u, ProfileView.pretty(e.getKey()), "Lv " + e.getValue().getAsInt());
			out.add(u);
		}
		return nonEmpty(out);
	}

	/** Result of {@code skyblock/museum?profile=}; {@code uuid} is the undashed player UUID. */
	public static List<Group> museum(JsonObject root, String uuid) {
		List<Group> out = new ArrayList<>();
		JsonObject member = obj(obj(root, "members"), uuid);
		if (member == null) return out;
		Group g = group("Museum");
		row(g, "Museum value", TextUtil.formatCoinsShort(num(member, "value")));
		row(g, "Appraisal", member.has("appraisal") && member.get("appraisal").getAsBoolean() ? "Yes" : "No");
		JsonObject items = obj(member, "items");
		row(g, "Items donated", items == null ? 0 : items.size());
		JsonArray special = member.get("special") instanceof JsonArray s ? s : null;
		row(g, "Special items", special == null ? 0 : special.size());
		out.add(g);
		return out;
	}
}
