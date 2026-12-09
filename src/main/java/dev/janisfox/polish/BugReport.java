package dev.janisfox.polish;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import dev.janisfox.chat.LineRecorder;
import dev.janisfox.config.ConfigMigration;
import dev.janisfox.config.KumoeConfig;
import dev.janisfox.config.Setting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringSetting;
import dev.janisfox.net.ServiceStatus;
import dev.janisfox.profile.ProfileModule;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.ReportText;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;

/**
 * Builds the text a bug report needs: versions, environment, the config (with masked values such as the API key
 * hidden and lists reduced to their size) and the recent Kumoe related log lines, all scrubbed by
 * {@link ReportText#redact}. Opened from {@link BugReportScreen}.
 */
public final class BugReport {
	public static final String REPO = "janisfox/kumoe";
	private static final int LOG_LINES = 120;
	private static final int UNMATCHED_LINES = 60;
	/** Only the end of latest.log is read; enough for a session's recent lines. */
	private static final int LOG_TAIL_BYTES = 512 * 1024;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private BugReport() {}

	public static String kumoeVersion() {
		return UpdateChecker.currentVersion();
	}

	public static String minecraftVersion() {
		return SharedConstants.getCurrentVersion().name();
	}

	/** {@code 1.0.0+26.2 on Minecraft 26.2}, for the issue form's version field. */
	public static String versionLine() {
		return kumoeVersion() + " on Minecraft " + minecraftVersion();
	}

	public static String issueUrl() {
		return ReportText.issueUrl(REPO, "[Bug] ", versionLine());
	}

	/** The full report as Markdown, ready to paste into the issue form. */
	public static String collect() {
		StringBuilder sb = new StringBuilder();
		sb.append("### Environment\n");
		sb.append("- Kumoe: ").append(kumoeVersion()).append('\n');
		sb.append("- Minecraft: ").append(minecraftVersion()).append('\n');
		sb.append("- Fabric Loader: ").append(modVersion("fabricloader")).append('\n');
		sb.append("- Fabric API: ").append(modVersion("fabric-api")).append('\n');
		sb.append("- Java: ").append(System.getProperty("java.version")).append(" (").append(System.getProperty("java.vendor")).append(")\n");
		sb.append("- OS: ").append(System.getProperty("os.name")).append(' ').append(System.getProperty("os.version"))
			.append(" (").append(System.getProperty("os.arch")).append(")\n");
		sb.append("- Generated: ").append(ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)).append('\n');
		sb.append("- On Hypixel: ").append(SkyBlock.onHypixel()).append(", in SkyBlock: ").append(SkyBlock.inSkyBlock())
			.append(", island: ").append(SkyBlock.island()).append('\n');
		sb.append("- Services: ").append(ServiceStatus.summary().replace("\n", "; ")).append('\n');
		sb.append("- Other mods: ").append(String.join(", ", otherMods())).append("\n\n");

		sb.append("<details><summary>Config</summary>\n\n```json\n").append(config()).append("\n```\n</details>\n\n");
		sb.append("<details><summary>Recent log lines</summary>\n\n```\n").append(String.join("\n", logLines())).append("\n```\n</details>\n");
		List<String> overridden = Patterns.overridden();
		if (!overridden.isEmpty()) sb.append("\nPatterns updated by patterns.json: ").append(String.join(", ", overridden)).append('\n');
		if (LineRecorder.active()) {
			List<LineRecorder.Line> unmatched = LineRecorder.unmatched();
			sb.append("\n<details><summary>Game text no pattern matches (").append(unmatched.size()).append(")</summary>\n\n```\n");
			for (LineRecorder.Line l : unmatched.subList(Math.max(0, unmatched.size() - UNMATCHED_LINES), unmatched.size())) {
				sb.append(l.kind().name().toLowerCase()).append(": ").append(l.text()).append('\n');
			}
			sb.append("```\n</details>\n");
		}
		return ReportText.redact(sb.toString(), secrets());
	}

	private static List<String> secrets() {
		List<String> out = new ArrayList<>();
		Minecraft mc = Minecraft.getInstance();
		if (mc.getUser() != null) out.add(mc.getUser().getName());
		for (Setting<?> s : Settings.all()) {
			if (s instanceof StringSetting str && str.isMasked()) out.add(str.get());
		}
		String key = ProfileModule.API_KEY.get();
		if (key != null) out.add(key);
		return out;
	}

	private static String modVersion(String id) {
		return FabricLoader.getInstance().getModContainer(id).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("not installed");
	}

	/** Top level mods other than Kumoe, Minecraft, Java and Fabric's own, as {@code id version}. */
	private static List<String> otherMods() {
		List<String> out = new ArrayList<>();
		for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
			if (c.getContainingMod().isPresent()) continue;
			String id = c.getMetadata().getId();
			if (id.equals("kumoe") || id.equals("minecraft") || id.equals("java") || id.equals("fabricloader") || id.startsWith("fabric-")) continue;
			out.add(id + " " + c.getMetadata().getVersion().getFriendlyString());
		}
		out.sort(Comparator.naturalOrder());
		return out.isEmpty() ? List.of("none") : out;
	}

	/** Settings and features that differ from the defaults; masked strings hidden, lists replaced by their size. */
	private static String config() {
		KumoeConfig cfg = KumoeConfig.get();
		JsonObject o = new JsonObject();
		o.addProperty("configVersion", ConfigMigration.CURRENT);
		JsonObject settings = new JsonObject();
		for (Map.Entry<String, JsonElement> e : cfg.settings.entrySet()) {
			settings.add(e.getKey(), scrub(e.getKey(), e.getValue()));
		}
		o.add("settings", settings);
		o.add("features", GSON.toJsonTree(cfg.features));
		return GSON.toJson(o);
	}

	private static JsonElement scrub(String id, JsonElement value) {
		if (Settings.get(id) instanceof StringSetting s && s.isMasked()) return new JsonPrimitive("<hidden>");
		if (value instanceof JsonArray a) return new JsonPrimitive("<" + a.size() + " entries>");
		if (value instanceof JsonObject obj) return new JsonPrimitive("<" + obj.size() + " entries>");
		return value;
	}

	private static List<String> logLines() {
		Path log = FabricLoader.getInstance().getGameDir().resolve("logs").resolve("latest.log");
		if (!Files.isRegularFile(log)) return List.of("(no logs/latest.log)");
		try {
			return ReportText.relevantLogLines(tail(log), LOG_LINES);
		} catch (IOException e) {
			return List.of("(could not read logs/latest.log: " + e + ")");
		}
	}

	private static List<String> tail(Path file) throws IOException {
		try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
			long len = raf.length();
			long start = Math.max(0, len - LOG_TAIL_BYTES);
			byte[] buf = new byte[(int) (len - start)];
			raf.seek(start);
			raf.readFully(buf);
			List<String> lines = new ArrayList<>(List.of(new String(buf, StandardCharsets.UTF_8).split("\\R")));
			if (start > 0 && !lines.isEmpty()) lines.removeFirst(); // likely cut in half
			return lines;
		}
	}
}
