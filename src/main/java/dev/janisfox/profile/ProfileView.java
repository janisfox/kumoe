package dev.janisfox.profile;

import static dev.janisfox.profile.ProfileApi.num;
import static dev.janisfox.profile.ProfileApi.obj;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.price.ItemValue;
import dev.janisfox.price.Prices;
import net.minecraft.world.item.ItemStack;

/**
 * Everything the profile screen shows for one profile, computed once (off the client thread) from the raw member JSON.
 *
 * <p>API fields read (verify against a live response): {@code player_data.experience.SKILL_*},
 * {@code currencies.coin_purse}, {@code leveling.experience}, {@code dungeons.dungeon_types.catacombs.experience},
 * {@code dungeons.player_classes.<class>.experience}, {@code slayer.slayer_bosses.<type>.xp},
 * {@code inventory.{inv_contents,inv_armor,equipment_contents,ender_chest_contents,wardrobe_contents,personal_vault_contents}.data},
 * {@code inventory.bag_contents.talisman_bag.data}, {@code inventory.backpack_contents.<n>.data},
 * {@code pets_data.pets[]}, profile-level {@code banking.balance}.
 */
public final class ProfileView {
	public record Skill(String name, Levels.Level level, double xp, boolean counts) {}
	public record Named(String name, Levels.Level level, double xp) {}
	public record Pet(String type, String tier, int level, double progress, double exp, String held, boolean active, double value,
		int candy, PetInfo.Detail detail) {
		public String displayName() { return pretty(type); }
	}
	public record Section(String name, double value) {}
	public record Top(String name, double value) {}

	public final String profileName;
	public final List<Skill> skills = new ArrayList<>();
	public double skillAverage;
	public Levels.Level catacombs;
	public double catacombsXp;
	public final List<Named> classes = new ArrayList<>();
	public String selectedClass = "";
	public final List<Named> slayers = new ArrayList<>();
	public double purse, bank, sbLevel;
	public boolean inventoryApi;
	/** Section name to slots (positions kept for inventory/armor/equipment/wardrobe/ender chest, compacted for bags). */
	public final Map<String, List<ItemStack>> items = new LinkedHashMap<>();
	public final Map<String, List<ItemStack>> backpacks = new LinkedHashMap<>();
	public final List<Pet> pets = new ArrayList<>();
	public final List<Section> networthSections = new ArrayList<>();
	public final List<Top> topItems = new ArrayList<>();
	public double networth;
	/** Page name (see {@link ProfileScreen}) to its groups: collections, mining, bestiary, dungeons, kuudra, rift, power. */
	public final Map<String, List<ProfilePages.Group>> pages = new LinkedHashMap<>();
	public final String profileId;

	private static final String[] SKILL_NAMES = {"farming", "mining", "combat", "foraging", "fishing", "enchanting",
		"alchemy", "taming", "carpentry", "runecrafting", "social"};
	private static final String[] CLASSES = {"healer", "mage", "berserk", "archer", "tank"};
	private static final String[] SLAYERS = {"zombie", "spider", "wolf", "enderman", "blaze", "vampire"};
	private static final String[] SLAYER_LABELS = {"Revenant Horror", "Tarantula Broodfather", "Sven Packmaster", "Voidgloom Seraph", "Inferno Demonlord", "Riftstalker Bloodfiend"};
	private static final String[] PET_TIERS = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};

	public ProfileView(ProfileApi.Entry entry) {
		this.profileName = entry.name();
		this.profileId = entry.id();
		JsonObject m = entry.member();
		pages.put("collections", ProfilePages.collections(m));
		pages.put("mining", ProfilePages.mining(m));
		pages.put("foraging", ProfilePages.foraging(m));
		pages.put("bestiary", ProfilePages.bestiary(m));
		pages.put("dungeons", ProfilePages.dungeons(m));
		pages.put("kuudra", ProfilePages.kuudra(m));
		pages.put("rift", ProfilePages.rift(m));
		pages.put("power", ProfilePages.magicalPower(m));

		// ---- skills (average counts the nine non-cosmetic skills, fractional levels)
		JsonObject exp = obj(obj(m, "player_data"), "experience");
		double sum = 0;
		int counted = 0;
		for (String s : SKILL_NAMES) {
			double xp = num(exp, "SKILL_" + s.toUpperCase(Locale.ROOT));
			boolean cosmetic = s.equals("runecrafting") || s.equals("social");
			long[] table = s.equals("runecrafting") ? Levels.RUNECRAFTING : s.equals("social") ? Levels.SOCIAL : Levels.SKILL;
			int cap = cosmetic ? 25 : switch (s) {
				case "farming", "mining", "combat", "enchanting" -> 60;
				default -> 50;
			};
			Levels.Level lv = Levels.compute(xp, table, cap);
			skills.add(new Skill(pretty(s), lv, xp, !cosmetic));
			if (!cosmetic) {
				sum += lv.fractional();
				counted++;
			}
		}
		skillAverage = counted == 0 ? 0 : sum / counted;

		// ---- dungeons
		JsonObject dungeons = obj(m, "dungeons");
		catacombsXp = num(obj(obj(dungeons, "dungeon_types"), "catacombs"), "experience");
		catacombs = Levels.compute(catacombsXp, Levels.CATACOMBS, 0, 200, Levels.CATA_OVERFLOW);
		selectedClass = ProfileApi.str(dungeons, "selected_dungeon_class");
		for (String c : CLASSES) {
			double xp = num(obj(obj(dungeons, "player_classes"), c), "experience");
			classes.add(new Named(pretty(c), Levels.compute(xp, Levels.CATACOMBS, 0, 50, 0), xp));
		}

		// ---- slayers
		JsonObject bosses = obj(obj(m, "slayer"), "slayer_bosses");
		for (int i = 0; i < SLAYERS.length; i++) {
			double xp = num(obj(bosses, SLAYERS[i]), "xp");
			long[] steps = Levels.slayer(SLAYERS[i]);
			slayers.add(new Named(SLAYER_LABELS[i], Levels.compute(xp, steps, steps.length), xp));
		}

		purse = num(obj(m, "currencies"), "coin_purse");
		bank = entry.bank();
		sbLevel = num(obj(m, "leveling"), "experience") / 100.0;

		// ---- inventories
		JsonObject inv = obj(m, "inventory");
		inventoryApi = inv != null;
		if (inv != null) {
			put("Inventory", inv, "inv_contents");
			put("Armor", inv, "inv_armor");
			put("Equipment", inv, "equipment_contents");
			put("Wardrobe", inv, "wardrobe_contents");
			put("Ender Chest", inv, "ender_chest_contents");
			put("Vault", inv, "personal_vault_contents");
			JsonObject bags = obj(inv, "bag_contents");
			if (bags != null) {
				List<ItemStack> acc = compact(ItemDecoder.decode(ProfileApi.str(obj(bags, "talisman_bag"), "data")));
				if (!acc.isEmpty()) items.put("Accessories", acc);
			}
			JsonObject packs = obj(inv, "backpack_contents");
			if (packs != null) {
				for (String k : packs.keySet()) {
					List<ItemStack> list = compact(ItemDecoder.decode(ProfileApi.str(obj(packs, k), "data")));
					if (!list.isEmpty()) backpacks.put("Backpack " + (parse(k) + 1), list);
				}
			}
		}

		// ---- pets
		JsonObject petsData = obj(m, "pets_data");
		if (petsData != null && petsData.get("pets") instanceof JsonArray arr) {
			for (JsonElement el : arr) {
				JsonObject p = el.getAsJsonObject();
				String type = ProfileApi.str(p, "type"), tier = ProfileApi.str(p, "tier");
				double xp = num(p, "exp");
				String held = p.has("heldItem") && !p.get("heldItem").isJsonNull() ? p.get("heldItem").getAsString() : "";
				boolean active = p.has("active") && p.get("active").getAsBoolean();
				String skin = p.has("skin") && !p.get("skin").isJsonNull() ? p.get("skin").getAsString() : "";
				PetInfo.Detail d = PetInfo.describe(type, tier, xp, held, skin);
				pets.add(new Pet(type, tier, d.level(), d.progress(), xp, held, active, petValue(type, tier, held),
					(int) num(p, "candyUsed"), d));
			}
			pets.sort((a, b) -> a.active != b.active ? (a.active ? -1 : 1)
				: !a.detail.tier().equals(b.detail.tier()) ? Integer.compare(PetInfo.tierIndex(b.detail.tier()), PetInfo.tierIndex(a.detail.tier()))
				: Integer.compare(b.level, a.level));
		}

		computeNetworth();
	}

	private static String idxKey(String type, String tier) {
		for (int i = 0; i < PET_TIERS.length; i++) if (PET_TIERS[i].equalsIgnoreCase(tier)) return type + ";" + i;
		return type + ";0";
	}

	private static double petValue(String type, String tier, String held) {
		Double bin = Prices.lowestBin(idxKey(type, tier));
		double v = bin == null ? 0 : bin;
		if (!held.isEmpty()) {
			Prices.BazaarPrice bz = Prices.bazaar(held);
			Double hb = Prices.lowestBin(held);
			v += bz != null && bz.instantBuy() > 0 ? bz.instantBuy() : hb == null ? 0 : hb;
		}
		return v;
	}

	private void put(String name, JsonObject inv, String key) {
		List<ItemStack> list = ItemDecoder.decode(ProfileApi.str(obj(inv, key), "data"));
		if (!list.isEmpty()) items.put(name, list);
	}

	private static List<ItemStack> compact(List<ItemStack> in) {
		List<ItemStack> out = new ArrayList<>();
		for (ItemStack s : in) if (!s.isEmpty()) out.add(s);
		return out;
	}

	private static int parse(String s) {
		try {
			return Integer.parseInt(s);
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private void computeNetworth() {
		List<Top> all = new ArrayList<>();
		double total = 0;
		for (var e : items.entrySet()) total += add(e.getKey(), e.getValue(), all);
		double packs = 0;
		for (var e : backpacks.entrySet()) packs += add(null, e.getValue(), all);
		if (packs > 0) {
			networthSections.add(new Section("Backpacks", packs));
			total += packs;
		}
		double petSum = 0;
		for (Pet p : pets) petSum += p.value;
		if (petSum > 0) networthSections.add(new Section("Pets", petSum));
		networthSections.add(new Section("Purse", purse));
		networthSections.add(new Section("Bank", bank));
		total += petSum + purse + bank;
		networthSections.removeIf(s -> s.value <= 0);
		networthSections.sort((a, b) -> Double.compare(b.value, a.value));
		all.sort((a, b) -> Double.compare(b.value, a.value));
		for (int i = 0; i < Math.min(10, all.size()); i++) topItems.add(all.get(i));
		networth = total;
	}

	/** Adds a section (when {@code name} is non-null) and returns its value. */
	private double add(String name, List<ItemStack> stacks, List<Top> top) {
		double sum = 0;
		for (ItemStack s : stacks) {
			if (s.isEmpty()) continue;
			ItemValue.Estimate est = ItemValue.estimate(s);
			if (est == null) continue;
			sum += est.total();
			top.add(new Top(s.getHoverName().getString(), est.total()));
		}
		if (name != null && sum > 0) networthSections.add(new Section(name, sum));
		return sum;
	}

	static String pretty(String id) {
		StringBuilder sb = new StringBuilder();
		boolean up = true;
		for (char c : id.toCharArray()) {
			if (c == '_') {
				sb.append(' ');
				up = true;
			} else {
				sb.append(up ? Character.toUpperCase(c) : Character.toLowerCase(c));
				up = false;
			}
		}
		return sb.toString();
	}
}
