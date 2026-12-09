package dev.janisfox.price;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

class PricesParseTest {
	@Test
	void bazaarUsesTopOfOrderBookThenQuickStatus() {
		Map<String, Prices.BazaarPrice> m = Prices.parseBazaar(JsonParser.parseString("""
			{"success": true, "products": {
			  "ENCHANTED_DIAMOND": {
			    "buy_summary": [{"pricePerUnit": 10.5}, {"pricePerUnit": 11}],
			    "sell_summary": [{"pricePerUnit": 9.0}],
			    "quick_status": {"buyPrice": 12, "sellPrice": 8}},
			  "EMPTY_BOOK": {"buy_summary": [], "sell_summary": [], "quick_status": {"buyPrice": 3, "sellPrice": 2}},
			  "DEAD": {"quick_status": {"buyPrice": 0, "sellPrice": 0}},
			  "NO_QUICK": {"buy_summary": [{"pricePerUnit": 1.25}]}
			}}"""));
		assertEquals(new Prices.BazaarPrice(10.5, 9.0), m.get("ENCHANTED_DIAMOND"));
		assertEquals(new Prices.BazaarPrice(3, 2), m.get("EMPTY_BOOK"));
		assertEquals(new Prices.BazaarPrice(1.25, 0), m.get("NO_QUICK"));
		assertFalse(m.containsKey("DEAD"));
		assertEquals(3, m.size());
	}

	@Test
	void bazaarRejectsUnsuccessfulResponses() {
		assertThrows(IllegalStateException.class, () -> Prices.parseBazaar(JsonParser.parseString("{\"success\": false}")));
		assertThrows(IllegalStateException.class, () -> Prices.parseBazaar(JsonParser.parseString("{\"cause\": \"Invalid\"}")));
	}

	@Test
	void lowestBinKeepsOnlyNumbers() {
		Map<String, Double> m = Prices.parseLowestBin(JsonParser.parseString("""
			{"HYPERION": 1.2E9, "PET;3": 5000, "BAD": "x", "OBJ": {}, "NULL": null}"""));
		assertEquals(Map.of("HYPERION", 1.2e9, "PET;3", 5000.0), m);
	}

	@Test
	void averagesAcceptObjectsAndPlainNumbers() {
		Map<String, Prices.Average> m = Prices.parseAverages(JsonParser.parseString("""
			{"A": {"price": 100.5, "count": 4}, "B": 50, "C": {"count": 1}, "D": {"price": 7}}"""));
		assertEquals(new Prices.Average(100.5, 4), m.get("A"));
		assertEquals(new Prices.Average(50, 0), m.get("B"));
		assertEquals(new Prices.Average(7, 0), m.get("D"));
		assertFalse(m.containsKey("C"));
	}

	@Test
	void npcSellPricesSkipItemsWithoutOne() {
		Map<String, Double> m = Prices.parseNpc(JsonParser.parseString("""
			{"success": true, "items": [
			  {"id": "WHEAT", "npc_sell_price": 1},
			  {"id": "HYPERION"},
			  {"npc_sell_price": 3}
			]}"""));
		assertEquals(Map.of("WHEAT", 1.0), m);
		assertThrows(IllegalStateException.class, () -> Prices.parseNpc(JsonParser.parseString("{\"success\": false}")));
	}
}
