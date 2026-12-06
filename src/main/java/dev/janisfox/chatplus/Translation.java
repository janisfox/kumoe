package dev.janisfox.chatplus;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import dev.janisfox.Kumoe;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.net.Http;
import dev.janisfox.ui.Notify;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Chat translation. Opt-in and off by default: while enabled, the text of other players' chat messages is sent to a
 * public translation endpoint (Google's {@code translate.googleapis.com}, no key) and the result is shown as a
 * client-side line below the message. Only the message text is sent, never your name or session.
 */
public final class Translation {
	private static final String HOST = "translate.googleapis.com";

	public static final Feature FEATURE = Features.register(new Feature("chat.translate", Category.CHAT, "Chat translation")
		.description("Sends the text of other players' chat messages to a translation service (translate.googleapis.com) and shows the translation under the message. Off by default.")
		.defaultEnabled(false));
	public static final StringSetting TARGET = Settings.register(new StringSetting("chat.translate.target", Category.CHAT, "Target language", "en")
		.description("Language code to translate into, like en, de, fr, es.")
		.maxLength(8)
		.parent(FEATURE));
	public static final IntSetting MIN_LENGTH = Settings.register(new IntSetting("chat.translate.min_length", Category.CHAT, "Minimum length", 12, 4, 60)
		.description("Shorter messages are not sent.")
		.parent(FEATURE));

	private Translation() {}

	static void init() {
		Http.limit(HOST, 20, Duration.ofMinutes(1));
	}

	/** Called for every plain chat line after it was shown. */
	static void onChat(String text) {
		if (!FEATURE.isEnabled()) return;
		Matcher m = PlayerFormat.PLAYER_LINE.matcher(text);
		if (!m.matches()) return;
		Minecraft mc = Minecraft.getInstance();
		String sender = m.group(5);
		if (mc.player == null || sender.equalsIgnoreCase(mc.player.getName().getString())) return;
		String body = text.substring(text.indexOf(": ", m.start(5)) + 2).strip();
		if (body.length() < MIN_LENGTH.get() || body.contains("http") || body.startsWith("!")) return;
		String lang = TARGET.get().strip().toLowerCase(Locale.ROOT);
		if (lang.isEmpty()) return;
		String url = "https://" + HOST + "/translate_a/single?client=gtx&sl=auto&dt=t&tl="
			+ URLEncoder.encode(lang, StandardCharsets.UTF_8) + "&q=" + URLEncoder.encode(body, StandardCharsets.UTF_8);
		Http.getJson(url, Duration.ofHours(1)).thenAcceptAsync(json -> show(json, body, lang, sender), Http.CLIENT_THREAD)
			.exceptionally(e -> {
				Kumoe.LOGGER.debug("Translation failed: {}", e.toString());
				return null;
			});
	}

	// Response shape: [[["translated text","original text",null,null,10]], null, "de", ...]
	private static void show(JsonElement json, String original, String lang, String sender) {
		if (json == null || !json.isJsonArray()) return;
		JsonArray root = json.getAsJsonArray();
		if (root.size() < 3 || !root.get(0).isJsonArray()) return;
		String detected = root.get(2).isJsonPrimitive() ? root.get(2).getAsString() : "";
		if (detected.equalsIgnoreCase(lang)) return;
		StringBuilder sb = new StringBuilder();
		for (JsonElement part : root.get(0).getAsJsonArray()) {
			if (part.isJsonArray() && !part.getAsJsonArray().isEmpty() && part.getAsJsonArray().get(0).isJsonPrimitive()) {
				sb.append(part.getAsJsonArray().get(0).getAsString());
			}
		}
		String translated = sb.toString().strip();
		if (translated.isEmpty() || translated.equalsIgnoreCase(original)) return;
		Notify.chat(Component.literal("§8[§7" + detected + "→" + lang + "§8] §7" + sender + ": §f" + translated));
	}
}
