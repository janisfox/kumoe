package dev.janisfox.scoreboard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.janisfox.Kumoe;
import dev.janisfox.skyblock.SkyBlock;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * Builds the custom scoreboard rows every few ticks from the sidebar, the tab list and the element settings. A null
 * entry in {@link #rows()} marks a section divider.
 */
final class CustomScoreboard {
	private static final int INTERVAL = 5;
	private static final List<ScoreboardElement> ELEMENTS = Elements.all();

	private static List<ScoreboardElement.Row> rows = List.of();
	private static int version;
	private static int ticks;

	private CustomScoreboard() {}

	static List<ScoreboardElement> elements() { return ELEMENTS; }

	/** Rows top to bottom; null is a divider between two sections. */
	static List<ScoreboardElement.Row> rows() { return rows; }

	/** Changes whenever {@link #rows()} is rebuilt. */
	static int version() { return version; }

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < INTERVAL) return;
			ticks = 0;
			if (!ScoreboardModule.FEATURE.isEnabled() || !SkyBlock.inSkyBlock()) {
				if (!rows.isEmpty()) {
					rows = List.of();
					version++;
				}
				return;
			}
			try {
				rows = build();
				version++;
			} catch (RuntimeException e) {
				Kumoe.LOGGER.warn("Custom scoreboard failed", e);
			}
		});
	}

	private static List<ScoreboardElement.Row> build() {
		ScoreboardContext ctx = new ScoreboardContext(SkyBlock.scoreboardLines(), SkyBlock.scoreboardFormatted());
		// Every element runs so that claiming does not depend on what the player hides.
		Map<String, List<ScoreboardElement.Row>> byId = new HashMap<>();
		Map<String, ScoreboardElement.Section> sections = new HashMap<>();
		for (ScoreboardElement e : ELEMENTS) {
			byId.put(e.id(), e.lines(ctx));
			sections.put(e.id(), e.section());
		}

		boolean dividers = ScoreboardModule.DIVIDERS.get();
		List<ScoreboardElement.Row> out = new ArrayList<>();
		ScoreboardElement.Section last = null;
		for (String entry : ScoreboardModule.ORDER.get()) {
			if (ElementOrderSetting.hidden(entry)) continue;
			List<ScoreboardElement.Row> part = byId.get(entry);
			if (part == null || part.isEmpty()) continue;
			ScoreboardElement.Section section = sections.get(entry);
			if (dividers && last != null && section != last) out.add(null);
			last = section;
			out.addAll(part);
		}
		return java.util.Collections.unmodifiableList(out);
	}
}
