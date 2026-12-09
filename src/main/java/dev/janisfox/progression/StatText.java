package dev.janisfox.progression;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.util.Patterns;

/**
 * Reads levels the game shows as text into {@link PlayerState} stat keys. No Minecraft classes, so it can be tested.
 * <ul>
 * <li>Tab list widget lines: {@code Farming 50: MAX}, {@code Combat 25: 12.5%}, {@code Catacombs 30: 4.2%}</li>
 * <li>Item names in the Your Skills menu: {@code Farming L}, {@code Mining 45}, {@code Dungeoneering XXX}</li>
 * <li>Accessory bag lore: {@code Magical Power: 1,234}</li>
 * </ul>
 */
final class StatText {
	/** Menu whose item names are the player's own current levels. */
	static final String SKILLS_MENU = "Your Skills";
	static final Pattern BAG_TITLE = Patterns.compile("progression.StatText.BAG_TITLE", "^Accessory Bag(?: \\(\\d+/\\d+\\))?$");

	private static final Pattern LEVEL = Patterns.compile("progression.StatText.LEVEL", 
		"^(?:Skills: )?(Farming|Mining|Combat|Foraging|Fishing|Enchanting|Alchemy|Taming|Carpentry|Runecrafting|Social|Catacombs|Dungeoneering"
			+ "|Healer|Mage|Berserk|Archer|Tank) (\\d{1,3}|[IVXLC]{1,8})(?:: .*)?$");
	private static final Pattern MAGICAL_POWER = Patterns.compile("progression.StatText.MAGICAL_POWER", "^(?:Total )?Magical Power: ([\\d,]+)$");

	private StatText() {}

	/** Adds the level on {@code line} to {@code out} (keeping the higher value if the key is already there). */
	static boolean level(String line, Map<String, Double> out) {
		Matcher m = LEVEL.matcher(line.strip());
		if (!m.matches()) return false;
		int n = number(m.group(2));
		if (n < 0) return false;
		String name = m.group(1).toLowerCase(Locale.ROOT);
		String key = switch (name) {
			case "catacombs", "dungeoneering" -> "catacombs";
			case "healer", "mage", "berserk", "archer", "tank" -> "class." + name;
			default -> "skill." + name;
		};
		out.merge(key, (double) n, Math::max);
		return true;
	}

	/** The magical power on an accessory bag lore line, or -1. */
	static int magicalPower(String line) {
		Matcher m = MAGICAL_POWER.matcher(line.strip());
		if (!m.matches()) return -1;
		try {
			return Integer.parseInt(m.group(1).replace(",", ""));
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** Decimal or roman numeral, -1 if neither. */
	static int number(String s) {
		if (s.chars().allMatch(Character::isDigit)) return Integer.parseInt(s);
		int total = 0, prev = 0;
		for (int i = s.length() - 1; i >= 0; i--) {
			int v = switch (s.charAt(i)) {
				case 'I' -> 1;
				case 'V' -> 5;
				case 'X' -> 10;
				case 'L' -> 50;
				case 'C' -> 100;
				default -> -1;
			};
			if (v < 0) return -1;
			total += v < prev ? -v : v;
			prev = Math.max(prev, v);
		}
		return total;
	}
}
