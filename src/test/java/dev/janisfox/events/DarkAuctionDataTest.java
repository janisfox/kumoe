package dev.janisfox.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

class DarkAuctionDataTest {
	private static List<DarkAuctionData.Entry> entries() throws IOException {
		return DarkAuctionData.parse(JsonParser.parseString(Files.readString(Path.of("data/events/dark_auction.json"), StandardCharsets.UTF_8)));
	}

	@Test
	void matchesByNamePetAndBook() throws IOException {
		List<DarkAuctionData.Entry> e = entries();
		assertEquals(20_000_000, DarkAuctionData.find(e, "Ender Artifact", null, "EPIC", Map.of()).minBid());
		assertEquals(10_000_000, DarkAuctionData.find(e, "[Lvl 1] Jellyfish", "Jellyfish", "LEGENDARY", Map.of()).minBid());
		assertEquals(500_000, DarkAuctionData.find(e, "[Lvl 1] Turtle", "Turtle", "EPIC", Map.of()).minBid());
		assertEquals(10_000_000, DarkAuctionData.find(e, "Enchanted Book", null, "RARE", Map.of("vicious", 5)).minBid());
		assertEquals(500_000, DarkAuctionData.find(e, "Enchanted Book", null, "RARE", Map.of("sharpness", 6)).minBid());
		assertNull(DarkAuctionData.find(e, "Enchanted Book", null, "RARE", Map.of("sharpness", 5)));
		assertNull(DarkAuctionData.find(e, "[Lvl 1] Turtle", "Turtle", "RARE", Map.of()));
	}
}
