package dev.janisfox.patterns;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Checks the mod's Hypixel text patterns against real (or documented) game lines in
 * {@code src/test/resources/game-lines/*.txt}, without starting the game. See the header of any of those files for the
 * format; {@code /kumoe debug capture} records lines in a form that can be pasted straight in.
 */
class PatternFixturesTest {
	private static final Path FIXTURES = Path.of("src/test/resources/game-lines");

	private record Fixture(String file, int line, String key, String text, boolean negative, List<String> groups) {}

	private static List<PatternSources.Source> sources;
	private static Map<String, PatternSources.Source> byKey;

	@BeforeAll
	static void scan() {
		sources = PatternSources.all();
		byKey = new HashMap<>();
		for (PatternSources.Source s : sources) byKey.putIfAbsent(s.file().replace(".java", "") + " " + s.field(), s);
	}

	@Test
	void sourcesAreFound() {
		assertTrue(sources.size() > 300, "expected the scanner to find the mod's patterns, found " + sources.size());
	}

	@Test
	void everyLiteralPatternCompiles() {
		List<String> bad = new ArrayList<>();
		for (PatternSources.Source s : sources) {
			try {
				s.compile();
			} catch (PatternSyntaxException e) {
				bad.add(s.file() + ":" + s.line() + " " + e.getDescription());
			}
		}
		assertEquals(List.of(), bad);
	}

	@Test
	void fixtureLinesMatchTheirPattern() throws IOException {
		List<Fixture> fixtures = readFixtures();
		assertTrue(fixtures.size() > 100, "fixtures missing");
		List<String> failures = new ArrayList<>();
		for (Fixture f : fixtures) {
			String where = f.file() + ":" + f.line() + " [" + f.key() + "] ";
			PatternSources.Source s = byKey.get(f.key());
			if (s == null) {
				failures.add(where + "no such pattern field (renamed or removed?)");
				continue;
			}
			boolean ok = s.accepts(f.text());
			if (f.negative()) {
				if (ok) failures.add(where + "should not match: " + f.text());
				continue;
			}
			if (!ok) {
				failures.add(where + "doesn't match: \"" + f.text() + "\"\n      regex: " + s.regex());
				continue;
			}
			if (f.groups() == null) continue;
			Matcher m = s.compile().matcher(f.text());
			if (!(s.wholeLine() ? m.matches() : m.find())) continue;
			List<String> got = new ArrayList<>();
			for (int i = 1; i <= m.groupCount(); i++) got.add(m.group(i) == null ? "" : m.group(i));
			if (!got.equals(f.groups())) failures.add(where + "groups " + got + ", expected " + f.groups() + " for \"" + f.text() + "\"");
		}
		assertEquals("", String.join("\n", failures));
	}

	private static List<Fixture> readFixtures() throws IOException {
		List<Fixture> out = new ArrayList<>();
		try (Stream<Path> files = Files.list(FIXTURES)) {
			for (Path p : files.filter(f -> f.toString().endsWith(".txt")).sorted().toList()) {
				List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
				String key = null;
				for (int i = 0; i < lines.size(); i++) {
					String raw = lines.get(i);
					if (raw.isBlank() || raw.startsWith("#")) continue;
					if (raw.startsWith("[") && raw.endsWith("]") && raw.contains(" ") && !raw.contains("]  ")) {
						String inner = raw.substring(1, raw.length() - 1);
						// "[dungeons/RunEvents PROGRESS]" is a header; a game line that happens to look like one would need a "/"
						if (inner.matches("\\w+(?:/\\w+)+ \\w+")) {
							key = inner;
							continue;
						}
					}
					if (key == null) throw new IllegalStateException(p + ":" + (i + 1) + " line before any [pattern] header");
					boolean negative = raw.startsWith("!");
					String text = negative ? raw.substring(1) : raw;
					List<String> groups = null;
					int arrow = text.lastIndexOf(" => ");
					if (arrow >= 0) {
						groups = Arrays.stream(text.substring(arrow + 4).split(" \\| ", -1)).map(String::strip).toList();
						text = text.substring(0, arrow);
					}
					out.add(new Fixture(p.getFileName().toString(), i + 1, key, text, negative, groups));
				}
			}
		}
		return out;
	}
}
