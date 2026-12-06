package dev.janisfox.dungeons.puzzles;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;

/** Features and settings of the dungeon puzzle solvers. Highlight only: nothing clicks or moves for you. */
public final class PuzzleSettings {
	public static final Feature PUZZLES = Features.register(new Feature("dungeons.puzzles", Category.DUNGEONS, "Puzzle solvers")
		.description("Highlights the solution of dungeon puzzles in the world. Highlight only, nothing is clicked or moved for you. "
			+ "Answers and layouts come from community data downloaded at runtime (see Download community data in General) "
			+ "and the room has to be recognised first."));

	public static final BoolSetting QUIZ = solver("quiz", "Quiz (trivia)", "Highlights the correct answer platform of the trivia room.");
	public static final BoolSetting WEIRDOS = solver("weirdos", "Three Weirdos", "Marks the chest with the reward (green) and the wrong chests (red) from what the NPCs say.");
	public static final BoolSetting BEAMS = solver("beams", "Creeper Beams", "Marks the pairs of sea lanterns to link, one color per pair.");
	public static final BoolSetting BOULDER = solver("boulder", "Boulder", "Numbers the boulders to move for the current layout.");
	public static final BoolSetting ICE_FILL = solver("ice_fill", "Ice Fill", "Draws the path over the three floors of the ice fill room.");
	public static final BoolSetting TP_MAZE = solver("tp_maze", "Teleport Maze", "Marks the teleport pads: the one you are probably facing, and the ones you already used.");

	public static final BoolSetting WATER = solver("water", "Water Board", "Shows which levers to flip and when, from the open gates and the block pattern.");
	public static final BoolSetting ICE_PATH = solver("ice_path", "Ice Path", "Draws the slides the silverfish has to make to reach the exit.");
	public static final BoolSetting TIC_TAC_TOE = solver("tic_tac_toe", "Tic Tac Toe", "Marks the best next move when it is your turn.");

	private PuzzleSettings() {}

	private static BoolSetting solver(String id, String name, String description) {
		return Settings.register(new BoolSetting("dungeons.puzzles." + id, Category.DUNGEONS, name, true)
			.description(description).parent(PUZZLES));
	}

	/** Forces the registrations above; call before the config loads. */
	public static void init() {}
}
