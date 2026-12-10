package dev.janisfox.misc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

class GeorgePricesTest {
	@Test
	void pricesByPetAndRarity() throws IOException {
		GeorgePrices g = GeorgePrices.parse(JsonParser.parseString(Files.readString(Path.of("data/pets/george.json"), StandardCharsets.UTF_8)));
		assertEquals(5_000_000, g.price("Black Cat", "LEGENDARY"));
		assertEquals(5_000, g.price("Bat", "LEGENDARY"));
		assertEquals(12_500, g.price("tiger", "UNCOMMON"));
		assertEquals(-1, g.price("Black Cat", "COMMON"));
		assertEquals(-1, g.price("Not A Pet", "EPIC"));
	}

	@Test
	void petNames() {
		assertEquals("Black Cat", GeorgePrices.petName("[Lvl 100] Black Cat"));
		assertEquals("Ender Dragon", GeorgePrices.petName("[Lvl 87] Ender Dragon ✦"));
		assertNull(GeorgePrices.petName("Aspect of the End"));
	}
}
