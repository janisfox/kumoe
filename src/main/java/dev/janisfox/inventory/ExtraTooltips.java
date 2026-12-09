package dev.janisfox.inventory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.storage.StorageCache;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/**
 * Extra tooltip lines read from item data: museum donation status, dungeon item quality and floor, dye color, prehistoric
 * egg progress, Midas bid and compactor / deletor contents. Every line is separately switchable; none of them needs a
 * network request.
 */
public final class ExtraTooltips {
	public static final Feature EXTRA = Features.register(new Feature("inventory.extra_tooltips", Category.INVENTORY, "Extra tooltip lines")
		.description("Adds lines from hidden item data: museum status, dungeon quality, dye color, prehistoric egg blocks walked, Midas bid, compactor contents."));
	public static final BoolSetting MUSEUM = Settings.register(
		new BoolSetting("inventory.extra_tooltips.museum", Category.INVENTORY, "Museum donated", true)
			.description("Says whether an item of this type is in your remembered museum (open the museum menus once).").parent(EXTRA));
	public static final BoolSetting QUALITY = Settings.register(
		new BoolSetting("inventory.extra_tooltips.quality", Category.INVENTORY, "Dungeon quality and floor", true).parent(EXTRA));
	public static final BoolSetting DYE = Settings.register(
		new BoolSetting("inventory.extra_tooltips.dye", Category.INVENTORY, "Dye color", true).parent(EXTRA));
	public static final BoolSetting EGG = Settings.register(
		new BoolSetting("inventory.extra_tooltips.egg", Category.INVENTORY, "Prehistoric egg blocks walked", true).parent(EXTRA));

	public static final BoolSetting MIDAS = Settings.register(
		new BoolSetting("inventory.extra_tooltips.midas", Category.INVENTORY, "Midas bid", true)
			.description("Midas' Sword / Staff: coins paid so far (winning bid plus added coins) and what is left to the maximum.").parent(EXTRA));

	public static final BoolSetting MISSING_ENCHANTS = Settings.register(
		new BoolSetting("inventory.extra_tooltips.missing_enchants", Category.INVENTORY, "Missing enchantments", true)
			.description("Enchantments the item could still get (from the item repo). The count is always shown, the names while Shift is held.").parent(EXTRA));
	public static final BoolSetting OBTAINED = Settings.register(
		new BoolSetting("inventory.extra_tooltips.obtained", Category.INVENTORY, "Date obtained", false)
			.description("When the item was created, from its hidden timestamp.").parent(EXTRA));

	public static final BoolSetting COMPACTOR = Settings.register(
		new BoolSetting("inventory.extra_tooltips.compactor", Category.INVENTORY, "Compactor / deletor contents", true)
			.description("Personal Compactor and Personal Deletor: the items each slot is set to, read from the item data.").parent(EXTRA));

	/** Item data keys of compactor / deletor slots: {@code personal_compact_0}, {@code personal_deletor_3}. */
	private static final Pattern PERSONAL_SLOT = Patterns.compile("inventory.ExtraTooltips.PERSONAL_SLOT", "^personal_(?:compact|compactor|deletor)_(\\d+)$");
	private static final int MAX_LISTED = 12;

	// Example: "255:0:128" (the `color` attribute of dyed leather armor, r:g:b)
	private static final Pattern COLOR = Patterns.compile("inventory.ExtraTooltips.COLOR", "^(\\d{1,3}):(\\d{1,3}):(\\d{1,3})$");

	private static Set<String> museumIds = Set.of();
	private static boolean museumDirty = true;

	private ExtraTooltips() {}

	public static void init() {
		StorageCache.onUpdate(key -> {
			if (key.startsWith("museum")) museumDirty = true;
		});
		Safe.tooltip((stack, context, flag, lines) -> {
			if (!EXTRA.isEnabled() || !SkyBlock.inSkyBlock()) return;
			SkyBlockItem sb = SkyBlockItem.of(stack);
			if (sb == null) return;
			List<Component> extra = lines(sb);
			if (MISSING_ENCHANTS.get() && !sb.enchants().isEmpty()) {
				List<String> missing = MissingEnchants.missing(sb, stack);
				if (!missing.isEmpty()) {
					Theme t = Theme.current;
					if (extra.isEmpty()) extra = new ArrayList<>(2);
					boolean shift = net.minecraft.client.Minecraft.getInstance().hasShiftDown();
					extra.add(Component.literal("Missing enchantments: " + missing.size() + (shift ? "" : " (Shift)")).withColor(t.textMuted()));
					if (shift) extra.addAll(MissingEnchants.lines(missing, t.textMuted(), 42));
				}
			}
			if (!extra.isEmpty()) lines.addAll(extra);
		});
	}

	private static List<Component> lines(SkyBlockItem sb) {
		List<Component> out = new ArrayList<>(3);
		Theme t = Theme.current;
		CompoundTag d = sb.data();
		if (QUALITY.get() && d.contains("baseStatBoostPercentage")) {
			int q = d.getIntOr("baseStatBoostPercentage", 0);
			int floor = d.getIntOr("item_tier", -1);
			String text = "Dungeon quality: " + q + "/50" + (floor >= 0 ? " (floor " + floor + ")" : "");
			out.add(Component.literal(text).withColor(t.textMuted()));
		}
		if (DYE.get()) {
			String color = d.getStringOr("color", "");
			Matcher m = COLOR.matcher(color);
			if (m.matches()) {
				int rgb = (clamp(m.group(1)) << 16) | (clamp(m.group(2)) << 8) | clamp(m.group(3));
				out.add(Component.literal(String.format(Locale.ROOT, "Dye color: #%06X", rgb)).withColor(t.textMuted()));
			}
		}
		if (EGG.get() && d.contains("blocks_walked")) {
			out.add(Component.literal("Blocks walked: " + d.getIntOr("blocks_walked", 0)).withColor(t.textMuted()));
		}
		if (MIDAS.get() && (sb.id().equals("MIDAS_SWORD") || sb.id().equals("MIDAS_STAFF")) && d.contains("winning_bid")) {
			long paid = d.getLongOr("winning_bid", 0) + d.getLongOr("additional_coins", 0);
			long max = sb.id().equals("MIDAS_STAFF") ? 100_000_000L : 50_000_000L;
			String text = "Midas bid: " + TextUtil.formatCoinsShort(paid) + " / " + TextUtil.formatCoinsShort(max);
			out.add(Component.literal(text).withColor(paid >= max ? t.success() : t.textMuted()));
		}
		if (COMPACTOR.get() && (sb.id().startsWith("PERSONAL_COMPACTOR") || sb.id().startsWith("PERSONAL_DELETOR"))) {
			personalSlots(d, out, t);
		}
		if (OBTAINED.get()) {
			String when = obtained(d);
			if (when != null) out.add(Component.literal("Obtained: " + when).withColor(t.textMuted()));
		}
		if (MUSEUM.get() && museumIds().contains(sb.id())) {
			out.add(Component.literal("In your museum").withColor(t.success()));
		}
		return out;
	}

	/** Lists the configured items of a Personal Compactor / Deletor in slot order, one line each. */
	private static void personalSlots(CompoundTag d, List<Component> out, Theme t) {
		TreeMap<Integer, String> slots = new TreeMap<>();
		for (String key : d.keySet()) {
			Matcher m = PERSONAL_SLOT.matcher(key);
			if (!m.matches()) continue;
			String id = d.getStringOr(key, "");
			if (!id.isEmpty()) slots.put(Integer.parseInt(m.group(1)), id);
		}
		if (slots.isEmpty()) {
			out.add(Component.literal("No items set").withColor(t.textMuted()));
			return;
		}
		out.add(Component.literal("Set to:").withColor(t.textMuted()));
		int shown = 0;
		for (String id : slots.values()) {
			if (shown++ == MAX_LISTED) {
				out.add(Component.literal(" ... and " + (slots.size() - MAX_LISTED) + " more").withColor(t.textMuted()));
				break;
			}
			out.add(Component.literal(" " + RepoItems.displayName(id)).withColor(t.text()));
		}
	}

	/**
	 * Creation date from the {@code timestamp} attribute: epoch milliseconds on newer items, a text date such as
	 * {@code "6/14/20 3:12 PM"} on old ones (shown as is).
	 */
	private static String obtained(CompoundTag d) {
		long ms = d.getLongOr("timestamp", 0);
		if (ms > 1_000_000_000_000L) {
			java.time.LocalDate date = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
			long days = java.time.temporal.ChronoUnit.DAYS.between(date, java.time.LocalDate.now());
			String ago = days >= 365 ? (days / 365) + "y " + (days % 365 / 30) + "mo ago" : days >= 30 ? (days / 30) + "mo ago" : days + "d ago";
			return date + " (" + ago + ")";
		}
		String text = d.getStringOr("timestamp", "");
		return text.isEmpty() ? null : text;
	}

	private static int clamp(String s) {
		return Math.min(255, Integer.parseInt(s));
	}

	private static Set<String> museumIds() {
		if (!museumDirty) return museumIds;
		museumDirty = false;
		Set<String> ids = new HashSet<>();
		for (Map.Entry<String, StorageCache.Snapshot> e : StorageCache.menus().entrySet()) {
			if (!e.getKey().startsWith("museum")) continue;
			for (StorageCache.Entry item : e.getValue().items) if (!item.id.isEmpty()) ids.add(item.id);
		}
		museumIds = ids;
		return ids;
	}
}
