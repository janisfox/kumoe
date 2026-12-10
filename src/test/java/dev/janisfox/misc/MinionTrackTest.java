package dev.janisfox.misc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class MinionTrackTest {
	private static final long HOUR = 3_600_000L;

	@Test
	void countsItemsAddedBetweenLooks() {
		MinionTrack t = new MinionTrack();
		t.observe(Map.of("CRUDE_GABAGOOL", 10), false, HOUR);
		t.observe(Map.of("CRUDE_GABAGOOL", 30, "CHILI_PEPPER", 1), false, 3 * HOUR);
		assertEquals(2, t.hours(), 1e-9);
		assertEquals(20, t.produced.get("CRUDE_GABAGOOL"));
		assertEquals(1, t.produced.get("CHILI_PEPPER"));
		// 20 x 100 + 1 x 5,000 over 2 h
		assertEquals(3_500, t.valuePerHour(id -> id.equals("CHILI_PEPPER") ? 5_000 : 100), 1e-9);
	}

	@Test
	void skipsCollectedAndFullIntervals() {
		MinionTrack t = new MinionTrack();
		t.observe(Map.of("COBBLESTONE", 500), false, 0);
		t.observe(Map.of("COBBLESTONE", 10), false, HOUR); // collected: not counted, new baseline
		assertEquals(0, t.watchedMs);
		t.observe(Map.of("COBBLESTONE", 900), true, 2 * HOUR); // full: may have stopped
		t.observe(Map.of("COBBLESTONE", 900), true, 5 * HOUR);
		assertEquals(0, t.watchedMs);
		t.observe(Map.of(), false, 6 * HOUR); // collected
		t.observe(Map.of("COBBLESTONE", 64), false, 7 * HOUR);
		assertEquals(HOUR, t.watchedMs);
		assertEquals(64, t.produced.get("COBBLESTONE"));
	}

	@Test
	void noRateBeforeAnHour() {
		MinionTrack t = new MinionTrack();
		t.observe(Map.of("COBBLESTONE", 1), false, 0);
		t.observe(Map.of("COBBLESTONE", 50), false, HOUR / 2);
		assertEquals(0, t.valuePerHour(id -> 1));
	}

	@Test
	void fuelDurationFromRepoLore() {
		// INFERNO_FUEL_CRUDE_GABAGOOL, CATALYST, ENCHANTED_COAL, ENCHANTED_LAVA_BUCKET in the item repo
		assertEquals(24, MinionTrack.fuelHours(List.of("Minion Fuel", "", "Can be used as minion fuel",
			"exclusively in the Inferno minion for", "24 hours!", "", "Speed multiplier: 10x")));
		assertEquals(3, MinionTrack.fuelHours(List.of("Minion Fuel", "", "When in a minion, this increases the",
			"number of resources created by 3x", "for 3 hours!")));
		assertEquals(24, MinionTrack.fuelHours(List.of("Minion Fuel", "Collection Item", "", "Increases the speed of",
			"your minion by 10% for 24", "hours!")));
		assertEquals(0, MinionTrack.fuelHours(List.of("Minion Fuel", "", "Increases the speed of your minion",
			"by 25%. Unlimited Duration!")));
		assertEquals(-1, MinionTrack.fuelHours(List.of("Minion Fuel")));
		assertEquals(48, MinionTrack.fuelHours(List.of("lasts for 2 days")));
	}

	@Test
	void fuelCostPerHour() {
		assertEquals(1_000, MinionTrack.fuelPerHour(24, 24_000), 1e-9);
		assertEquals(0, MinionTrack.fuelPerHour(0, 0));
		assertEquals(-1, MinionTrack.fuelPerHour(-1, 5));
		assertEquals(-1, MinionTrack.fuelPerHour(24, 0));
	}
}
