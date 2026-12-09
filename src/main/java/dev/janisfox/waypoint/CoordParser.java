package dev.janisfox.waypoint;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.util.Patterns;

/**
 * Finds coordinates in free text: {@code x: 12, y: 34, z: 56}, {@code (12, 34, 56)}, {@code 12,34,56} or
 * {@code 12 34 56}. The text around the numbers is returned as {@link Result#rest()} (usually a name).
 */
public final class CoordParser {
	private static final String NUM = "(-?\\d+(?:\\.\\d+)?)";
	// Example: "x: 12, y: 34, z: 56" / "X=12 Y=34 Z=56" / "x 12 y 34 z 56"
	private static final Pattern LABELED = Patterns.compile("waypoint.CoordParser.LABELED", "(?i)\\bx\\s*[:=]?\\s*" + NUM + "[,;\\s]+y\\s*[:=]?\\s*" + NUM + "[,;\\s]+z\\s*[:=]?\\s*" + NUM);
	// Example: "(12, 34, 56)" / "12,34,56" / "12 34 56"
	private static final Pattern PLAIN = Patterns.compile("waypoint.CoordParser.PLAIN", "(?<![\\w.])\\(?\\s*" + NUM + "\\s*[,;\\s]\\s*" + NUM + "\\s*[,;\\s]\\s*" + NUM + "\\s*\\)?(?![\\w.])");

	/** Parsed position and the surrounding text with the coordinates cut out (trimmed). */
	public record Result(int x, int y, int z, String rest, boolean labeled) {}

	private CoordParser() {}

	/** @param allowPlain also accept bare numbers; chat uses false for untrusted lines without a channel prefix */
	public static Result find(String text, boolean allowPlain) {
		Matcher m = LABELED.matcher(text);
		boolean labeled = true;
		if (!m.find()) {
			if (!allowPlain) return null;
			m = PLAIN.matcher(text);
			if (!m.find()) return null;
			labeled = false;
		}
		String rest = (text.substring(0, m.start()) + " " + text.substring(m.end())).replaceAll("\\s+", " ").trim();
		rest = rest.replaceAll("^[\\-:|,;]+\\s*|\\s*[\\-:|,;]+$", "").trim();
		return new Result(floor(m.group(1)), floor(m.group(2)), floor(m.group(3)), rest, labeled);
	}

	private static int floor(String s) {
		return (int) Math.floor(Double.parseDouble(s));
	}
}
