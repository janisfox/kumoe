package dev.janisfox.foraging;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.util.Patterns;

/**
 * Value of the hunting shards shown in a fusion menu, grouped by shard and sorted by total value. No Minecraft
 * classes, so it is unit tested.
 */
final class FusionValue {
	/** Item name of a shard (unverified): {@code "Hideonleaf Shard"}, {@code "Hideonleaf Shard x3"}, {@code "3x Hideonleaf Shard"}. */
	private static final Pattern SHARD_NAME = Patterns.compile("foraging.FusionValue.SHARD_NAME", "^(?:(\\d+)x )?(.+?) Shard(?: x(\\d+))?$");

	/** One kind of shard in the menu. {@code unit} is 0 when it has no price. */
	record Line(String name, String id, int count, double unit) {
		double total() { return unit * count; }
	}

	/** A slot's item: SkyBlock id (may be empty), plain name and stack count. */
	record Slot(String id, String name, int count) {}

	private FusionValue() {}

	/** {@code SHARD_<NAME>} for a shard item name, or null if the name is not a shard's. */
	static String idFromName(String plainName) {
		Matcher m = SHARD_NAME.matcher(plainName.strip());
		if (!m.matches()) return null;
		return "SHARD_" + m.group(2).strip().toUpperCase(Locale.ROOT).replace(' ', '_').replace("'", "");
	}

	/** Shard count from the name ({@code "3x ..."} or {@code "... x3"}), else the stack size. */
	static int countFromName(String plainName, int stackCount) {
		Matcher m = SHARD_NAME.matcher(plainName.strip());
		if (!m.matches()) return stackCount;
		String n = m.group(1) != null ? m.group(1) : m.group(3);
		return n != null ? Integer.parseInt(n) : stackCount;
	}

	/** Groups the shard slots of a menu; non-shard slots are skipped. */
	static List<Line> lines(List<Slot> slots, ToDoubleFunction<String> price) {
		Map<String, Line> byId = new LinkedHashMap<>();
		for (Slot s : slots) {
			String id = s.id() != null && s.id().startsWith("SHARD_") ? s.id() : idFromName(s.name());
			if (id == null) continue;
			int count = countFromName(s.name(), s.count());
			Matcher m = SHARD_NAME.matcher(s.name().strip());
			String name = m.matches() ? m.group(2).strip() : s.name();
			Line old = byId.get(id);
			byId.put(id, new Line(name, id, (old == null ? 0 : old.count()) + count, Math.max(0, price.applyAsDouble(id))));
		}
		List<Line> out = new ArrayList<>(byId.values());
		out.sort(Comparator.comparingDouble(Line::total).reversed().thenComparing(Line::name));
		return out;
	}
}
