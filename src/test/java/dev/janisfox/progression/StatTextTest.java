package dev.janisfox.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class StatTextTest {
	@Test
	void readsTabListAndMenuLevels() {
		Map<String, Double> out = new HashMap<>();
		assertTrue(StatText.level(" Farming 50: MAX", out));
		assertTrue(StatText.level("Skills: Combat 25: 12.5%", out));
		assertTrue(StatText.level("Mining XLV", out));
		assertTrue(StatText.level("Catacombs 30: 4.2%", out));
		assertTrue(StatText.level("Mage XXIV", out));
		assertEquals(Map.of("skill.farming", 50.0, "skill.combat", 25.0, "skill.mining", 45.0, "catacombs", 30.0, "class.mage", 24.0), out);

		assertTrue(StatText.level("Dungeoneering 31", out));
		assertEquals(31.0, out.get("catacombs"));
	}

	@Test
	void ignoresOtherLines() {
		Map<String, Double> out = new HashMap<>();
		assertFalse(StatText.level("Farming Level 60", out), "reward rows in a skill menu");
		assertFalse(StatText.level("Cooking 20", out));
		assertFalse(StatText.level("[302] Mage", out));
		assertFalse(StatText.level("Farming XYZ", out));
		assertTrue(out.isEmpty());
	}

	@Test
	void romanNumerals() {
		assertEquals(4, StatText.number("IV"));
		assertEquals(49, StatText.number("XLIX"));
		assertEquals(60, StatText.number("LX"));
		assertEquals(17, StatText.number("17"));
		assertEquals(-1, StatText.number("XQ"));
	}

	@Test
	void magicalPower() {
		assertEquals(1234, StatText.magicalPower("Magical Power: 1,234"));
		assertEquals(987, StatText.magicalPower("Total Magical Power: 987"));
		assertEquals(-1, StatText.magicalPower("Magical Power Bonus: +5"));
	}
}
