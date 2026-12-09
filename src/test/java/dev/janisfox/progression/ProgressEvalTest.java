package dev.janisfox.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import dev.janisfox.progression.ProgressEval.GoalResult;
import dev.janisfox.progression.ProgressEval.PathResult;
import dev.janisfox.progression.ProgressEval.Status;
import dev.janisfox.progression.ProgressionData.Path;

class ProgressEvalTest {
	private static Path path(String json) {
		return ProgressionData.parse(JsonParser.parseString(json)).paths().getFirst();
	}

	private static final String THREE_STAGES = """
		{"paths": [{"id": "p", "stages": [
		  {"id": "one", "goals": [{"stat": "skill.combat", "min": 20}, {"items": ["SWORD_A"], "slot": "weapon"}]},
		  {"id": "two", "goals": [{"stat": "skill.combat", "min": 30}, {"items": ["SWORD_B"], "slot": "weapon"}]},
		  {"id": "three", "goals": [{"items": ["SWORD_C"], "slot": "weapon"}]}
		]}]}""";

	@Test
	void tickedLaterUpgradeOutgrowsEarlierSlots() {
		Path p = path(THREE_STAGES);
		String swordC = p.stages().get(2).goals().getFirst().key();
		PathResult r = ProgressEval.evaluate(p, new PlayerState(), Set.of(swordC));
		assertEquals(Status.OUTGROWN, r.stages().get(0).goals().get(1).status());
		assertEquals(Status.OUTGROWN, r.stages().get(1).goals().get(1).status());
		assertEquals(Status.TICKED, r.stages().get(2).goals().getFirst().status());
	}

	@Test
	void unknownLevelsDoNotHoldBackTheCurrentStage() {
		Path p = path(THREE_STAGES);
		PlayerState s = new PlayerState();
		s.addItem("SWORD_A", "Inventory");
		s.addItem("SWORD_B", "Inventory");
		// no level data: stages one and two only have an unknown level left, stage three misses its sword
		PathResult r = ProgressEval.evaluate(p, s, Set.of());
		assertEquals(Status.UNKNOWN, r.stages().get(0).goals().getFirst().status());
		assertEquals(2, r.current());

		// a known missing level does hold it back
		s.stats.put("skill.combat", 10.0);
		assertEquals(0, ProgressEval.evaluate(p, s, Set.of()).current());
	}

	@Test
	void onlyUnknownLeftFallsBackToFirstIncompleteStage() {
		Path p = path(THREE_STAGES);
		PlayerState s = new PlayerState();
		s.addItem("SWORD_C", "Inventory");
		assertEquals(0, ProgressEval.evaluate(p, s, Set.of()).current());
	}

	private static final String GEAR = """
		{"paths": [{"id": "p", "stages": [{"id": "s", "goals": [
		  {"items": ["H", "C", "L", "B"], "count": 3, "label": "Armor"},
		  {"pet": "SHEEP", "tier": "EPIC"},
		  {"stat": "skill.combat", "min": 10},
		  {"stat": "skill.mining", "min": 10}
		]}]}]}""";

	@Test
	void costTakesTheCheapestMissingPieces() {
		Path p = path(GEAR);
		PlayerState s = new PlayerState();
		s.addItem("H", "Armor");
		Map<String, Double> prices = new HashMap<>(Map.of("C", 30.0, "L", 10.0, "B", 20.0, "SHEEP;3", 500.0));
		List<GoalResult> goals = ProgressEval.evaluate(p, s, Set.of()).stages().getFirst().goals();

		assertEquals(30.0, ProgressEval.cost(goals.get(0), id -> prices.getOrDefault(id, Double.NaN)), "L + B");
		assertEquals(500.0, ProgressEval.cost(goals.get(1), id -> prices.getOrDefault(id, Double.NaN)));
		assertEquals(0.0, ProgressEval.cost(goals.get(2), id -> 1.0), "levels are not bought");

		prices.remove("B");
		prices.remove("C");
		assertTrue(Double.isNaN(ProgressEval.cost(goals.get(0), id -> prices.getOrDefault(id, Double.NaN))), "2 needed, 1 priced");
	}

	@Test
	void nextPicksTheClosestThenTheCheapestKnownGoal() {
		Path p = path(GEAR);
		PlayerState s = new PlayerState();
		s.stats.put("skill.combat", 9.0); // 90 %
		s.addItem("H", "Armor"); // 33 %
		var stage = ProgressEval.evaluate(p, s, Set.of()).stages().getFirst();
		GoalResult next = ProgressEval.next(stage, r -> 0);
		assertEquals("skill.combat", next.goal().stat(), "mining is unknown and skipped");

		s.stats.put("skill.combat", 3.0); // 30 %, now armor (33 %) is closer
		stage = ProgressEval.evaluate(p, s, Set.of()).stages().getFirst();
		assertSame(stage.goals().getFirst(), ProgressEval.next(stage, r -> 0));

		var allTicked = ProgressEval.evaluate(p, s, Set.copyOf(p.stages().getFirst().goals().stream().map(g -> g.key()).toList()));
		assertNull(ProgressEval.next(allTicked.stages().getFirst(), r -> 0));
	}

	@Test
	void goalKeysSurviveReorderingAndNewGoals() {
		Path before = path("""
			{"paths": [{"id": "p", "stages": [{"id": "s", "goals": [
			  {"stat": "skill.combat", "min": 20}, {"items": ["SWORD"]}, {"manual": true, "label": "Talk to Bob!"}]}]}]}""");
		Path after = path("""
			{"paths": [{"id": "p", "stages": [{"id": "s", "goals": [
			  {"pet": "SHEEP", "tier": "rare"}, {"manual": true, "label": "Talk to Bob!"}, {"items": ["sword", "OTHER"]},
			  {"stat": "skill.combat", "min": 20}]}]}]}""");
		Set<String> keysBefore = Set.copyOf(before.stages().getFirst().goals().stream().map(g -> g.key()).toList());
		Set<String> keysAfter = Set.copyOf(after.stages().getFirst().goals().stream().map(g -> g.key()).toList());
		assertTrue(keysAfter.containsAll(keysBefore), keysBefore + " vs " + keysAfter);
		assertTrue(keysAfter.contains("p:s:pet:SHEEP:RARE"));
		assertTrue(keysAfter.contains("p:s:manual:talk_to_bob_"));
		assertTrue(keysAfter.contains("p:s:skill.combat@20"));
	}

	@Test
	void explicitIdsWinAndDuplicatesAreRejected() {
		Path p = path("""
			{"paths": [{"id": "p", "stages": [{"id": "s", "goals": [{"id": "sword", "items": ["SWORD"]}]}]}]}""");
		assertEquals("p:s:sword", p.stages().getFirst().goals().getFirst().key());
		assertThrows(ProgressionData.FormatException.class, () -> path("""
			{"paths": [{"id": "p", "stages": [{"id": "s", "goals": [{"items": ["SWORD"]}, {"items": ["SWORD", "X"]}]}]}]}"""));
	}

	@Test
	void warpsMustBePlainWords() {
		path("""
			{"paths": [{"id": "p", "stages": [{"id": "s", "goals": [{"manual": true, "label": "x"}],
			  "areas": [{"name": "Hub", "warp": "hub"}, {"name": "Nowhere"}]}]}]}""");
		assertThrows(ProgressionData.FormatException.class, () -> path("""
			{"paths": [{"id": "p", "stages": [{"id": "s", "goals": [{"manual": true, "label": "x"}],
			  "areas": [{"name": "Hub", "warp": "hub; /pay someone 1000"}]}]}]}"""));
	}

	@Test
	void tierBoostRaisesPetRarity() {
		assertEquals(3, PlayerState.petTier("epic", ""));
		assertEquals(4, PlayerState.petTier("EPIC", "PET_ITEM_TIER_BOOST"));
		assertEquals(5, PlayerState.petTier("MYTHIC", "PET_ITEM_TIER_BOOST"), "capped at mythic");
		assertEquals(0, PlayerState.petTier("SPECIAL", ""), "unknown counts as common");
	}
}
