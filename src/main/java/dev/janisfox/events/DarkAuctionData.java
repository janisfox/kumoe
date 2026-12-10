package dev.janisfox.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Dark Auction items and minimum bids from {@code data/events/dark_auction.json} (Kumoe data repo). No Minecraft
 * classes, so it can be tested.
 */
public final class DarkAuctionData {
	/** An item and how to recognise it: by item name, by pet name and rarity, or by the enchantment on a book. */
	public record Entry(String name, long minBid, String matchName, String pet, String rarity, String enchant, int level, boolean darkerOnly) {
		boolean matches(String itemName, String petName, String itemRarity, Map<String, Integer> enchants) {
			if (matchName != null) return matchName.equalsIgnoreCase(itemName);
			if (pet != null) return pet.equalsIgnoreCase(petName) && rarity.equals(itemRarity);
			return enchant != null && enchants.size() == 1 && Integer.valueOf(level).equals(enchants.get(enchant));
		}
	}

	private DarkAuctionData() {}

	public static List<Entry> parse(JsonElement json) {
		List<Entry> out = new ArrayList<>();
		for (JsonElement e : json.getAsJsonObject().getAsJsonArray("items")) {
			JsonObject o = e.getAsJsonObject();
			JsonObject m = o.getAsJsonObject("match");
			out.add(new Entry(o.get("name").getAsString(), o.get("minBid").getAsLong(),
				m.has("name") ? m.get("name").getAsString() : null,
				m.has("pet") ? m.get("pet").getAsString() : null,
				m.has("rarity") ? m.get("rarity").getAsString() : null,
				m.has("enchant") ? m.get("enchant").getAsString() : null,
				m.has("level") ? m.get("level").getAsInt() : 0,
				o.has("darkerOnly") && o.get("darkerOnly").getAsBoolean()));
		}
		return out;
	}

	/** The entry for an item, or null. {@code petName} may be null for non-pets. */
	public static Entry find(List<Entry> entries, String itemName, String petName, String rarity, Map<String, Integer> enchants) {
		for (Entry e : entries) if (e.matches(itemName, petName, rarity, enchants)) return e;
		return null;
	}
}
