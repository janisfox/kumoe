package dev.janisfox.crimson;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Dojo score display (challenge, score, rank and points to the next rank, read from the scoreboard) and the volcano
 * explosivity (read from the tab list or scoreboard). Display only.
 */
final class Dojo {
	// Example scoreboard lines: "Challenge: Force", "Score: 540", "Rank: B"
	private static final Pattern CHALLENGE = Patterns.compile("crimson.Dojo.CHALLENGE", "(?i)^challenge:?\\s*(.+)$");
	private static final Pattern SCORE = Patterns.compile("crimson.Dojo.SCORE", "(?i)^(?:score|points):?\\s*(-?[\\d,]+).*$");
	private static final Pattern RANK = Patterns.compile("crimson.Dojo.RANK", "(?i)^rank:?\\s*([SABCDF])\\b.*$");
	// Example chat line: "Challenge Rank: A" (end of a challenge)
	private static final Pattern RESULT = Patterns.compile("crimson.Dojo.RESULT", "^\\s*Challenge Rank:\\s*([SABCDF])\\b.*$");
	// Example tab line: "Volcano Explosivity: Low" or "Explosivity: Medium"
	private static final Pattern EXPLOSIVITY = Patterns.compile("crimson.Dojo.EXPLOSIVITY", "(?i).*explosivity:?\\s*([A-Za-z ]+?)\\s*$");

	/** Score needed for S, A, B, C, D. */
	private static final int[] THRESHOLDS = {1000, 800, 600, 400, 200};
	private static final String[] RANKS = {"S", "A", "B", "C", "D"};

	private static String challenge = "";
	private static int score = -1;
	private static String rank = "";
	private static String lastResult = "";
	private static String volcano = "";
	private static List<Component> dojoLines = List.of();
	private static List<Component> volcanoLines = List.of();
	private static int ticks;

	private Dojo() {}

	static void init() {
		ChatHooks.onChat(RESULT, m -> lastResult = m.group(1).toUpperCase(Locale.ROOT));
		Safe.endTick(Dojo::tick);
		TextHud.of("crimson.dojo", "Dojo score", () -> dojoLines)
			.title("Dojo")
			.refreshTicks(5)
			.at(0.01f, 0.25f)
			.showWhen(() -> CrimsonModule.DOJO.isEnabled() && SkyBlock.isOn(Island.CRIMSON_ISLE) && !dojoLines.isEmpty())
			.register();
		TextHud.of("crimson.volcano", "Volcano", () -> volcanoLines)
			.refreshTicks(20)
			.at(0.01f, 0.15f)
			.showWhen(() -> CrimsonModule.VOLCANO.isEnabled() && SkyBlock.isOn(Island.CRIMSON_ISLE) && !volcanoLines.isEmpty())
			.register();
	}

	private static void tick(Minecraft mc) {
		if (++ticks < 10) return;
		ticks = 0;
		if (mc.player == null || !SkyBlock.isOn(Island.CRIMSON_ISLE)) return;
		if (CrimsonModule.DOJO.isEnabled()) readDojo();
		if (CrimsonModule.VOLCANO.isEnabled()) readVolcano();
	}

	private static void readDojo() {
		String ch = "", rk = "";
		int sc = -1;
		for (String raw : SkyBlock.scoreboardLines()) {
			String line = TextUtil.strip(raw).trim();
			Matcher m = CHALLENGE.matcher(line);
			if (m.matches()) ch = m.group(1).trim();
			m = SCORE.matcher(line);
			if (m.matches()) sc = (int) TextUtil.parseNumber(m.group(1));
			m = RANK.matcher(line);
			if (m.matches()) rk = m.group(1).toUpperCase(Locale.ROOT);
		}
		challenge = ch;
		score = sc;
		rank = rk;
		List<Component> out = new ArrayList<>();
		if (!ch.isEmpty() || sc >= 0) {
			if (!ch.isEmpty()) out.add(Component.literal("§7Challenge: §f" + ch));
			if (sc >= 0) {
				String computed = rank.isEmpty() ? rankFor(sc) : rank;
				out.add(Component.literal("§7Score: §f" + sc + " §7Rank: §b" + computed));
				int next = pointsToNext(sc);
				if (next > 0) out.add(Component.literal("§7Next rank in §f" + next + " §7points"));
			}
		} else if (!lastResult.isEmpty()) {
			out.add(Component.literal("§7Last rank: §b" + lastResult));
		}
		dojoLines = out;
	}

	static String rankFor(int sc) {
		for (int i = 0; i < THRESHOLDS.length; i++) if (sc >= THRESHOLDS[i]) return RANKS[i];
		return "F";
	}

	static int pointsToNext(int sc) {
		for (int i = THRESHOLDS.length - 1; i >= 0; i--) if (sc < THRESHOLDS[i]) return THRESHOLDS[i] - sc;
		return 0;
	}

	private static void readVolcano() {
		String found = "";
		for (String raw : SkyBlock.tabLines()) {
			Matcher m = EXPLOSIVITY.matcher(TextUtil.strip(raw).trim());
			if (m.matches()) {
				found = m.group(1).trim();
				break;
			}
		}
		if (found.isEmpty()) {
			for (String raw : SkyBlock.scoreboardLines()) {
				Matcher m = EXPLOSIVITY.matcher(TextUtil.strip(raw).trim());
				if (m.matches()) {
					found = m.group(1).trim();
					break;
				}
			}
		}
		if (!found.equals(volcano)) {
			if (!volcano.isEmpty() && !found.isEmpty() && CrimsonModule.VOLCANO_CHAT.get()) {
				Notify.chat("Volcano explosivity: " + found);
			}
			volcano = found;
		}
		volcanoLines = found.isEmpty() ? List.of() : List.of(Component.literal("§7Volcano: §f" + found));
	}
}
