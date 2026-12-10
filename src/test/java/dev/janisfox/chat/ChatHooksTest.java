package dev.janisfox.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ChatHooksTest {
	@AfterEach
	void restore() {
		ChatHooks.setOverrides(Map.of());
	}

	@Test
	void chatNeedsTheWholeLineActionBarDoesNot() {
		Pattern p = Pattern.compile("\\+([\\d,.]+) Foraging \\(([\\d,.]+)%\\)");
		String bar = "❤ 2000/2000     +12.5 Foraging (45.2%)     ❈ 500/500✎ Mana";
		assertFalse(new ChatHooks.Handler(p, m -> {}, ChatHooks.Kind.CHAT, "t").test(bar));
		assertTrue(new ChatHooks.Handler(p, m -> {}, ChatHooks.Kind.ACTION_BAR, "t").test(bar));
	}

	@Test
	void overrideMustKeepTheGroups() {
		assertNull(ChatHooks.checkOverride("^You got (\\d+) (.+)!$", "^You (?:got|received) (\\d+)x? (.+)!$"));
		assertNotNull(ChatHooks.checkOverride("^You got (\\d+) (.+)!$", "^You got (.+)!$"));
		assertNotNull(ChatHooks.checkOverride("^You got (\\d+)$", "^You got ((\\d+)$"));
	}

	@Test
	void overrideReplacesThePatternOfExistingAndNewHooks() {
		String original = "^OLD WORDING (\\d+)$";
		ChatHooks.Handler before = new ChatHooks.Handler(Pattern.compile(original), m -> {}, ChatHooks.Kind.CHAT, "t");
		assertEquals(1, ChatHooks.setOverrides(Map.of(original, "^NEW WORDING (\\d+)$", "^(a)$", "^b$")));
		ChatHooks.Handler after = new ChatHooks.Handler(Pattern.compile(original), m -> {}, ChatHooks.Kind.CHAT, "t");
		assertTrue(after.isOverridden());
		assertTrue(after.test("NEW WORDING 4"));
		assertFalse(after.test("OLD WORDING 4"));
		// handlers not registered through ChatHooks aren't in its lists, so only new ones pick the override up
		assertFalse(before.isOverridden());
	}
}
