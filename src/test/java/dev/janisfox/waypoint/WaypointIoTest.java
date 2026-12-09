package dev.janisfox.waypoint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class WaypointIoTest {
	private static final int DEFAULT = 0xFFA78BFA;

	@Test
	void ownLineFormat() {
		List<Waypoint> list = WaypointIo.parse("Chest|10|70|-20|FF0000\nNo color|1|2|3", DEFAULT);
		assertEquals(2, list.size());
		assertEquals("Chest", list.get(0).name);
		assertEquals(-20, list.get(0).z);
		assertEquals(0xFFFF0000, list.get(0).color);
		assertEquals(DEFAULT, list.get(1).color);
	}

	@Test
	void jsonListsAndFreeText() {
		List<Waypoint> json = WaypointIo.parse("[{\"name\":\"A\",\"x\":1.7,\"y\":2,\"z\":-3.2}]", DEFAULT);
		assertEquals(1, json.size());
		assertEquals(1, json.getFirst().x);
		assertEquals(-4, json.getFirst().z);

		List<Waypoint> text = WaypointIo.parse("Spot x: 5, y: 6, z: 7", DEFAULT);
		assertEquals("Spot", text.getFirst().name);
	}

	@Test
	void badInputGivesEmptyList() {
		assertTrue(WaypointIo.parse(null, DEFAULT).isEmpty());
		assertTrue(WaypointIo.parse("   ", DEFAULT).isEmpty());
		assertTrue(WaypointIo.parse("nothing here", DEFAULT).isEmpty());
	}

	@Test
	void roundTrip() {
		List<Waypoint> in = List.of(new Waypoint("A|B", 1, 2, 3, 0xFF123456));
		List<Waypoint> out = WaypointIo.parse(WaypointIo.export(in), DEFAULT);
		assertEquals(1, out.size());
		assertEquals("A/B", out.getFirst().name);
		assertEquals(0xFF123456, out.getFirst().color);
	}
}
