package dev.janisfox.economy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Museum donations from the Hypixel items resource ({@code /v2/resources/skyblock/items}): every item with a
 * {@code museum_data} object can be donated. Weapons and rarities are donated one item at a time ({@code donation_xp});
 * armor is donated as a whole set ({@code armor_set_donation_xp}, keyed by set id, every piece needed). An item's
 * {@code parent} is the lower tier it upgrades from: donating the item also covers its parent, so the parent is not
 * listed as missing. No Minecraft classes, so it is unit tested.
 */
public final class MuseumData {
	/**
	 * Something that can be donated.
	 *
	 * @param key    item id, or armor set id for sets
	 * @param type   {@code WEAPONS}, {@code ARMOR_SETS}, {@code RARITIES} or another category name
	 * @param xp     SkyBlock XP for donating it
	 * @param pieces item ids to buy: the item itself, or every piece of the set
	 * @param parent lower tier this item upgrades from, or null
	 */
	public record Donation(String key, String type, int xp, List<String> pieces, String parent) {}

	/** A missing donation with its price; {@code cost} 0 when some piece has no price. */
	public record Missing(Donation donation, double cost) {
		public double perXp() { return cost <= 0 || donation.xp() <= 0 ? Double.MAX_VALUE : cost / donation.xp(); }
	}

	public static final Comparator<Missing> BY_VALUE = Comparator.comparingDouble(Missing::perXp)
		.thenComparing(Comparator.comparingInt((Missing m) -> m.donation().xp()).reversed())
		.thenComparing(m -> m.donation().key());

	private MuseumData() {}

	/** Parses the items resource into donations, keyed by {@link Donation#key()}. */
	public static Map<String, Donation> parse(JsonObject resource) {
		Map<String, Donation> out = new LinkedHashMap<>();
		Map<String, List<String>> setPieces = new LinkedHashMap<>();
		Map<String, Integer> setXp = new HashMap<>();
		if (resource == null || !(resource.get("items") instanceof com.google.gson.JsonArray items)) return out;
		for (JsonElement el : items) {
			if (!el.isJsonObject()) continue;
			JsonObject item = el.getAsJsonObject();
			if (!(item.get("museum_data") instanceof JsonObject museum)) continue;
			String id = str(item, "id");
			if (id.isEmpty()) continue;
			String type = str(museum, "type").toUpperCase(Locale.ROOT);
			if (museum.get("armor_set_donation_xp") instanceof JsonObject sets && !sets.isEmpty()) {
				for (Map.Entry<String, JsonElement> set : sets.entrySet()) {
					setPieces.computeIfAbsent(set.getKey(), k -> new ArrayList<>()).add(id);
					if (set.getValue().isJsonPrimitive()) setXp.merge(set.getKey(), set.getValue().getAsInt(), Math::max);
				}
				continue;
			}
			int xp = museum.has("donation_xp") && museum.get("donation_xp").isJsonPrimitive() ? museum.get("donation_xp").getAsInt() : 0;
			out.put(id, new Donation(id, type.isEmpty() ? "WEAPONS" : type, xp, List.of(id), parent(museum.get("parent"))));
		}
		for (Map.Entry<String, List<String>> set : setPieces.entrySet()) {
			out.put(set.getKey(), new Donation(set.getKey(), "ARMOR_SETS", setXp.getOrDefault(set.getKey(), 0),
				List.copyOf(set.getValue()), null));
		}
		return out;
	}

	/** {@code "parent": "ID"} or {@code "parent": {"anything": "ID"}}; null otherwise. */
	private static String parent(JsonElement e) {
		if (e == null || e.isJsonNull()) return null;
		if (e.isJsonPrimitive()) return e.getAsString().isEmpty() ? null : e.getAsString();
		if (e instanceof JsonObject o) {
			for (Map.Entry<String, JsonElement> en : o.entrySet()) {
				if (en.getValue().isJsonPrimitive() && !en.getValue().getAsString().isEmpty()) return en.getValue().getAsString();
			}
		}
		return null;
	}

	/**
	 * Keys counted as donated: the donated keys, armor sets whose every piece is in {@code donatedItems}, and the
	 * parents (lower tiers) of everything donated, transitively.
	 */
	public static Set<String> covered(Map<String, Donation> all, Set<String> donatedKeys, Set<String> donatedItems) {
		Set<String> covered = new HashSet<>(donatedKeys);
		for (String item : donatedItems) if (all.containsKey(item)) covered.add(item);
		for (Donation d : all.values()) {
			if (d.type().equals("ARMOR_SETS") && donatedItems.containsAll(d.pieces())) covered.add(d.key());
		}
		List<String> queue = new ArrayList<>(covered);
		while (!queue.isEmpty()) {
			Donation d = all.get(queue.removeLast());
			if (d != null && d.parent() != null && covered.add(d.parent())) queue.add(d.parent());
		}
		return covered;
	}

	/** Donations not covered, priced by {@code price} (0 or less = unknown), cheapest XP first. */
	public static List<Missing> missing(Map<String, Donation> all, Set<String> covered, ToDoubleFunction<String> price) {
		List<Missing> out = new ArrayList<>();
		for (Donation d : all.values()) {
			if (covered.contains(d.key()) || d.xp() <= 0) continue;
			double cost = 0;
			for (String piece : d.pieces()) {
				double p = price.applyAsDouble(piece);
				if (p <= 0) {
					cost = 0;
					break;
				}
				cost += p;
			}
			out.add(new Missing(d, cost));
		}
		out.sort(BY_VALUE);
		return out;
	}

	private static String str(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
	}
}
