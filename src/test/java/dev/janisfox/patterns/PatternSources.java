package dev.janisfox.patterns;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Finds every {@code Pattern.compile("...")} with a literal regex in the mod's sources, without loading the classes
 * (most of them need a running game). Each pattern comes with the field it is stored in and the example lines quoted
 * in the comment right above it, which is where {@code ROADMAP-PLAN.md} asks every Hypixel text pattern to show one.
 */
final class PatternSources {
	/** One literal pattern in the sources. {@code file} is relative to the package root, e.g. {@code dungeons/RunEvents.java}. */
	record Source(String file, int line, String field, String regex, int flags, boolean wholeLine, List<String> examples) {
		Pattern compile() {
			return Pattern.compile(regex, flags);
		}

		/** "dungeons/RunEvents.java PROGRESS", the key fixture files use. */
		String key() {
			return file + " " + field;
		}

		/**
		 * Whether the pattern reads {@code line} the way the mod applies it: patterns handed to {@code ChatHooks} must
		 * match the whole line, the rest are searched ({@code ^...$} patterns still need the whole line).
		 */
		boolean accepts(String line) {
			Matcher m = compile().matcher(line);
			return wholeLine ? m.matches() : m.find();
		}
	}

	static final Path ROOT = Path.of("src/main/java/dev/janisfox");

	private static final Pattern COMPILE = Pattern.compile("Pattern\\.compile\\(");
	private static final Pattern FIELD = Pattern.compile("(\\w+)\\s*=\\s*$");
	/** Quoted text in a comment: {@code "..."}, possibly inside {@code {@code ...}}. */
	/** {@code ChatHooks.onChat(FIELD, ...)} / {@code hide(FIELD)}: these must match whole lines (action bar hooks search). */
	private static final Pattern HOOKED = Pattern.compile("ChatHooks\\.(?:onChat|hide)\\(\\s*(\\w+)\\s*[,)]");
	private static final Pattern INLINE = Pattern.compile("ChatHooks\\.(onChat|onActionBar|hide)\\((\\s*)\"");
	private static final Pattern QUOTED = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)+)\"");

	private PatternSources() {}

	static List<Source> all() {
		List<Source> out = new ArrayList<>();
		try (Stream<Path> files = Files.walk(ROOT)) {
			for (Path p : files.filter(f -> f.toString().endsWith(".java")).sorted().toList()) {
				out.addAll(scan(ROOT.relativize(p).toString().replace('\\', '/'), Files.readString(p, StandardCharsets.UTF_8)));
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return out;
	}

	static List<Source> scan(String file, String src) {
		List<Source> out = new ArrayList<>();
		Set<String> hooked = new HashSet<>();
		for (Matcher h = HOOKED.matcher(src); h.find(); ) hooked.add(h.group(1));
		Matcher m = COMPILE.matcher(src);
		while (m.find()) {
			int[] end = new int[1];
			String regex = readLiterals(src, m.end(), end);
			if (regex == null) continue; // built at runtime, can't check here
			int flags = readFlags(src, end[0]);
			int lineStart = src.lastIndexOf('\n', m.start()) + 1;
			String before = src.substring(lineStart, m.start());
			Matcher f = FIELD.matcher(before);
			String field = f.find() ? f.group(1) : "line" + lineOf(src, m.start());
			out.add(new Source(file, lineOf(src, m.start()), field, regex, flags, hooked.contains(field), examplesAbove(src, lineStart)));
		}
		// Regexes handed to ChatHooks as strings: ChatHooks.onChat("^...$", ...)
		Matcher inline = INLINE.matcher(src);
		while (inline.find()) {
			int[] end = new int[1];
			String regex = readLiterals(src, inline.end(2), end);
			if (regex == null) continue;
			int line = lineOf(src, inline.start());
			int lineStart = src.lastIndexOf('\n', inline.start()) + 1;
			out.add(new Source(file, line, "inline" + line, regex, 0, !inline.group(1).equals("onActionBar"), examplesAbove(src, lineStart)));
		}
		return out;
	}

	private static int lineOf(String src, int index) {
		int n = 1;
		for (int i = 0; i < index; i++) if (src.charAt(i) == '\n') n++;
		return n;
	}

	/** Reads {@code "a" + "b"} starting at {@code i}; null if the argument is anything but string literals. */
	private static String readLiterals(String src, int i, int[] end) {
		StringBuilder sb = new StringBuilder();
		boolean any = false;
		while (i < src.length()) {
			char c = src.charAt(i);
			if (Character.isWhitespace(c) || c == '+') {
				i++;
			} else if (c == '"') {
				if (src.startsWith("\"\"\"", i)) return null; // text blocks: not used for patterns
				i++;
				while (src.charAt(i) != '"') {
					char d = src.charAt(i++);
					if (d != '\\') {
						sb.append(d);
						continue;
					}
					char e = src.charAt(i++);
					switch (e) {
						case 'n' -> sb.append('\n');
						case 't' -> sb.append('\t');
						case 'u' -> {
							sb.append((char) Integer.parseInt(src.substring(i, i + 4), 16));
							i += 4;
						}
						default -> sb.append(e); // \\ \" \'
					}
				}
				i++;
				any = true;
			} else if (c == ')' || c == ',') {
				end[0] = i;
				return any ? sb.toString() : null;
			} else {
				return null;
			}
		}
		return null;
	}

	private static int readFlags(String src, int i) {
		if (src.charAt(i) != ',') return 0;
		int close = src.indexOf(')', i);
		String args = src.substring(i + 1, close);
		int flags = 0;
		if (args.contains("CASE_INSENSITIVE")) flags |= Pattern.CASE_INSENSITIVE;
		if (args.contains("DOTALL")) flags |= Pattern.DOTALL;
		if (args.contains("MULTILINE")) flags |= Pattern.MULTILINE;
		if (args.contains("UNICODE_CASE")) flags |= Pattern.UNICODE_CASE;
		return flags;
	}

	/** Quoted examples in the comment lines directly above the line at {@code lineStart} (blank lines end the comment). */
	private static List<String> examplesAbove(String src, int lineStart) {
		List<String> lines = new ArrayList<>();
		int end = lineStart - 1;
		while (end > 0) {
			int start = src.lastIndexOf('\n', end - 1) + 1;
			String line = src.substring(start, end).strip();
			boolean comment = line.startsWith("//") || line.startsWith("/*") || line.startsWith("*");
			if (!comment) break;
			lines.addFirst(line);
			end = start - 1;
		}
		List<String> examples = new ArrayList<>();
		for (String line : lines) {
			Matcher q = QUOTED.matcher(line);
			while (q.find()) examples.add(q.group(1).replace("\\\"", "\""));
		}
		return examples;
	}
}
