package dev.janisfox.mining;

import dev.janisfox.Kumoe;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

/** Frost vignette on the screen edges that grows with your cold. Purely visual. */
final class ColdOverlay {
	private ColdOverlay() {}

	static void init() {
		HudElementRegistry.addFirst(Kumoe.id("mining_cold"), (g, delta) -> {
			int cold = ColdWarning.cold();
			if (cold <= 0 || !MiningModule.COLD_OVERLAY.get() || !MiningModule.COLD.isEnabled()) return;
			int w = g.guiWidth(), h = g.guiHeight();
			float f = Math.min(1f, cold / 100f);
			int edge = Math.max(4, (int) (Math.min(w, h) * 0.18f * f));
			int steps = 6;
			for (int i = 0; i < steps; i++) {
				int a = (int) (110 * f * (steps - i) / steps);
				int color = a << 24 | Theme.current.frost();
				int off = edge * i / steps, thick = Math.max(1, edge / steps);
				Draw.rect(g, off, off, w - 2 * off, thick, color);
				Draw.rect(g, off, h - off - thick, w - 2 * off, thick, color);
				Draw.rect(g, off, off + thick, thick, h - 2 * off - 2 * thick, color);
				Draw.rect(g, w - off - thick, off + thick, thick, h - 2 * off - 2 * thick, color);
			}
		});
	}
}
