package dev.janisfox.dungeons;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import net.minecraft.network.chat.Component;

/**
 * Floor 7 boss timers, from the boss dialogue (community wiki: Wither King, Goldor, Necron):
 * <ul>
 * <li>Wither King (M7): a dragon spawns every 30 s once the first two spawn; counts destroyed statues (5 to win).</li>
 * <li>Goldor: the gate opens 5 s after the last terminal, lever and device of a section ({@code (7/7)}).</li>
 * <li>Necron: his frenzy lasts about 10 s after he announces it.</li>
 * </ul>
 * Display only. Times are approximate; server lag stretches them.
 */
final class BossTimers {
	/** Chat: {@code "[BOSS] The Wither King: My enemies are now my strongest allies!"} (the first two dragons spawn). */
	private static final Pattern DRAGONS_START = Pattern.compile("^\\[BOSS\\] The Wither King: My enemies are now my strongest allies!$");
	/** Chat when a statue is destroyed: {@code "[BOSS] The Wither King: Oh, this one hurts!"}. */
	private static final Pattern STATUE = Pattern.compile("^\\[BOSS\\] The Wither King: (?:Oh, this one hurts!|My soul is disposable\\.|I have more of those\\.)$");
	/** Chat at the end of the fight: {@code "[BOSS] The Wither King: Incredible. You did what I couldn't do myself."} / {@code "Thank you for coming all the way here."}. */
	private static final Pattern KING_END = Pattern.compile("^\\[BOSS\\] The Wither King: (?:Incredible\\. You did what I couldn't do myself\\.|Thank you for coming all the way here\\.)$");
	/** Chat before the frenzy: {@code "[BOSS] Necron: WITNESS MY RAW NUCLEAR POWER!"}. */
	private static final Pattern FRENZY = Pattern.compile("^\\[BOSS\\] Necron: (?:WITNESS MY RAW NUCLEAR POWER!|Sometimes when you have a problem, you just need to destroy it all and start again\\.)$");

	static final long DRAGON_MS = 30_000, GATE_MS = 5_000, FRENZY_MS = 10_000;

	private static long dragonsSince, gateAt, frenzyUntil;
	private static int statues;

	private BossTimers() {}

	static void init() {
		ChatHooks.onChat(DRAGONS_START, m -> {
			dragonsSince = System.currentTimeMillis();
			statues = 0;
		});
		ChatHooks.onChat(STATUE, m -> statues = Math.min(5, statues + 1));
		ChatHooks.onChat(KING_END, m -> dragonsSince = 0);
		ChatHooks.onChat(FRENZY, m -> frenzyUntil = System.currentTimeMillis() + FRENZY_MS);
		ChatHooks.onChat(RunEvents.PROGRESS, m -> {
			if (m.group(3).equals(m.group(4))) gateAt = System.currentTimeMillis() + GATE_MS;
		});
		SkyBlock.onIslandChange(i -> reset());
		TextHud.of("dungeons.boss_timers", "F7 boss timers", BossTimers::lines)
			.title("Boss")
			.refreshTicks(2)
			.minWidth(110)
			.at(0.5f, 0.3f)
			.showWhen(() -> DungeonSettings.BOSS_HELPERS.isEnabled() && DungeonState.inRun() && active())
			.register();
	}

	private static void reset() {
		dragonsSince = gateAt = frenzyUntil = 0;
		statues = 0;
	}

	private static boolean active() {
		long now = System.currentTimeMillis();
		return (DungeonSettings.DRAGON_TIMER.get() && dragonsSince > 0)
			|| (DungeonSettings.GOLDOR_GATE.get() && gateAt > now)
			|| (DungeonSettings.NECRON_FRENZY.get() && frenzyUntil > now);
	}

	/** Time to the next dragon: dragons come every {@link #DRAGON_MS} after the first two. */
	static long untilNextDragon(long since, long now) {
		long elapsed = Math.max(0, now - since);
		return DRAGON_MS - elapsed % DRAGON_MS;
	}

	private static List<Component> lines() {
		Theme t = Theme.current;
		long now = System.currentTimeMillis();
		List<Component> out = new ArrayList<>(3);
		if (DungeonSettings.DRAGON_TIMER.get() && dragonsSince > 0) {
			out.add(line("Next dragon ~" + seconds(untilNextDragon(dragonsSince, now)) + " · statues " + statues + "/5", t.text()));
		}
		if (DungeonSettings.GOLDOR_GATE.get() && gateAt > now) out.add(line("Gate opens in " + seconds(gateAt - now), t.accent()));
		if (DungeonSettings.NECRON_FRENZY.get() && frenzyUntil > now) out.add(line("Necron frenzy ~" + seconds(frenzyUntil - now), t.text()));
		return out;
	}

	private static String seconds(long ms) {
		return String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
	}

	private static Component line(String text, int color) {
		return Component.literal(text).withColor(color & 0xFFFFFF);
	}
}
