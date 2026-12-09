package dev.janisfox.dungeons;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import com.google.gson.JsonObject;

import dev.janisfox.profile.ProfileApi;
import dev.janisfox.profile.Levels;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.CommandSender;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/**
 * Event driven helpers of a run: score alerts, crypt reminder, mimic / prince, deaths, terminal progress and times,
 * splits, teammate alerts, leap and party join lines. Everything is information display; the only chat output is
 * through {@link CommandSender#sendOptIn} with settings that default to off.
 */
final class RunEvents {
	// Chat: "A Prince falls. +1 Bonus Score"
	private static final Pattern PRINCE = Patterns.compile("dungeons.RunEvents.PRINCE", "^\\s*A Prince falls\\. \\+1 Bonus Score\\s*$");
	// Chat: " ☠ Name was killed by Zombie and became a ghost." / " ☠ You died and became a ghost."
	private static final Pattern DEATH = Patterns.compile("dungeons.RunEvents.DEATH", "^\\s*☠ (\\w{3,16}|You) .*became a ghost\\.?\\s*$");
	// Chat: "Name activated a terminal! (3/7)", "Name completed a device! (1/1)", "Name activated a lever! (2/2)"
	private static final Pattern PROGRESS = Patterns.compile("dungeons.RunEvents.PROGRESS", "^(\\w{3,16}) (?:activated|completed) a (terminal|device|lever)! \\((\\d+)/(\\d+)\\)$");
	// Chat: "[BOSS] The Watcher: Oh.. hello?" (blood door opened; the Watcher greets differently per floor, verify wording)
	private static final Pattern BLOOD_OPENED = Patterns.compile("dungeons.RunEvents.BLOOD_OPENED", "^\\[BOSS\\] The Watcher: (?:Congratulations, you made it through the Entrance\\.|Ah, you've finally arrived\\.|Ah, we meet again.*|So you made it this far.*|You've managed to scratch and claw your way here, eh\\?|I'm starting to get tired of seeing you around here.*|Oh\\.\\. hello\\?|Things feel a little more roomy now, eh\\?)$");
	// Chat: "[BOSS] The Watcher: You have proven yourself. You may pass." (blood cleared)
	private static final Pattern BLOOD_DONE = Patterns.compile("dungeons.RunEvents.BLOOD_DONE", "^\\[BOSS\\] The Watcher: You have proven yourself.*$");
	// Chat: "[BOSS] Maxor: WELL! WELL! WELL!" (first line of the floor boss)
	private static final Pattern BOSS_LINE = Patterns.compile("dungeons.RunEvents.BOSS_LINE", "^\\[BOSS\\] (?!The Watcher)([^:]+): .*$");
	// Chat at the end of a run: "                     Team Score: 305 (S+)"
	private static final Pattern TEAM_SCORE = Patterns.compile("dungeons.RunEvents.TEAM_SCORE", "^\\s*Team Score: (\\d+) \\((.+)\\)\\s*$");
	// Chat: "You have teleported to Name!" (spirit leap)
	private static final Pattern LEAPED = Patterns.compile("dungeons.RunEvents.LEAPED", "^You have teleported to (\\w{3,16})!$");
	// Chat: "Party Finder > Name joined the dungeon group! (Archer Level 50)"
	private static final Pattern PF_JOIN = Patterns.compile("dungeons.RunEvents.PF_JOIN", "^Party Finder > (\\w{3,16}) joined the dungeon group! \\((\\w+) Level (\\d+)\\)$");

	private static final String[] SPLIT_NAMES = {"Blood opened", "Blood done", "Boss entered", "Finished"};

	private static int seenRun = -1;
	private static final Map<String, Integer> DEATHS = new LinkedHashMap<>();
	/** player -> {terminals, devices, levers}. */
	private static final Map<String, int[]> PROGRESS_BY_PLAYER = new LinkedHashMap<>();
	private static final int[] TOTALS = new int[3];
	private static final int[] MAXES = new int[3];
	private static final List<String> TERMINAL_TIMES = new ArrayList<>();
	private static long terminalOpenedAt;
	private static boolean terminalWasOpen;
	private static final int[] SPLITS = {-1, -1, -1, -1};

	private static final Map<String, Long> LOW_HEALTH_AT = new HashMap<>();
	private static final Map<String, Long> LAST_SEEN = new HashMap<>();
	private static final Map<String, Boolean> WARNED_MISSING = new HashMap<>();

	private RunEvents() {}

	static void init() {
		ChatHooks.onChat(PRINCE, m -> {
			if (DungeonState.inRun() && DungeonSettings.RUN_ALERTS.isEnabled()) Notify.chat("Prince killed (+1 bonus score)");
		});
		ChatHooks.onChat(DEATH, m -> {
			if (!DungeonState.inRun()) return;
			String who = m.group(1);
			if (who.equals("You")) who = selfName();
			DEATHS.merge(who, 1, Integer::sum);
		});
		ChatHooks.onChat(PROGRESS, m -> {
			if (!DungeonState.inRun()) return;
			String who = m.group(1);
			int kind = switch (m.group(2)) {
				case "terminal" -> 0;
				case "device" -> 1;
				default -> 2;
			};
			TOTALS[kind] = Integer.parseInt(m.group(3));
			MAXES[kind] = Integer.parseInt(m.group(4));
			PROGRESS_BY_PLAYER.computeIfAbsent(who, k -> new int[3])[kind]++;
			if (kind == 0 && who.equals(selfName()) && terminalOpenedAt > 0) {
				double s = (System.nanoTime() - terminalOpenedAt) / 1e9;
				TERMINAL_TIMES.add(String.format("%.2fs", s));
				if (TERMINAL_TIMES.size() > 7) TERMINAL_TIMES.remove(0);
			}
			terminalOpenedAt = 0;
		});
		ChatHooks.onChat(BLOOD_OPENED, m -> split(0));
		ChatHooks.onChat(BLOOD_DONE, m -> split(1));
		ChatHooks.onChat(BOSS_LINE, m -> {
			if (SPLITS[2] < 0) split(2);
		});
		ChatHooks.onChat(TEAM_SCORE, m -> split(3));
		ChatHooks.onChat(LEAPED, m -> {
			if (DungeonState.inRun() && DungeonSettings.TEAMMATES.isEnabled()) {
				CommandSender.sendOptIn("/pc Leaped to " + m.group(1), DungeonSettings.LEAP_ANNOUNCE);
			}
		});
		ChatHooks.onChat(PF_JOIN, m -> {
			if (DungeonSettings.PARTY_JOIN.isEnabled()) {
				Notify.chat(m.group(1) + " joined as " + m.group(2) + " " + m.group(3));
				if (DungeonSettings.PARTY_JOIN_API.get()) lookupJoiner(m.group(1));
			}
		});
		MobDetector.onMobDespawn(RunEvents::mobGone);

		Safe.endTick(mc -> {
			if (mc.player == null || mc.level == null) return;
			if (DungeonState.runId != seenRun) {
				seenRun = DungeonState.runId;
				clearRun();
			}
			if (!DungeonState.inRun()) return;
			if (mc.player.tickCount % 10 == 0) {
				scoreAlerts();
				cryptReminder();
			}
			trackTerminal(mc);
			if (mc.player.tickCount % 5 == 0) teammates(mc);
		});

		TextHud.of("dungeons.deaths", "Dungeon deaths", RunEvents::deathLines)
			.title("Deaths").refreshTicks(10).at(0.80f, 0.55f).minWidth(70)
			.showWhen(() -> DungeonSettings.RUN_ALERTS.isEnabled() && DungeonSettings.DEATH_HUD.get() && DungeonState.inRun() && !DEATHS.isEmpty())
			.register();
		TextHud.of("dungeons.terminals", "Terminal status", RunEvents::terminalLines)
			.title("Terminals").refreshTicks(10).at(0.80f, 0.62f).minWidth(90)
			.showWhen(() -> DungeonSettings.BOSS.isEnabled() && DungeonState.inRun() && (MAXES[0] + MAXES[1] + MAXES[2] > 0))
			.register();
		TextHud.of("dungeons.splits", "Run splits", RunEvents::splitLines)
			.title("Splits").refreshTicks(10).at(0.80f, 0.75f).minWidth(90)
			.showWhen(() -> DungeonSettings.SPLITS.isEnabled() && DungeonState.inRun())
			.register();
	}

	/** Cata level and secrets of a joining player from the Hypixel API (needs the API key of the Profile settings; silent without). */
	private static void lookupJoiner(String name) {
		ProfileApi.load(name).thenAccept(result -> {
			ProfileApi.Entry entry = null;
			for (ProfileApi.Entry e : result.profiles()) {
				if (entry == null || e.selected()) entry = e;
			}
			if (entry == null) return;
			JsonObject dungeons = entry.member().has("dungeons") && entry.member().get("dungeons").isJsonObject()
				? entry.member().getAsJsonObject("dungeons") : new JsonObject();
			long secrets = dungeons.has("secrets") ? dungeons.get("secrets").getAsLong() : 0;
			JsonObject types = dungeons.has("dungeon_types") && dungeons.get("dungeon_types").isJsonObject()
				? dungeons.getAsJsonObject("dungeon_types") : new JsonObject();
			JsonObject cata = types.has("catacombs") && types.get("catacombs").isJsonObject() ? types.getAsJsonObject("catacombs") : new JsonObject();
			double xp = cata.has("experience") ? cata.get("experience").getAsDouble() : 0;
			int level = Levels.compute(xp, Levels.CATACOMBS, 0, 200, Levels.CATA_OVERFLOW).level();
			Notify.chat(name + ": Catacombs " + level + ", " + String.format("%,d", secrets) + " secrets");
		}).exceptionally(e -> null);
	}

	private static String selfName() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player == null ? "" : mc.player.getGameProfile().name();
	}

	private static void clearRun() {
		DEATHS.clear();
		PROGRESS_BY_PLAYER.clear();
		TERMINAL_TIMES.clear();
		java.util.Arrays.fill(TOTALS, 0);
		java.util.Arrays.fill(MAXES, 0);
		java.util.Arrays.fill(SPLITS, -1);
		terminalOpenedAt = 0;
		LOW_HEALTH_AT.clear();
		LAST_SEEN.clear();
		WARNED_MISSING.clear();
	}

	private static void split(int i) {
		if (DungeonState.inRun() && SPLITS[i] < 0) SPLITS[i] = Math.max(0, DungeonState.elapsedSeconds);
	}

	// ---------------------------------------------------------------- alerts

	private static void scoreAlerts() {
		DungeonState.Score s = DungeonState.score();
		if (s == null) return;
		if (s.total() >= 270 && !DungeonState.alerted270) {
			DungeonState.alerted270 = true;
			if (DungeonSettings.SCORE.isEnabled() && DungeonSettings.ALERT_270.get()) Notify.title("S reached", "Score " + s.total(), true);
		}
		if (s.total() >= 270 && !DungeonState.announced270 && DungeonSettings.SCORE.isEnabled()) {
			if (CommandSender.sendOptIn("/pc 270 score", DungeonSettings.ANNOUNCE_SCORE)) DungeonState.announced270 = true;
		}
		if (s.total() >= 300 && !DungeonState.announced300 && DungeonSettings.SCORE.isEnabled()) {
			if (CommandSender.sendOptIn("/pc 300 score", DungeonSettings.ANNOUNCE_SCORE)) DungeonState.announced300 = true;
		}
	}

	private static void cryptReminder() {
		int minutes = DungeonSettings.CRYPT_REMINDER.get();
		if (!DungeonSettings.RUN_ALERTS.isEnabled() || minutes <= 0 || DungeonState.cryptWarned || DungeonState.finished) return;
		if (DungeonState.elapsedSeconds >= minutes * 60 && DungeonState.crypts < 5) {
			DungeonState.cryptWarned = true;
			Notify.toast("Crypts", DungeonState.crypts + " / 5 crypts found", true);
		}
	}

	private static void mobGone(SkyBlockMob mob) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !DungeonState.inRun() || !DungeonSettings.RUN_ALERTS.isEnabled()) return;
		if (!mob.name().toLowerCase(java.util.Locale.ROOT).contains("mimic")) return;
		if (mob.entity() == null || mob.entity().distanceTo(mc.player) > 12) return; // unloaded far away, not killed
		if (DungeonState.mimicKilled) return;
		DungeonState.mimicKilled = true;
		Notify.chat("Mimic killed");
		CommandSender.sendOptIn("/pc Mimic Killed!", DungeonSettings.ANNOUNCE_MIMIC);
	}

	private static void trackTerminal(Minecraft mc) {
		boolean open = DungeonSettings.BOSS.isEnabled()
			&& mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> s
			&& TerminalSolvers.isTerminalTitle(ContainerHooks.title(s));
		if (open && !terminalWasOpen) terminalOpenedAt = System.nanoTime();
		terminalWasOpen = open;
	}

	// ---------------------------------------------------------------- teammates

	private static void teammates(Minecraft mc) {
		if (!DungeonSettings.TEAMMATES.isEnabled()) return;
		long now = System.currentTimeMillis();
		int threshold = DungeonSettings.LOW_HEALTH.get();
		if (threshold > 0) {
			String self = selfName();
			for (Player p : mc.level.players()) {
				String name = p.getGameProfile().name();
				if (name.equals(self) || !DungeonRoster.contains(name) || p.getMaxHealth() <= 0) continue;
				int pct = Math.round(p.getHealth() * 100f / p.getMaxHealth());
				if (pct >= threshold || p.getHealth() <= 0) continue;
				Long last = LOW_HEALTH_AT.get(name);
				if (last != null && now - last < 15000) continue;
				LOW_HEALTH_AT.put(name, now);
				Notify.toast("Low health", name + " at " + pct + "%", true);
			}
		}
		if (DungeonSettings.MISSING_WARN.get() && DungeonState.elapsedSeconds > 20) {
			List<DungeonRoster.Member> members = DungeonRoster.members();
			for (DungeonRoster.Member m : members) {
				LAST_SEEN.put(m.name(), now);
				WARNED_MISSING.remove(m.name());
			}
			if (members.isEmpty()) return;
			for (var e : LAST_SEEN.entrySet()) {
				if (now - e.getValue() > 15000 && WARNED_MISSING.putIfAbsent(e.getKey(), true) == null) {
					Notify.toast("Teammate missing", e.getKey() + " left the tab list", true);
				}
			}
		}
	}

	// ---------------------------------------------------------------- HUD text

	private static Component line(String text, int argb) {
		return Component.literal(text).withColor(argb & 0xFFFFFF);
	}

	private static List<Component> deathLines() {
		List<Component> out = new ArrayList<>(DEATHS.size());
		Theme t = Theme.current;
		for (var e : DEATHS.entrySet()) out.add(line(e.getKey() + "  " + e.getValue(), t.danger()));
		return out;
	}

	private static List<Component> terminalLines() {
		List<Component> out = new ArrayList<>(8);
		Theme t = Theme.current;
		String[] names = {"Terminals", "Devices", "Levers"};
		for (int i = 0; i < 3; i++) {
			if (MAXES[i] <= 0) continue;
			out.add(line(names[i] + " " + TOTALS[i] + "/" + MAXES[i], TOTALS[i] >= MAXES[i] ? t.success() : t.text()));
		}
		for (var e : PROGRESS_BY_PLAYER.entrySet()) {
			int[] c = e.getValue();
			out.add(line(e.getKey() + "  " + c[0] + "T " + c[1] + "D " + c[2] + "L", t.textMuted()));
		}
		if (!TERMINAL_TIMES.isEmpty()) out.add(line("Yours: " + String.join(" ", TERMINAL_TIMES), t.accent()));
		return out;
	}

	private static String mmss(int s) {
		return String.format("%02d:%02d", s / 60, s % 60);
	}

	private static List<Component> splitLines() {
		List<Component> out = new ArrayList<>(6);
		Theme t = Theme.current;
		out.add(line("Run " + (DungeonState.elapsedSeconds < 0 ? "--:--" : mmss(DungeonState.elapsedSeconds)), t.text()));
		for (int i = 0; i < SPLITS.length; i++) {
			if (SPLITS[i] >= 0) out.add(line(SPLIT_NAMES[i] + " " + mmss(SPLITS[i]), t.textMuted()));
		}
		if (SPLITS[0] >= 0 && SPLITS[1] >= 0) out.add(line("Blood camp " + (SPLITS[1] - SPLITS[0]) + "s", t.accent()));
		return out;
	}
}
