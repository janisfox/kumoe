package dev.janisfox.dungeons;

import java.util.Locale;

/**
 * All numbers behind the score calculator, in one place. Everything marked "verify" comes from memory of the
 * community-documented formula and should be checked against a real run.
 *
 * <p>Score = Skill (0-100) + Exploration (0-100) + Speed (0-100) + Bonus.
 * <ul>
 * <li>Skill = 20 + 80 * roomsCleared% - puzzlePenalty - deathPenalty</li>
 * <li>Exploration = 60 * roomsCleared% + 40 * min(1, secrets% / requiredSecrets%)</li>
 * <li>Speed = 100 - overtimePenalty</li>
 * <li>Bonus = min(5, crypts) + mimic(2) + paul(10)</li>
 * </ul>
 */
final class ScoreTables {
	private ScoreTables() {}

	/** Per-floor constants. */
	record Floor(String id, int requiredSecretsPercent, int timeLimitSeconds, boolean hasMimic) {}

	/** Rank thresholds, highest first. verify: S+ 300, S 270, A 230, B 160, C 100. */
	static final int[] RANK_MIN = {300, 270, 230, 160, 100, 0};
	static final String[] RANK_NAME = {"S+", "S", "A", "B", "C", "D"};

	/** Points lost per failed puzzle. verify: community wiki says 10 (not 2). */
	static final int PUZZLE_PENALTY = 10;
	/** Points lost per death. verify */
	static final int DEATH_PENALTY = 2;
	/** Points of the first death given back by the Spirit pet (spirit: the first death costs 1). verify */
	static final int SPIRIT_REFUND = 1;
	/** Max crypts points. */
	static final int CRYPT_MAX = 5;
	static final int MIMIC_BONUS = 2;
	static final int PAUL_BONUS = 10;
	/**
	 * Speed penalty: one point per this many seconds over the floor's time limit. verify: the real curve is
	 * piecewise and not documented here; this is a linear approximation.
	 */
	static final double SECONDS_PER_SPEED_POINT = 3.0;

	// verify (limits and required secrets): entrance/F1-F3 600 s, F4 720, F5 600, F6 720, F7 840, M1-M5 480, M6 720, M7 900.
	// Required secrets: E,F1 30%, F2 40, F3 50, F4 60, F5 70, F6 85, F7 100, every master floor 100.
	private static final Floor[] FLOORS = {
		new Floor("E", 30, 600, false),
		new Floor("F1", 30, 600, false),
		new Floor("F2", 40, 600, false),
		new Floor("F3", 50, 600, false),
		new Floor("F4", 60, 720, false),
		new Floor("F5", 70, 600, false),
		new Floor("F6", 85, 720, true),
		new Floor("F7", 100, 840, true),
		new Floor("M1", 100, 480, true),
		new Floor("M2", 100, 480, true),
		new Floor("M3", 100, 480, true),
		new Floor("M4", 100, 480, true),
		new Floor("M5", 100, 480, true),
		new Floor("M6", 100, 720, true),
		new Floor("M7", 100, 900, true),
	};

	/** The floor with this id ("F7", "M3", "E"), or null for unknown ids. */
	static Floor floor(String id) {
		if (id == null) return null;
		String up = id.toUpperCase(Locale.ROOT);
		for (Floor f : FLOORS) if (f.id.equals(up)) return f;
		return null;
	}

	static String rank(int score) {
		for (int i = 0; i < RANK_MIN.length; i++) if (score >= RANK_MIN[i]) return RANK_NAME[i];
		return "D";
	}
}
