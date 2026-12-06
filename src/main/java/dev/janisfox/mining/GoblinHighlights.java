package dev.janisfox.mining;

import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.render.Glow;
import net.minecraft.world.entity.Entity;

/** Glow on Golden Goblins and Treasure Hoarders (rare, easy to miss). Information only. */
final class GoblinHighlights {
	private static final int GOLD = 0xFFAA00;
	private static final int HOARDER = 0xFFFFFF;

	private GoblinHighlights() {}

	static void init() {
		Glow.register(e -> kind(e) == 1, () -> GOLD);
		Glow.register(e -> kind(e) == 2, () -> HOARDER);
	}

	private static int kind(Entity e) {
		if (!MiningModule.GOBLINS.isEnabled() || !MiningModule.inMiningArea()) return 0;
		SkyBlockMob mob = MobDetector.of(e);
		if (mob == null) return 0;
		if (mob.name().contains("Golden Goblin")) return 1;
		if (mob.name().contains("Treasure Hoarder")) return 2;
		return 0;
	}
}
