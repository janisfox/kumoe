package dev.janisfox.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.chat.PatternOverrides;
import dev.janisfox.misc.GeorgePrices;
import dev.janisfox.mining.MiningData;
import dev.janisfox.patterns.PatternSourcesAccess;
import dev.janisfox.progression.ProgressionData;

/** The Kumoe data repo ({@code data/}): what players download, so a broken file here breaks features for everyone. */
class DataFilesTest {
	private static final Path DATA = Path.of("data");

	private static JsonElement read(String path) throws IOException {
		return JsonParser.parseString(Files.readString(DATA.resolve(path), StandardCharsets.UTF_8));
	}

	@Test
	void everyFileParsesAndHasARevision() throws IOException {
		List<String> bad = new ArrayList<>();
		try (Stream<Path> files = Files.walk(DATA)) {
			for (Path p : files.filter(f -> f.toString().endsWith(".json")).toList()) {
				try {
					JsonElement json = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8));
					if (!json.isJsonObject() || !json.getAsJsonObject().has("revision") || json.getAsJsonObject().get("revision").getAsInt() < 1) {
						bad.add(p + ": needs an integer \"revision\" of at least 1");
					}
				} catch (RuntimeException e) {
					bad.add(p + ": " + e.getMessage());
				}
			}
		}
		assertEquals(List.of(), bad);
	}

	@Test
	void patternOverridesReplaceRealPatterns() throws IOException {
		Map<String, String> overrides = PatternOverrides.parse(read("patterns.json"));
		Set<String> used = PatternSourcesAccess.regexes().stream().collect(Collectors.toSet());
		List<String> bad = new ArrayList<>();
		for (Map.Entry<String, String> e : overrides.entrySet()) {
			if (!used.contains(e.getKey())) bad.add("not a regex in the code (copy it exactly): " + e.getKey());
			String why = ChatHooks.checkOverride(e.getKey(), e.getValue());
			if (why != null) bad.add(e.getValue() + ": " + why);
		}
		assertEquals(List.of(), bad);
	}

	@Test
	void featureFilesParse() throws IOException {
		assertEquals(12, MiningData.parseFetchur(read("mining/fetchur.json")).size());
		assertTrue(MiningData.parseBlocks(read("mining/block_strength.json")).size() >= 20);
		assertTrue(GeorgePrices.parse(read("pets/george.json")).size() > 50);
		assertTrue(ProgressionData.parse(read("progression/paths.json")).revision() >= 1);
	}
}
