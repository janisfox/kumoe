package dev.janisfox.foraging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class FusionValueTest {
	@Test
	void shardIdsFromNames() {
		assertEquals("SHARD_HIDEONLEAF", FusionValue.idFromName("Hideonleaf Shard"));
		assertEquals("SHARD_BIRRIES", FusionValue.idFromName("3x Birries Shard"));
		assertEquals("SHARD_LAPIS_ZOMBIE", FusionValue.idFromName("Lapis Zombie Shard x2"));
		assertNull(FusionValue.idFromName("Close"));
		assertEquals(3, FusionValue.countFromName("3x Birries Shard", 1));
		assertEquals(2, FusionValue.countFromName("Lapis Zombie Shard x2", 1));
		assertEquals(5, FusionValue.countFromName("Hideonleaf Shard", 5));
	}

	@Test
	void groupsAndSortsByValue() {
		Map<String, Double> prices = Map.of("SHARD_HIDEONLEAF", 1000.0, "SHARD_BIRRIES", 50_000.0);
		List<FusionValue.Line> lines = FusionValue.lines(List.of(
			new FusionValue.Slot("", "Hideonleaf Shard", 4),
			new FusionValue.Slot("SHARD_BIRRIES", "Birries Shard", 1),
			new FusionValue.Slot("", "Hideonleaf Shard x2", 1),
			new FusionValue.Slot("", "Fusion Confirm", 1),
			new FusionValue.Slot("", "Invisibug Shard", 1)), id -> prices.getOrDefault(id, 0.0));
		assertEquals(List.of("Birries", "Hideonleaf", "Invisibug"), lines.stream().map(FusionValue.Line::name).toList());
		assertEquals(6, lines.get(1).count());
		assertEquals(6000, lines.get(1).total());
		assertEquals(0, lines.get(2).unit());
	}
}
