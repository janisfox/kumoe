package dev.janisfox.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class HistoryDataTest {
	private static HistoryData.Day day(String date, double networth, double mining) {
		HistoryData.Day d = new HistoryData.Day();
		d.date = date;
		d.networth = networth;
		if (mining >= 0) d.stats.put("skill.mining", mining);
		return d;
	}

	@Test
	void sameDayMergesAndKeepsKnownValues() {
		HistoryData.History h = new HistoryData.History();
		HistoryData.record(h, day("2026-12-01", 100, 20));
		HistoryData.record(h, day("2026-12-01", -1, 21));
		assertEquals(1, h.days.size());
		assertEquals(100, h.days.getFirst().networth);
		assertEquals(21, h.days.getFirst().stats.get("skill.mining"));
	}

	@Test
	void changeSinceUsesNewestReadingBeforeCutoff() {
		HistoryData.History h = new HistoryData.History();
		HistoryData.record(h, day("2026-11-01", 50, -1));
		HistoryData.record(h, day("2026-12-01", 100, -1));
		HistoryData.record(h, day("2026-12-03", -1, -1)); // networth unknown that day
		HistoryData.record(h, day("2026-12-09", 160, -1));
		LocalDate today = LocalDate.parse("2026-12-09");
		assertEquals(60, HistoryData.changeSince(h, HistoryData.Metric.NETWORTH, today, 7));
		assertEquals(110, HistoryData.changeSince(h, HistoryData.Metric.NETWORTH, today, 30));
		assertTrue(Double.isNaN(HistoryData.changeSince(h, HistoryData.Metric.NETWORTH, today, 365)));
		assertEquals(160, HistoryData.latest(h, HistoryData.Metric.NETWORTH));
	}

	@Test
	void averagesAndTotals() {
		HistoryData.Day d = day("2026-12-09", -1, 30);
		d.stats.put("skill.farming", 50.0);
		d.stats.put("skill.runecrafting", 25.0); // not part of the average
		d.stats.put("slayer.zombie", 9.0);
		d.stats.put("slayer.wolf", 7.0);
		assertEquals(40, HistoryData.Metric.SKILL_AVERAGE.value(d));
		assertEquals(16, HistoryData.Metric.SLAYER_LEVELS.value(d));
		assertTrue(Double.isNaN(HistoryData.Metric.NETWORTH.value(d)));
		assertTrue(Double.isNaN(HistoryData.Metric.CATACOMBS.value(d)));
	}

	@Test
	void keepsAtMostMaxDaysInDateOrder() {
		HistoryData.History h = new HistoryData.History();
		LocalDate start = LocalDate.parse("2024-01-01");
		for (int i = HistoryData.MAX_DAYS + 9; i >= 0; i--) HistoryData.record(h, day(start.plusDays(i).toString(), i, -1));
		assertEquals(HistoryData.MAX_DAYS, h.days.size());
		assertTrue(h.days.getFirst().date.compareTo(h.days.getLast().date) < 0);
	}
}
