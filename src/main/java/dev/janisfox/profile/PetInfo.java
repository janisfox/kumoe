package dev.janisfox.profile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.repo.RepoConstants;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Pet stats and abilities at a given level, the way NEU shows them: the repo's pet item ({@code TYPE;tierIndex}) has
 * a lore template with placeholders ({@code {LVL}}, stat names like {@code {STRENGTH}}, ability numbers {@code {0}},
 * {@code {1}}, ...) and {@code constants/petnums.json} has the values at level 1 and level 100, which are interpolated
 * linearly. Dragons that level to 200 use {@code stats_levelling_curve} ({@code "101:200:1"}: values scale between
 * levels 101 and 200).
 *
 * <p>A Tier Boost held item raises the rarity by one, like in game.
 */
public final class PetInfo {
	public static final String[] TIERS = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};
	private static final Pattern PLACEHOLDER = Patterns.compile("profile.PetInfo.PLACEHOLDER", "\\{([A-Z0-9_]+)}");
	private static final String TIER_BOOST = "PET_ITEM_TIER_BOOST";

	/**
	 * Everything the pet views show.
	 *
	 * @param name     display name with color, e.g. {@code §6Ender Dragon}
	 * @param tier     effective rarity (after Tier Boost)
	 * @param level    level (1..100, or 200 for dragons)
	 * @param maxLevel highest level of this pet
	 * @param progress 0..1 towards the next level, 1 when maxed
	 * @param stats    stat name to value, e.g. {@code Strength -> +50}
	 * @param lore     filled-in lore lines (formatting codes), without the "Right-click to add" footer
	 * @param icon     skull with the pet's texture, lore and name set
	 */
	public record Detail(String name, String tier, int level, int maxLevel, double progress, double xpInto, double xpNeed,
		Map<String, String> stats, List<String> lore, ItemStack icon, String heldName, List<String> heldLore) {}

	private PetInfo() {}

	public static int tierIndex(String tier) {
		for (int i = 0; i < TIERS.length; i++) if (TIERS[i].equalsIgnoreCase(tier)) return i;
		return 0;
	}

	/** Builds the detail of one pet. Works with whatever the repo has; missing data just leaves stats empty. */
	public static Detail describe(String type, String tier, double exp, String held, String skin) {
		int ti = tierIndex(tier);
		if (TIER_BOOST.equals(held)) ti = Math.min(TIERS.length - 1, ti + 1);
		String effTier = TIERS[ti];

		// ---- level (dragons have 100 extra levels of a custom table)
		JsonObject custom = obj(obj(RepoConstants.json("pets"), "custom_pet_leveling"), type);
		int maxLevel = custom != null && custom.has("max_level") ? custom.get("max_level").getAsInt() : 100;
		long[] steps = Levels.PET;
		if (custom != null && custom.get("pet_levels") instanceof JsonArray extra) {
			steps = new long[Levels.PET.length + extra.size()];
			System.arraycopy(Levels.PET, 0, steps, 0, Levels.PET.length);
			for (int i = 0; i < extra.size(); i++) steps[Levels.PET.length + i] = extra.get(i).getAsLong();
		}
		Levels.Level lv = Levels.compute(exp, steps, Levels.petOffset(effTier), maxLevel - 1, 0);
		int level = Math.min(maxLevel, lv.level() + 1);

		// ---- interpolated numbers
		JsonObject nums = obj(obj(RepoConstants.json("petnums"), type), effTier);
		java.util.LinkedHashMap<String, Double> statNums = new java.util.LinkedHashMap<>();
		List<Double> otherNums = new ArrayList<>();
		if (nums != null) {
			JsonObject min = obj(nums, "1"), max = obj(nums, "100");
			double frac = (level - 1) / 99.0;
			if (nums.has("stats_levelling_curve")) {
				String[] c = nums.get("stats_levelling_curve").getAsString().split(":");
				try {
					int from = Integer.parseInt(c[0]), to = Integer.parseInt(c[1]);
					frac = level < from ? 0 : (level - from) / (double) Math.max(1, to - from);
				} catch (RuntimeException ignored) {
					// malformed curve: keep the linear 1..100 mix
				}
			}
			frac = Math.clamp(frac, 0, 1);
			if (min != null && max != null) {
				JsonObject s0 = obj(min, "statNums"), s1 = obj(max, "statNums");
				if (s0 != null && s1 != null) {
					for (String k : s1.keySet()) {
						double a = s0.has(k) ? s0.get(k).getAsDouble() : 0, b = s1.get(k).getAsDouble();
						statNums.put(k, a + (b - a) * frac);
					}
				}
				if (min.get("otherNums") instanceof JsonArray o0 && max.get("otherNums") instanceof JsonArray o1) {
					for (int i = 0; i < o1.size(); i++) {
						double a = i < o0.size() ? o0.get(i).getAsDouble() : 0, b = o1.get(i).getAsDouble();
						otherNums.add(a + (b - a) * frac);
					}
				}
			}
		}

		// ---- lore template of this (or the closest lower) rarity
		RepoItems.Item item = null;
		for (int i = ti; i >= 0 && item == null; i--) item = RepoItems.get(type + ";" + i);
		String name = (item == null ? "§f" + ProfileView.pretty(type) : stripLevel(item.rawName()));
		if (!name.startsWith("§")) name = "§f" + name;
		name = rarityColor(effTier) + TextUtil.strip(name);
		List<String> lore = new ArrayList<>();
		Map<String, String> stats = new java.util.LinkedHashMap<>();
		if (item != null) {
			for (String line : item.lore()) {
				String plain = TextUtil.strip(line);
				if (plain.startsWith("Right-click to add") || plain.startsWith("Right-click to convert")) continue;
				if (plain.endsWith(" PET") && plain.equals(plain.toUpperCase(Locale.ROOT))) {
					lore.add(rarityColor(effTier) + "§l" + effTier + " PET");
					continue;
				}
				String filled = fill(line, level, statNums, otherNums);
				lore.add(filled);
				Matcher m = PLACEHOLDER.matcher(line);
				if (m.find() && statNums.containsKey(m.group(1))) {
					String plainFilled = TextUtil.strip(filled);
					int colon = plainFilled.indexOf(':');
					if (colon > 0) stats.put(plainFilled.substring(0, colon).strip(), plainFilled.substring(colon + 1).strip());
				}
			}
			while (!lore.isEmpty() && TextUtil.strip(lore.getLast()).isBlank()) lore.removeLast();
		}
		if (stats.isEmpty()) {
			for (var e : statNums.entrySet()) stats.put(ProfileView.pretty(e.getKey()), "+" + format(e.getValue()));
		}

		String heldName = "";
		List<String> heldLore = List.of();
		if (held != null && !held.isEmpty()) {
			RepoItems.Item h = RepoItems.get(held);
			heldName = h == null ? "§a" + ProfileView.pretty(held.replace("PET_ITEM_", "")) : h.rawName();
			if (h != null) heldLore = heldEffect(h.lore());
		}

		String texture = item == null ? null : item.texture();
		if (skin != null && !skin.isEmpty()) {
			RepoItems.Item skinItem = RepoItems.get("PET_SKIN_" + skin);
			if (skinItem != null && skinItem.texture() != null) texture = skinItem.texture();
		}
		ItemStack icon = texture != null ? ItemDecoder.head(texture) : new ItemStack(net.minecraft.world.item.Items.BONE);
		icon.set(DataComponents.CUSTOM_NAME, ItemDecoder.legacy("§7[Lvl " + level + "] " + name));
		List<Component> tip = new ArrayList<>();
		for (String l : lore) tip.add(ItemDecoder.legacy(l));
		if (!heldName.isEmpty()) {
			tip.add(Component.empty());
			tip.add(ItemDecoder.legacy("§6Held Item: " + heldName));
		}
		icon.set(DataComponents.LORE, new ItemLore(tip));
		return new Detail(name, effTier, level, maxLevel, lv.progress(), lv.into(), lv.need(), stats, lore, icon, heldName, heldLore);
	}

	/** Removes the {@code §7[Lvl {LVL}] } prefix of the repo's pet names. */
	private static String stripLevel(String raw) {
		int i = raw.indexOf("] ");
		return i >= 0 && raw.contains("{LVL}") ? raw.substring(i + 2) : raw;
	}

	private static String fill(String line, int level, Map<String, Double> stats, List<Double> other) {
		Matcher m = PLACEHOLDER.matcher(line);
		StringBuilder sb = new StringBuilder();
		while (m.find()) {
			String key = m.group(1);
			String value;
			if (key.equals("LVL")) value = Integer.toString(level);
			else if (stats.containsKey(key)) value = format(stats.get(key));
			else if (key.chars().allMatch(Character::isDigit) && Integer.parseInt(key) < other.size()) value = format(other.get(Integer.parseInt(key)));
			else value = m.group(0);
			m.appendReplacement(sb, Matcher.quoteReplacement(value));
		}
		m.appendTail(sb);
		return sb.toString();
	}

	/** One decimal at most, no trailing {@code .0} (NEU style). */
	static String format(double v) {
		double r = Math.floor(v * 10 + 1e-6) / 10;
		return r == Math.rint(r) ? String.format(Locale.ROOT, "%,d", (long) r) : String.format(Locale.ROOT, "%,.1f", r);
	}

	/** The effect part of a pet item's lore: the lines between the generic pet-item blurb and the rarity footer. */
	private static List<String> heldEffect(List<String> lore) {
		List<String> out = new ArrayList<>();
		boolean skip = false;
		for (String l : lore) {
			String p = TextUtil.strip(l);
			if (p.startsWith("Pet Items can boost") || p.startsWith("Consumed on use")) {
				skip = true;
				continue;
			}
			if (skip) {
				if (p.isBlank()) skip = false;
				continue;
			}
			if (p.startsWith("Right-click") || p.endsWith("PET ITEM") || p.startsWith("The pet must be visible")) continue;
			out.add(l);
		}
		while (!out.isEmpty() && TextUtil.strip(out.getFirst()).isBlank()) out.removeFirst();
		while (!out.isEmpty() && TextUtil.strip(out.getLast()).isBlank()) out.removeLast();
		return out;
	}

	public static String rarityColor(String tier) {
		return switch (tier == null ? "" : tier.toUpperCase(Locale.ROOT)) {
			case "UNCOMMON" -> "§a";
			case "RARE" -> "§9";
			case "EPIC" -> "§5";
			case "LEGENDARY" -> "§6";
			case "MYTHIC" -> "§d";
			default -> "§f";
		};
	}

	private static JsonObject obj(JsonElement e, String key) {
		if (!(e instanceof JsonObject o)) return null;
		return o.get(key) instanceof JsonObject r ? r : null;
	}
}
