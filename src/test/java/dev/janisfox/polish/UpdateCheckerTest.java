package dev.janisfox.polish;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class UpdateCheckerTest {
	@Test
	void comparesNumericallyAndIgnoresMinecraftSuffix() {
		assertTrue(UpdateChecker.compare("1.10.0", "1.9.9") > 0);
		assertTrue(UpdateChecker.compare("1.0.0+26.2", "1.0.1+26.2") < 0);
		assertEquals(0, UpdateChecker.compare("1.0", "1.0.0"));
		assertEquals(0, UpdateChecker.compare("1.2.0+26.2", "1.2.0+26.3"));
		assertEquals(0, UpdateChecker.compare("dev", "1.0.0"));
	}
}
