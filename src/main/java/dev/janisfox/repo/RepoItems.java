package dev.janisfox.repo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.item.Rarity;
import dev.janisfox.util.TextUtil;

/**
 * Every SkyBlock item of the NEU repo: id to display name, lore, legacy (1.8) item and wiki link. Ids are in NEU
 * format (see {@code PriceKeys#auction()}), pets are {@code NAME;rarity} (e.g. {@code ENDER_DRAGON;4}), enchanted
 * books {@code SHARPNESS;6}. Empty until {@link Repo#ready()}.
 */
public final class RepoItems {
	/**
	 * @param id        NEU id, e.g. {@code HYPERION}
	 * @param rawName   display name with formatting codes, e.g. {@code §6Hyperion}
	 * @param name      display name without formatting
	 * @param lore      lore lines with formatting codes
	 * @param legacyId  legacy item id as in the repo, e.g. {@code minecraft:iron_sword}
	 * @param damage    legacy damage value
	 * @param wikiUrl   wiki page, or null
	 * @param rarity    parsed from the last lore line
	 * @param texture   base64 skin texture of skull items (pets, talismans), or null
	 * @param itemModel Hypixel item model id ({@code hypixel_skyblock:item/...}) from the {@code ItemModel} tag, or null
	 * @param color     leather dye color, or -1
	 * @param glint     true if the item is enchanted (glint)
	 */
	public record Item(String id, String rawName, String name, List<String> lore, String legacyId, int damage,
		String wikiUrl, Rarity rarity, String texture, String itemModel, int color, boolean glint) {
		/** Last lore line without formatting, e.g. {@code LEGENDARY DUNGEON SWORD}; empty if none. */
		public String typeLine() {
			return lore.isEmpty() ? "" : TextUtil.strip(lore.getLast());
		}
	}

	private static volatile Map<String, Item> items = Map.of();
	private static volatile Map<String, Item> byName = Map.of();

	private RepoItems() {}

	public static int count() { return items.size(); }

	public static Item get(String id) {
		return id == null ? null : items.get(id);
	}

	public static Collection<Item> all() {
		return items.values();
	}

	/** Display name without formatting, or {@code id} itself when the item is unknown. */
	public static String displayName(String id) {
		Item item = get(id);
		return item == null ? id : item.name();
	}

	/** Item by display name (formatting and case ignored), or null. Ambiguous names return an arbitrary match. */
	public static Item byName(String name) {
		return name == null ? null : byName.get(TextUtil.strip(name).strip().toLowerCase(Locale.ROOT));
	}

	/** Items whose name or id contains every word of {@code query}, names that start with it first. */
	public static List<Item> search(String query, int limit) {
		String q = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
		if (q.isEmpty()) return List.of();
		String[] words = q.split("\\s+");
		List<Item> starts = new ArrayList<>(), rest = new ArrayList<>();
		for (Item item : items.values()) {
			String hay = item.name().toLowerCase(Locale.ROOT) + ' ' + item.id().toLowerCase(Locale.ROOT).replace('_', ' ');
			boolean all = true;
			for (String w : words) {
				if (!hay.contains(w)) {
					all = false;
					break;
				}
			}
			if (!all) continue;
			(item.name().toLowerCase(Locale.ROOT).startsWith(q) ? starts : rest).add(item);
		}
		starts.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
		rest.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
		starts.addAll(rest);
		return starts.size() > limit ? List.copyOf(starts.subList(0, limit)) : List.copyOf(starts);
	}

	// ---------------------------------------------------------------- loading (called by Repo)

	static final class Builder {
		final Map<String, Item> items = new HashMap<>();
		final Map<String, Item> byName = new HashMap<>();

		void read(JsonObject o) {
			String id = string(o, "internalname");
			if (id == null) return;
			String raw = string(o, "displayname");
			if (raw == null) raw = id;
			List<String> lore = new ArrayList<>();
			if (o.has("lore") && o.get("lore").isJsonArray()) {
				for (JsonElement l : o.getAsJsonArray("lore")) lore.add(l.getAsString());
			}
			Rarity rarity = lore.isEmpty() ? Rarity.UNKNOWN : Rarity.fromLoreLine(TextUtil.strip(lore.getLast()));
			String legacy = string(o, "itemid");
			int damage = o.has("damage") && o.get("damage").isJsonPrimitive() ? o.get("damage").getAsInt() : 0;
			Item item = new Item(id, raw, TextUtil.strip(raw).strip(), List.copyOf(lore), legacy == null ? "" : legacy,
				damage, wiki(o), rarity, texture(o), nbtString(o, ITEM_MODEL), nbtColor(o), nbtGlint(o));
			items.put(id, item);
			byName.putIfAbsent(item.name().toLowerCase(Locale.ROOT), item);
		}

		private static final java.util.regex.Pattern TEXTURE = java.util.regex.Pattern.compile("Value:\\\\?\"([A-Za-z0-9+/=]{20,})\\\\?\"");

		private static final java.util.regex.Pattern ITEM_MODEL = java.util.regex.Pattern.compile("ItemModel:\\\\?\"([a-z0-9_.:/-]+)\\\\?\"");
		private static final java.util.regex.Pattern COLOR = java.util.regex.Pattern.compile("\\bcolor:(\\d+)");

		private static String nbtString(JsonObject o, java.util.regex.Pattern p) {
			String nbt = string(o, "nbttag");
			if (nbt == null) return null;
			java.util.regex.Matcher m = p.matcher(nbt);
			return m.find() ? m.group(1) : null;
		}

		private static int nbtColor(JsonObject o) {
			String c = nbtString(o, COLOR);
			try {
				return c == null ? -1 : Integer.parseInt(c);
			} catch (NumberFormatException e) {
				return -1;
			}
		}

		private static boolean nbtGlint(JsonObject o) {
			String nbt = string(o, "nbttag");
			return nbt != null && (nbt.contains("ench:[") || nbt.contains("ench:{"));
		}

		/** Skin texture from the SNBT {@code nbttag} of skull items. */
		private static String texture(JsonObject o) {
			String nbt = string(o, "nbttag");
			if (nbt == null || !nbt.contains("textures")) return null;
			java.util.regex.Matcher m = TEXTURE.matcher(nbt);
			return m.find() ? m.group(1) : null;
		}

		/** Prefers the official wiki link of the {@code info} array. */
		private static String wiki(JsonObject o) {
			if (!o.has("info") || !o.get("info").isJsonArray()) return null;
			JsonArray info = o.getAsJsonArray("info");
			String first = null;
			for (JsonElement e : info) {
				String s = e.getAsString();
				if (!s.startsWith("http")) continue;
				if (s.contains("wiki.hypixel.net")) return s;
				if (first == null) first = s;
			}
			return first;
		}

		private static String string(JsonObject o, String key) {
			return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : null;
		}
	}

	static void install(Builder b) {
		items = Map.copyOf(b.items);
		byName = Map.copyOf(b.byName);
	}
}
