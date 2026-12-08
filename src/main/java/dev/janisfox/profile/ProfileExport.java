package dev.janisfox.profile;

import static dev.janisfox.profile.ProfileApi.obj;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;

import dev.janisfox.Kumoe;
import dev.janisfox.item.Rarity;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.net.Http;
import dev.janisfox.price.ItemValue;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.TextUtil;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * {@code /kumoe export [player] [profile]}: writes one SkyBlock profile as a single readable JSON file to
 * {@code config/kumoe/exports/}. It holds the computed numbers the profile viewer shows (levels, networth, ...), every
 * item decoded with name, lore and attributes, the garden and museum, and the complete raw API data with all base64
 * inventory blobs replaced by decoded items, so nothing the API returns is left out.
 */
public final class ProfileExport {
	private ProfileExport() {}

	public static final int FORMAT_VERSION = 1;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().serializeNulls().create();
	private static final String[] ARMOR_SLOTS = {"boots", "leggings", "chestplate", "helmet"};
	private static final String[] WARDROBE_ROWS = {"helmet", "chestplate", "leggings", "boots"};
	private static final String[] EQUIPMENT_SLOTS = {"necklace", "cloak", "belt", "gloves"};
	/** Raw inventory paths that already appear decoded in {@code inventories} / {@code gear}, to not repeat them. */
	private static final Map<String, String> DECODED_ELSEWHERE = Map.of(
		"inventory.inv_contents", "inventories.inventory",
		"inventory.inv_armor", "gear.armor",
		"inventory.equipment_contents", "gear.equipment",
		"inventory.wardrobe_contents", "gear.wardrobe",
		"inventory.ender_chest_contents", "inventories.enderChest",
		"inventory.personal_vault_contents", "inventories.personalVault",
		"inventory.bag_contents.talisman_bag", "inventories.accessoryBag");

	static Path exportDir() {
		return FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID).resolve("exports");
	}

	/** Loads, builds and writes the export, reporting progress and the result in chat. */
	public static void run(String player, String profileName) {
		Notify.chat("§7Exporting profile data...");
		ProfileApi.load(player).thenCompose(result -> {
			ProfileApi.Entry entry = pick(result, profileName);
			String undashed = result.uuid().toString().replace("-", "");
			// garden and museum are optional extras: a failure there must not stop the export
			CompletableFuture<JsonObject> garden = optional(ProfileApi.fetch("skyblock/garden?profile=" + entry.id()));
			CompletableFuture<JsonObject> museum = optional(ProfileApi.fetch("skyblock/museum?profile=" + entry.id()));
			return garden.thenCombine(museum, (g, m) -> write(result, entry, undashed, g, m));
		}).whenCompleteAsync((file, e) -> {
			if (e == null) {
				done(file);
				return;
			}
			Throwable c = e instanceof CompletionException && e.getCause() != null ? e.getCause() : e;
			if (c instanceof ProfileApi.ProfileException) {
				Notify.chat("§c" + c.getMessage());
			} else {
				Kumoe.LOGGER.warn("Profile export failed", c);
				Notify.chat("§cCould not export the profile: " + c);
			}
		}, Http.CLIENT_THREAD);
	}

	private static ProfileApi.Entry pick(ProfileApi.Result result, String profileName) {
		if (profileName == null || profileName.isBlank()) return result.profiles().getFirst(); // selected is sorted first
		for (ProfileApi.Entry p : result.profiles()) if (p.name().equalsIgnoreCase(profileName)) return p;
		StringBuilder names = new StringBuilder();
		for (ProfileApi.Entry p : result.profiles()) names.append(names.isEmpty() ? "" : ", ").append(p.name());
		throw new ProfileApi.ProfileException(result.name() + " has no profile '" + profileName + "'. Profiles: " + names);
	}

	private static CompletableFuture<JsonObject> optional(CompletableFuture<JsonObject> f) {
		return f.exceptionally(e -> null);
	}

	private static void done(Path file) {
		String size = String.format(Locale.ROOT, "%.1f MB", sizeOf(file) / 1_048_576.0);
		MutableComponent msg = Component.literal("§aProfile exported §7(" + size + "): §f" + file.getFileName() + " ");
		msg.append(button("[Open]", "Open the file", new ClickEvent.OpenFile(file)));
		msg.append(Component.literal(" "));
		msg.append(button("[Folder]", "Open the exports folder", new ClickEvent.OpenFile(file.getParent())));
		msg.append(Component.literal(" "));
		msg.append(button("[Copy path]", "Copy the file path", new ClickEvent.CopyToClipboard(file.toAbsolutePath().toString())));
		Notify.chat(msg);
	}

	private static long sizeOf(Path file) {
		try {
			return Files.size(file);
		} catch (IOException e) {
			return 0;
		}
	}

	private static Component button(String label, String hover, ClickEvent click) {
		return Component.literal(label).setStyle(Style.EMPTY.withColor(dev.janisfox.ui.Theme.current.accent())
			.withClickEvent(click).withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}

	// ---------------------------------------------------------------- building

	private static Path write(ProfileApi.Result result, ProfileApi.Entry entry, String undashed, JsonObject garden, JsonObject museum) {
		JsonObject root = build(result, entry, undashed, garden, museum);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path file = exportDir().resolve("profile-" + safe(result.name()) + "-" + safe(entry.name()) + "-" + stamp + ".json");
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, GSON.toJson(root));
		} catch (IOException e) {
			throw new ProfileApi.ProfileException("Could not write the export file: " + e.getMessage());
		}
		return file;
	}

	private static String safe(String s) {
		String out = s == null ? "" : s.replaceAll("[^A-Za-z0-9_-]", "");
		return out.isEmpty() ? "unknown" : out;
	}

	static JsonObject build(ProfileApi.Result result, ProfileApi.Entry entry, String undashed, JsonObject garden, JsonObject museum) {
		ProfileView v = new ProfileView(entry);
		JsonObject member = entry.member();
		JsonObject root = new JsonObject();
		root.addProperty("format", "kumoe-profile-export");
		root.addProperty("formatVersion", FORMAT_VERSION);
		root.addProperty("exportedAt", Instant.now().toString());
		root.addProperty("kumoeVersion", FabricLoader.getInstance().getModContainer(Kumoe.MOD_ID)
			.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("unknown"));
		root.add("about", about());

		JsonObject player = new JsonObject();
		player.addProperty("name", result.name());
		player.addProperty("uuid", result.uuid().toString());
		root.add("player", player);
		root.add("profile", profileInfo(result, entry, undashed));
		root.add("summary", summary(v, member));
		root.add("gear", gear(v, member));
		root.add("inventories", inventories(v));
		root.add("pets", pets(v));
		root.add("pages", pages(v, garden, museum, undashed));

		JsonObject raw = new JsonObject();
		raw.add("member", decodeBlobs(member.deepCopy(), ""));
		JsonObject profile = entry.profile() == null ? new JsonObject() : entry.profile().deepCopy();
		profile.remove("members"); // other co-op members' data is theirs; their ids are listed in profile.coopMembers
		raw.add("profile", profile);
		raw.add("garden", garden == null ? null : obj(garden, "garden"));
		JsonObject museumMember = obj(obj(museum, "members"), undashed);
		raw.add("museum", museumMember == null ? null : decodeBlobs(museumMember.deepCopy(), "museum"));
		root.add("raw", raw);
		return root;
	}

	private static JsonArray about() {
		JsonArray a = new JsonArray();
		a.add("SkyBlock profile export from the Kumoe mod, built from the Hypixel API (data can be a few minutes old).");
		a.add("summary/gear/inventories/pets/pages: values computed by Kumoe (levels, networth, item details). Coin values are estimates from bazaar and lowest BIN prices at export time.");
		a.add("Levels: 'level' is the whole level, 'progress' is 0..1 towards the next one, 'xpIntoLevel'/'xpForNextLevel' are XP in the current level (0 when maxed).");
		a.add("Items: 'id' is the SkyBlock item id, 'lore' is the tooltip without formatting codes, 'attributes' is the item's full SkyBlock data (gemstones, scrolls, upgrades, ...). Nested bag/backpack item contents are decoded in place.");
		a.add("raw: the complete Hypixel API data for this player and profile. Inventory blobs are decoded to item lists; the ones already shown above are replaced by a pointer like 'see gear.armor'.");
		a.add("Timestamps in raw data are Unix epoch milliseconds unless the key says otherwise.");
		return a;
	}

	private static JsonObject profileInfo(ProfileApi.Result result, ProfileApi.Entry entry, String undashed) {
		JsonObject o = new JsonObject();
		o.addProperty("id", entry.id());
		o.addProperty("name", entry.name());
		o.addProperty("selected", entry.selected());
		String mode = ProfileApi.str(entry.profile(), "game_mode");
		o.addProperty("gameMode", mode.isEmpty() ? "normal" : mode);
		JsonArray coop = new JsonArray();
		JsonObject members = obj(entry.profile(), "members");
		if (members != null) for (String id : members.keySet()) if (!id.equals(undashed)) coop.add(id);
		o.add("coopMembers", coop);
		JsonArray others = new JsonArray();
		for (ProfileApi.Entry p : result.profiles()) {
			if (p == entry) continue;
			JsonObject e = new JsonObject();
			e.addProperty("id", p.id());
			e.addProperty("name", p.name());
			e.addProperty("selected", p.selected());
			others.add(e);
		}
		o.add("otherProfiles", others);
		return o;
	}

	private static JsonObject summary(ProfileView v, JsonObject member) {
		JsonObject s = new JsonObject();
		s.addProperty("skyblockLevel", round(v.sbLevel));
		s.addProperty("purse", Math.round(v.purse));
		s.addProperty("bank", Math.round(v.bank));
		s.addProperty("skillAverage", round(v.skillAverage));

		JsonArray skills = new JsonArray();
		for (ProfileView.Skill sk : v.skills) {
			JsonObject o = level(sk.name(), sk.level(), sk.xp());
			o.addProperty("countsForAverage", sk.counts());
			skills.add(o);
		}
		s.add("skills", skills);

		JsonObject dungeons = new JsonObject();
		dungeons.add("catacombs", level("Catacombs", v.catacombs, v.catacombsXp));
		dungeons.addProperty("selectedClass", v.selectedClass.isEmpty() ? null : ProfileView.pretty(v.selectedClass));
		JsonArray classes = new JsonArray();
		double classSum = 0;
		for (ProfileView.Named c : v.classes) {
			classes.add(level(c.name(), c.level(), c.xp()));
			classSum += c.level().fractional();
		}
		dungeons.add("classes", classes);
		dungeons.addProperty("classAverage", v.classes.isEmpty() ? 0 : round(classSum / v.classes.size()));
		s.add("dungeons", dungeons);

		JsonArray slayers = new JsonArray();
		JsonObject bosses = obj(obj(member, "slayer"), "slayer_bosses");
		String[] keys = {"zombie", "spider", "wolf", "enderman", "blaze", "vampire"};
		for (int i = 0; i < v.slayers.size(); i++) {
			ProfileView.Named sl = v.slayers.get(i);
			JsonObject o = level(sl.name(), sl.level(), sl.xp());
			if (i < keys.length) {
				o.addProperty("key", keys[i]);
				JsonObject boss = obj(bosses, keys[i]);
				JsonObject kills = new JsonObject();
				if (boss != null) {
					for (int t = 0; t < 5; t++) {
						double n = ProfileApi.num(boss, "boss_kills_tier_" + t);
						if (n > 0) kills.addProperty("T" + (t + 1), (long) n);
					}
				}
				o.add("bossKills", kills);
			}
			slayers.add(o);
		}
		s.add("slayers", slayers);

		JsonObject nw = new JsonObject();
		nw.addProperty("total", Math.round(v.networth));
		JsonObject sections = new JsonObject();
		for (ProfileView.Section sec : v.networthSections) sections.addProperty(sec.name(), Math.round(sec.value()));
		nw.add("sections", sections);
		JsonArray top = new JsonArray();
		for (ProfileView.Top t : v.topItems) {
			JsonObject o = new JsonObject();
			o.addProperty("name", t.name());
			o.addProperty("value", Math.round(t.value()));
			top.add(o);
		}
		nw.add("topItems", top);
		nw.addProperty("note", "Estimate. Sacks, storage not in the API, museum and co-op items are not included.");
		s.add("networth", nw);
		s.addProperty("inventoryApiEnabled", v.inventoryApi);
		return s;
	}

	private static JsonObject level(String name, Levels.Level lv, double xp) {
		JsonObject o = new JsonObject();
		o.addProperty("name", name);
		o.addProperty("level", lv.level());
		o.addProperty("progress", round(lv.progress()));
		o.addProperty("xp", Math.round(xp));
		o.addProperty("xpIntoLevel", Math.round(lv.into()));
		o.addProperty("xpForNextLevel", Math.round(lv.need()));
		o.addProperty("maxed", lv.need() <= 0);
		return o;
	}

	private static JsonObject gear(ProfileView v, JsonObject member) {
		JsonObject g = new JsonObject();
		g.add("armor", named(v.items.getOrDefault("Armor", List.of()), ARMOR_SLOTS));
		g.add("equipment", named(v.items.getOrDefault("Equipment", List.of()), EQUIPMENT_SLOTS));

		JsonObject wardrobe = new JsonObject();
		double eq = ProfileApi.num(obj(member, "inventory"), "wardrobe_equipped_slot");
		int equipped = eq > 0 ? (int) eq : -1;
		wardrobe.addProperty("equippedSet", equipped > 0 ? equipped : null);
		wardrobe.addProperty("note", "Sets are numbered like in game. The worn set's pieces are in gear.armor, so that set shows empty here.");
		JsonArray sets = new JsonArray();
		List<ItemStack> all = v.items.getOrDefault("Wardrobe", List.of());
		for (int page = 0; page * 36 < all.size(); page++) {
			for (int col = 0; col < 9; col++) {
				JsonObject set = new JsonObject();
				int number = page * 9 + col + 1;
				set.addProperty("set", number);
				set.addProperty("equipped", number == equipped);
				boolean any = false;
				for (int r = 0; r < 4; r++) {
					int idx = page * 36 + r * 9 + col;
					ItemStack s = idx < all.size() ? all.get(idx) : ItemStack.EMPTY;
					set.add(WARDROBE_ROWS[r], s.isEmpty() ? null : item(s, -1));
					any |= !s.isEmpty();
				}
				if (any || number == equipped) sets.add(set);
			}
		}
		wardrobe.add("sets", sets);
		g.add("wardrobe", wardrobe);
		return g;
	}

	private static JsonObject named(List<ItemStack> stacks, String[] names) {
		JsonObject o = new JsonObject();
		for (int i = 0; i < names.length; i++) {
			ItemStack s = i < stacks.size() ? stacks.get(i) : ItemStack.EMPTY;
			o.add(names[i], s.isEmpty() ? null : item(s, -1));
		}
		for (int i = names.length; i < stacks.size(); i++) if (!stacks.get(i).isEmpty()) o.add("slot" + i, item(stacks.get(i), -1));
		return o;
	}

	private static JsonObject inventories(ProfileView v) {
		JsonObject o = new JsonObject();
		o.add("inventory", slots(v.items.get("Inventory")));
		o.add("enderChest", slots(v.items.get("Ender Chest")));
		o.add("personalVault", slots(v.items.get("Vault")));
		o.add("accessoryBag", slots(v.items.get("Accessories")));
		JsonObject packs = new JsonObject();
		for (var e : v.backpacks.entrySet()) packs.add(e.getKey(), slots(e.getValue()));
		o.add("backpacks", packs);
		return o;
	}

	/** Non-empty stacks with their slot index; null when the section is missing (API off or never opened). */
	private static JsonArray slots(List<ItemStack> stacks) {
		if (stacks == null) return null;
		JsonArray a = new JsonArray();
		for (int i = 0; i < stacks.size(); i++) if (!stacks.get(i).isEmpty()) a.add(item(stacks.get(i), i));
		return a;
	}

	private static JsonObject item(ItemStack s, int slot) {
		return item(s, slot, 0);
	}

	/** {@code depth} counts bags inside items; past the limit nested contents are left out. */
	private static JsonObject item(ItemStack s, int slot, int depth) {
		JsonObject o = new JsonObject();
		if (slot >= 0) o.addProperty("slot", slot);
		o.addProperty("name", TextUtil.strip(s.getHoverName().getString()));
		SkyBlockItem sb = SkyBlockItem.of(s);
		o.addProperty("id", sb == null ? null : sb.id());
		o.addProperty("count", s.getCount());
		if (sb != null) {
			if (sb.rarity() != Rarity.UNKNOWN) o.addProperty("rarity", sb.rarity().name());
			if (sb.hasReforge()) o.addProperty("reforge", sb.reforge());
			if (sb.stars() > 0) o.addProperty("stars", sb.stars());
			if (sb.recombobulated()) o.addProperty("recombobulated", true);
			if (sb.hotPotatoBooks() > 0) o.addProperty("hotPotatoBooks", sb.hotPotatoBooks());
			if (!sb.enchants().isEmpty()) {
				JsonObject ench = new JsonObject();
				sb.enchants().forEach(ench::addProperty);
				o.add("enchants", ench);
			}
		}
		ItemValue.Estimate est = ItemValue.estimate(s);
		if (est != null && est.total() > 0) o.addProperty("estimatedValue", Math.round(est.total()));
		ItemLore lore = s.get(DataComponents.LORE);
		if (lore != null) {
			JsonArray lines = new JsonArray();
			for (Component c : lore.lines()) lines.add(TextUtil.strip(c.getString()));
			o.add("lore", lines);
		}
		CompoundTag attrs = SkyBlockItem.attributes(s);
		if (attrs != null) {
			attrs.remove("enchantments"); // already above
			attrs.remove("timestamp");
			o.add("attributes", nbt(attrs, depth));
		}
		return o;
	}

	private static JsonArray pets(ProfileView v) {
		JsonArray a = new JsonArray();
		for (ProfileView.Pet p : v.pets) {
			PetInfo.Detail d = p.detail();
			JsonObject o = new JsonObject();
			o.addProperty("type", p.type());
			o.addProperty("name", TextUtil.strip(d.name()));
			o.addProperty("tier", d.tier());
			o.addProperty("baseTier", p.tier());
			o.addProperty("level", d.level());
			o.addProperty("maxLevel", d.maxLevel());
			o.addProperty("progress", round(d.progress()));
			o.addProperty("xp", Math.round(p.exp()));
			o.addProperty("active", p.active());
			o.addProperty("heldItem", p.held().isEmpty() ? null : p.held());
			if (d.heldName() != null && !d.heldName().isEmpty()) o.addProperty("heldItemName", TextUtil.strip(d.heldName()));
			o.addProperty("candyUsed", p.candy());
			if (p.value() > 0) o.addProperty("estimatedValue", Math.round(p.value()));
			JsonObject stats = new JsonObject();
			d.stats().forEach(stats::addProperty);
			o.add("stats", stats);
			JsonArray lore = new JsonArray();
			for (String line : d.lore()) lore.add(TextUtil.strip(line));
			o.add("lore", lore);
			a.add(o);
		}
		return a;
	}

	private static JsonObject pages(ProfileView v, JsonObject garden, JsonObject museum, String undashed) {
		JsonObject o = new JsonObject();
		for (var e : v.pages.entrySet()) o.add(e.getKey(), groups(e.getValue()));
		if (garden != null) o.add("garden", groups(ProfilePages.garden(garden)));
		if (museum != null) o.add("museum", groups(ProfilePages.museum(museum, undashed)));
		return o;
	}

	private static JsonObject groups(List<ProfilePages.Group> groups) {
		JsonObject o = new JsonObject();
		for (ProfilePages.Group g : groups) {
			JsonObject rows = new JsonObject();
			for (ProfilePages.Row r : g.rows()) rows.addProperty(r.label(), r.value());
			o.add(g.title(), rows);
		}
		return o;
	}

	// ---------------------------------------------------------------- raw data

	/**
	 * Walks the raw API JSON and replaces every inventory blob ({@code {"type": 0, "data": "<base64>"}}) with its
	 * decoded items, or with a pointer when the same items are already exported above.
	 */
	private static JsonElement decodeBlobs(JsonElement el, String path) {
		if (el instanceof JsonObject o) {
			if (o.get("data") instanceof JsonPrimitive p && p.isString() && o.has("type")) {
				String pointer = path.startsWith("inventory.backpack_contents.") ? "inventories.backpacks" : DECODED_ELSEWHERE.get(path);
				if (pointer != null) return new JsonPrimitive("see " + pointer);
				List<ItemStack> items = ItemDecoder.decode(p.getAsString());
				return slots(items);
			}
			for (String k : List.copyOf(o.keySet())) o.add(k, decodeBlobs(o.get(k), path.isEmpty() ? k : path + "." + k));
			return o;
		}
		if (el instanceof JsonArray a) {
			for (int i = 0; i < a.size(); i++) a.set(i, decodeBlobs(a.get(i), path));
			return a;
		}
		return el;
	}

	/**
	 * NBT to JSON. Byte arrays are usually nested inventories (new year cake bags, backpack items, ...): those are
	 * decoded to items, anything else becomes a size note instead of thousands of numbers.
	 */
	private static JsonElement nbt(Tag tag, int depth) {
		if (tag instanceof CompoundTag c) {
			JsonObject o = new JsonObject();
			for (String k : c.keySet()) o.add(k, nbt(c.get(k), depth));
			return o;
		}
		if (tag instanceof ListTag l) {
			JsonArray a = new JsonArray();
			for (Tag t : l) a.add(nbt(t, depth));
			return a;
		}
		if (tag instanceof ByteArrayTag b) {
			List<ItemStack> items = depth < 2 ? ItemDecoder.decodeRaw(b.getAsByteArray()) : null;
			if (items == null) return new JsonPrimitive("<" + b.size() + " bytes>");
			JsonArray a = new JsonArray();
			for (int i = 0; i < items.size(); i++) if (!items.get(i).isEmpty()) a.add(item(items.get(i), i, depth + 1));
			return a;
		}
		return NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, tag);
	}

	private static double round(double d) {
		return Math.round(d * 1000) / 1000.0;
	}
}
