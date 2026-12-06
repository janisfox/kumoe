package dev.janisfox.scoreboard;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.Kumoe;
import dev.janisfox.skyblock.SkyBlock;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.network.chat.Component;

/** Builds the custom scoreboard text every few ticks from the sidebar, the tab list and the element settings. */
final class CustomScoreboard {
	private static final int INTERVAL = 5;
	private static final List<ScoreboardElement> ELEMENTS = Elements.all();

	private static List<Component> lines = List.of();
	private static int ticks;

	private CustomScoreboard() {}

	static List<ScoreboardElement> elements() { return ELEMENTS; }

	static List<Component> lines() { return lines; }

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < INTERVAL) return;
			ticks = 0;
			if (!ScoreboardModule.FEATURE.isEnabled() || !SkyBlock.inSkyBlock()) {
				lines = List.of();
				return;
			}
			try {
				lines = build();
			} catch (RuntimeException e) {
				Kumoe.LOGGER.warn("Custom scoreboard failed", e);
			}
		});
	}

	private static List<Component> build() {
		ScoreboardContext ctx = new ScoreboardContext(SkyBlock.scoreboardLines());
		// Every element runs so that claiming does not depend on what the player hides.
		java.util.Map<String, List<Component>> byId = new java.util.HashMap<>();
		for (ScoreboardElement e : ELEMENTS) byId.put(e.id(), e.lines(ctx));

		List<Component> out = new ArrayList<>();
		for (String entry : ScoreboardModule.ORDER.get()) {
			if (ElementOrderSetting.hidden(entry)) continue;
			List<Component> part = byId.get(entry);
			if (part != null) out.addAll(part);
		}
		return List.copyOf(out);
	}
}
