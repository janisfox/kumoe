package dev.janisfox.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class TextUtilTest {
	@ParameterizedTest
	@CsvSource({
		"'1,234.5', 1234.5",
		"12k, 12000",
		"12K, 12000",
		"3.2M, 3200000",
		"1B, 1000000000",
		"' 5 ', 5",
		"-2.5k, -2500",
		"'515,000,000', 515000000",
		"0.1, 0.1",
	})
	void parseNumber(String in, double expected) {
		assertEquals(expected, TextUtil.parseNumber(in), 1e-6);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"", "   ", "abc", "k", "1.2.3", "12x"})
	void parseNumberRejectsGarbage(String in) {
		assertTrue(Double.isNaN(TextUtil.parseNumber(in)), () -> "expected NaN for " + in);
	}

	@ParameterizedTest
	@CsvSource({
		"0.5, 0.5",
		"7.3, 7.3",
		"0, 0.0",
		"1234, '1,234'",
		"515000000, '515,000,000'",
		"-1500, '-1,500'",
	})
	void formatCoins(double in, String expected) {
		assertEquals(expected, TextUtil.formatCoins(in));
	}

	@Test
	void formatCoinsHandlesNonFinite() {
		assertEquals("?", TextUtil.formatCoins(Double.NaN));
		assertEquals("?", TextUtil.formatCoins(Double.POSITIVE_INFINITY));
		assertEquals("?", TextUtil.formatCoinsShort(Double.NaN));
	}

	@ParameterizedTest
	@CsvSource({
		"999999, '999,999'",
		"1000000, 1M",
		"1234567, 1.23M",
		"45600000, 45.6M",
		"515000000, 515M",
		"999600000, 1B",
		"2100000000, 2.1B",
		"-2500000, -2.5M",
	})
	void formatCoinsShort(double in, String expected) {
		assertEquals(expected, TextUtil.formatCoinsShort(in));
	}

	@ParameterizedTest
	@CsvSource({
		"30, <1m",
		"-60, <1m",
		"720, 12m",
		"11100, 3h 5m",
		"187200, 2d 4h",
	})
	void formatAge(long seconds, String expected) {
		assertEquals(expected, TextUtil.formatAge(Duration.ofSeconds(seconds)));
	}

	@ParameterizedTest
	@CsvSource({
		"1h30m, 5400",
		"45m, 2700",
		"2d 3h, 183600",
		"90s, 90",
		"1H, 3600",
		"' 10 m ', 600",
	})
	void parseDuration(String in, long seconds) {
		assertEquals(Duration.ofSeconds(seconds), TextUtil.parseDuration(in));
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"", "abc", "1h x", "x1h", "0m", "5", "1y", "99999999999999999999h"})
	void parseDurationRejectsGarbage(String in) {
		assertNull(TextUtil.parseDuration(in));
	}

	@Test
	void stripRemovesFormattingCodes() {
		assertEquals("Hello World", TextUtil.strip("§aHello §l§kWorld"));
		assertEquals("", TextUtil.strip(null));
	}

	@Test
	void cleanDropsScoreboardFiller() {
		assertEquals("Purse: 12", TextUtil.clean("§6Purse: §e1⚽2 "));
		assertEquals("Late Winter 3rd", TextUtil.clean(" Late Winter 3rd\uD83C\uDF82"));
		assertEquals("", TextUtil.clean(null));
	}
}
