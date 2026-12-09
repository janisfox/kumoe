package dev.janisfox.util;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Text helpers for bug reports, kept free of game classes so they can be unit tested: picking the useful log lines,
 * scrubbing personal data out of them and building the GitHub "new issue" link.
 */
public final class ReportText {
	private static final Pattern UUID_DASHED = Patterns.compile("util.ReportText.UUID_DASHED", "(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b");
	private static final Pattern UUID_PLAIN = Patterns.compile("util.ReportText.UUID_PLAIN", "(?i)\\b[0-9a-f]{32}\\b");
	private static final Pattern IPV4 = Patterns.compile("util.ReportText.IPV4", "\\b(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d{1,5})?\\b");
	private static final Pattern EMAIL = Patterns.compile("util.ReportText.EMAIL", "[\\w.+-]+@[\\w-]+\\.[\\w.-]+");
	/** {@code key=abc}, {@code apiKey: abc}, {@code token=abc} and the like. */
	private static final Pattern SECRET_PARAM = Patterns.compile("util.ReportText.SECRET_PARAM", "(?i)\\b(key|api[_-]?key|token|access[_-]?token|secret|password)(\\s*[=:]\\s*)([^\\s&\"',;]+)");
	/** Launcher arguments: {@code --accessToken abc}, {@code --uuid abc}. */
	private static final Pattern SECRET_ARG = Patterns.compile("util.ReportText.SECRET_ARG", "(?i)(--(?:accessToken|session|uuid|xuid|clientId)\\s+)(\\S+)");
	/** Home folder in paths: {@code /home/name/}, {@code /Users/name/}, {@code C:\Users\name\}. */
	private static final Pattern HOME = Patterns.compile("util.ReportText.HOME", "(?i)([/\\\\](?:home|Users)[/\\\\])[^/\\\\\\s]+");

	private ReportText() {}

	/**
	 * Removes personal data: the given {@code secrets} (player name, API key; blank ones are ignored), UUIDs, IP
	 * addresses, e-mail addresses, {@code key=...} / {@code token ...} values and the user name in home folder paths.
	 */
	public static String redact(String text, Collection<String> secrets) {
		if (text == null || text.isEmpty()) return "";
		String s = text;
		for (String secret : secrets) {
			if (secret == null || secret.isBlank() || secret.length() < 3) continue;
			s = Pattern.compile(Pattern.quote(secret), Pattern.CASE_INSENSITIVE).matcher(s).replaceAll("<redacted>");
		}
		s = SECRET_PARAM.matcher(s).replaceAll("$1$2<redacted>");
		s = SECRET_ARG.matcher(s).replaceAll("$1<redacted>");
		s = UUID_DASHED.matcher(s).replaceAll("<uuid>");
		s = UUID_PLAIN.matcher(s).replaceAll("<uuid>");
		s = EMAIL.matcher(s).replaceAll("<email>");
		s = IPV4.matcher(s).replaceAll("<ip>");
		s = HOME.matcher(s).replaceAll("$1<user>");
		return s;
	}

	/**
	 * The last {@code max} log lines worth reading for a Kumoe bug: entries that mention Kumoe, WARN / ERROR entries,
	 * and the lines that continue any of those (exception messages and stack traces, which do not start with the
	 * {@code [time] [thread/LEVEL]} prefix).
	 */
	public static List<String> relevantLogLines(List<String> lines, int max) {
		Deque<String> out = new ArrayDeque<>();
		boolean keepEntry = false;
		for (String line : lines) {
			if (line.startsWith("[")) {
				String lower = line.toLowerCase(Locale.ROOT);
				keepEntry = lower.contains("kumoe") || lower.contains("dev.janisfox")
					|| line.contains("/WARN]") || line.contains("/ERROR]") || line.contains("/FATAL]");
			}
			if (keepEntry && !line.isBlank()) {
				out.addLast(line);
				if (out.size() > max) out.removeFirst();
			}
		}
		return new ArrayList<>(out);
	}

	/**
	 * Link to a new GitHub issue using the {@code bug_report.yml} form, with the title and version fields filled in.
	 * The report itself is too long for a URL; the user pastes it from the clipboard.
	 */
	public static String issueUrl(String repo, String title, String version) {
		return "https://github.com/" + repo + "/issues/new?template=bug_report.yml"
			+ "&title=" + enc(title)
			+ "&version=" + enc(version);
	}

	private static String enc(String s) {
		return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8).replace("+", "%20");
	}
}
