package dev.janisfox.dungeons;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import net.minecraft.network.chat.Component;

/**
 * The score HUD, the secrets / rooms HUD and the chat hooks (action bar secrets, mimic, end of run) feeding
 * {@link DungeonState}.
 */
final class DungeonHuds {
	// Action bar: "... ⚡ 3/7 Secrets ..." (stripped text of the whole bar)
	private static final Pattern ACTION_SECRETS = Patterns.compile("dungeons.DungeonHuds.ACTION_SECRETS", "^.*?(\\d+)/(\\d+) Secrets.*$");
	// Party chat or system: "Mimic Killed!" / "Mimic Dead!" (also the "$SKYTILS-DUNGEON-SCORE-MIMIC$" marker some mods send)
	private static final Pattern MIMIC = Patterns.compile("dungeons.DungeonHuds.MIMIC", "^.*(?:Mimic (?:Killed|Dead)!?|\\$SKYTILS-DUNGEON-SCORE-MIMIC\\$).*$");
	// Chat at the end of a run: "                     Team Score: 305 (S+)"
	private static final Pattern TEAM_SCORE = Patterns.compile("dungeons.DungeonHuds.TEAM_SCORE", "^\\s*Team Score: (\\d+) \\((.+)\\)\\s*$");
	// Chat at the end of a run: "                > EXTRA STATS <"
	private static final Pattern EXTRA_STATS = Patterns.compile("dungeons.DungeonHuds.EXTRA_STATS", "^\\s*> EXTRA STATS <\\s*$");

	private DungeonHuds() {}

	static void init() {
		DungeonState.init();

		ChatHooks.onActionBar(ACTION_SECRETS, m -> {
			if (DungeonState.inRun()) DungeonState.onRoomSecrets(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
		});
		ChatHooks.onChat(MIMIC, m -> {
			if (DungeonState.inRun()) DungeonState.mimicKilled = true;
		});
		ChatHooks.onChat(TEAM_SCORE, m -> {
			if (!DungeonState.inRun()) return;
			DungeonState.finalScore = m.group(1) + " (" + m.group(2) + ")";
			DungeonState.finished = true;
			summary();
		});
		ChatHooks.onChat(EXTRA_STATS, m -> {
			if (DungeonState.inRun()) DungeonState.finished = true;
		});

		TextHud.of("dungeons.score", "Dungeon score", DungeonHuds::scoreLines)
			.title("Score").refreshTicks(10).at(0.80f, 0.35f).minWidth(80)
			.showWhen(() -> DungeonSettings.SCORE.isEnabled() && DungeonState.inRun())
			.register();
		TextHud.of("dungeons.secrets", "Dungeon secrets", DungeonHuds::secretLines)
			.title("Dungeon").refreshTicks(10).at(0.80f, 0.15f).minWidth(80)
			.showWhen(() -> DungeonSettings.SECRETS.isEnabled() && DungeonState.inRun())
			.register();
	}

	private static String time(int s) {
		return s < 0 ? "--:--" : String.format("%02d:%02d", s / 60, s % 60);
	}

	private static Component colored(String text, int argb) {
		return Component.literal(text).withColor(argb & 0xFFFFFF);
	}

	private static List<Component> scoreLines() {
		List<Component> out = new ArrayList<>(6);
		Theme t = Theme.current;
		DungeonState.Score s = DungeonState.score();
		if (s == null) {
			out.add(colored("Waiting for data...", t.textMuted()));
			return out;
		}
		boolean sPlus = s.total() >= ScoreTables.RANK_MIN[0];
		out.add(colored(s.total() + "  " + s.rank(), sPlus ? t.success() : t.accent()));
		out.add(colored("Skill " + s.skill() + "  Explore " + s.explore(), t.text()));
		out.add(colored("Speed " + s.speed() + "  Bonus " + s.bonus(), t.text()));
		if (s.toSPlus() > 0) {
			out.add(colored((s.toS() > 0 ? "S in " + s.toS() + " / " : "S ok / ") + "S+ in " + s.toSPlus(), t.textMuted()));
		} else {
			out.add(colored("S+ reached", t.success()));
		}
		if (DungeonState.gameScore >= 0) out.add(colored("Game: " + DungeonState.gameScore, t.textMuted()));
		out.add(colored(DungeonState.floorId + "  " + time(DungeonState.elapsedSeconds), t.textMuted()));

		if (sPlus && !DungeonState.alerted && DungeonSettings.ALERT_300.get()) {
			DungeonState.alerted = true;
			Notify.title("S+ reached", "Score " + s.total(), true);
		}
		return out;
	}

	private static List<Component> secretLines() {
		List<Component> out = new ArrayList<>(6);
		Theme t = Theme.current;
		if (DungeonState.roomSecretsFresh()) {
			boolean done = DungeonState.roomFound >= DungeonState.roomTotal;
			out.add(colored("Room secrets " + DungeonState.roomFound + "/" + DungeonState.roomTotal, done ? t.success() : t.text()));
		} else {
			out.add(colored("Room secrets -", t.textMuted()));
		}
		if (DungeonState.secretsPercent >= 0) {
			ScoreTables.Floor f = ScoreTables.floor(DungeonState.floorId);
			String need = f == null ? "" : " / " + f.requiredSecretsPercent() + "%";
			boolean ok = f != null && DungeonState.secretsPercent >= f.requiredSecretsPercent();
			out.add(colored("Found " + trim(DungeonState.secretsPercent) + "%" + need, ok ? t.success() : t.text()));
		}
		if (DungeonState.completedRooms >= 0) {
			int total = DungeonState.totalRooms();
			out.add(colored("Rooms " + DungeonState.completedRooms + (total > 0 ? " / ~" + total : ""), t.text()));
		}
		out.add(colored("Crypts " + DungeonState.crypts + "  Deaths " + DungeonState.deaths,
			DungeonState.deaths > 0 ? t.danger() : t.textMuted()));
		return out;
	}

	private static String trim(double v) {
		return v == Math.rint(v) ? String.valueOf((int) v) : String.format("%.1f", v);
	}

	private static void summary() {
		if (!DungeonSettings.SECRETS.isEnabled() || !DungeonSettings.SUMMARY.get()) return;
		DungeonState.Score est = DungeonState.score();
		StringBuilder sb = new StringBuilder();
		sb.append(DungeonState.floorId).append(" done in ").append(time(DungeonState.elapsedSeconds));
		sb.append(" | score ").append(DungeonState.finalScore == null ? "?" : DungeonState.finalScore);
		if (est != null) sb.append(" (est. ").append(est.total()).append(")");
		if (DungeonState.secretsPercent >= 0) sb.append(" | secrets ").append(trim(DungeonState.secretsPercent)).append("%");
		sb.append(" | crypts ").append(DungeonState.crypts).append(" | deaths ").append(DungeonState.deaths);
		Notify.chat(sb.toString());
	}
}
