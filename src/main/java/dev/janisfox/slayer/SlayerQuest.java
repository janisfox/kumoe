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
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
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

	// "Revenant Horror IV"
	private static final Pattern BOSS_LINE = Pattern.compile("^(.+?) (I{1,3}|IV|V)$");
	// "(123/1,500) Combat XP", "(1.2k/1.5k) Combat XP", "(3/10) Kills"
	private static final Pattern PROGRESS_LINE = Pattern.compile("^\\(([\\d,.]+[kKmM]?)/([\\d,.]+[kKmM]?)\\) (.+)$");
	// "SLAYER QUEST STARTED!"
	private static final Pattern CHAT_STARTED = Pattern.compile("^\\s*SLAYER QUEST STARTED!\\s*$");
	// "SLAYER QUEST COMPLETE!"
	private static final Pattern CHAT_COMPLETE = Pattern.compile("^\\s*SLAYER QUEST COMPLETE!\\s*$");
	// "SLAYER QUEST FAILED!"
	private static final Pattern CHAT_FAILED = Pattern.compile("^\\s*SLAYER QUEST FAILED!\\s*$");
	// "SLAYER BOSS SPAWNED!", "Your Slayer boss has spawned"
	private static final Pattern CHAT_SPAWNED = Pattern.compile("^(?i).*(?:slayer boss spawned|slayer boss has spawned).*$");

	private static final long START_WINDOW_MS = 20_000;

	private static Quest current;
	private static String lastBoss;
	private static int lastTier;
	private static long startedAt;
	private static boolean alerted;
	private static boolean completedCounted;
	private static int ticks;

	private SlayerQuest() {}

	public static Quest current() { return current; }
	/** Boss name of the current or most recent quest, or null. */
	public static String lastBoss() { return lastBoss; }

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < 5) return;
			ticks = 0;
			update();
		});
		ChatHooks.onChat(CHAT_STARTED, m -> startedAt = System.currentTimeMillis());
		ChatHooks.onChat(CHAT_COMPLETE, m -> {
			if (lastBoss == null || completedCounted) return;
			completedCounted = true;
			SlayerProfit.onComplete(lastBoss);
		});
		ChatHooks.onChat(CHAT_FAILED, m -> {
			if (lastBoss == null) return;
			completedCounted = true;
			SlayerProfit.onFailed(lastBoss);
		});
		ChatHooks.onChat(CHAT_SPAWNED, m -> alertSpawn(lastBoss == null ? "Slayer boss" : lastBoss));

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
		Quest q = parse(SkyBlock.scoreboardLines());
		Quest old = current;
		current = q;
		if (q == null) return;
		lastBoss = q.boss();
		lastTier = q.tierNum();

		boolean isNew = old == null || !old.boss().equals(q.boss()) || old.tierNum() != q.tierNum();
		if (isNew) {
			alerted = false;
			completedCounted = false;
			if (System.currentTimeMillis() - startedAt < START_WINDOW_MS) {
				startedAt = 0;
				SlayerProfit.onStart(q.boss(), q.tierNum());
			}
		}
		if (q.state() == State.BOSS) {
			if (old == null || old.state() != State.BOSS) alertSpawn(q.boss() + " " + q.tier());
		} else {
			alerted = false;
		}
		if (q.state() == State.SLAIN && (old == null || old.state() != State.SLAIN)) SlayerProfit.noteSlain();
	}

	private static void alertSpawn(String boss) {
		if (alerted || !SlayerSettings.BOSS_ALERT.isEnabled()) return;
		alerted = true;
		Notify.title("BOSS SPAWNED", boss, SlayerSettings.ALERT_SOUND.get());
	}

	static Quest parse(List<String> lines) {
		for (int i = 0; i < lines.size(); i++) {
			if (!lines.get(i).equals("Slayer Quest")) continue;
			if (i + 1 >= lines.size()) return null;
			Matcher b = BOSS_LINE.matcher(lines.get(i + 1));
			if (!b.matches()) return null;
			String tier = b.group(2);
			String third = i + 2 < lines.size() ? lines.get(i + 2) : "";
			State state = State.PROGRESS;
			double cur = 0, max = 0;
			String unit = "";
			if (third.equalsIgnoreCase("Slay the boss!")) state = State.BOSS;
			else if (third.equalsIgnoreCase("Boss slain!")) state = State.SLAIN;
			else if (third.equalsIgnoreCase("Quest failed!")) state = State.FAILED;
			else {
				Matcher p = PROGRESS_LINE.matcher(third);
				if (p.matches()) {
					cur = TextUtil.parseNumber(p.group(1));
					max = TextUtil.parseNumber(p.group(2));
					unit = p.group(3);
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
