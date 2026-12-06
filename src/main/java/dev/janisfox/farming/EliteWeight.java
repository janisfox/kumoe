package dev.janisfox.farming;

import java.time.Duration;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Elite farming weight and leaderboard rank from elitebot.dev, shown as a HUD in the Garden.
 *
 * <p><b>ASSUMED endpoints, verify:</b> {@code /weight/<uuid>} and {@code /leaderboard/rank/farmingweight/<uuid>}. The
 * JSON is searched for the first numeric field called {@code totalWeight} / {@code weight} and {@code rank} /
 * {@code position}. Failures leave the HUD showing "unavailable".
 *
 * <p><b>Default OFF:</b> api.elitebot.dev now redirects to api.eliteskyblock.com, whose terms forbid unapproved
 * public use. The feature stays disabled by default until approval is obtained.
 */
final class EliteWeight {
	private static final String BASE = "https://api.elitebot.dev";

	private static volatile List<Component> lines = List.of();
	private static volatile double weight = -1, rank = -1;
	private static volatile String state = "";
	private static long lastFetch;
	private static boolean fetching;

	private EliteWeight() {}

	static void init() {
		TextHud.of("farming.elite", "Elite farming weight", () -> lines)
			.title("Farming weight")
			.refreshTicks(20)
			.at(0.02f, 0.55f)
			.showWhen(() -> FarmingConfig.ELITE.isEnabled() && SkyBlock.isOn(Island.GARDEN) && !lines.isEmpty())
			.register();
		ClientTickEvents.END_CLIENT_TICK.register(EliteWeight::tick);
	}

	private static void tick(Minecraft mc) {
		if (mc.player == null || !FarmingConfig.ELITE.isEnabled() || !SkyBlock.isOn(Island.GARDEN)) return;
		long now = System.currentTimeMillis();
		if (!fetching && now - lastFetch > 30 * 60_000L) {
			fetching = true;
			lastFetch = now;
			String uuid = mc.player.getUUID().toString().replace("-", "");
			Http.getJson(BASE + "/weight/" + uuid, Duration.ofMinutes(30)).whenCompleteAsync((json, err) -> {
				if (err != null) {
					state = "unavailable";
					Kumoe.LOGGER.warn("Farming: elite weight unavailable: {}", err.toString());
				} else {
					weight = find(json, "totalweight", "weight");
					state = weight < 0 ? "unavailable" : "";
				}
				Http.getJson(BASE + "/leaderboard/rank/farmingweight/" + uuid, Duration.ofMinutes(30)).whenCompleteAsync((j2, e2) -> {
					fetching = false;
					rank = e2 != null ? -1 : find(j2, "rank", "position");
				}, Http.CLIENT_THREAD);
			}, Http.CLIENT_THREAD);
		}
		if (weight >= 0) {
			lines = rank >= 0
				? List.of(Component.literal("§7Weight: §f" + String.format("%,.2f", weight)), Component.literal("§7Rank: §f#" + String.format("%,d", (long) rank)))
				: List.of(Component.literal("§7Weight: §f" + String.format("%,.2f", weight)));
		} else {
			lines = state.isEmpty() ? List.of() : List.of(Component.literal("§7Weight: §8" + state));
		}
	}

	private static double find(JsonElement el, String... keys) {
		if (el == null) return -1;
		if (el.isJsonObject()) {
			JsonObject o = el.getAsJsonObject();
			for (String k : keys) {
				for (var e : o.entrySet()) {
					if (e.getKey().equalsIgnoreCase(k) && e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) return e.getValue().getAsDouble();
				}
			}
			for (var e : o.entrySet()) {
				double d = find(e.getValue(), keys);
				if (d >= 0) return d;
			}
		} else if (el.isJsonArray()) {
			for (JsonElement c : el.getAsJsonArray()) {
				double d = find(c, keys);
				if (d >= 0) return d;
			}
		} else if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
			return el.getAsDouble();
		}
		return -1;
	}
}
