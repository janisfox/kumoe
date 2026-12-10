package dev.janisfox.misc;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * What George (Pet Care, Hub) pays for a pet, from {@code data/pets/george.json} (Kumoe data repo). No Minecraft classes,
 * so it can be tested.
 */
public final class GeorgePrices {
	/** Pet item name: {@code "[Lvl 100] Black Cat"}, with a {@code " ✦"} when the pet has a skin. */
	private static final Pattern PET_NAME = Pattern.compile("^\\[Lvl \\d+\\] (.+?)(?: ✦)?$");

	/** Lower-case pet name → rarity name → coins. */
	private final Map<String, Map<String, Long>> prices;

	private GeorgePrices(Map<String, Map<String, Long>> prices) {
		this.prices = prices;
	}

	public static GeorgePrices parse(JsonElement json) {
		Map<String, Map<String, Long>> out = new HashMap<>();
		for (JsonElement g : json.getAsJsonObject().getAsJsonArray("groups")) {
			JsonObject group = g.getAsJsonObject();
			Map<String, Long> byRarity = new HashMap<>();
			for (Map.Entry<String, JsonElement> e : group.getAsJsonObject("prices").entrySet()) byRarity.put(e.getKey(), e.getValue().getAsLong());
			for (JsonElement pet : group.getAsJsonArray("pets")) out.put(pet.getAsString().toLowerCase(Locale.ROOT), byRarity);
		}
		return new GeorgePrices(out);
	}

	/** Pet name in a pet item name, or null if it isn't one. */
	public static String petName(String itemName) {
		Matcher m = PET_NAME.matcher(itemName.strip());
		return m.matches() ? m.group(1) : null;
	}

	/** Coins George pays for {@code pet} at {@code rarity} (e.g. "LEGENDARY"), or -1 if unknown. */
	public long price(String pet, String rarity) {
		Map<String, Long> byRarity = prices.get(pet.toLowerCase(Locale.ROOT));
		if (byRarity == null) return -1;
		return byRarity.getOrDefault(rarity, -1L);
	}

	public int size() {
		return prices.size();
	}
}
