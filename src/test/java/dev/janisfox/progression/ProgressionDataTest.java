package dev.janisfox.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import dev.janisfox.progression.ProgressEval.GoalResult;
import dev.janisfox.progression.ProgressEval.PathResult;
import dev.janisfox.progression.ProgressEval.Status;
import dev.janisfox.progression.ProgressionData.Data;
import dev.janisfox.progression.ProgressionData.GoalType;
import dev.janisfox.progression.ProgressionData.Path;

class ProgressionDataTest {
	private static Data bundled() throws IOException {
		try (InputStream in = ProgressionDataTest.class.getClassLoader().getResourceAsStream("assets/kumoe/data/progression/paths.json")) {
			assertNotNull(in, "missing bundled paths.json");
			return ProgressionData.parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
		}
	}

	private static Data parse(String json) {
		return ProgressionData.parse(JsonParser.parseString(json));
	}

	@Test
	void bundledFileParsesWithTheAgreedPaths() throws IOException {
		Data d = bundled();
		assertTrue(d.revision() >= 1);
		List<String> ids = d.paths().stream().map(Path::id).toList();
		assertEquals(List.of("mage", "berserk", "archer", "tank", "healer", "slayer", "kuudra", "mining", "farming", "fishing", "foraging"), ids);
		for (Path p : d.paths()) {
			assertFalse(p.stages().isEmpty(), p.id());
			Set<String> keys = new HashSet<>();
			for (var s : p.stages()) {
				assertFalse(s.goals().isEmpty(), p.id() + ":" + s.id() + " has no goals");
				for (var g : s.goals()) assertTrue(keys.add(g.key()), "duplicate goal key " + g.key());
			}
		}
	}

	@Test
	void templateStagesAreMergedIntoClassPaths() throws IOException {
		Path mage = bundled().path("mage");
		var early = mage.stages().getFirst();
		// shared Catacombs goal first, then the mage's own
		assertEquals("catacombs", early.goals().getFirst().stat());
		assertTrue(early.goals().getFirst().key().startsWith("dungeons:early:"));
		assertTrue(early.goals().stream().anyMatch(g -> "class.mage".equals(g.stat())));
		assertFalse(early.areas().isEmpty());
	}

	@Test
	void rejectsBrokenFiles() {
		assertThrows(ProgressionData.FormatException.class, () -> parse("{\"paths\": []}"));
		assertThrows(ProgressionData.FormatException.class, () -> parse(
			"{\"paths\": [{\"id\": \"a\", \"stages\": [{\"id\": \"s\", \"goals\": [{\"stat\": \"skill.cooking\"}]}]}]}"));
		assertThrows(ProgressionData.FormatException.class, () -> parse(
			"{\"paths\": [{\"id\": \"a\", \"stages\": [{\"id\": \"s\", \"goals\": [{\"items\": [\"A\"], \"count\": 2}]}]}]}"));
		assertThrows(ProgressionData.FormatException.class, () -> parse(
			"{\"paths\": [{\"id\": \"a\", \"base\": \"missing\", \"stages\": [{\"id\": \"s\", \"goals\": [{\"manual\": true, \"label\": \"x\"}]}]}]}"));
	}

	private static final String SAMPLE = """
		{"paths": [{"id": "p", "stages": [
		  {"id": "one", "goals": [
		    {"stat": "skill.combat", "min": 20},
		    {"items": ["A_HELMET", "A_CHESTPLATE"], "count": 2, "slot": "armor", "label": "A armor"},
		    {"items": ["SWORD"], "slot": "weapon"},
		    {"pet": "SHEEP", "tier": "LEGENDARY"}
		  ]},
		  {"id": "two", "goals": [
		    {"items": ["B_HELMET", "B_CHESTPLATE"], "count": 2, "slot": "armor", "label": "B armor"},
		    {"manual": true, "label": "Do the thing"}
		  ]}
		]}]}""";

	@Test
	void evaluatesGoalsAgainstPlayerState() {
		Path p = parse(SAMPLE).path("p");
		PlayerState s = new PlayerState();
		s.stats.put("skill.combat", 25.0);
		s.addItem("STARRED_B_HELMET", "Wardrobe");
		s.addItem("B_CHESTPLATE", "Armor");
		s.addItem("A_HELMET", "Ender Chest");
		s.pets.add(new PlayerState.Pet("SHEEP", 3, 100));

		PathResult r = ProgressEval.evaluate(p, s, Set.of());
		List<GoalResult> one = r.stages().get(0).goals();
		assertEquals(Status.DONE, one.get(0).status());
		assertEquals(Status.OUTGROWN, one.get(1).status(), "A armor is replaced by B armor");
		assertEquals(Status.MISSING, one.get(2).status());
		assertEquals(Status.PARTIAL, one.get(3).status(), "epic sheep is not legendary");
		assertEquals(0, r.current());
		assertEquals(Status.DONE, r.stages().get(1).goals().get(0).status());
		assertEquals("in Wardrobe", r.stages().get(1).goals().get(0).detail());

		String manual = r.stages().get(1).goals().get(1).goal().key();
		String sword = one.get(2).goal().key();
		String sheep = one.get(3).goal().key();
		PathResult ticked = ProgressEval.evaluate(p, s, Set.of(manual, sword, sheep));
		assertEquals(Status.TICKED, ticked.stages().get(1).goals().get(1).status());
		assertEquals(ticked.total(), ticked.done());
		assertEquals(1, ticked.current(), "all done: current is the last stage");
	}

	@Test
	void unknownStatsStayUnknown() {
		Path p = parse(SAMPLE).path("p");
		GoalResult r = ProgressEval.evaluate(p, new PlayerState(), Set.of()).stages().get(0).goals().get(0);
		assertEquals(GoalType.STAT, r.goal().type());
		assertEquals(Status.UNKNOWN, r.status());
		assertEquals("Combat 20", r.goal().label());
	}
}
