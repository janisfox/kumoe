package dev.janisfox.mining;

import java.util.List;

import dev.janisfox.feature.Category;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.tracker.ProfitTracker;
import dev.janisfox.tracker.TrackerHud;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Crystal Hollows extras: an area label HUD (area name and distance to the Crystal Nucleus at the middle of the map)
 * and a nucleus run counter (each entry to the nucleus area counts one run, with time per run).
 */
final class CrystalHollowsExtras {
	/** The nucleus sits in the middle of the 624 block wide hollows (x/z 202 to 823). */
	private static final double CENTER = 513;

	static final ProfitTracker NUCLEUS = new ProfitTracker("nucleus", "Nucleus runs", Category.MINING);
	private static boolean inNucleus;
	private static long enteredAt;
	private static String lastArea = "";
	private static int ticks;

	private CrystalHollowsExtras() {}

	static void init() {
		TrackerHud.register(NUCLEUS, () -> MiningModule.NUCLEUS_RUNS.isEnabled() && SkyBlock.isOn(Island.CRYSTAL_HOLLOWS), 0.01f, 0.62f);
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			lastArea = SkyBlock.area() == null ? "" : SkyBlock.area();
			boolean now = SkyBlock.isOn(Island.CRYSTAL_HOLLOWS) && lastArea.contains("Crystal Nucleus");
			if (now && !inNucleus && MiningModule.NUCLEUS_RUNS.isEnabled()) {
				NUCLEUS.addCount("Runs");
				enteredAt = System.currentTimeMillis();
			} else if (!now && inNucleus && MiningModule.NUCLEUS_RUNS.isEnabled()) {
				NUCLEUS.addCount("Seconds in nucleus", (System.currentTimeMillis() - enteredAt) / 1000);
			}
			inNucleus = now;
		});
		TextHud.of("mining.area", "Hollows area", CrystalHollowsExtras::lines)
			.refreshTicks(10)
			.minWidth(110)
			.at(0.01f, 0.1f)
			.showWhen(() -> MiningModule.AREA_LABELS.isEnabled() && SkyBlock.isOn(Island.CRYSTAL_HOLLOWS))
			.register();
	}

	private static List<Component> lines() {
		Theme t = Theme.current;
		Minecraft mc = Minecraft.getInstance();
		Component area = Component.literal(lastArea.isEmpty() ? "Crystal Hollows" : lastArea).withColor(t.text());
		if (mc.player == null) return List.of(area);
		double dx = mc.player.getX() - CENTER, dz = mc.player.getZ() - CENTER;
		long dist = Math.round(Math.sqrt(dx * dx + dz * dz));
		return List.of(area, Component.literal("Nucleus: " + dist + "m").withColor(t.textMuted()));
	}
}
