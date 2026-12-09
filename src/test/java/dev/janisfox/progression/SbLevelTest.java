package dev.janisfox.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class SbLevelTest {
	@Test
	void xpPerLevelBands() {
		assertEquals(5, SbLevel.skillSbXp(10));
		assertEquals(10, SbLevel.skillSbXp(11));
		assertEquals(20, SbLevel.skillSbXp(50));
		assertEquals(30, SbLevel.skillSbXp(60));
		assertEquals(0, SbLevel.skillSbXp(61));
		assertEquals(20, SbLevel.catacombsSbXp(39));
		assertEquals(40, SbLevel.catacombsSbXp(40));
		assertEquals(0, SbLevel.catacombsSbXp(51));
	}

	@Test
	void cheapestFirstAndCapsSkipped() {
		List<SbLevel.Step> steps = SbLevel.steps(Map.of("skill.mining", 30.0, "skill.taming", 5.0,
			"skill.farming", 60.0, "catacombs", 20.0, "skill.runecrafting", 3.0));
		assertEquals(List.of("Taming", "Catacombs", "Mining"), steps.stream().map(SbLevel.Step::name).toList());
		assertEquals(5, steps.getFirst().from());
		assertEquals(750, steps.getFirst().xp()); // level 5 -> 6
		assertEquals(5, steps.getFirst().sbXp());
		assertTrue(steps.get(1).xpPerSbXp() < steps.get(2).xpPerSbXp());
	}

	@Test
	void levelFromTotalXp() {
		assertEquals(312, SbLevel.level(31_245));
		assertEquals(45, SbLevel.xpIntoLevel(31_245));
	}
}
