package dev.janisfox.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class CakePricesTest {
	private static final long HOUR = 3600_000L;

	@Test
	void keepsCheapestFreshPrice() {
		CakePrices.Book b = new CakePrices.Book();
		assertTrue(CakePrices.record(b, 12, 50_000, 0));
		assertFalse(CakePrices.record(b, 12, 70_000, HOUR));
		assertTrue(CakePrices.record(b, 12, 40_000, 2 * HOUR));
		assertEquals(40_000, b.years.get(12).price);
		// after three days any listing replaces the old one
		assertTrue(CakePrices.record(b, 12, 90_000, 2 * HOUR + CakePrices.MAX_AGE_MS));
		assertEquals(90_000, b.years.get(12).price);
		assertFalse(CakePrices.record(b, 0, 1, 0));
	}

	@Test
	void cheapestMissingSkipsOwnedAndStale() {
		CakePrices.Book b = new CakePrices.Book();
		CakePrices.record(b, 1, 900, 0);
		CakePrices.record(b, 2, 100, 10 * HOUR);
		CakePrices.record(b, 3, 500, 10 * HOUR);
		CakePrices.record(b, 4, 50, 10 * HOUR);
		List<CakePrices.Offer> offers = CakePrices.cheapestMissing(b, Set.of(4), CakePrices.MAX_AGE_MS + HOUR);
		assertEquals(List.of(2, 3), offers.stream().map(CakePrices.Offer::year).toList());
	}
}
