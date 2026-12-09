package dev.janisfox.price;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.janisfox.economy.ValueSettings;
import dev.janisfox.item.Rarity;
import dev.janisfox.item.SkyBlockItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;

/**
 * Estimated coin value of a SkyBlock item: the base item at market price plus everything applied to it.
 *
 * <pre>{@code
 * ItemValue.Estimate e = ItemValue.estimate(stack);
 * if (e != null) {
 *     double total = e.total();                       // whole stack, every component
 *     for (ItemValue.Part p : e.parts()) { ... }      // BASE first, then the applied upgrades
 * }
 * }</pre>
 *
 * <p><b>Pricing.</b> Base item: Bazaar instant sell, else lowest BIN, else craft cost, else NPC sell price.
 * Components that are bought (books, stones, essence, ...) use the Bazaar instant buy price, falling back to the
 * lowest BIN. All applied components are multiplied by the "Applied upgrades worth" setting (default 85%), since
 * upgrades never resell at full price; the base price is not scaled.
 *
 * <p><b>Scope.</b> Values are for the whole stack (count already multiplied in). The result ignores the per-component
 * toggles of the settings screen, so other workstreams get a stable number; use {@link Estimate#total(Predicate)}
 * with {@code ValueSettings.ENABLED} to honour the toggles like the tooltip does. Estimates are approximate by
 * nature (see the notes on stars and pets below), they are meant for comparing and ranking, not for exact trades.
 *
 * <p><b>Performance.</b> Results are cached per {@link ItemStack} instance (identity) for a few seconds and are
 * invalidated whenever {@link Prices#stamp()} changes, so calling this for every slot of a chest every frame is
 * fine. Not for use off the client thread while prices are refreshing is fine too: the cache is synchronized.
 *
 * <p><b>Known approximations.</b> Stars: essence cost per star is a rough table by rarity (the real per-item costs
 * are not downloaded); master stars use the Bazaar master star items. Pets: only the lowest BIN of the type and
 * rarity, plus held item and skin; the pet level is not valued. Enchants: levels without a Bazaar listing are
 * derived from the nearest lower level (each level doubles); stacking enchants (Champion, Expertise, ...) and free
 * ones (Telekinesis, ...) are ignored.
 */
public final class ItemValue {
	private ItemValue() {}

	/** What a {@link Part} is, used for the per-component toggles and labels. */
	public enum Kind {
		BASE("Base"),
		ENCHANTS("Enchants"),
		REFORGE("Reforge"),
		RECOMBOBULATOR("Recombobulator"),
		POTATO("Potato books"),
		STARS("Stars"),
		GEMSTONES("Gemstones"),
		PET("Pet extras"),
		EXTRAS("Other");

		public final String label;

		Kind(String label) {
			this.label = label;
		}
	}

	/**
	 * One line of the breakdown.
	 *
	 * @param kind  component type
	 * @param label short description, e.g. {@code "Sharpness 7, Giant Killer 7"} or {@code "5 stars"}
	 * @param value coins, whole stack, after the applied-upgrade percentage
	 */
	public record Part(Kind kind, String label, double value) {}

	/**
	 * @param total sum of all part values, whole stack
	 * @param parts breakdown, {@link Kind#BASE} first when the base item has a price; unmodifiable
	 */
	public record Estimate(double total, List<Part> parts) {
		/** Sum of the parts whose kind passes {@code filter}. */
		public double total(Predicate<Kind> filter) {
			double sum = 0;
			for (Part p : parts) if (filter.test(p.kind())) sum += p.value();
			return sum;
		}
	}

	private record Entry(long stamp, int version, int count, long expires, Estimate value) {}

	private static final long TTL_NANOS = 10_000_000_000L;
	private static final Map<ItemStack, Entry> CACHE = Collections.synchronizedMap(new WeakHashMap<>());
	private static volatile int version;

	/** Drops every cached estimate, e.g. after a setting that changes values was edited. */
	public static void invalidate() {
		version++;
	}

	/**
	 * Estimated value of {@code stack} (whole stack), or null if it is not a SkyBlock item or nothing about it can
	 * be priced (yet). Cheap to call repeatedly, see the class notes.
	 */
	public static Estimate estimate(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return null;
		long stamp = Prices.stamp();
		long now = System.nanoTime();
		Entry e = CACHE.get(stack);
		if (e != null && e.stamp == stamp && e.version == version && e.count == stack.getCount() && now < e.expires) {
			return e.value;
		}
		Estimate value;
		try {
			value = compute(stack);
		} catch (RuntimeException ex) {
			value = null;
		}
		CACHE.put(stack, new Entry(stamp, version, stack.getCount(), now + TTL_NANOS, value));
		return value;
	}

	// ---------------------------------------------------------------- compute

	private static Estimate compute(ItemStack stack) {
		PriceKeys keys = PriceKeys.of(stack);
		if (keys == null) return null;
		CompoundTag tag = SkyBlockItem.attributes(stack);
		if (tag == null) return null;
		int count = Math.max(1, stack.getCount());
		double factor = ValueSettings.UPGRADE_PERCENT.get() / 100.0;

		List<Part> parts = new ArrayList<>(6);
		boolean book = "ENCHANTED_BOOK".equals(keys.id());
		boolean singleBook = book && !keys.bazaar().equals("ENCHANTED_BOOK") && Prices.bazaar(keys.bazaar()) != null;

		double base = basePrice(keys, singleBook);
		if (base > 0) parts.add(new Part(Kind.BASE, "Base item", base * count));

		// ---- enchants (books with several enchants are their own base: all enchants count)
		if (!singleBook && tag.contains("enchantments")) {
			CompoundTag ench = tag.getCompoundOrEmpty("enchantments");
			double sum = 0;
			StringBuilder names = new StringBuilder();
			for (String name : ench.keySet()) {
				int level = ench.getIntOr(name, 0);
				double v = enchantValue(name, level);
				if (v <= 0) continue;
				sum += v;
				if (names.length() > 0) names.append(", ");
				names.append(prettify(name)).append(' ').append(level);
			}
			addPart(parts, Kind.ENCHANTS, names.toString(), sum * factor * count);
		}

		if ("PET".equals(keys.id())) {
			petParts(parts, tag, factor * count);
		}

		// ---- reforge stone
		String reforge = tag.getStringOr("modifier", "");
		String stone = ReforgeStones.stoneFor(reforge);
		if (stone != null) {
			double v = componentPrice(stone);
			addPart(parts, Kind.REFORGE, prettify(reforge), v * factor * count);
		}

		// ---- recombobulator
		if (tag.getIntOr("rarity_upgrades", 0) > 0) {
			addPart(parts, Kind.RECOMBOBULATOR, "Recombobulator 3000", componentPrice("RECOMBOBULATOR_3000") * factor * count);
		}

		// ---- potato books (1-10 hot, 11-15 fuming)
		int hpb = tag.getIntOr("hot_potato_count", 0);
		if (hpb > 0) {
			int hot = Math.min(hpb, 10), fuming = Math.max(0, Math.min(hpb, 15) - 10);
			double v = hot * componentPrice("HOT_POTATO_BOOK") + fuming * componentPrice("FUMING_POTATO_BOOK");
			addPart(parts, Kind.POTATO, hot + " hot" + (fuming > 0 ? ", " + fuming + " fuming" : ""), v * factor * count);
		}

		// ---- stars
		int stars = tag.getIntOr("upgrade_level", tag.getIntOr("dungeon_item_level", 0));
		if (stars > 0) {
			Rarity rarity = SkyBlockItem.rarityOf(stack);
			double v = StarValue.value(keys.id(), stars, rarity);
			addPart(parts, Kind.STARS, stars + (stars == 1 ? " star" : " stars"), v * factor * count);
		}

		// ---- gemstones
		gemParts(parts, tag, factor * count);

		// ---- everything else
		extraParts(parts, tag, factor * count);

		// ---- Midas weapons: the winning bid plus coins added later (not discounted, it is what was paid)
		if (keys.id().startsWith("MIDAS_")) {
			double bid = tag.getLongOr("winning_bid", 0) + tag.getLongOr("additional_coins", 0);
			if (bid > 0) addPart(parts, Kind.EXTRAS, "Midas bid", bid * count);
		}

		double total = 0;
		for (Part p : parts) total += p.value();
		if (total <= 0) return null;
		return new Estimate(total, Collections.unmodifiableList(parts));
	}

	private static void addPart(List<Part> parts, Kind kind, String label, double value) {
		if (value > 0) parts.add(new Part(kind, label, value));
	}

	// ---------------------------------------------------------------- base

	private static double basePrice(PriceKeys keys, boolean singleBook) {
		if (ValueSettings.npcOnly()) {
			Double only = Prices.npcSell(keys.id());
			return only != null && only > 0 ? only : 0;
		}
		Prices.BazaarPrice bz = Prices.bazaar(keys.bazaar());
		if (bz != null) {
			double p = bz.instantSell() > 0 ? bz.instantSell() : bz.instantBuy();
			if (p > 0) return p;
		}
		Double bin = Prices.binPrice(keys.auction());
		if (bin != null && bin > 0) return bin;
		if (singleBook) return 0;
		Double craft = Recipes.craftCost(keys.auction());
		if (craft != null && craft > 0) return craft;
		Double npc = Prices.npcSell(keys.id());
		return npc != null && npc > 0 ? npc : 0;
	}

	/** Price of something that is bought to apply: Bazaar instant buy, else instant sell, else lowest BIN, else 0. */
	private static double componentPrice(String id) {
		if (ValueSettings.npcOnly()) return 0;
		Prices.BazaarPrice bz = Prices.bazaar(id);
		if (bz != null) {
			if (bz.instantBuy() > 0) return bz.instantBuy();
			if (bz.instantSell() > 0) return bz.instantSell();
		}
		Double bin = Prices.lowestBin(id);
		return bin != null && bin > 0 ? bin : 0;
	}

	// ---------------------------------------------------------------- enchants

	/** Enchants that come for free or whose level cannot be bought. */
	private static final Set<String> IGNORED_ENCHANTS = Set.of(
		"telekinesis", "scavenger", "smelting_touch", "harvesting", "turbo_warts",
		// stacking enchants: the level comes from use, not from a book
		"champion", "expertise", "compact", "cultivating", "hecatomb", "toxophilite", "tabasco_cultivating",
		"ultimate_one_for_all");

	private static double enchantValue(String name, int level) {
		if (level <= 0 || IGNORED_ENCHANTS.contains(name)) return 0;
		String upper = name.toUpperCase(Locale.ROOT);
		double exact = componentPrice("ENCHANTMENT_" + upper + "_" + level);
		if (exact > 0) return exact;
		// No listing for this level: take the nearest lower level, each level up doubles the books needed (max 2 up).
		for (int lower = level - 1; lower >= 1 && level - lower <= 2; lower--) {
			double p = componentPrice("ENCHANTMENT_" + upper + "_" + lower);
			if (p > 0) return p * (1L << (level - lower));
		}
		return 0;
	}

	// ---------------------------------------------------------------- pets

	private static void petParts(List<Part> parts, CompoundTag tag, double scale) {
		String held = "", skin = "";
		var nested = tag.getCompound("petInfo");
		if (nested.isPresent()) {
			held = nested.get().getStringOr("heldItem", "");
			skin = nested.get().getStringOr("skin", "");
		} else {
			String json = tag.getStringOr("petInfo", "");
			if (!json.isEmpty()) {
				try {
					JsonObject o = JsonParser.parseString(json).getAsJsonObject();
					if (o.has("heldItem") && !o.get("heldItem").isJsonNull()) held = o.get("heldItem").getAsString();
					if (o.has("skin") && !o.get("skin").isJsonNull()) skin = o.get("skin").getAsString();
				} catch (RuntimeException ignored) {
					// malformed petInfo: no extras
				}
			}
		}
		if (!held.isEmpty()) addPart(parts, Kind.PET, prettify(held.replace("PET_ITEM_", "").toLowerCase(Locale.ROOT)), componentPrice(held) * scale);
		if (!skin.isEmpty()) addPart(parts, Kind.PET, prettify(skin.toLowerCase(Locale.ROOT)) + " skin", componentPrice("PET_SKIN_" + skin.toUpperCase(Locale.ROOT)) * scale);
	}

	// ---------------------------------------------------------------- gemstones

	private static final Set<String> GEM_TYPES = Set.of("RUBY", "AMBER", "SAPPHIRE", "JADE", "AMETHYST", "TOPAZ", "JASPER", "OPAL", "CITRINE", "ONYX", "PERIDOT", "AQUAMARINE");

	/** {@code gems: {"JASPER_0": "FLAWLESS", "UNIVERSAL_0": "FINE", "UNIVERSAL_0_gem": "RUBY", "unlocked_slots": [...]}} */
	private static void gemParts(List<Part> parts, CompoundTag tag, double scale) {
		if (!tag.contains("gems")) return;
		CompoundTag gems = tag.getCompoundOrEmpty("gems");
		double sum = 0;
		int n = 0;
		for (String key : gems.keySet()) {
			if (key.endsWith("_gem") || key.equals("unlocked_slots") || key.endsWith("_uuid")) continue;
			String quality;
			var el = gems.get(key);
			if (el == null) continue;
			if (el instanceof CompoundTag c) quality = c.getStringOr("quality", "");
			else quality = el.asString().orElse("");
			if (quality.isEmpty()) continue;
			int us = key.lastIndexOf('_');
			String type = us > 0 ? key.substring(0, us) : key;
			if (!GEM_TYPES.contains(type)) type = gems.getStringOr(key + "_gem", "");
			if (type.isEmpty() || !GEM_TYPES.contains(type)) continue;
			double v = componentPrice(quality.toUpperCase(Locale.ROOT) + "_" + type + "_GEM");
			if (v > 0) {
				sum += v;
				n++;
			}
		}
		addPart(parts, Kind.GEMSTONES, n + (n == 1 ? " gemstone" : " gemstones"), sum * scale);
		slotParts(parts, tag.getStringOr("id", ""), gems, scale);
	}

	/** Unlocked gemstone slots ({@code gems.unlocked_slots: ["JASPER_0", "COMBAT_0"]}) at their unlock cost. */
	private static void slotParts(List<Part> parts, String itemId, CompoundTag gems, double scale) {
		if (ValueSettings.npcOnly()) return;
		var unlocked = gems.getListOrEmpty("unlocked_slots");
		double sum = 0;
		int n = 0;
		for (int i = 0; i < unlocked.size(); i++) {
			String slot = unlocked.getString(i).orElse("");
			double cost = 0;
			for (Prices.SlotCost c : Prices.gemSlotCost(itemId, slot)) {
				cost += c.itemId() == null ? c.coins() : componentPrice(c.itemId()) * c.amount();
			}
			if (cost > 0) {
				sum += cost;
				n++;
			}
		}
		addPart(parts, Kind.GEMSTONES, n + (n == 1 ? " unlocked slot" : " unlocked slots"), sum * scale);
	}

	// ---------------------------------------------------------------- other applied items

	/** Integer counters in the item data and the item they represent. */
	private static final Map<String, String> COUNTERS = Map.of(
		"art_of_war_count", "THE_ART_OF_WAR",
		"artOfPeaceApplied", "THE_ART_OF_PEACE",
		"wood_singularity_count", "WOOD_SINGULARITY",
		"farming_for_dummies_count", "FARMING_FOR_DUMMIES",
		"polarvoid_book_count", "POLARVOID_BOOK",
		"jalapeno_count", "JALAPENO_BOOK",
		"wet_book_count", "WET_BOOK",
		"tuned_transmission", "TRANSMISSION_TUNER",
		"mana_disintegrator_count", "MANA_DISINTEGRATOR",
		"bookworm_books", "BOOKWORM_BOOK");

	private static void extraParts(List<Part> parts, CompoundTag tag, double scale) {
		double sum = 0;
		StringBuilder names = new StringBuilder();
		for (Map.Entry<String, String> c : COUNTERS.entrySet()) {
			int n = tag.getIntOr(c.getKey(), 0);
			if (n <= 0) continue;
			double v = componentPrice(c.getValue()) * n;
			if (v <= 0) continue;
			sum += v;
			appendName(names, prettify(c.getValue().toLowerCase(Locale.ROOT)) + (n > 1 ? " x" + n : ""));
		}
		String dye = tag.getStringOr("dye_item", "");
		if (!dye.isEmpty()) {
			double v = componentPrice(dye);
			if (v > 0) {
				sum += v;
				appendName(names, prettify(dye.toLowerCase(Locale.ROOT)));
			}
		}
		String enrich = tag.getStringOr("talisman_enrichment", "");
		if (!enrich.isEmpty()) {
			double v = componentPrice("TALISMAN_ENRICHMENT_" + enrich.toUpperCase(Locale.ROOT));
			if (v > 0) {
				sum += v;
				appendName(names, "Enrichment");
			}
		}
		if (tag.get("ability_scroll") instanceof ListTag scrolls) {
			for (int i = 0; i < scrolls.size(); i++) {
				String id = scrolls.getStringOr(i, "");
				double v = id.isEmpty() ? 0 : componentPrice(id);
				if (v > 0) {
					sum += v;
					appendName(names, prettify(id.toLowerCase(Locale.ROOT)));
				}
			}
		}
		for (String slot : DRILL_PARTS) {
			String id = tag.getStringOr(slot, "");
			double v = id.isEmpty() ? 0 : componentPrice(id.toUpperCase(Locale.ROOT));
			if (v > 0) {
				sum += v;
				appendName(names, prettify(id.toLowerCase(Locale.ROOT)));
			}
		}
		for (String slot : ROD_PARTS) {
			String id = tag.getCompoundOrEmpty(slot).getStringOr("part", "");
			double v = id.isEmpty() ? 0 : componentPrice(id.toUpperCase(Locale.ROOT));
			if (v > 0) {
				sum += v;
				appendName(names, prettify(id.toLowerCase(Locale.ROOT)));
			}
		}
		String skin = tag.getStringOr("skin", "");
		if (!skin.isEmpty()) {
			double v = componentPrice(skin.toUpperCase(Locale.ROOT));
			if (v <= 0) v = componentPrice("SKIN_" + skin.toUpperCase(Locale.ROOT));
			if (v > 0) {
				sum += v;
				appendName(names, prettify(skin.toLowerCase(Locale.ROOT)) + " skin");
			}
		}
		addPart(parts, Kind.EXTRAS, names.toString(), sum * scale);
	}

	/** Item data keys holding the ID of an applied drill part. */
	private static final String[] DRILL_PARTS = {"drill_part_upgrade_module", "drill_part_fuel_tank", "drill_part_engine"};
	/** Item data keys of the fishing rod part compounds ({@code {"part": "SHREDDED_LINE", ...}}). */
	private static final String[] ROD_PARTS = {"line", "hook", "sinker"};

	private static void appendName(StringBuilder sb, String s) {
		if (sb.length() > 0) sb.append(", ");
		sb.append(s);
	}

	/** {@code ultimate_wise} -> {@code Ultimate Wise}. */
	static String prettify(String id) {
		StringBuilder sb = new StringBuilder(id.length());
		boolean up = true;
		for (char ch : id.toCharArray()) {
			if (ch == '_') {
				sb.append(' ');
				up = true;
			} else {
				sb.append(up ? Character.toUpperCase(ch) : ch);
				up = false;
			}
		}
		return sb.toString();
	}
}
