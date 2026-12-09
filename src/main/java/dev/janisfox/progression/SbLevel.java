package dev.janisfox.progression;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.janisfox.profile.Levels;

/**
 * Next steps for SkyBlock level: the next level of every skill and of Catacombs, ranked by how much skill / dungeon
 * XP one SkyBlock XP costs, so the cheapest are on top. No Minecraft classes, so it is unit tested.
 *
 * <p>SkyBlock XP per level (SkyBlock wiki, from memory; fix here if Hypixel changes it): skills give 5 XP for levels
 * 1-10, 10 for 11-25, 20 for 26-50 and 30 for 51-60; Catacombs gives 20 XP for levels 1-39 and 40 for 40-50.
 * Runecrafting and social give none. A SkyBlock level is 100 XP.
 */
public final class SbLevel {
	public static final String[] SKILLS = {"farming", "mining", "combat", "foraging", "fishing", "enchanting", "alchemy",
		"taming", "carpentry"};
	public static final int SKILL_CAP = 60, CATA_CAP = 50;

	/**
	 * One level to gain.
	 *
	 * @param name  e.g. {@code "Mining"} or {@code "Catacombs"}
	 * @param from  current level
	 * @param xp    skill or dungeon XP needed for the next level (from the level start)
	 * @param sbXp  SkyBlock XP that level gives
	 */
	public record Step(String name, int from, long xp, int sbXp) {
		public double xpPerSbXp() { return sbXp <= 0 ? Double.MAX_VALUE : (double) xp / sbXp; }
	}

	private SbLevel() {}

	public static int skillSbXp(int level) {
		if (level <= 0 || level > SKILL_CAP) return 0;
		return level <= 10 ? 5 : level <= 25 ? 10 : level <= 50 ? 20 : 30;
	}

	public static int catacombsSbXp(int level) {
		if (level <= 0 || level > CATA_CAP) return 0;
		return level <= 39 ? 20 : 40;
	}

	/** Known next levels, cheapest XP per SkyBlock XP first. Stats use the progression keys ({@code skill.mining}). */
	public static List<Step> steps(Map<String, Double> stats) {
		List<Step> out = new ArrayList<>();
		for (String skill : SKILLS) {
			Double v = stats.get("skill." + skill);
			if (v == null || v.isNaN()) continue;
			int level = v.intValue();
			if (level >= SKILL_CAP) continue;
			out.add(new Step(capitalize(skill), level, Levels.SKILL[level], skillSbXp(level + 1)));
		}
		Double cata = stats.get("catacombs");
		if (cata != null && !cata.isNaN() && cata.intValue() < CATA_CAP) {
			int level = cata.intValue();
			out.add(new Step("Catacombs", level, Levels.CATACOMBS[level], catacombsSbXp(level + 1)));
		}
		out.sort(Comparator.comparingDouble(Step::xpPerSbXp).thenComparing(Step::name));
		return out;
	}

	/** SkyBlock level and XP into it, from total SkyBlock XP. */
	public static int level(double totalXp) {
		return (int) Math.floor(Math.max(0, totalXp) / 100.0);
	}

	public static int xpIntoLevel(double totalXp) {
		return (int) (Math.max(0, totalXp) % 100);
	}

	private static String capitalize(String s) {
		return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
	}
}
