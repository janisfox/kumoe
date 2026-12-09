package dev.janisfox.slayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Reads the slayer quest from the sidebar and drives the quest HUD, the boss spawn alert and the quest lifecycle
 * (started / completed / failed) for {@link SlayerProfit}.
 *
 * <p>Sidebar format (assumed):
 * <pre>
 * Slayer Quest
 * Revenant Horror IV
 * (123/1,500) Combat XP        or   Slay the boss!   or   Boss slain!
 * </pre>
 */
public final class SlayerQuest {
	public enum State { PROGRESS, BOSS, SLAIN, FAILED }

	/** @param max 0 when unknown */
	public record Quest(String boss, String tier, int tierNum, State state, double current, double max, String unit) {
		public double percent() {
			return max <= 0 ? (state == State.PROGRESS ? 0 : 100) : Math.min(100, current * 100 / max);
		}
	}

	// "Slayer Quest" (sometimes with stray decoration around it)
	private static final Pattern HEADER_LINE = Patterns.compile("slayer.SlayerQuest.HEADER_LINE", "^(?i)\\W*slayer quest\\W*$");
	// "Revenant Horror IV"
	private static final Pattern BOSS_LINE = Patterns.compile("slayer.SlayerQuest.BOSS_LINE", "^(.+?)\\s+(I{1,3}|IV|V)\\s*$");
	// "(123/1,500) Combat XP", "(1.2k/1.5k) Combat XP", "(3/10) Kills", also without the parentheses
	private static final Pattern PROGRESS_LINE = Patterns.compile("slayer.SlayerQuest.PROGRESS_LINE", "^\\(?\\s*([\\d,.]+[kKmM]?)\\s*/\\s*([\\d,.]+[kKmM]?)\\s*\\)?\\s*(.*)$");
	// "SLAYER QUEST STARTED!"
	private static final Pattern CHAT_STARTED = Patterns.compile("slayer.SlayerQuest.CHAT_STARTED", "^\\s*SLAYER QUEST STARTED!?\\s*$");
	// "SLAYER QUEST COMPLETE!"
	private static final Pattern CHAT_COMPLETE = Patterns.compile("slayer.SlayerQuest.CHAT_COMPLETE", "^\\s*SLAYER QUEST COMPLETED?!?\\s*$");
	// "SLAYER QUEST FAILED!"
	private static final Pattern CHAT_FAILED = Patterns.compile("slayer.SlayerQuest.CHAT_FAILED", "^\\s*SLAYER QUEST FAILED!?\\s*$");
	/** Any chat line mentioning slayer, recorded for {@code /kumoe debug slayer} so wording changes are visible. */
	private static final Pattern CHAT_ANY_SLAYER = Patterns.compile("slayer.SlayerQuest.CHAT_ANY_SLAYER", "^(?i)(.*slayer.*)$");
	// "SLAYER BOSS SPAWNED!", "Your Slayer boss has spawned"
	private static final Pattern CHAT_SPAWNED = Patterns.compile("slayer.SlayerQuest.CHAT_SPAWNED", "^(?i).*(?:slayer boss spawned|slayer boss has spawned).*$");

	private static final long START_WINDOW_MS = 20_000;

	private static Quest current;
	private static String lastBoss;
	private static int lastTier;
	private static long startedAt;
	private static boolean alerted;
	private static boolean completedCounted;
	/** Start cost already charged for the current quest. */
	private static boolean startCounted;
	private static int ticks;
	private static int updates;

	private static final int LOG_SIZE = 20;
	private static final java.util.ArrayDeque<String> LOG = new java.util.ArrayDeque<>();

	private SlayerQuest() {}

	public static Quest current() { return current; }
	/** Boss name of the current or most recent quest, or null. */
	public static String lastBoss() { return lastBoss; }

	public static void init() {
		Safe.endTick(mc -> {
			if (++ticks < 5) return;
			ticks = 0;
			update();
		});
		ChatHooks.onChat(CHAT_STARTED, m -> {
			log("chat: quest started");
			// A new quest, even when it is the same boss and tier as the last one (the sidebar alone can't tell).
			startedAt = System.currentTimeMillis();
			startCounted = false;
			completedCounted = false;
			alerted = false;
		});
		ChatHooks.onChat(CHAT_COMPLETE, m -> {
			log("chat: quest complete (boss " + lastBoss + ", already counted " + completedCounted + ")");
			countComplete();
		});
		ChatHooks.onChat(CHAT_FAILED, m -> {
			log("chat: quest failed (boss " + lastBoss + ", already counted " + completedCounted + ")");
			if (lastBoss == null || completedCounted) return;
			completedCounted = true;
			SlayerProfit.onFailed(lastBoss);
		});
		ChatHooks.onChat(CHAT_SPAWNED, m -> {
			log("chat: boss spawned");
			alertSpawn(lastBoss == null ? "Slayer boss" : lastBoss);
		});
		ChatHooks.onChat(CHAT_ANY_SLAYER, m -> log("chat seen: \"" + m.group(1).strip() + "\""));

		TextHud.of("slayer.quest", "Slayer quest", SlayerQuest::hudLines)
			.title("Slayer")
			.refreshTicks(10)
			.minWidth(110)
			.at(0.02f, 0.45f)
			.showWhen(() -> SlayerSettings.QUEST_HUD.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	// ---------------------------------------------------------------- scoreboard

	private static void update() {
		if (!SkyBlock.inSkyBlock()) {
			current = null;
			return;
		}
		updates++;
		Quest q = parse(SkyBlock.scoreboardLines());
		Quest old = current;
		current = q;
		if (!sameShape(old, q)) log("sidebar: " + describe(old) + " -> " + describe(q));
		if (q == null) return;
		lastBoss = q.boss();
		lastTier = q.tierNum();

		boolean otherQuest = old == null || !old.boss().equals(q.boss()) || old.tierNum() != q.tierNum();
		// Same boss and tier again (e.g. auto-restarted quest): the sidebar goes from slain / failed back to progress.
		boolean restarted = old != null && !otherQuest && q.state() == State.PROGRESS
			&& (old.state() == State.SLAIN || old.state() == State.FAILED);
		if (otherQuest || restarted) {
			alerted = false;
			completedCounted = false;
		}
		if (!startCounted && startedAt > 0 && System.currentTimeMillis() - startedAt < START_WINDOW_MS) {
			startedAt = 0;
			startCounted = true;
			log("start cost charged: " + q.boss() + " " + q.tier());
			SlayerProfit.onStart(q.boss(), q.tierNum());
		}
		if (q.state() == State.BOSS) {
			if (old == null || old.state() != State.BOSS) alertSpawn(q.boss() + " " + q.tier());
		} else {
			alerted = false;
		}
		if (q.state() == State.SLAIN && old != null && old.state() == State.BOSS) {
			SlayerProfit.noteSlain();
			// Fallback in case the completion chat line is missed or worded differently; the chat hook dedups.
			countComplete();
		}
	}

	private static void countComplete() {
		if (lastBoss == null || completedCounted) return;
		completedCounted = true;
		log("boss counted: " + lastBoss);
		SlayerProfit.onComplete(lastBoss);
	}

	// ---------------------------------------------------------------- debug

	private static void log(String msg) {
		String time = java.time.LocalTime.now().withNano(0).toString();
		LOG.addLast(time + " " + msg);
		while (LOG.size() > LOG_SIZE) LOG.removeFirst();
		if (dev.janisfox.config.CoreSettings.DEBUG_MODE.get()) dev.janisfox.Kumoe.LOGGER.info("[slayer] {}", msg);
	}

	private static boolean sameShape(Quest a, Quest b) {
		if (a == null || b == null) return a == b;
		return a.boss().equals(b.boss()) && a.tierNum() == b.tierNum() && a.state() == b.state();
	}

	private static String describe(Quest q) {
		return q == null ? "none" : q.boss() + " " + q.tier() + " " + q.state();
	}

	/** State, parse result, the sidebar lines around the quest and recent slayer events, for {@code /kumoe debug slayer}. */
	public static List<String> debugDump() {
		List<String> out = new ArrayList<>();
		out.add("in SkyBlock: " + SkyBlock.inSkyBlock() + ", updates: " + updates + ", quest HUD on: " + SlayerSettings.QUEST_HUD.isEnabled()
			+ ", profit on: " + SlayerSettings.PROFIT.isEnabled());
		Quest q = current;
		out.add("parsed: " + (q == null ? "none" : describe(q) + " " + q.current() + "/" + q.max() + " " + q.unit()));
		out.add("last boss: " + lastBoss + " " + lastTier + ", start counted: " + startCounted + ", complete counted: " + completedCounted
			+ ", alerted: " + alerted + ", started chat: " + (startedAt == 0 ? "-" : (System.currentTimeMillis() - startedAt) + " ms ago"));
		List<String> lines = SkyBlock.scoreboardLines();
		int header = -1;
		for (int i = 0; i < lines.size(); i++) if (lines.get(i).toLowerCase(Locale.ROOT).contains("slayer")) { header = i; break; }
		if (header < 0) {
			out.add("sidebar: no line containing \"slayer\" (" + lines.size() + " lines)");
		} else {
			for (int i = header; i < Math.min(lines.size(), header + 3); i++) out.add("sidebar[" + i + "]: \"" + lines.get(i) + "\"");
		}
		if (LOG.isEmpty()) out.add("no slayer events yet");
		else out.addAll(LOG);
		return out;
	}

	private static void alertSpawn(String boss) {
		if (alerted || !SlayerSettings.BOSS_ALERT.isEnabled()) return;
		alerted = true;
		Notify.title("BOSS SPAWNED", boss, SlayerSettings.ALERT_SOUND.get());
	}

	static Quest parse(List<String> lines) {
		for (int i = 0; i < lines.size(); i++) {
			if (!HEADER_LINE.matcher(lines.get(i).trim()).matches()) continue;
			if (i + 1 >= lines.size()) return null;
			Matcher b = BOSS_LINE.matcher(lines.get(i + 1).trim());
			if (!b.matches()) return null;
			String tier = b.group(2);
			String third = i + 2 < lines.size() ? lines.get(i + 2).trim() : "";
			State state = State.PROGRESS;
			double cur = 0, max = 0;
			String unit = "";
			String lower = third.toLowerCase(Locale.ROOT);
			if (lower.contains("slay the boss")) state = State.BOSS;
			else if (lower.contains("boss slain")) state = State.SLAIN;
			else if (lower.contains("failed")) state = State.FAILED;
			else {
				Matcher p = PROGRESS_LINE.matcher(third);
				if (p.matches()) {
					cur = TextUtil.parseNumber(p.group(1));
					max = TextUtil.parseNumber(p.group(2));
					if (Double.isNaN(cur)) cur = 0;
					if (Double.isNaN(max)) max = 0;
					unit = p.group(3).trim();
				}
			}
			return new Quest(b.group(1), tier, roman(tier), state, cur, max, unit);
		}
		return null;
	}

	static int roman(String s) {
		return switch (s) {
			case "I" -> 1;
			case "II" -> 2;
			case "III" -> 3;
			case "IV" -> 4;
			case "V" -> 5;
			default -> 0;
		};
	}

	// ---------------------------------------------------------------- HUD

	static Component colored(String text, int argb) {
		return Component.literal(text).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(argb & 0xFFFFFF)));
	}

	private static List<Component> hudLines() {
		Quest q = current;
		if (q == null) return List.of();
		Theme t = Theme.current;
		List<Component> out = new ArrayList<>(4);
		out.add(colored(q.boss() + " " + q.tier(), t.accent()));
		switch (q.state()) {
			case PROGRESS -> {
				int pct = (int) Math.round(q.percent());
				int filled = (int) Math.round(q.percent() / 5f);
				MutableComponent bar = Component.empty();
				bar.append(colored("|".repeat(filled), t.accent()));
				bar.append(colored("|".repeat(20 - filled), t.textMuted()));
				bar.append(Component.literal(" " + pct + "%"));
				out.add(bar);
				if (q.max() > 0) {
					out.add(colored(TextUtil.formatCoins(q.current()) + " / " + TextUtil.formatCoins(q.max()) + " " + q.unit(), t.textMuted()));
				}
			}
			case BOSS -> out.add(colored("Slay the boss!", t.danger()));
			case SLAIN -> out.add(colored("Boss slain!", t.success()));
			case FAILED -> out.add(colored("Quest failed", t.danger()));
		}
		if (SlayerProfit.BOSSES.total() > 0) {
			out.add(colored(String.format(Locale.ROOT, "%.1f bosses/h (%d)", SlayerProfit.BOSSES.perHour(), (int) SlayerProfit.BOSSES.total()), t.textMuted()));
		}
		return out;
	}
}
