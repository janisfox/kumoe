package dev.janisfox.waypoint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class CoordParserTest {
	@Test
	void labeledCoordinates() {
		assertEquals(new CoordParser.Result(12, 34, -56, "Party > Steve", true),
			CoordParser.find("Party > Steve: x: 12, y: 34, z: -56", false));
		assertEquals(new CoordParser.Result(1, 2, 3, "", true), CoordParser.find("X=1 Y=2 Z=3", false));
	}

	@Test
	void plainCoordinatesOnlyWhenAllowed() {
		assertNull(CoordParser.find("12 34 56", false));
		assertEquals(new CoordParser.Result(12, 34, 56, "Treasure", false), CoordParser.find("Treasure (12, 34, 56)", true));
		assertEquals(new CoordParser.Result(-2, 64, 10, "", false), CoordParser.find("-1.5,64.9,10", true));
	}

	@Test
	void noCoordinates() {
		assertNull(CoordParser.find("version 1.2.3 is out", true));
		assertNull(CoordParser.find("hello", true));
	}
}
