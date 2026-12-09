package dev.janisfox.polish;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.Patterns;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/**
 * Looks for a newer release on Modrinth once per session and tells the player in chat. Silent when the request
 * fails or the project has no matching version.
 */
final class UpdateChecker {
	/** First run of digits and dots in a version, e.g. {@code 1.2.3} out of {@code 1.2.3+26.2}. */
	private static final Pattern VERSION = Patterns.compile("polish.UpdateChecker.VERSION", "(\\d+(?:\\.\\d+)*)");
	private static final String PROJECT_URL = "https://modrinth.com/mod/kumoe";

	private static boolean started;
	private static volatile Component pending;
	private static boolean announced;

	private UpdateChecker() {}

	static String currentVersion() {
		return FabricLoader.getInstance().getModContainer(Kumoe.MOD_ID)
			.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");
	}

	/** Starts the (single) request of this session. */
	static void start() {
		if (started) return;
		started = true;
		String mc = SharedConstants.getCurrentVersion().name();
		String url = "https://api.modrinth.com/v2/project/kumoe/version?loaders="
			+ URLEncoder.encode("[\"fabric\"]", StandardCharsets.UTF_8)
			+ "&game_versions=" + URLEncoder.encode("[\"" + mc + "\"]", StandardCharsets.UTF_8);
		Http.getJson(url, Duration.ofHours(6)).whenComplete((json, error) -> {
			if (error != null) {
				Kumoe.LOGGER.debug("Update check failed: {}", error.toString());
				return;
			}
			try {
				handle(json);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.debug("Update check: unexpected response", e);
			}
		});
	}

	private static void handle(JsonElement json) {
		if (!json.isJsonArray()) return;
		JsonArray versions = json.getAsJsonArray();
		String current = currentVersion();
		for (JsonElement el : versions) {
			JsonObject v = el.getAsJsonObject();
			if (!"release".equals(optString(v, "version_type"))) continue;
			String number = optString(v, "version_number");
			if (number == null) continue;
			if (compare(number, current) > 0) {
				String id = optString(v, "id");
				String link = id == null ? PROJECT_URL : PROJECT_URL + "/version/" + id;
				pending = Component.literal("§7Kumoe §f" + number + "§7 is available (you have " + current + "). ")
					.append(Component.literal("§d[Open download page]").withStyle(Style.EMPTY
						.withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create(link)))));
			}
			return; // the list is newest first; only the first release matters
		}
	}

	/** Called every tick from the client thread; shows the message once the player is in a world. */
	static void tick(Minecraft mc) {
		if (announced || pending == null || mc.player == null) return;
		announced = true;
		Notify.chat(pending);
	}

	private static String optString(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
	}

	/** Numeric comparison of the leading dotted number of two versions; unparsable versions compare equal. */
	static int compare(String a, String b) {
		Matcher ma = VERSION.matcher(a), mb = VERSION.matcher(b);
		if (!ma.find() || !mb.find()) return 0;
		String[] pa = ma.group(1).split("\\."), pb = mb.group(1).split("\\.");
		for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
			long x = i < pa.length ? parse(pa[i]) : 0, y = i < pb.length ? parse(pb[i]) : 0;
			if (x != y) return Long.compare(x, y);
		}
		return 0;
	}

	private static long parse(String s) {
		try {
			return Long.parseLong(s);
		} catch (NumberFormatException e) {
			return 0;
		}
	}
}
