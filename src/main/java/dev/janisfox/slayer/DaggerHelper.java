package dev.janisfox.slayer;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Inferno Demonlord dagger helper: says which dagger and attunement the boss's current attunement needs and whether the
 * held dagger already matches. Firedust daggers (Firedust, Kindlebane, Pyrochaos) cover Auric and Ashen, Twilight
 * daggers (Twilight, Mawdredge, Deathripper) cover Spirit and Crystal. Text only; switching stays the player's job.
 */
final class DaggerHelper {
	/** Which dagger family a held item belongs to. */
	enum Family { NONE, FIREDUST, TWILIGHT }

	// Item IDs: FIREDUST_DAGGER, BURSTFIRE_DAGGER, HEARTFIRE_DAGGER / MAWDREDGE_DAGGER, BURSTMAW_DAGGER, HEARTMAW_DAGGER
	private static final Pattern FIRE_ID = Patterns.compile("slayer.DaggerHelper.FIRE_ID", "^(?:FIREDUST|BURSTFIRE|HEARTFIRE)_DAGGER$");
	private static final Pattern MAW_ID = Patterns.compile("slayer.DaggerHelper.MAW_ID", "^(?:MAWDREDGE|BURSTMAW|HEARTMAW)_DAGGER$");
	// Display names as a fallback: "Firedust Dagger", "Kindlebane Dagger", "Pyrochaos Dagger", "Twilight Dagger", ...
	private static final Pattern FIRE_NAME = Patterns.compile("slayer.DaggerHelper.FIRE_NAME", "(?i)\\b(?:Firedust|Kindlebane|Pyrochaos) Dagger\\b");
	private static final Pattern MAW_NAME = Patterns.compile("slayer.DaggerHelper.MAW_NAME", "(?i)\\b(?:Twilight|Mawdredge|Deathripper) Dagger\\b");
	// Attunement of the held dagger, from its name or lore: "Attuned: Ashen", "Attunement: Spirit", "ASHEN ♨"
	private static final Pattern HELD_ATTUNE = Patterns.compile("slayer.DaggerHelper.HELD_ATTUNE", "(?i)(?:attun\\w*:?\\s*)?\\b(ASHEN|SPIRIT|CRYSTAL|AURIC)\\b");

	private DaggerHelper() {}

	/** The family that can hit a boss with {@code attunement} (upper case), or {@link Family#NONE}. */
	static Family needed(String attunement) {
		return switch (attunement) {
			case "ASHEN", "AURIC" -> Family.FIREDUST;
			case "SPIRIT", "CRYSTAL" -> Family.TWILIGHT;
			default -> Family.NONE;
		};
	}

	static Family family(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return Family.NONE;
		String id = SkyBlockItem.idOf(stack);
		if (FIRE_ID.matcher(id).matches()) return Family.FIREDUST;
		if (MAW_ID.matcher(id).matches()) return Family.TWILIGHT;
		String name = TextUtil.strip(stack.getHoverName().getString());
		if (FIRE_NAME.matcher(name).find()) return Family.FIREDUST;
		if (MAW_NAME.matcher(name).find()) return Family.TWILIGHT;
		return Family.NONE;
	}

	/** The attunement the held dagger is set to (upper case), or null if neither its name nor lore say. */
	static String heldAttunement(ItemStack stack) {
		Matcher m = HELD_ATTUNE.matcher(TextUtil.strip(stack.getHoverName().getString()));
		if (m.find()) return m.group(1).toUpperCase(Locale.ROOT);
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return null;
		for (Component line : lore.lines()) {
			String text = TextUtil.strip(line.getString());
			if (!text.toLowerCase(Locale.ROOT).contains("attun")) continue;
			Matcher l = HELD_ATTUNE.matcher(text);
			if (l.find()) return l.group(1).toUpperCase(Locale.ROOT);
		}
		return null;
	}

	/**
	 * Advice for the HUD, e.g. {@code "Twilight dagger, Spirit"} or {@code "Firedust dagger, Ashen (switch dagger)"}.
	 * {@code ok[0]} is set to whether the held item already matches (false while unknown).
	 */
	static String advice(String attunement, ItemStack held, boolean[] ok) {
		ok[0] = false;
		Family need = needed(attunement);
		if (need == Family.NONE) return null;
		String want = (need == Family.FIREDUST ? "Firedust" : "Twilight") + " dagger, " + capitalize(attunement);
		Family have = family(held);
		if (have == Family.NONE) return want;
		if (have != need) return want + " (switch dagger)";
		String heldAtt = heldAttunement(held);
		if (heldAtt == null) return want;
		if (!heldAtt.equals(attunement)) return want + " (switch attunement)";
		ok[0] = true;
		return want + " ✔";
	}

	private static String capitalize(String s) {
		return s.isEmpty() ? s : s.charAt(0) + s.substring(1).toLowerCase(Locale.ROOT);
	}
}
