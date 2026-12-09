package dev.janisfox.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class ProfilerTest {
	@Test
	void sortsByTotalTimeAndKeepsWorstCall() {
		Profiler.reset();
		Profiler.add("tick handler a", 1_000_000);
		Profiler.add("tick handler a", 3_000_000);
		Profiler.add("HUD widget b", 10_000_000);
		List<Profiler.Stat> top = Profiler.top(5);
		assertEquals("HUD widget b", top.get(0).source);
		assertEquals(2, top.get(1).calls());
		assertEquals(4_000_000, top.get(1).totalNanos());
		assertEquals(3_000_000, top.get(1).maxNanos());
		List<String> report = Profiler.report(5);
		assertEquals(3, report.size());
		assertTrue(report.get(2).contains("tick handler a  (2 calls, avg 2000.0 µs, max 3.00 ms)"), report.get(2));
		Profiler.reset();
		assertTrue(Profiler.top(5).isEmpty());
	}

	@Test
	void endIgnoresZeroStart() {
		Profiler.reset();
		Profiler.end("x", 0);
		assertTrue(Profiler.top(5).isEmpty());
	}
}
