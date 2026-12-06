package dev.janisfox.mining;

import dev.janisfox.render.WorldRender;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;

/**
 * Precision mining highlight: the weak spot of the block you mine is marked by crit particles; a small box is drawn
 * there for a moment. Highlight only. Particle type is a guess and needs an in-game check.
 */
final class PrecisionMining {
	private static final long SHOW_MS = 1500;
	private static final double MAX_DIST_SQ = 10 * 10;

	private static volatile double x, y, z;
	private static volatile long at;

	private PrecisionMining() {}

	static void init() {
		WorldRender.onRender(ctx -> {
			if (!MiningModule.PRECISION.isEnabled() || System.currentTimeMillis() - at > SHOW_MS) return;
			double s = 0.12;
			ctx.box(new AABB(x - s, y - s, z - s, x + s, y + s, z + s), 0x80FFFFFF, 0xFFA78BFA, 2f, true);
		});
	}

	static void onCrit(double px, double py, double pz) {
		if (!MiningModule.PRECISION.isEnabled() || !MiningModule.inMiningArea()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.distanceToSqr(px, py, pz) > MAX_DIST_SQ) return;
		x = px;
		y = py;
		z = pz;
		at = System.currentTimeMillis();
	}
}
