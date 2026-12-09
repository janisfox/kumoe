package dev.janisfox.progression;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.janisfox.Kumoe;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.net.Http;
import dev.janisfox.profile.ItemDecoder;
import dev.janisfox.profile.Levels;
import dev.janisfox.profile.ProfileApi;
import dev.janisfox.profile.ProfileModule;
import dev.janisfox.profile.ProfilePages;
import dev.janisfox.repo.RemoteData;
import dev.janisfox.skyblock.ProfileState;
import dev.janisfox.storage.StorageCache;
import dev.janisfox.util.DataStore;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Progression helper state: the paths ({@link ProgressionData}, bundled {@code paths.json} or the newer copy from
 * the Kumoe data repo), the chosen main, ticked-off goals, and what the player has ({@link PlayerState}).
 *
 * <p>Player data comes from two places, merged: the Hypixel API (when a key is set; levels, clears, every inventory,
 * pets) and Kumoe's in-game caches (current inventory and armor, remembered storage menus, the pets menu). The last
 * API result is kept per profile, so the screen has data right away and works offline.
 *
 * <p>API fields read: {@code player_data.experience.SKILL_*}, {@code dungeons.dungeon_types.{catacombs,master_catacombs}},
 * {@code dungeons.player_classes.*.experience}, {@code slayer.slayer_bosses.*.xp}, {@code skill_tree.experience.mining}
 * (HOTM; older profiles: {@code mining_core.experience}), {@code accessory_bag_storage.highest_magical_power},
 * {@code leveling.experience}, {@code nether_island_player_data.{kuudra_completed_tiers,*_reputation}},
 * {@code inventory.*}, {@code pets_data.pets[]}, and {@code skyblock/garden} {@code garden.garden_experience}.
 */
public final class Progression {
	private static final String BUNDLED = "/assets/kumoe/progression/paths.json";
	private static final String REMOTE_PATH = "progression/paths.json";
	private static final String[] SKILLS = {"farming", "mining", "combat", "foraging", "fishing", "enchanting", "alchemy",
		"taming", "carpentry", "runecrafting", "social"};
	private static final String[] CLASSES = {"healer", "mage", "berserk", "archer", "tank"};
	private static final String[] SLAYERS = {"zombie", "spider", "wolf", "enderman", "blaze", "vampire"};
	private static final String[] KUUDRA = {"none", "hot", "burning", "fiery", "infernal"};

	/** Per profile: chosen main, ticked goals, last API result. */
	public static final class Store {
		public String main = "";
		public Set<String> ticked = new HashSet<>();
		public PlayerState api;
		public long apiTime;
		public String apiProfile = "";
		/** Levels read in game ({@link InGameStats}), latest reading per stat key. */
		public Map<String, Double> seen = new HashMap<>();
	}

	/** Across profiles: the last chosen main, used while the profile (or its choice) is unknown. */
	public static final class Global {
		public String lastMain = "";
		public boolean hideDone;
	}

	private static final DataStore<Store> STORE = DataStore.ofProfile("progression", Store.class, Store::new);
	private static final DataStore<Global> GLOBAL = DataStore.of("progression_global", Global.class, Global::new);

	private static ProgressionData.Data data;
	private static String dataSource = "";
	private static String dataError;
	private static boolean loading;
	private static String apiError;
	/** Bumped whenever paths or player data change, so screens know to rebuild. */
	private static int version;

	private Progression() {}

	static void init() {
		loadBundled();
		RemoteData.json(RemoteData.Source.KUMOE, REMOTE_PATH, json -> {
			try {
				ProgressionData.Data remote = ProgressionData.parse(json);
				if (data == null || remote.revision() > data.revision()) {
					data = remote;
					dataSource = "Kumoe data repo, revision " + remote.revision();
					version++;
				}
			} catch (RuntimeException e) {
				Kumoe.LOGGER.warn("Remote progression paths are not usable: {}", e.toString());
			}
		});
		InGameStats.init();
		ProfileState.onProfileChange(name -> {
			apiError = null;
			version++;
		});
	}

	private static void loadBundled() {
		try (InputStream in = Progression.class.getResourceAsStream(BUNDLED)) {
			if (in == null) throw new IllegalStateException("missing " + BUNDLED);
			data = ProgressionData.parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
			dataSource = "bundled, revision " + data.revision();
		} catch (Exception e) {
			dataError = "Could not read the bundled progression paths: " + e.getMessage();
			Kumoe.LOGGER.error("Bundled progression paths are broken", e);
		}
	}

	// ---------------------------------------------------------------- accessors

	public static ProgressionData.Data data() { return data; }
	public static String dataSource() { return dataSource; }
	public static String dataError() { return dataError; }
	public static int version() { return version; }
	public static boolean loading() { return loading; }
	public static String apiError() { return apiError; }
	public static long apiTime() { return STORE.get().apiTime; }

	/** Whether the SkyBlock profile is known, so per-profile choices (ticks, API data) can be saved. */
	public static boolean profileKnown() {
		return DataStore.profileKey() != null && ProfileState.known();
	}

	/** Player data changed in game (inventory, a storage menu): open screens rebuild. */
	static void changed() {
		version++;
	}

	/** Stores levels read in game, replacing earlier readings of the same stats. */
	static void recordSeen(Map<String, Double> found) {
		if (!profileKnown()) return;
		Map<String, Double> seen = STORE.get().seen;
		boolean diff = false;
		for (Map.Entry<String, Double> e : found.entrySet()) {
			if (!e.getValue().equals(seen.get(e.getKey()))) diff = true;
		}
		if (!diff) return;
		STORE.edit(st -> st.seen.putAll(found));
		version++;
	}

	public static boolean hideDone() {
		return GLOBAL.get().hideDone;
	}

	public static void toggleHideDone() {
		GLOBAL.edit(g -> g.hideDone = !g.hideDone);
		version++;
	}

	public static boolean hasApiKey() {
		String key = ProfileModule.API_KEY.get();
		return key != null && !key.isBlank();
	}

	/** The chosen main for this profile (falls back to the last one chosen anywhere), or null. */
	public static ProgressionData.Path main() {
		if (data == null) return null;
		String id = STORE.get().main;
		if (id == null || id.isEmpty()) id = GLOBAL.get().lastMain;
		return id == null || id.isEmpty() ? null : data.path(id);
	}

	public static void setMain(String id) {
		STORE.edit(s -> s.main = id);
		GLOBAL.edit(g -> g.lastMain = id);
		version++;
	}

	public static Set<String> ticked() {
		return STORE.get().ticked;
	}

	/** @return false if nothing was saved because the profile is unknown */
	public static boolean toggleTick(String key) {
		if (!profileKnown()) return false;
		STORE.edit(s -> {
			if (!s.ticked.remove(key)) s.ticked.add(key);
		});
		version++;
		return true;
	}

	/**
	 * API data (last known) merged with what Kumoe has seen in game. Levels take the higher of the API value and the
	 * last in-game reading, since either can be the newer one. Client thread.
	 */
	public static PlayerState state() {
		PlayerState s = new PlayerState();
		addInGame(s);
		Store st = STORE.get();
		s.merge(st.api);
		st.seen.forEach((k, v) -> s.stats.merge(k, v, Math::max));
		return s;
	}

	// ---------------------------------------------------------------- Hypixel API

	/**
	 * Loads the profile from the Hypixel API (no-op without a key, while loading, or while the profile is unknown).
	 * The result is dropped if the profile changes before it arrives, so it is never saved to the wrong profile.
	 */
	public static void refresh() {
		if (loading || !hasApiKey() || !profileKnown()) return;
		loading = true;
		apiError = null;
		version++;
		String storeKey = DataStore.profileKey();
		String wanted = ProfileState.name();
		ProfileApi.load(null).thenCompose(result -> {
			ProfileApi.Entry entry = pick(result.profiles(), wanted);
			PlayerState s = fromApi(entry.member());
			return ProfileApi.fetch("skyblock/garden?profile=" + entry.id())
				.handle((garden, e) -> {
					JsonObject g = garden == null ? null : obj(garden, "garden");
					if (g != null) s.stats.put("garden", (double) ProfilePages.gardenLevel(num(g, "garden_experience")));
					return new Object[] {s, entry.name()};
				});
		}).whenCompleteAsync((r, e) -> {
			loading = false;
			if (!storeKey.equals(DataStore.profileKey())) {
				version++;
				return;
			}
			if (e != null) {
				Throwable c = e instanceof CompletionException && e.getCause() != null ? e.getCause() : e;
				apiError = c instanceof ProfileApi.ProfileException ? c.getMessage() : "Could not load your profile.";
				if (!(c instanceof ProfileApi.ProfileException)) Kumoe.LOGGER.warn("Progression profile load failed", c);
			} else {
				STORE.edit(st -> {
					st.api = (PlayerState) r[0];
					st.apiTime = System.currentTimeMillis();
					st.apiProfile = (String) r[1];
				});
			}
			version++;
		}, Http.CLIENT_THREAD);
	}

	private static ProfileApi.Entry pick(List<ProfileApi.Entry> profiles, String wanted) {
		for (ProfileApi.Entry e : profiles) if (e.name().equalsIgnoreCase(wanted)) return e;
		throw new ProfileApi.ProfileException("The Hypixel API has no profile called " + wanted + " for you yet.");
	}

	/** Everything the paths can check, from one profile member object. Runs off the client thread. */
	static PlayerState fromApi(JsonObject m) {
		PlayerState s = new PlayerState();
		Map<String, Double> st = s.stats;

		JsonObject exp = obj(obj(m, "player_data"), "experience");
		if (exp != null) {
			for (String skill : SKILLS) {
				double xp = num(exp, "SKILL_" + skill.toUpperCase(Locale.ROOT));
				long[] table = skill.equals("runecrafting") ? Levels.RUNECRAFTING : skill.equals("social") ? Levels.SOCIAL : Levels.SKILL;
				st.put("skill." + skill, (double) Levels.compute(xp, table, table.length).level());
			}
		}

		JsonObject dungeons = obj(m, "dungeons");
		if (dungeons != null) {
			JsonObject types = obj(dungeons, "dungeon_types");
			JsonObject cata = obj(types, "catacombs");
			st.put("catacombs", (double) Levels.compute(num(cata, "experience"), Levels.CATACOMBS, 0, 200, Levels.CATA_OVERFLOW).level());
			JsonObject normal = obj(cata, "tier_completions");
			JsonObject master = obj(obj(types, "master_catacombs"), "tier_completions");
			for (int f = 0; f <= 7; f++) {
				st.put("floor." + f, num(normal, Integer.toString(f)));
				if (f > 0) st.put("master." + f, num(master, Integer.toString(f)));
			}
			JsonObject classes = obj(dungeons, "player_classes");
			for (String c : CLASSES) {
				st.put("class." + c, (double) Levels.compute(num(obj(classes, c), "experience"), Levels.CATACOMBS, 0, 50, 0).level());
			}
		}

		JsonObject bosses = obj(obj(m, "slayer"), "slayer_bosses");
		if (bosses != null) {
			for (String type : SLAYERS) {
				long[] steps = Levels.slayer(type);
				st.put("slayer." + type, (double) Levels.compute(num(obj(bosses, type), "xp"), steps, steps.length).level());
			}
		}

		JsonObject tree = obj(obj(m, "skill_tree"), "experience");
		double hotmXp = tree != null && tree.has("mining") ? num(tree, "mining") : num(obj(m, "mining_core"), "experience");
		if (tree != null || obj(m, "mining_core") != null) {
			st.put("hotm", (double) Levels.compute(hotmXp, Levels.HOTM, Levels.HOTM.length).level() + 1);
		}

		JsonObject bag = obj(m, "accessory_bag_storage");
		if (bag != null) st.put("magical_power", num(bag, "highest_magical_power"));
		JsonObject leveling = obj(m, "leveling");
		if (leveling != null) {
			st.put("sb_level", Math.floor(num(leveling, "experience") / 100.0));
			st.put("sb_xp", num(leveling, "experience"));
		}

		JsonObject nether = obj(m, "nether_island_player_data");
		if (nether != null) {
			JsonObject tiers = obj(nether, "kuudra_completed_tiers");
			for (String t : KUUDRA) st.put("kuudra." + t, num(tiers, t));
			st.put("reputation", Math.max(num(nether, "barbarians_reputation"), num(nether, "mages_reputation")));
		}

		JsonObject inv = obj(m, "inventory");
		if (inv != null) {
			items(s, inv, "inv_contents", "Inventory");
			items(s, inv, "inv_armor", "Armor");
			items(s, inv, "equipment_contents", "Equipment");
			items(s, inv, "wardrobe_contents", "Wardrobe");
			items(s, inv, "ender_chest_contents", "Ender Chest");
			items(s, inv, "personal_vault_contents", "Vault");
			JsonObject bags = obj(inv, "bag_contents");
			if (bags != null) items(s, bags, "talisman_bag", "Accessory Bag");
			JsonObject packs = obj(inv, "backpack_contents");
			if (packs != null) {
				for (String k : packs.keySet()) items(s, packs, k, "Backpack " + (parseInt(k) + 1));
			}
		}

		JsonObject petsData = obj(m, "pets_data");
		if (petsData != null && petsData.get("pets") instanceof JsonArray arr) {
			for (JsonElement el : arr) {
				if (!el.isJsonObject()) continue;
				JsonObject p = el.getAsJsonObject();
				String held = p.has("heldItem") && p.get("heldItem").isJsonPrimitive() ? p.get("heldItem").getAsString() : "";
				addPet(s, str(p, "type"), str(p, "tier"), num(p, "exp"), held);
			}
		}
		return s;
	}

	private static void items(PlayerState s, JsonObject parent, String key, String where) {
		String b64 = str(obj(parent, key), "data");
		if (b64.isEmpty()) return;
		try {
			for (ItemStack stack : ItemDecoder.decode(b64)) s.addItem(SkyBlockItem.idOf(stack), where);
		} catch (RuntimeException e) {
			Kumoe.LOGGER.debug("Could not decode {}: {}", where, e.toString());
		}
	}

	private static void addPet(PlayerState s, String type, String tier, double exp, String held) {
		if (type.isEmpty()) return;
		int t = PlayerState.petTier(tier, held);
		int level = 1 + Levels.compute(exp, Levels.PET, Levels.petOffset(tier), 99, 0).level();
		s.pets.add(new PlayerState.Pet(type.toUpperCase(Locale.ROOT), t, level));
	}

	// ---------------------------------------------------------------- in game

	/** Current inventory and armor, every remembered storage menu, and pets from the pets menu. Client thread. */
	static void addInGame(PlayerState s) {
		var player = Minecraft.getInstance().player;
		if (player != null) {
			Inventory inv = player.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) s.addItem(SkyBlockItem.idOf(inv.getItem(i)), "your inventory");
		}
		for (Map.Entry<String, StorageCache.Snapshot> e : StorageCache.menus().entrySet()) {
			String where = storageName(e.getKey(), e.getValue().title);
			for (StorageCache.Entry item : e.getValue().items) {
				if (!item.id.isEmpty() && !item.id.equals("PET")) s.addItem(item.id, where);
			}
		}
		if (Minecraft.getInstance().level != null) {
			for (StorageCache.Found f : StorageCache.find(stack -> SkyBlockItem.idOf(stack).equals("PET"))) {
				CompoundTag tag = SkyBlockItem.attributes(f.stack());
				if (tag == null) continue;
				JsonObject info = petInfo(tag);
				if (info != null) addPet(s, str(info, "type"), str(info, "tier"), num(info, "exp"), str(info, "heldItem"));
			}
		}
	}

	private static JsonObject petInfo(CompoundTag tag) {
		var nested = tag.getCompound("petInfo");
		if (nested.isPresent()) {
			JsonObject o = new JsonObject();
			CompoundTag t = nested.get();
			o.addProperty("type", t.getStringOr("type", ""));
			o.addProperty("tier", t.getStringOr("tier", ""));
			o.addProperty("exp", t.getDoubleOr("exp", 0));
			o.addProperty("heldItem", t.getStringOr("heldItem", ""));
			return o;
		}
		String json = tag.getStringOr("petInfo", "");
		if (json.isEmpty()) return null;
		try {
			return JsonParser.parseString(json).getAsJsonObject();
		} catch (RuntimeException e) {
			return null;
		}
	}

	private static String storageName(String key, String title) {
		String kind = key.contains(":") ? key.substring(0, key.indexOf(':')) : key;
		return switch (kind) {
			case "enderchest" -> "Ender Chest";
			case "backpack" -> "Backpack " + key.substring(key.indexOf(':') + 1);
			case "wardrobe" -> "Wardrobe";
			case "accessory" -> "Accessory Bag";
			case "pets" -> "Pets menu";
			case "vault" -> "Vault";
			case "museum" -> "Museum";
			case "forge" -> "Forge";
			case "chest" -> "an island chest";
			case "sack" -> key.substring(key.indexOf(':') + 1);
			default -> title == null || title.isEmpty() ? kind : title;
		};
	}

	// ---------------------------------------------------------------- json helpers

	private static JsonObject obj(JsonObject o, String key) {
		JsonElement e = o == null ? null : o.get(key);
		return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
	}

	private static String str(JsonObject o, String key) {
		JsonElement e = o == null ? null : o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
	}

	private static double num(JsonObject o, String key) {
		JsonElement e = o == null ? null : o.get(key);
		return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : 0;
	}

	private static int parseInt(String s) {
		try {
			return Integer.parseInt(s);
		} catch (NumberFormatException e) {
			return 0;
		}
	}
}
