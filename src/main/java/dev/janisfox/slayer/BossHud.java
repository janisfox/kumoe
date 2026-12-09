package dev.janisfox.slayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Boss health HUD, RNG meter / remaining kills HUD, spawn soon alert, kill time message and the line to the own boss.
 * Everything is display only.
 */
public final class BossHud {
	// "RNG Meter - 45.2%", "RNG METER! ... (45%)": exact wording unknown, the first percent after "RNG Meter" counts.
	private static final Pattern RNG = Patterns.compile("slayer.BossHud.RNG", "(?i)RNG METER\\D{0,40}?(\\d+(?:\\.\\d+)?)\\s*%");

	/** Names of dungeon and world bosses shown when no slayer boss is around (substring, lower case). */
	private static final List<String> OTHER_BOSSES = List.of(
		"bonzo", "scarf", "the professor", "thorn", "livid", "sadan", "maxor", "storm", "goldor", "necron", "wither king",
		"bladesoul", "barbarian duke", "mage outlaw", "ashfang", "magma boss", "thunder", "lord jawbus", "reindrake",
		"yeti", "bal", "dragon", "arachne", "broodmother", "kuudra");

	/** Dungeon boss speech: {@code "[BOSS] Maxor: ..."}. The speaker is the current fight stage. */
	private static final Pattern DUNGEON_BOSS = Patterns.compile("slayer.BossHud.DUNGEON_BOSS", "^\\[BOSS] ([^:]{2,30}): ");
	/** Master mode F7 speakers in fight order, shown as phase numbers. */
	private static final List<String> F7_ORDER = List.of("Maxor", "Storm", "Goldor", "Necron", "Wither King");

	private static String dungeonStage;
	private static String dungeonFirst;
	private static long dungeonStageMs, dungeonStartMs;
	private static double rngPercent = -1;
	private static String rngBoss = "";
	private static double lastCurrent = -1;
	private static double perKill;
	private static boolean soonAlerted;
	private static SlayerQuest.State lastState;
	private static long bossStartMs;
	private static int ticks;

	private BossHud() {}

	public static void init() {
		ChatHooks.onChat(RNG, m -> {
			rngPercent = Double.parseDouble(m.group(1));
			rngBoss = SlayerQuest.lastBoss() == null ? "" : SlayerQuest.lastBoss();
		});
		ChatHooks.onChat(DUNGEON_BOSS, m -> {
			String who = m.group(1).strip();
			long now = System.currentTimeMillis();
			if (dungeonStage == null || now - dungeonStageMs > 600_000) {
				dungeonStartMs = now;
				dungeonFirst = who;
			}
			if (!who.equals(dungeonStage)) {
				dungeonStage = who;
				dungeonStageMs = now;
			}
		});
		SkyBlock.onIslandChange(i -> dungeonStage = null);
		Safe.endTick(mc -> {
			if (++ticks < 5) return;
			ticks = 0;
			track();
		});
		WorldRender.onRender(BossHud::renderLine);

		TextHud.of("slayer.boss_health", "Boss health", BossHud::bossLines)
			.title("Boss")
			.refreshTicks(5)
			.minWidth(120)
			.at(0.4f, 0.08f)
			.showWhen(() -> BossSettings.BOSS_HUD.isEnabled() && SkyBlock.inSkyBlock())
			.register();
		TextHud.of("slayer.meta", "Slayer extras", BossHud::metaLines)
			.title("Slayer extras")
			.refreshTicks(10)
			.minWidth(110)
			.at(0.02f, 0.62f)
			.showWhen(() -> BossSettings.META.isEnabled() && SkyBlock.inSkyBlock() && SlayerQuest.current() != null)
			.register();
	}

	/** Slayer kills needed until the boss spawns, or -1 when unknown. */
	public static int remainingKills() {
		SlayerQuest.Quest q = SlayerQuest.current();
		if (q == null || q.state() != SlayerQuest.State.PROGRESS || q.max() <= 0 || perKill <= 0) return -1;
		return (int) Math.max(0, Math.ceil((q.max() - q.current()) / perKill));
	}

	// ---------------------------------------------------------------- tracking

	private static void track() {
		SlayerQuest.Quest q = SlayerQuest.current();
		if (q == null) {
			lastCurrent = -1;
			perKill = 0;
			lastState = null;
			return;
		}
		if (q.state() == SlayerQuest.State.PROGRESS) {
			if (lastCurrent >= 0 && q.current() > lastCurrent) {
				double delta = q.current() - lastCurrent;
				if (q.max() <= 0 || delta < q.max() / 2) perKill = delta;
			}
			lastCurrent = q.current();
			int left = remainingKills();
			if (!soonAlerted && left >= 0 && left <= BossSettings.SOON_KILLS.get() && BossSettings.META.isEnabled()
				&& BossSettings.SOON_ALERT.get() && q.current() > 0) {
				soonAlerted = true;
				Notify.title("BOSS SOON", q.boss() + " spawns in " + left + (left == 1 ? " kill" : " kills"), true);
			}
		} else {
			lastCurrent = -1;
			soonAlerted = q.state() == SlayerQuest.State.BOSS && soonAlerted;
		}
		if (q.state() == SlayerQuest.State.PROGRESS && lastState != SlayerQuest.State.PROGRESS) soonAlerted = false;

		if (q.state() == SlayerQuest.State.BOSS && lastState != SlayerQuest.State.BOSS) bossStartMs = System.currentTimeMillis();
		if (q.state() == SlayerQuest.State.SLAIN && lastState == SlayerQuest.State.BOSS && bossStartMs > 0
			&& BossSettings.KILL_TIME.get() && BossSettings.META.isEnabled()) {
			Notify.chat(Component.literal("§7Boss killed in §f" + String.format(Locale.ROOT, "%.1fs", (System.currentTimeMillis() - bossStartMs) / 1000.0)));
		}
		lastState = q.state();
	}

	// ---------------------------------------------------------------- HUD

	private static List<Component> metaLines() {
		Theme t = Theme.current;
		List<Component> out = new ArrayList<>(3);
		int left = remainingKills();
		if (left >= 0) out.add(SlayerQuest.colored("Kills to spawn: " + left, t.text()));
		if (rngPercent >= 0) out.add(SlayerQuest.colored("RNG meter: " + String.format(Locale.ROOT, "%.1f%%", rngPercent) + (rngBoss.isEmpty() ? "" : " (" + rngBoss + ")"), t.textMuted()));
		if (out.isEmpty()) out.add(SlayerQuest.colored("Waiting for data...", t.textMuted()));
		return out;
	}

	private static List<Component> bossLines() {
		Theme t = Theme.current;
		SkyBlockMob mob = OwnBoss.mob();
		boolean own = mob != null;
		if (!own) mob = otherBoss();
		if (mob == null) return dungeonOnly(t);
		List<Component> out = new ArrayList<>(5);
		out.add(SlayerQuest.colored(mob.name(), t.accent()));
		long max = mob.maxHp() > 0 ? mob.maxHp() : (own ? OwnBoss.maxHp() : 0);
		String hp = TextUtil.formatCoinsShort(mob.hp()) + (max > 0 ? " / " + TextUtil.formatCoinsShort(max) : "");
		double frac = max > 0 ? Math.clamp((double) mob.hp() / max, 0, 1) : 1;
		int filled = (int) Math.round(frac * 20);
		MutableComponent bar = Component.empty();
		bar.append(SlayerQuest.colored("|".repeat(filled), t.accent()));
		bar.append(SlayerQuest.colored("|".repeat(20 - filled), t.textMuted()));
		out.add(bar);
		out.add(SlayerQuest.colored(hp, t.text()));
		if (own) {
			String phase = BossHelpers.phase();
			if (phase != null) out.add(SlayerQuest.colored(phase, t.danger()));
			long age = OwnBoss.ageMs();
			if (age > 0) out.add(SlayerQuest.colored(String.format(Locale.ROOT, "Time: %d:%02d", age / 60000, age / 1000 % 60), t.textMuted()));
		}
		if (!own && dungeonStage != null) addDungeonStage(out, t);
		return out;
	}

	/** Dungeon boss phase and fight time from the boss chat lines, when no boss entity is in range. */
	private static List<Component> dungeonOnly(Theme t) {
		if (dungeonStage == null || System.currentTimeMillis() - dungeonStageMs > 600_000) return List.of();
		List<Component> out = new ArrayList<>(3);
		out.add(SlayerQuest.colored(dungeonStage, t.accent()));
		addDungeonStage(out, t);
		return out;
	}

	private static void addDungeonStage(List<Component> out, Theme t) {
		int idx = F7_ORDER.indexOf(dungeonStage);
		boolean f7 = idx >= 0 && F7_ORDER.get(0).equals(dungeonFirst);
		out.add(SlayerQuest.colored(f7 ? "Phase " + (idx + 1) : "Stage: " + dungeonStage, t.danger()));
		long now = System.currentTimeMillis();
		long stage = now - dungeonStageMs, total = now - dungeonStartMs;
		out.add(SlayerQuest.colored(String.format(Locale.ROOT, "Phase time: %d:%02d  Fight: %d:%02d",
			stage / 60000, stage / 1000 % 60, total / 60000, total / 1000 % 60), t.textMuted()));
	}

	private static SkyBlockMob otherBoss() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return null;
		SkyBlockMob best = null;
		double bestDist = 70 * 70;
		for (SkyBlockMob mob : MobDetector.mobs()) {
			if (mob.entity() == null) continue;
			String n = mob.name().toLowerCase(Locale.ROOT);
			boolean boss = false;
			for (String b : OTHER_BOSSES) {
				if (n.contains(b)) {
					boss = true;
					break;
				}
			}
			if (!boss) continue;
			double d = mob.entity().distanceToSqr(mc.player);
			if (d < bestDist) {
				bestDist = d;
				best = mob;
			}
		}
		return best;
	}

	// ---------------------------------------------------------------- world

	private static void renderLine(WorldRender.Ctx ctx) {
		if (!BossSettings.OWN_LINE.isEnabled() || !SkyBlock.inSkyBlock()) return;
		Entity boss = OwnBoss.entity();
		if (boss == null) return;
		ctx.lineFromCrosshair(new Vec3(boss.getX(), boss.getY() + boss.getBbHeight() / 2, boss.getZ()),
			0xFF000000 | BossSettings.OWN_LINE_COLOR.get(), 2f, true);
	}
}
