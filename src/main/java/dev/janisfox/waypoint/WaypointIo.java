package dev.janisfox.waypoint;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import dev.janisfox.Kumoe;
import dev.janisfox.util.Patterns;

/**
 * Text import and export of waypoints.
 *
 * <p>Own format, one waypoint per line: {@code name|x|y|z|RRGGBB} (a leading {@code #} on the color is fine, the
 * color may be left out). Import additionally accepts lines with {@code x y z}, {@code x,y,z}, {@code x: 1, y: 2, z: 3}
 * (optionally with a name before or after), and JSON as written by other SkyBlock mods: any array or object tree that
 * contains objects with numeric {@code x}, {@code y}, {@code z} (Skytils category lists, ColeWeight / Soopy style
 * arrays). Names come from {@code name} or {@code options.name}, colors from {@code color} (number, {@code #RRGGBB}
 * or {@code {r,g,b}}) or {@code r}/{@code g}/{@code b} (0-255, or 0-1 floats).
 */
public final class WaypointIo {
	// Example: "Jungle Temple|-17|60|202|A78BFA"
	private static final Pattern OWN_LINE = Patterns.compile("waypoint.WaypointIo.OWN_LINE", "^(.*?)\\|(-?\\d+(?:\\.\\d+)?)\\|(-?\\d+(?:\\.\\d+)?)\\|(-?\\d+(?:\\.\\d+)?)(?:\\|#?([0-9a-fA-F]{6,8}))?$");

	private WaypointIo() {}

	/** One line per permanent waypoint, in the own format. */
	public static String export(List<Waypoint> list) {
		StringBuilder sb = new StringBuilder();
		for (Waypoint w : list) {
			if (w.expiresAt != 0) continue;
			if (!sb.isEmpty()) sb.append('\n');
			sb.append(w.name.replace('|', '/').replace('\n', ' ')).append('|').append(w.x).append('|').append(w.y).append('|').append(w.z)
				.append('|').append(String.format("%06X", w.color & 0xFFFFFF));
		}
		return sb.toString();
	}

	/** Parses {@code text} into new waypoints (default color where none is given). Never throws; bad input gives an empty list. */
	public static List<Waypoint> parse(String text, int defaultColor) {
		List<Waypoint> out = new ArrayList<>();
		String t = text == null ? "" : text.trim();
		if (t.isEmpty()) return out;
		t = unwrap(t);
		if (t.startsWith("[") || t.startsWith("{")) {
			try {
				walk(JsonParser.parseString(t), defaultColor, out, "");
				return out;
			} catch (RuntimeException e) {
				Kumoe.LOGGER.debug("Waypoint import: not valid JSON, trying lines", e);
			}
		}
		for (String line : t.split("\\R")) {
			Waypoint w = parseLine(line.trim(), defaultColor);
			if (w != null) out.add(w);
		}
		return out;
	}

	/**
	 * Some tools share waypoints as a tagged or bare base64 blob (optionally gzipped JSON), e.g. a
	 * {@code <Skytils-Waypoint-Data>(V1):} prefix. Returns the decoded JSON text, or {@code t} when it is not such a blob.
	 */
	private static String unwrap(String t) {
		String s = t;
		if (s.startsWith("<")) {
			int end = s.indexOf(':');
			if (end < 0 || !s.substring(0, end).contains(">")) return t;
			s = s.substring(end + 1).trim();
		}
		if (s.length() < 16 || !s.matches("[A-Za-z0-9+/=_\\-\\s]+") || s.contains("|") || s.contains(" ") && s.length() < 64) return t;
		try {
			byte[] raw = Base64.getMimeDecoder().decode(s.replace('-', '+').replace('_', '/'));
			if (raw.length > 2 && (raw[0] & 0xFF) == 0x1F && (raw[1] & 0xFF) == 0x8B) {
				try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(raw))) {
					raw = in.readNBytes(1 << 20);
				}
			}
			String decoded = new String(raw, StandardCharsets.UTF_8).trim();
			return decoded.startsWith("[") || decoded.startsWith("{") ? decoded : t;
		} catch (IOException | IllegalArgumentException e) {
			return t;
		}
	}

	private static Waypoint parseLine(String line, int defaultColor) {
		if (line.isEmpty()) return null;
		Matcher m = OWN_LINE.matcher(line);
		if (m.matches()) {
			String name = m.group(1).trim();
			int color = m.group(5) == null ? defaultColor : (int) (Long.parseLong(m.group(5).substring(0, 6), 16)) | 0xFF000000;
			return new Waypoint(name.isEmpty() ? "Waypoint" : name, floor(m.group(2)), floor(m.group(3)), floor(m.group(4)), color);
		}
		CoordParser.Result r = CoordParser.find(line, true);
		if (r == null) return null;
		return new Waypoint(r.rest().isEmpty() ? "Waypoint" : r.rest(), r.x(), r.y(), r.z(), defaultColor);
	}

	private static void walk(JsonElement e, int defaultColor, List<Waypoint> out, String inheritedName) {
		if (e.isJsonArray()) {
			for (JsonElement child : e.getAsJsonArray()) walk(child, defaultColor, out, inheritedName);
		} else if (e.isJsonObject()) {
			JsonObject o = e.getAsJsonObject();
			if (isNumber(o, "x") && isNumber(o, "y") && isNumber(o, "z")) {
				out.add(fromObject(o, defaultColor));
				return;
			}
			for (Map.Entry<String, JsonElement> entry : o.entrySet()) {
				if (entry.getValue().isJsonArray() || entry.getValue().isJsonObject()) walk(entry.getValue(), defaultColor, out, inheritedName);
			}
		}
	}

	private static Waypoint fromObject(JsonObject o, int defaultColor) {
		String name = str(o, "name");
		if (name == null && o.has("options") && o.get("options").isJsonObject()) name = str(o.getAsJsonObject("options"), "name");
		int color = color(o, defaultColor);
		if (color == defaultColor && o.has("options") && o.get("options").isJsonObject()) color = color(o.getAsJsonObject("options"), defaultColor);
		return new Waypoint(name == null || name.isBlank() ? "Waypoint" : name.trim(),
			floor(o.get("x").getAsDouble()), floor(o.get("y").getAsDouble()), floor(o.get("z").getAsDouble()), color);
	}

	private static int color(JsonObject o, int fallback) {
		JsonElement c = o.get("color");
		if (c != null) {
			if (c.isJsonPrimitive()) {
				JsonPrimitive p = c.getAsJsonPrimitive();
				if (p.isNumber()) return p.getAsInt() | 0xFF000000;
				try {
					String s = p.getAsString().trim().replace("#", "");
					if (s.length() >= 6) return (int) Long.parseLong(s.substring(s.length() - 6), 16) | 0xFF000000;
				} catch (NumberFormatException ignored) {
					// fall through to the default
				}
			} else if (c.isJsonObject()) {
				return rgb(c.getAsJsonObject(), fallback);
			}
		}
		return rgb(o, fallback);
	}

	private static int rgb(JsonObject o, int fallback) {
		if (!isNumber(o, "r") || !isNumber(o, "g") || !isNumber(o, "b")) return fallback;
		double r = o.get("r").getAsDouble(), g = o.get("g").getAsDouble(), b = o.get("b").getAsDouble();
		boolean unit = r <= 1 && g <= 1 && b <= 1; // 0-1 floats (a 0-255 color this dark is never wanted)
		if (unit) {
			r *= 255;
			g *= 255;
			b *= 255;
		}
		return 0xFF000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
	}

	private static int clamp(double v) {
		return (int) Math.clamp(Math.round(v), 0, 255);
	}

	private static boolean isNumber(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber();
	}

	private static String str(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
	}

	private static int floor(String s) {
		return (int) Math.floor(Double.parseDouble(s));
	}

	private static int floor(double d) {
		return (int) Math.floor(d);
	}

}
