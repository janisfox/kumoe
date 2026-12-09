package dev.janisfox.farming;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Jacob's Farming Contest timer.
 *
 * <p><b>Schedule (ASSUMED, verify):</b> a contest starts every real hour at :15 and lasts 20 minutes (one SkyBlock
 * day, every third SkyBlock day). The next/current contest is derived from the wall clock only.
 *
 * <p><b>Crops:</b> {@value #URL} is fetched (cached 5 minutes) and parsed defensively: the first array found under a
 * key called {@code crops} (strings, or objects with a {@code crop}/{@code name} field) is used; if there is none, any
 * known crop names in the first array of strings found anywhere are used. Only the first three are kept. The response
 * format and whether "now" returns the current or the next contest are unverified. On failure the HUD shows
 * "unknown crops".
 *
 * <p><b>Score:</b> taken from scoreboard lines such as {@code Collected 12,345} and {@code GOLD with 12,345}. No
 * public medal threshold source is assumed, so none are shown.
 */
public final class ContestTracker {
	private static final String URL = "https://api.elitebot.dev/contests/at/now";
	private static final long HOUR = 3_600_000L, MINUTE = 60_000L;
	private static final long OFFSET = 15 * MINUTE, LENGTH = 20 * MINUTE;
	/** Scoreboard: {@code Collected 12,345}. */
	private static final Pattern SB_COLLECTED = Patterns.compile("farming.ContestTracker.SB_COLLECTED", "^Collected ([\\d,]+)");
	/** Scoreboard: {@code BRONZE with 12,345} (also SILVER, GOLD, PLATINUM, DIAMOND). */
	private static final Pattern SB_MEDAL = Patterns.compile("farming.ContestTracker.SB_MEDAL", "^([A-Z]+) with ([\\d,]+)");
	/** Scoreboard: {@code Top 12.5%} or {@code #123}. */
	private static final Pattern SB_POSITION = Patterns.compile("farming.ContestTracker.SB_POSITION", "^(?:Top [\\d.]+%|#[\\d,]+)");

	private static volatile List<Crops> crops = List.of();
	private static volatile boolean fetchFailed;
	private static volatile long lastFetch;
	private static boolean fetching;
	private static long notifiedFor;
	private static boolean wasActive;
	private static long lastCollected = -1;
	private static String lastMedal;
	private static int ticks;
	private static List<Component> lines = List.of();

	private ContestTracker() {}

	static void init() {
		Safe.endTick(ContestTracker::tick);
		TextHud.of("farming.contest", "Jacob's contest", () -> lines)
			.title("Jacob's Contest")
			.refreshTicks(10)
			.at(0.02f, 0.05f)
			.showWhen(() -> FarmingConfig.CONTEST.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	/** Start of the current contest if one is running, else of the next one. */
	private static long contestStart(long now) {
		long start = now - now % HOUR + OFFSET;
		if (now >= start + LENGTH) start += HOUR;
		return start;
	}

	private static void tick(Minecraft mc) {
		if (mc.level == null || !FarmingConfig.CONTEST.isEnabled() || !SkyBlock.inSkyBlock()) return;
		if (++ticks % 10 != 0) return;
		long now = System.currentTimeMillis();
		long start = contestStart(now);
		boolean active = now >= start;
		maybeFetch(now);
		if (FarmingConfig.CONTEST_MEDALS.isEnabled()) ContestMedals.maybeFetch(now);
		if (wasActive && !active) {
			Crops farmed = CropTracker.currentCrop();
			if (farmed == null || !crops.contains(farmed)) farmed = crops.isEmpty() ? farmed : crops.get(0);
			ContestMedals.finish(farmed, lastCollected, lastMedal);
			lastCollected = -1;
			lastMedal = null;
		}
		wasActive = active;
		if (!active && FarmingConfig.CONTEST_ALERT.isEnabled()) maybeAlert(now, start);
		lines = build(now, start, active);
	}

	private static void maybeFetch(long now) {
		if (fetching || now - lastFetch < 5 * MINUTE) return;
		fetching = true;
		lastFetch = now;
		Http.getJson(URL, Duration.ofMinutes(5)).whenCompleteAsync((json, err) -> {
			fetching = false;
			if (err != null) {
				fetchFailed = true;
				Kumoe.LOGGER.warn("Farming: contest crops unavailable: {}", err.toString());
				return;
			}
			try {
				List<Crops> parsed = parseCrops(json);
				crops = parsed;
				fetchFailed = parsed.isEmpty();
			} catch (RuntimeException e) {
				fetchFailed = true;
				Kumoe.LOGGER.warn("Farming: unexpected contest response: {}", e.toString());
			}
		}, Http.CLIENT_THREAD);
	}

	// ---------------------------------------------------------------- parsing

	static List<Crops> parseCrops(JsonElement json) {
		JsonArray arr = findCropsArray(json);
		Set<Crops> out = new LinkedHashSet<>();
		if (arr != null) collect(arr, out);
		return List.copyOf(new ArrayList<>(out).subList(0, Math.min(3, out.size())));
	}

	private static JsonArray findCropsArray(JsonElement el) {
		if (el.isJsonObject()) {
			JsonObject o = el.getAsJsonObject();
			if (o.has("crops") && o.get("crops").isJsonArray()) return o.getAsJsonArray("crops");
			for (var e : o.entrySet()) {
				JsonArray found = findCropsArray(e.getValue());
				if (found != null) return found;
			}
		} else if (el.isJsonArray()) {
			JsonArray a = el.getAsJsonArray();
			for (JsonElement child : a) {
				if (child.isJsonPrimitive() && Crops.byName(child.getAsString()) != null) return a;
			}
			for (JsonElement child : a) {
				JsonArray found = findCropsArray(child);
				if (found != null) return found;
			}
		}
		return null;
	}

	private static void collect(JsonArray arr, Set<Crops> out) {
		for (JsonElement el : arr) {
			String name = null;
			if (el.isJsonPrimitive()) name = el.getAsString();
			else if (el.isJsonObject()) {
				JsonObject o = el.getAsJsonObject();
				if (o.has("crop")) name = o.get("crop").getAsString();
				else if (o.has("name")) name = o.get("name").getAsString();
			}
			Crops c = Crops.byName(name);
			if (c != null) out.add(c);
		}
	}

	// ---------------------------------------------------------------- alert

	private static void maybeAlert(long now, long start) {
		if (notifiedFor == start) return;
		long lead = FarmingConfig.CONTEST_MINUTES.get() * MINUTE;
		if (start - now > lead) return;
		List<Crops> cur = crops;
		List<String> favs = FarmingConfig.FAVORITE_CROPS.get();
		List<Crops> hits = new ArrayList<>();
		for (Crops c : cur) {
			if (favs.isEmpty()) { hits.add(c); continue; }
			for (String f : favs) if (Crops.byName(f) == c) { hits.add(c); break; }
		}
		if (!favs.isEmpty() && hits.isEmpty()) {
			if (!cur.isEmpty()) notifiedFor = start; // crops known and none is a favorite: stay quiet
			return;
		}
		notifiedFor = start;
		String list = cur.isEmpty() ? "unknown crops" : names(cur);
		Notify.toast("Jacob's Contest soon", "In " + formatDuration(start - now) + ": " + list, true);
	}

	// ---------------------------------------------------------------- HUD

	private static List<Component> build(long now, long start, boolean active) {
		List<Component> out = new ArrayList<>(6);
		if (active) {
			out.add(Component.literal("§7Ends in: §a" + formatDuration(start + LENGTH - now)));
		} else {
			out.add(Component.literal("§7Next in: §f" + formatDuration(start - now)));
		}
		List<Crops> cur = crops;
		out.add(Component.literal("§7Crops: §f" + (cur.isEmpty() ? (fetchFailed ? "unknown crops" : "loading...") : names(cur))));
		if (active) {
			for (String raw : SkyBlock.scoreboardLines()) {
				String line = TextUtil.clean(raw);
				Matcher m;
				if ((m = SB_COLLECTED.matcher(line)).find()) {
					lastCollected = (long) TextUtil.parseNumber(m.group(1));
					out.add(Component.literal("§7Collected: §f" + m.group(1)));
				} else if ((m = SB_MEDAL.matcher(line)).find()) {
					lastMedal = m.group(1);
					if (lastCollected < 0) lastCollected = (long) TextUtil.parseNumber(m.group(2));
					out.add(Component.literal("§7" + capitalize(m.group(1)) + ": §f" + m.group(2)));
				} else if (SB_POSITION.matcher(line).find()) out.add(Component.literal("§7Position: §f" + line));
			}
		}
		if (FarmingConfig.CONTEST_MEDALS.isEnabled()) out.addAll(ContestMedals.lines(cur, active ? lastCollected : -1, CropTracker.currentCrop()));
		return out;
	}

	private static String names(List<Crops> list) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < list.size(); i++) sb.append(i == 0 ? "" : ", ").append(list.get(i).displayName);
		return sb.toString();
	}

	private static String capitalize(String s) {
		return s.isEmpty() ? s : s.charAt(0) + s.substring(1).toLowerCase(Locale.ROOT);
	}

	private static String formatDuration(long ms) {
		long s = Math.max(0, ms / 1000);
		return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
	}
}
