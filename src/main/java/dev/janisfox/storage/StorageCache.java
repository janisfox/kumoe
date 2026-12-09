package dev.janisfox.storage;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import dev.janisfox.Kumoe;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.inventory.Slot;

/**
 * Remembers what is in the storage menus of the current profile: backpacks, ender chest pages, sacks, wardrobe,
 * accessory bag, pets menu, personal vault and museum. While one of these menus is open its items are snapshotted
 * (every {@value #CHECK_TICKS} ticks, when the content changed, and when it closes) into a per-profile
 * {@link DataStore} with the time of the snapshot, so they can be searched and valued later without opening the menu.
 *
 * <p>Menu titles are matched by the patterns below (written from memory, unknown menus are simply not stored). Item
 * stacks are persisted with Minecraft's item codec, so they come back with their full lore and SkyBlock data.
 *
 * <p>Read on the client thread. {@link #find} and {@link #all} decode stacks and need a loaded world.
 */
public final class StorageCache {
	private static final int CHECK_TICKS = 10;

	// Example: "Ender Chest (3/9)"
	private static final Pattern ENDER_CHEST = Patterns.compile("storage.StorageCache.ENDER_CHEST", "^Ender Chest \\((\\d+)/\\d+\\)$");
	// Example: "Jumbo Backpack (Slot #4)" / "Large Backpack (Slot #1)"
	private static final Pattern BACKPACK = Patterns.compile("storage.StorageCache.BACKPACK", "^.*Backpack \\(Slot #(\\d+)\\)$");
	// Example: "Wardrobe (2/2)"
	private static final Pattern WARDROBE = Patterns.compile("storage.StorageCache.WARDROBE", "^Wardrobe \\((\\d+)/\\d+\\)$");
	// Example: "Accessory Bag (1/3)"
	private static final Pattern ACCESSORY_BAG = Patterns.compile("storage.StorageCache.ACCESSORY_BAG", "^Accessory Bag(?: \\((\\d+)/\\d+\\))?$");
	// Example: "Pets (1/4)" or "Pets"
	private static final Pattern PETS = Patterns.compile("storage.StorageCache.PETS", "^Pets(?: \\((\\d+)/\\d+\\))?$");
	// Example: "Personal Vault"
	private static final Pattern VAULT = Patterns.compile("storage.StorageCache.VAULT", "^Personal Vault$");
	// Examples: "Your Museum", "Museum Weapons"
	private static final Pattern MUSEUM = Patterns.compile("storage.StorageCache.MUSEUM", "^(?:Your )?Museum(?: .*)?$");
	// Example: "Forge" (the items being forged, with their lore)
	private static final Pattern FORGE = Patterns.compile("storage.StorageCache.FORGE", "^(?:The )?Forge$");
	// Examples: "Chest", "Large Chest" (a chest you placed on your island; keyed by its position)
	private static final Pattern ISLAND_CHEST = Patterns.compile("storage.StorageCache.ISLAND_CHEST", "^(?:Large )?Chest$");
	// Examples: "Mining Sack", "Enchanted Agronomy Sack" (not "Sack of Sacks")
	private static final Pattern SACK = Patterns.compile("storage.StorageCache.SACK", "^(?!Sack of Sacks).*\\bSack$");
	// Example (sack item lore): "Stored: 12,345/20,000" or "Stored: 1.2M/2.4M"
	private static final Pattern STORED = Patterns.compile("storage.StorageCache.STORED", "^Stored: ([\\d,.]+[kKmMbB]?)(?:/.*)?$");
	private static final List<String> NAV_NAMES = List.of("next page", "previous page", "go back", "close", "back", "sort", "sack of sacks");

	/** One remembered item. {@code stored} is the sack amount ({@code Stored:} lore) or the stack size. */
	public static final class Entry {
		public int slot;
		public int count;
		public String id = "";
		public String name = "";
		public long stored;
		JsonElement stack;
		transient ItemStack decoded;
	}

	/** Contents of one menu at {@link #time}. */
	public static final class Snapshot {
		public String title = "";
		public long time;
		public List<Entry> items = new ArrayList<>();
	}

	public static final class Data {
		public Map<String, Snapshot> menus = new LinkedHashMap<>();
	}

	/** An item found by {@link #find}. */
	public record Found(String menu, String title, int slot, ItemStack stack, long time) {}

	private static final DataStore<Data> STORE = DataStore.ofProfile("storage", Data.class, Data::new);
	private static final List<Consumer<String>> LISTENERS = new CopyOnWriteArrayList<>();
	private static int ticks;
	private static int lastSignature;
	private static String lastKey = "";
	/** Key of the island chest that is open now ({@code chest:x,y,z}), empty if none. */
	private static String chestKey = "";

	private StorageCache() {}

	public static void init() {
		Safe.endTick(mc -> {
			if (++ticks < CHECK_TICKS) return;
			ticks = 0;
			if (mc.gui.screen() instanceof AbstractContainerScreen<?> screen) {
				try {
					snapshot(screen, false);
				} catch (RuntimeException e) {
					Kumoe.LOGGER.warn("Storage snapshot failed", e);
				}
			} else {
				lastKey = "";
			}
		});
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			chestKey = "";
			if (SkyBlock.isOn(Island.PRIVATE_ISLAND) && ISLAND_CHEST.matcher(ContainerHooks.title(container)).matches()
				&& client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
				BlockPos pos = hit.getBlockPos();
				chestKey = "chest:" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
			}
			ScreenEvents.remove(screen).register(s -> {
				try {
					snapshot(container, true);
				} catch (RuntimeException e) {
					Kumoe.LOGGER.warn("Storage snapshot failed", e);
				}
			});
		});
	}

	// ---------------------------------------------------------------- queries

	/** Every remembered menu, key to snapshot (keys like {@code enderchest:2}, {@code backpack:1}, {@code sack:Mining Sack}). */
	public static Map<String, Snapshot> menus() {
		return STORE.get().menus;
	}

	/** Every remembered item. */
	public static List<Found> all() {
		return find(s -> true);
	}

	/** Remembered items matching {@code filter}. The stacks are copies. */
	public static List<Found> find(Predicate<ItemStack> filter) {
		List<Found> out = new ArrayList<>();
		for (Map.Entry<String, Snapshot> menu : menus().entrySet()) {
			Snapshot snap = menu.getValue();
			for (Entry e : snap.items) {
				ItemStack stack = decode(e);
				if (stack != null && !stack.isEmpty() && filter.test(stack)) {
					out.add(new Found(menu.getKey(), snap.title, e.slot, stack.copy(), snap.time));
				}
			}
		}
		return out;
	}

	/** Total amount of {@code skyBlockId} stored in the remembered sacks (0 if the sacks were never opened). */
	public static long sack(String skyBlockId) {
		long sum = 0;
		for (Map.Entry<String, Snapshot> menu : menus().entrySet()) {
			if (!menu.getKey().startsWith("sack:")) continue;
			for (Entry e : menu.getValue().items) if (skyBlockId.equals(e.id)) sum += e.stored;
		}
		return sum;
	}

	/** When {@code menuKey} was last seen (epoch millis), or 0. */
	public static long lastUpdated(String menuKey) {
		Snapshot s = menus().get(menuKey);
		return s == null ? 0 : s.time;
	}

	/** Called on the client thread with the menu key after a menu was (re)snapshotted. */
	public static void onUpdate(Consumer<String> listener) {
		LISTENERS.add(listener);
	}

	// ---------------------------------------------------------------- snapshot

	/** Maps a menu title to a storage key, or null if it is not a storage menu. */
	static String keyFor(String title) {
		Matcher m;
		if ((m = ENDER_CHEST.matcher(title)).matches()) return "enderchest:" + m.group(1);
		if ((m = BACKPACK.matcher(title)).matches()) return "backpack:" + m.group(1);
		if ((m = WARDROBE.matcher(title)).matches()) return "wardrobe:" + m.group(1);
		if ((m = ACCESSORY_BAG.matcher(title)).matches()) return "accessory:" + (m.group(1) == null ? "1" : m.group(1));
		if ((m = PETS.matcher(title)).matches()) return "pets:" + (m.group(1) == null ? "1" : m.group(1));
		if (VAULT.matcher(title).matches()) return "vault";
		if (MUSEUM.matcher(title).matches()) return "museum:" + title;
		if (SACK.matcher(title).matches()) return "sack:" + title;
		if (FORGE.matcher(title).matches()) return "forge";
		return null;
	}

	private static void snapshot(AbstractContainerScreen<?> screen, boolean closing) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		String title = ContainerHooks.title(screen);
		String key = keyFor(title);
		if (key == null && !chestKey.isEmpty() && ISLAND_CHEST.matcher(title).matches()) {
			key = chestKey;
			title = "Island chest (" + key.substring("chest:".length()) + ")";
		}
		if (key == null) return;

		List<Slot> slots = ContainerHooks.containerSlots(screen);
		int signature = 1;
		for (Slot slot : slots) {
			ItemStack s = slot.getItem();
			signature = signature * 31 + (s.isEmpty() ? 0 : s.getCount() * 7 + s.getHoverName().getString().hashCode());
		}
		if (!closing && key.equals(lastKey) && signature == lastSignature) return;
		lastKey = key;
		lastSignature = signature;

		Snapshot snap = new Snapshot();
		snap.title = title;
		snap.time = System.currentTimeMillis();
		RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, mc.level.registryAccess());
		boolean sack = key.startsWith("sack:");
		for (Slot slot : slots) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty() || isFiller(stack)) continue;
			Entry e = new Entry();
			e.slot = slot.index;
			e.count = stack.getCount();
			e.name = TextUtil.strip(stack.getHoverName().getString()).strip();
			SkyBlockItem sb = SkyBlockItem.of(stack);
			e.id = sb != null ? sb.id() : "";
			e.stored = stack.getCount();
			if (sack) {
				if (e.id.isEmpty()) {
					RepoItems.Item byName = RepoItems.byName(e.name);
					if (byName != null) e.id = byName.id();
				}
				long stored = storedAmount(stack);
				if (stored < 0) continue; // not an item of the sack (e.g. a menu button)
				e.stored = stored;
			}
			e.stack = ItemStack.OPTIONAL_CODEC.encodeStart(ops, stack).result().orElse(null);
			if (e.stack == null) continue;
			snap.items.add(e);
		}
		STORE.get().menus.put(key, snap);
		STORE.markDirty();
		for (Consumer<String> l : LISTENERS) {
			try {
				l.accept(key);
			} catch (RuntimeException ex) {
				Kumoe.LOGGER.error("Storage listener failed", ex);
			}
		}
	}

	/** Filler panes and navigation buttons are not stored items. */
	private static boolean isFiller(ItemStack stack) {
		String name = TextUtil.strip(stack.getHoverName().getString()).strip().toLowerCase(Locale.ROOT);
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		if (path.endsWith("glass_pane") && name.isEmpty()) return true;
		if (path.equals("barrier") || path.equals("arrow")) return true;
		return NAV_NAMES.contains(name);
	}

	/** Amount from the {@code Stored:} lore line of a sack item, or -1 if there is none. */
	private static long storedAmount(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return -1;
		for (var line : lore.lines()) {
			Matcher m = STORED.matcher(TextUtil.strip(line.getString()).strip());
			if (m.matches()) {
				double v = TextUtil.parseNumber(m.group(1));
				if (!Double.isNaN(v)) return Math.round(v);
			}
		}
		return -1;
	}

	private static ItemStack decode(Entry e) {
		if (e.decoded != null) return e.decoded;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || e.stack == null) return null;
		RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, mc.level.registryAccess());
		e.decoded = ItemStack.OPTIONAL_CODEC.parse(ops, e.stack).result().orElse(null);
		return e.decoded;
	}
}
