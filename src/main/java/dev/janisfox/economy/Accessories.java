package dev.janisfox.economy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.item.Rarity;
import dev.janisfox.price.Recipes;
import dev.janisfox.repo.RepoConstants;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.storage.StorageCache;

/**
 * Missing accessories, ranked by coins per magical power gained. Owned accessories come from the remembered accessory
 * bag pages ({@link StorageCache}); every accessory in the item repo (type line ending in {@code ACCESSORY}) is a
 * candidate. Upgrade lines from the repo's {@code parents.json} are respected: if you own a tier, lower tiers are not
 * listed and higher tiers count only the extra magical power.
 *
 * <p>Magical power per rarity: common 3, uncommon 5, rare 8, epic 12, legendary 16, mythic 22, special 3, very special
 * 5. Recombobulated accessories are counted at their base rarity. Prices are what buying one costs now (Bazaar, lowest
 * BIN, NPC shop), else the craft cost.
 */
public final class Accessories {
	/**
	 * One recommendation.
	 *
	 * @param id       item id
	 * @param name     display name with formatting codes
	 * @param rarity   base rarity
	 * @param mpGain   magical power gained by buying it (minus what the owned lower tier gives)
	 * @param cost     coins to get it, 0 if unknown
	 * @param upgrade  id of the owned lower tier it replaces, or null
	 */
	public record Missing(String id, String name, Rarity rarity, int mpGain, double cost, String upgrade) {
		public double perMp() { return cost <= 0 || mpGain <= 0 ? Double.MAX_VALUE : cost / mpGain; }
	}

	/** Summary of the computation. */
	public record Result(List<Missing> missing, int owned, int ownedMp, int candidates, long bagUpdated) {}

	public static final Comparator<Missing> BY_VALUE = Comparator.comparingDouble(Missing::perMp)
		.thenComparing(Comparator.comparingInt(Missing::mpGain).reversed());

	private Accessories() {}

	public static int magicalPower(Rarity r) {
		return switch (r) {
			case COMMON, SPECIAL -> 3;
			case UNCOMMON, VERY_SPECIAL -> 5;
			case RARE -> 8;
			case EPIC -> 12;
			case LEGENDARY -> 16;
			case MYTHIC -> 22;
			default -> 0;
		};
	}

	/** Whether a repo item is an accessory (type line {@code "LEGENDARY ACCESSORY"}, also hatcessories). */
	public static boolean isAccessory(RepoItems.Item item) {
		String type = item.typeLine().toUpperCase(java.util.Locale.ROOT);
		return type.endsWith("ACCESSORY") || type.endsWith("HATCESSORY");
	}

	/** Item ids in the remembered accessory bag pages. */
	public static Set<String> owned() {
		Set<String> ids = new HashSet<>();
		for (Map.Entry<String, StorageCache.Snapshot> e : StorageCache.menus().entrySet()) {
			if (!e.getKey().startsWith("accessory")) continue;
			for (StorageCache.Entry item : e.getValue().items) if (!item.id.isEmpty()) ids.add(item.id);
		}
		return ids;
	}

	private static long bagUpdated() {
		long t = 0;
		for (Map.Entry<String, StorageCache.Snapshot> e : StorageCache.menus().entrySet()) {
			if (e.getKey().startsWith("accessory")) t = Math.max(t, e.getValue().time);
		}
		return t;
	}

	public static Result compute() {
		Set<String> owned = owned();
		Map<String, List<String>> families = families();
		Set<String> ignored = ignored();

		Map<String, RepoItems.Item> accessories = new HashMap<>();
		for (RepoItems.Item item : RepoItems.all()) {
			if (isAccessory(item) && !ignored.contains(item.id())) accessories.put(item.id(), item);
		}

		// Family member -> (family, rank). Members not in a family are their own one-element family.
		Map<String, List<String>> familyOf = new HashMap<>();
		for (List<String> f : families.values()) for (String id : f) familyOf.put(id, f);

		int ownedMp = 0;
		Set<String> counted = new HashSet<>();
		for (String id : owned) {
			RepoItems.Item item = accessories.get(id);
			if (item == null) continue;
			List<String> f = familyOf.getOrDefault(id, List.of(id));
			String top = highestOwned(f, owned);
			if (counted.add(top)) {
				RepoItems.Item topItem = accessories.get(top);
				if (topItem != null) ownedMp += magicalPower(topItem.rarity());
			}
		}

		List<Missing> out = new ArrayList<>();
		for (RepoItems.Item item : accessories.values()) {
			String id = item.id();
			if (owned.contains(id)) continue;
			List<String> f = familyOf.getOrDefault(id, List.of(id));
			String have = highestOwned(f, owned);
			int rank = f.indexOf(id);
			int haveMp = 0;
			String upgrade = null;
			if (have != null) {
				if (f.indexOf(have) >= rank) continue; // an equal or better tier is already owned
				RepoItems.Item h = accessories.get(have);
				haveMp = h == null ? 0 : magicalPower(h.rarity());
				upgrade = have;
			}
			int gain = magicalPower(item.rarity()) - haveMp;
			if (gain <= 0) continue;
			out.add(new Missing(id, item.rawName(), item.rarity(), gain, price(id), upgrade));
		}
		out.sort(BY_VALUE);
		int ownedAccessories = 0;
		for (String id : owned) if (accessories.containsKey(id)) ownedAccessories++;
		return new Result(List.copyOf(out), ownedAccessories, ownedMp, accessories.size(), bagUpdated());
	}

	private static String highestOwned(List<String> family, Set<String> owned) {
		String best = null;
		for (String id : family) if (owned.contains(id)) best = id;
		return best;
	}

	private static double price(String id) {
		Double buy = Recipes.buyPrice(id);
		if (buy != null && buy > 0) return buy;
		Double craft = Recipes.craftCost(id);
		return craft == null ? 0 : craft;
	}

	/**
	 * Upgrade lines from {@code parents.json}: {@code {"WOLF_TALISMAN": ["WOLF_RING"], "CAMPFIRE_TALISMAN_1":
	 * ["CAMPFIRE_TALISMAN_2", ...]}} where the key is the lowest tier and the list the following tiers in order.
	 */
	private static Map<String, List<String>> families() {
		Map<String, List<String>> out = new HashMap<>();
		JsonElement root = RepoConstants.json("parents");
		if (!root.isJsonObject()) return out;
		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject().entrySet()) {
			if (!e.getValue().isJsonArray()) continue;
			List<String> f = new ArrayList<>();
			f.add(e.getKey());
			for (JsonElement c : e.getValue().getAsJsonArray()) {
				if (c.isJsonPrimitive()) f.add(c.getAsString());
			}
			if (f.size() > 1) out.put(e.getKey(), List.copyOf(f));
		}
		return out;
	}

	/** Accessories that do not count for magical power or cannot be obtained ({@code misc.json} → {@code ignored_talisman}). */
	private static Set<String> ignored() {
		Set<String> out = new HashSet<>();
		JsonElement misc = RepoConstants.json("misc");
		if (!misc.isJsonObject()) return out;
		JsonObject o = misc.getAsJsonObject();
		if (o.has("ignored_talisman") && o.get("ignored_talisman").isJsonArray()) {
			for (JsonElement e : o.getAsJsonArray("ignored_talisman")) if (e.isJsonPrimitive()) out.add(e.getAsString());
		}
		return out;
	}
}
