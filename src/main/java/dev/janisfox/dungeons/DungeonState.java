package dev.janisfox.dungeons;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;

/**
 * Live data of the current dungeon run, parsed from the tab list and the sidebar (twice a second), the action bar and
 * chat, plus the score estimate built from it. Everything is reset when leaving the Catacombs or when a new run starts
 * (elapsed time goes backwards).
 */
final class DungeonState {
	// Sidebar: "The Catacombs (F7)", "The Catacombs (M7)", "The Catacombs (E)"
	private static final Pattern FLOOR = Patterns.compile("dungeons.DungeonState.FLOOR", "^The Catacombs \\(([FME]\\d?)\\)$");
	// Sidebar: "Time Elapsed: 08m 23s", "Time Elapsed: 1h 02m 03s"
	private static final Pattern TIME = Patterns.compile("dungeons.DungeonState.TIME", "^Time Elapsed: (?:(\\d+)h )?(?:(\\d+)m )?(\\d+)s$");
	// Sidebar: "Cleared: 60% (123)" (the number in brackets is the game's own score estimate)
	private static final Pattern CLEARED = Patterns.compile("dungeons.DungeonState.CLEARED", "^Cleared: (\\d+)%(?: \\((\\d+)\\))?$");
	// Tab: "Secrets Found: 45%" (or "Secrets Found: 45.5%")
	private static final Pattern SECRETS = Patterns.compile("dungeons.DungeonState.SECRETS", "^Secrets Found: (\\d+(?:\\.\\d+)?)%$");
	// Tab: "Crypts: 3"
	private static final Pattern CRYPTS = Patterns.compile("dungeons.DungeonState.CRYPTS", "^Crypts: (\\d+)$");
	// Tab: "Deaths: (1)" or "Team Deaths: 1"
	private static final Pattern DEATHS = Patterns.compile("dungeons.DungeonState.DEATHS", "^(?:Team )?Deaths: \\(?(\\d+)\\)?$");
	// Tab: "Completed Rooms: 12"
	private static final Pattern ROOMS = Patterns.compile("dungeons.DungeonState.ROOMS", "^Completed Rooms: (\\d+)$");
	// Tab: "Puzzles: (3)"
	private static final Pattern PUZZLES = Patterns.compile("dungeons.DungeonState.PUZZLES", "^Puzzles: \\((\\d+)\\)$");
	// Tab: "Water Board: [✔]", "Boulder: [✖] (Name)", "Creeper Beams: [✦]"
	private static final Pattern PUZZLE_LINE = Patterns.compile("dungeons.DungeonState.PUZZLE_LINE", "^(.+?): \\[([✔✖✦])\\].*$");

	/** Result of {@link #score()}. */
	record Score(int skill, int explore, int speed, int bonus, int total, String rank, int toSPlus, int toS) {}

	static String floorId = "";
	static int elapsedSeconds = -1;
	static int clearedPercent = -1;
	static int gameScore = -1;
	static double secretsPercent = -1;
	static int crypts;
	static int deaths;
	static int completedRooms = -1;
	static int puzzles;
	static int puzzlesFailed;
	static int puzzlesPending;

	/** Secrets of the current room from the action bar ("3/7 Secrets"), -1 when not shown recently. */
	static int roomFound = -1, roomTotal = -1;
	static long roomSecretsAt;
	static boolean mimicKilled;
	static boolean finished;
	static boolean alerted;
	/** Alert flags of {@link RunEvents}, cleared together with the run. */
	static boolean alerted270, announced270, announced300, cryptWarned;
	/** Incremented whenever a run is reset, so other classes can drop their per-run state. */
	static int runId;
	/** Team score line from the end of run chat, or null. */
	static String finalScore;

	private static boolean tickHooked;

	private DungeonState() {}

	static void init() {
		if (tickHooked) return;
		tickHooked = true;
		int[] counter = {0};
		Safe.endTick(mc -> {
			if (++counter[0] < 10) return;
			counter[0] = 0;
			update();
		});
	}

	static boolean inRun() {
		return SkyBlock.island() == Island.CATACOMBS && !floorId.isEmpty();
	}

	static void reset() {
		floorId = "";
		elapsedSeconds = -1;
		clearedPercent = -1;
		gameScore = -1;
		secretsPercent = -1;
		crypts = 0;
		deaths = 0;
		completedRooms = -1;
		puzzles = 0;
		puzzlesFailed = 0;
		puzzlesPending = 0;
		roomFound = -1;
		roomTotal = -1;
		mimicKilled = false;
		finished = false;
		alerted = false;
		alerted270 = false;
		announced270 = false;
		announced300 = false;
		cryptWarned = false;
		runId++;
		finalScore = null;
	}

	static void onRoomSecrets(int found, int total) {
		roomFound = found;
		roomTotal = total;
		roomSecretsAt = System.currentTimeMillis();
	}

	/** Whether the action bar secret count is recent enough to show. */
	static boolean roomSecretsFresh() {
		return roomFound >= 0 && System.currentTimeMillis() - roomSecretsAt < 6000;
	}

	private static void update() {
		if (SkyBlock.island() != Island.CATACOMBS) {
			if (!floorId.isEmpty() || elapsedSeconds >= 0) reset();
			return;
		}
		String floor = "";
		int time = -1, cleared = -1, game = -1;
		for (String line : SkyBlock.scoreboardLines()) {
			Matcher m;
			if (floor.isEmpty() && (m = FLOOR.matcher(line)).matches()) {
				floor = m.group(1);
			} else if ((m = TIME.matcher(line)).matches()) {
				time = (m.group(1) == null ? 0 : Integer.parseInt(m.group(1))) * 3600
					+ (m.group(2) == null ? 0 : Integer.parseInt(m.group(2))) * 60
					+ Integer.parseInt(m.group(3));
			} else if ((m = CLEARED.matcher(line)).matches()) {
				cleared = Integer.parseInt(m.group(1));
				if (m.group(2) != null) game = Integer.parseInt(m.group(2));
			}
		}
		if (time >= 0 && time + 5 < elapsedSeconds) reset(); // a new run in the same lobby
		if (!floor.isEmpty()) floorId = floor;
		if (time >= 0) elapsedSeconds = time;
		if (cleared >= 0) clearedPercent = cleared;
		if (game >= 0) gameScore = game;

		int failed = 0, pending = 0;
		List<String> tab = SkyBlock.tabLines();
		for (String line : tab) {
			Matcher m;
			if ((m = SECRETS.matcher(line)).matches()) secretsPercent = Double.parseDouble(m.group(1));
			else if ((m = CRYPTS.matcher(line)).matches()) crypts = Integer.parseInt(m.group(1));
			else if ((m = DEATHS.matcher(line)).matches()) deaths = Integer.parseInt(m.group(1));
			else if ((m = ROOMS.matcher(line)).matches()) completedRooms = Integer.parseInt(m.group(1));
			else if ((m = PUZZLES.matcher(line)).matches()) puzzles = Integer.parseInt(m.group(1));
			else if ((m = PUZZLE_LINE.matcher(line)).matches()) {
				switch (m.group(2).charAt(0)) {
					case '✖' -> failed++;
					case '✦' -> pending++;
					default -> {}
				}
			}
		}
		puzzlesFailed = failed;
		puzzlesPending = pending;
	}

	/** Estimated total number of rooms (including the boss room), or 0 if it can't be derived yet. */
	static int totalRooms() {
		if (completedRooms <= 0 || clearedPercent <= 0) return 0;
		return (int) Math.round(completedRooms * 100.0 / clearedPercent);
	}

	/** The score estimate, or null before the floor or room percentage is known. */
	static Score score() {
		ScoreTables.Floor floor = ScoreTables.floor(floorId);
		if (floor == null || clearedPercent < 0) return null;
		double rooms = Math.min(1.0, clearedPercent / 100.0);

		int puzzleBad = puzzlesFailed + (DungeonSettings.PENDING_PUZZLES.get() ? puzzlesPending : 0);
		int deathPenalty = deaths * ScoreTables.DEATH_PENALTY;
		if (deaths > 0 && DungeonSettings.SPIRIT_PET.get()) deathPenalty -= ScoreTables.SPIRIT_REFUND;
		int skill = clamp(20 + 80 * rooms - puzzleBad * ScoreTables.PUZZLE_PENALTY - deathPenalty);

		double secrets = secretsPercent < 0 ? 0 : Math.min(1.0, secretsPercent / floor.requiredSecretsPercent());
		int explore = clamp(60 * rooms + 40 * secrets);

		double over = Math.max(0, elapsedSeconds - floor.timeLimitSeconds());
		int speed = clamp(100 - over / ScoreTables.SECONDS_PER_SPEED_POINT);

		int bonus = Math.min(ScoreTables.CRYPT_MAX, crypts);
		if (floor.hasMimic() && (mimicKilled || DungeonSettings.MIMIC.get())) bonus += ScoreTables.MIMIC_BONUS;
		if (DungeonSettings.PAUL.get()) bonus += ScoreTables.PAUL_BONUS;

		int total = skill + explore + speed + bonus;
		return new Score(skill, explore, speed, bonus, total, ScoreTables.rank(total),
			Math.max(0, ScoreTables.RANK_MIN[0] - total), Math.max(0, ScoreTables.RANK_MIN[1] - total));
	}

	private static int clamp(double v) {
		return (int) Math.max(0, Math.min(100, Math.floor(v)));
	}
}
