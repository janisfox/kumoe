package dev.janisfox.dungeons;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.skyblock.SkyBlock;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** The five (or fewer) players of the current run, read from the tab list twice a second. */
final class DungeonRoster {
	// Tab: "[MVP+] Name ♲ (Mage XX)", "Name (Healer 35)", "Name (DEAD)", "Name (EMPTY)" (class unknown while dead)
	private static final Pattern MEMBER = Pattern.compile(
		"^(?:\\[[^\\]]+\\] )?(\\w{3,16})(?: \\S+)* \\((?:(Archer|Berserk|Healer|Mage|Tank)(?: ([IVXLC]+|\\d+))?|(DEAD)|EMPTY)\\)$");

	/** One player of the run; {@code cls} is "" while unknown. */
	record Member(String name, String cls, String level, boolean dead) {}

	private static volatile List<Member> members = List.of();
	private static final Map<String, String> CLASS_BY_NAME = new HashMap<>();
	private static boolean hooked;

	private DungeonRoster() {}

	static void init() {
		if (hooked) return;
		hooked = true;
		int[] counter = {0};
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++counter[0] < 10) return;
			counter[0] = 0;
			update();
		});
	}

	static List<Member> members() {
		return members;
	}

	/** Class of a player of the run, or null. */
	static String classOf(String name) {
		return CLASS_BY_NAME.get(name);
	}

	static boolean contains(String name) {
		return CLASS_BY_NAME.containsKey(name);
	}

	static void clear() {
		members = List.of();
		CLASS_BY_NAME.clear();
	}

	/** RGB of a dungeon class (the in-game class colors). */
	static int color(String cls) {
		return switch (cls == null ? "" : cls) {
			case "Archer" -> 0xFFAA00;
			case "Berserk" -> 0xFF5555;
			case "Healer" -> 0xFF55FF;
			case "Mage" -> 0x55FFFF;
			case "Tank" -> 0x55FF55;
			default -> 0xAAAAAA;
		};
	}

	private static void update() {
		if (!DungeonState.inRun()) {
			if (!members.isEmpty()) clear();
			return;
		}
		List<Member> next = new ArrayList<>(5);
		for (String line : SkyBlock.tabLines()) {
			Matcher m = MEMBER.matcher(line);
			if (!m.matches()) continue;
			String name = m.group(1);
			boolean dead = m.group(4) != null;
			String cls = m.group(2) != null ? m.group(2) : CLASS_BY_NAME.getOrDefault(name, "");
			if (!cls.isEmpty()) CLASS_BY_NAME.put(name, cls);
			else CLASS_BY_NAME.putIfAbsent(name, "");
			next.add(new Member(name, cls, m.group(3) == null ? "" : m.group(3), dead));
		}
		members = List.copyOf(next);
	}
}
