package dev.janisfox.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;

class MuseumDataTest {
	private static final String RESOURCE = """
		{"success": true, "items": [
		  {"id": "ASPECT_OF_THE_END", "museum_data": {"donation_xp": 5, "type": "WEAPONS"}},
		  {"id": "ASPECT_OF_THE_VOID", "museum_data": {"donation_xp": 8, "type": "WEAPONS", "parent": {"parent": "ASPECT_OF_THE_END"}}},
		  {"id": "SPEED_TALISMAN", "museum_data": {"donation_xp": 1, "type": "RARITIES"}},
		  {"id": "FARM_ARMOR_HELMET", "museum_data": {"armor_set_donation_xp": {"FARM_ARMOR": 4}, "type": "ARMOR_SETS"}},
		  {"id": "FARM_ARMOR_CHESTPLATE", "museum_data": {"armor_set_donation_xp": {"FARM_ARMOR": 4}, "type": "ARMOR_SETS"}},
		  {"id": "DIRT", "npc_sell_price": 1}
		]}""";

	private static Map<String, MuseumData.Donation> all() {
		return MuseumData.parse(JsonParser.parseString(RESOURCE).getAsJsonObject());
	}

	@Test
	void parsesItemsAndArmorSets() {
		Map<String, MuseumData.Donation> all = all();
		assertEquals(Set.of("ASPECT_OF_THE_END", "ASPECT_OF_THE_VOID", "SPEED_TALISMAN", "FARM_ARMOR"), all.keySet());
		MuseumData.Donation set = all.get("FARM_ARMOR");
		assertEquals("ARMOR_SETS", set.type());
		assertEquals(4, set.xp());
		assertEquals(List.of("FARM_ARMOR_HELMET", "FARM_ARMOR_CHESTPLATE"), set.pieces());
		assertEquals("ASPECT_OF_THE_END", all.get("ASPECT_OF_THE_VOID").parent());
	}

	@Test
	void donatingAnUpgradeCoversItsLowerTier() {
		Map<String, MuseumData.Donation> all = all();
		Set<String> covered = MuseumData.covered(all, Set.of("ASPECT_OF_THE_VOID"), Set.of());
		assertTrue(covered.contains("ASPECT_OF_THE_END"));
		covered = MuseumData.covered(all, Set.of("ASPECT_OF_THE_END"), Set.of());
		assertFalse(covered.contains("ASPECT_OF_THE_VOID"));
	}

	@Test
	void armorSetNeedsEveryPieceSeen() {
		Map<String, MuseumData.Donation> all = all();
		assertFalse(MuseumData.covered(all, Set.of(), Set.of("FARM_ARMOR_HELMET")).contains("FARM_ARMOR"));
		assertTrue(MuseumData.covered(all, Set.of(), Set.of("FARM_ARMOR_HELMET", "FARM_ARMOR_CHESTPLATE")).contains("FARM_ARMOR"));
	}

	@Test
	void missingSortedByCostPerXpWithUnpricedLast() {
		Map<String, Double> prices = Map.of("ASPECT_OF_THE_END", 100_000.0, "ASPECT_OF_THE_VOID", 400_000.0,
			"SPEED_TALISMAN", 10_000.0, "FARM_ARMOR_HELMET", 1_000.0);
		List<MuseumData.Missing> missing = MuseumData.missing(all(), Set.of(), id -> prices.getOrDefault(id, 0.0));
		assertEquals(List.of("SPEED_TALISMAN", "ASPECT_OF_THE_END", "ASPECT_OF_THE_VOID", "FARM_ARMOR"),
			missing.stream().map(m -> m.donation().key()).toList());
		assertEquals(0, missing.getLast().cost()); // chestplate has no price
	}
}
