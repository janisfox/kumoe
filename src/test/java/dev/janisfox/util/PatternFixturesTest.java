package dev.janisfox.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * Runs {@code src/test/resources/fixtures/lines.txt}: real (or example) Hypixel lines against the named pattern
 * that should read them. A failing line means the pattern or the fixture is wrong. Lines saved in game with
 * {@code /kumoe debug lines save} can be pasted in as they are; {@code ?} lines (no pattern) are skipped.
 */
class PatternFixturesTest {
	private record Fixture(int line, String id, String text, char mode) {}

	@BeforeAll
	static void setUp() {
		Patterns.source = Map::of;
		// Many feature classes register settings whose category icon is an Item, which needs the vanilla registries.
		try {
			net.minecraft.SharedConstants.tryDetectVersion();
			net.minecraft.server.Bootstrap.bootStrap();
		} catch (Throwable e) {
			System.err.println("Minecraft bootstrap failed, classes that need it are reported per fixture: " + e);
		}
	}

	@TestFactory
	Stream<DynamicTest> fixtures() throws IOException {
		return load().stream().map(f -> DynamicTest.dynamicTest("line " + f.line() + ": " + f.id(), () -> check(f)));
	}

	private static void check(Fixture f) {
		Pattern p = pattern(f.id());
		boolean full = p.matcher(f.text()).matches();
		boolean part = p.matcher(f.text()).find();
		switch (f.mode()) {
			case '!' -> assertFalse(part, f.id() + " should not match: " + f.text());
			case '~' -> assertTrue(part, f.id() + " /" + p.pattern() + "/ finds nothing in: " + f.text());
			default -> assertTrue(full, f.id() + " /" + p.pattern() + "/ does not match: " + f.text());
		}
	}

	/** Loads the declaring class (its static fields register the pattern) and returns the pattern for {@code id}. */
	private static Pattern pattern(String id) {
		int dot = id.lastIndexOf('.');
		String className = "dev.janisfox." + id.substring(0, dot);
		Throwable initError = null;
		try {
			Class.forName(className, true, PatternFixturesTest.class.getClassLoader());
		} catch (ClassNotFoundException e) {
			fail("No class " + className + " for pattern " + id);
		} catch (Throwable e) {
			// Some classes touch Minecraft in their static init; the patterns declared before that are registered.
			initError = e;
		}
		Pattern p = Patterns.current(id, null);
		if (p == null && initError != null) {
			Throwable root = initError;
			while (root.getCause() != null) root = root.getCause();
			fail("No pattern registered as " + id + ": loading " + className + " failed with " + root);
		}
		assertNotNull(p, "No pattern registered as " + id + " (renamed? then update the fixtures)");
		return p;
	}

	private static List<Fixture> load() throws IOException {
		List<Fixture> out = new ArrayList<>();
		try (InputStream in = PatternFixturesTest.class.getResourceAsStream("/fixtures/lines.txt")) {
			assertNotNull(in, "fixtures/lines.txt missing");
			String[] lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R");
			for (int i = 0; i < lines.length; i++) {
				String l = lines[i];
				if (l.isBlank() || l.startsWith("#")) continue;
				int sep = l.indexOf(" | ");
				if (sep < 0) fail("fixtures/lines.txt line " + (i + 1) + " has no ' | '");
				String id = l.substring(0, sep).strip();
				String text = l.substring(sep + 3);
				if (id.equals("?")) continue;
				char mode = id.charAt(0) == '~' || id.charAt(0) == '!' ? id.charAt(0) : '=';
				if (mode != '=') id = id.substring(1);
				out.add(new Fixture(i + 1, id, text, mode));
			}
		}
		return out;
	}

	/** Ids are {@code <package>.<Class>.<FIELD>} so pattern updates and fixtures find them; a rename must keep that. */
	@Test
	void idsFollowFieldNames() throws IOException {
		java.nio.file.Path root = java.nio.file.Path.of("src/main/java/dev/janisfox");
		Pattern decl = Pattern.compile("static final Pattern (\\w+) = Patterns\\.compile\\(\"([^\"]+)\"");
		List<String> wrong = new ArrayList<>();
		java.util.Set<String> seen = new java.util.HashSet<>();
		try (Stream<java.nio.file.Path> files = java.nio.file.Files.walk(root)) {
			for (java.nio.file.Path f : (Iterable<java.nio.file.Path>) files.filter(x -> x.toString().endsWith(".java"))::iterator) {
				String rel = root.relativize(f).toString().replace('\\', '/');
				if (rel.equals("util/Patterns.java")) continue; // its Javadoc example
				String prefix = rel.substring(0, rel.length() - ".java".length()).replace('/', '.');
				var m = decl.matcher(java.nio.file.Files.readString(f));
				while (m.find()) {
					String expected = prefix + "." + m.group(1);
					if (!m.group(2).equals(expected)) wrong.add(m.group(2) + " should be " + expected);
					if (!seen.add(m.group(2))) wrong.add(m.group(2) + " is used twice");
				}
			}
		}
		assertTrue(seen.size() > 300, "found only " + seen.size() + " patterns");
		assertTrue(wrong.isEmpty(), String.join("\n", wrong));
	}

	// ---------------------------------------------------------------- override rules

	@Test
	void overrideMustKeepGroups() {
		Pattern builtIn = Pattern.compile("^(\\w+) joined the party\\.$");
		assertNull(Patterns.checkOverride(builtIn, "^(\\w+) has joined the party\\.$", 0));
		assertNotNull(Patterns.checkOverride(builtIn, "^\\w+ joined the party\\.$", 0));
		assertNotNull(Patterns.checkOverride(builtIn, "^(\\w+ joined", 0));
		Pattern named = Pattern.compile("^(?<name>\\w+) left$");
		assertNotNull(Patterns.checkOverride(named, "^(?<player>\\w+) left$", 0));
	}

	@Test
	void parsesOverrideFile() {
		Map<String, String> m = Patterns.parse(com.google.gson.JsonParser.parseString(
			"{\"patterns\": {\"skyblock.Party.YOU_LEFT\": \"^You left\\\\.$\", \"bad\": 3, \"obj\": {}}}"));
		assertEquals("^You left\\.$", m.get("skyblock.Party.YOU_LEFT"));
		assertEquals("3", m.get("bad"));
		assertFalse(m.containsKey("obj"));
		assertTrue(Patterns.parse(com.google.gson.JsonParser.parseString("[]")).isEmpty());
	}
}
