package dev.janisfox.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class ReportTextTest {
	@Test
	void redactsPlayerNameAndSecrets() {
		String out = ReportText.redact("Setting user: Steve123, key abcdef", List.of("Steve123", "abcdef"));
		assertEquals("Setting user: <redacted>, key <redacted>", out);
	}

	@Test
	void ignoresBlankAndShortSecrets() {
		assertEquals("a b c", ReportText.redact("a b c", java.util.Arrays.asList("", null, "b")));
	}

	@Test
	void redactsUrlKeysAndUuids() {
		String out = ReportText.redact(
			"GET https://api.hypixel.net/v2/skyblock/profiles?uuid=069a79f444e94726a5befca90e38aaf5&key=1b2c3d4e-0000 failed",
			List.of());
		assertEquals("GET https://api.hypixel.net/v2/skyblock/profiles?uuid=<uuid>&key=<redacted> failed", out);
		assertEquals("player <uuid>", ReportText.redact("player 069a79f4-44e9-4726-a5be-fca90e38aaf5", List.of()));
	}

	@Test
	void redactsLauncherArgsIpsMailAndHome() {
		assertEquals("--accessToken <redacted> --version 26.2",
			ReportText.redact("--accessToken eyJhbGciOi.abc --version 26.2", List.of()));
		assertEquals("Connecting to <ip>", ReportText.redact("Connecting to 192.168.1.20:25565", List.of()));
		assertEquals("mail <email>", ReportText.redact("mail someone@example.com", List.of()));
		assertEquals("/home/<user>/.minecraft/logs", ReportText.redact("/home/alex/.minecraft/logs", List.of()));
		assertEquals("C:\\Users\\<user>\\AppData", ReportText.redact("C:\\Users\\alex\\AppData", List.of()));
	}

	@Test
	void keepsOrdinaryText() {
		String line = "[12:00:00] [Render thread/WARN]: Missing key kumoe.foo in de_de, Kumoe 1.0.0+26.2";
		assertEquals(line, ReportText.redact(line, List.of()));
	}

	@Test
	void picksKumoeWarningsAndTheirStackTraces() {
		List<String> log = List.of(
			"[12:00:00] [Render thread/INFO]: Loading 120 mods",
			"[12:00:01] [Render thread/INFO]: [Kumoe] Loaded config",
			"[12:00:02] [Worker/WARN]: Bazaar price fetch failed: timed out",
			"[12:00:03] [Render thread/INFO]: Reloading resource packs",
			"[12:00:04] [Render thread/ERROR]: Kumoe tick handler crashed",
			"java.lang.IllegalStateException: boom",
			"\tat dev.janisfox.slayer.OwnBoss.tick(OwnBoss.java:42)",
			"\t... 12 more",
			"[12:00:05] [Render thread/INFO]: Stopping!",
			"\tat not.ours.Trace(After.java:1)");
		assertEquals(List.of(
			"[12:00:01] [Render thread/INFO]: [Kumoe] Loaded config",
			"[12:00:02] [Worker/WARN]: Bazaar price fetch failed: timed out",
			"[12:00:04] [Render thread/ERROR]: Kumoe tick handler crashed",
			"java.lang.IllegalStateException: boom",
			"\tat dev.janisfox.slayer.OwnBoss.tick(OwnBoss.java:42)",
			"\t... 12 more"), ReportText.relevantLogLines(log, 100));
	}

	@Test
	void keepsOnlyTheLastLines() {
		List<String> log = new ArrayList<>();
		for (int i = 0; i < 50; i++) log.add("[t] [main/WARN]: line " + i);
		List<String> out = ReportText.relevantLogLines(log, 10);
		assertEquals(10, out.size());
		assertEquals("[t] [main/WARN]: line 49", out.getLast());
		assertEquals("[t] [main/WARN]: line 40", out.getFirst());
	}

	@Test
	void issueUrlUsesTheFormAndEncodesFields() {
		String url = ReportText.issueUrl("janisfox/kumoe", "[Bug] ", "1.0.0+26.2 on Minecraft 26.2");
		assertTrue(url.startsWith("https://github.com/janisfox/kumoe/issues/new?template=bug_report.yml&"));
		assertTrue(url.contains("&title=%5BBug%5D%20"));
		assertTrue(url.contains("&version=1.0.0%2B26.2%20on%20Minecraft%2026.2"));
		assertFalse(url.contains(" "));
	}
}
