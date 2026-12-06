package dev.janisfox.dungeons.puzzles;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.dungeons.map.RoomInfo;
import dev.janisfox.render.WorldRender;
import dev.janisfox.repo.RemoteData;
import dev.janisfox.ui.Theme;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/**
 * Trivia room: the question and the three options (a, b, c) arrive in chat; the platform of the option matching a
 * known answer is highlighted. Answers come from {@code quiz-answers.json} (Odin, downloaded at runtime).
 */
final class QuizSolver implements Solver {
	/** Room relative platform positions of options a, b, c. */
	private static final int[][] PLATFORMS = {{20, 70, 6}, {15, 70, 9}, {10, 70, 6}};
	private static final String OPTION_MARKS = "ⓐⓑⓒ";
	/** Seconds: start of the SkyBlock calendar and length of a SkyBlock year. */
	private static final long YEAR_ZERO = 1560276000L, YEAR_LENGTH = 446400L;

	private static final Map<String, List<String>> ANSWERS = new HashMap<>();

	private List<String> current;
	private final boolean[] correct = new boolean[3];
	private BlockPos[] spots = new BlockPos[3];

	QuizSolver() {
		RemoteData.json(RemoteData.Source.ODIN, "src/main/resources/assets/odin/puzzles/quiz-answers.json", QuizSolver::load);
		ChatHooks.onChat(".*", this::onChat);
	}

	private static void load(JsonElement json) {
		Map<String, List<String>> map = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : ((JsonObject) json).entrySet()) {
			List<String> l = new ArrayList<>();
			e.getValue().getAsJsonArray().forEach(a -> l.add(a.getAsString()));
			map.put(e.getKey(), l);
		}
		ANSWERS.clear();
		ANSWERS.putAll(map);
	}

	private void onChat(Matcher m) {
		if (!enabled() || spots[0] == null) return;
		String msg = m.group().trim();
		if (msg.contains("correctly!") && msg.contains("Oruo")) {
			java.util.Arrays.fill(correct, false);
			if (msg.contains("final question")) current = null;
			return;
		}
		int option = msg.isEmpty() ? -1 : OPTION_MARKS.indexOf(msg.charAt(0));
		if (option >= 0) {
			if (current != null && current.stream().anyMatch(msg::endsWith)) correct[option] = true;
			return;
		}
		List<String> found = null;
		if (msg.endsWith("What SkyBlock year is it?")) {
			long year = (System.currentTimeMillis() / 1000 - YEAR_ZERO) / YEAR_LENGTH + 1;
			found = List.of("Year " + year);
		} else {
			for (Map.Entry<String, List<String>> e : ANSWERS.entrySet()) {
				if (msg.contains(e.getKey())) {
					found = e.getValue();
					break;
				}
			}
		}
		if (found != null) {
			current = found;
			java.util.Arrays.fill(correct, false);
		}
	}

	@Override
	public String room() {
		return "Quiz";
	}

	@Override
	public boolean enabled() {
		return PuzzleSettings.QUIZ.get();
	}

	@Override
	public void enter(RoomInfo.Located loc, ClientLevel level) {
		for (int i = 0; i < 3; i++) spots[i] = loc.toWorld(PLATFORMS[i][0], PLATFORMS[i][1] - 1, PLATFORMS[i][2]);
	}

	@Override
	public void render(WorldRender.Ctx ctx, RoomInfo.Located loc) {
		int c = Theme.current.success();
		for (int i = 0; i < 3; i++) {
			if (!correct[i] || spots[i] == null) continue;
			AABB box = new AABB(spots[i]);
			ctx.box(box, Puzzles.fill(c), Puzzles.solid(c), 2f, false);
			ctx.beacon(spots[i], Puzzles.solid(c));
		}
	}

	@Override
	public void reset() {
		current = null;
		java.util.Arrays.fill(correct, false);
		spots = new BlockPos[3];
	}
}
